"""
Authentication and Session Business Logic Service.
Handles registration, credentials verification, atomic refresh token rotation,
theft/reuse detection with token family revocation, and session invalidation.
"""

from datetime import datetime, timedelta, timezone
from typing import Optional, Tuple
import uuid
from fastapi import HTTPException, status
from sqlalchemy import or_, select, update
from sqlalchemy.ext.asyncio import AsyncSession
from app.core.config import settings
from app.core.security import (
    create_access_token,
    generate_opaque_token,
    hash_password,
    hash_token,
    verify_password,
)
from app.models.session import UserSession
from app.models.user import User


def to_epoch_ms(dt: datetime) -> int:
    """Convert UTC datetime to epoch milliseconds."""
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return int(dt.timestamp() * 1000)


class AuthService:
    @staticmethod
    async def register_user(
        db: AsyncSession,
        username: str,
        email: str,
        password: str,
        client_ip: Optional[str] = None,
        user_agent: Optional[str] = None,
    ) -> Tuple[User, str, str, int]:
        """
        Register a new user identity and issue initial authentication credentials.
        Returns: (user, access_token, refresh_token, expires_at_ms)
        """
        normalized_email = email.strip().lower()
        normalized_username = username.strip()

        # Check for existing email or username conflict
        existing_stmt = select(User).where(
            or_(
                User.email == normalized_email,
                User.username == normalized_username,
            )
        )
        existing_result = await db.execute(existing_stmt)
        existing_user = existing_result.scalar_one_or_none()

        if existing_user is not None:
            if existing_user.email.lower() == normalized_email:
                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail="An account with this email already exists.",
                )
            else:
                raise HTTPException(
                    status_code=status.HTTP_409_CONFLICT,
                    detail="An account with this username already exists.",
                )

        # Hash password using Argon2id
        hashed_password = hash_password(password)

        # Create user record
        user = User(
            email=normalized_email,
            username=normalized_username,
            password_hash=hashed_password,
            is_active=True,
        )
        db.add(user)
        await db.flush()  # Assigns user.id

        # Generate initial session and refresh token
        raw_refresh_token = generate_opaque_token()
        refresh_hash = hash_token(raw_refresh_token)
        family_id = uuid.uuid4()
        now = datetime.now(timezone.utc)
        refresh_expires = now + timedelta(days=settings.REFRESH_TOKEN_EXPIRE_DAYS)

        session = UserSession(
            user_id=user.id,
            refresh_token_hash=refresh_hash,
            token_family_id=family_id,
            is_consumed=False,
            is_revoked=False,
            expires_at=refresh_expires,
            client_ip=client_ip,
            user_agent=user_agent,
        )
        db.add(session)
        await db.flush()  # Assigns session.id

        # Issue access token
        access_token, access_exp = create_access_token(
            user_id=str(user.id),
            session_id=str(session.id),
        )

        await db.commit()
        await db.refresh(user)

        return user, access_token, raw_refresh_token, to_epoch_ms(access_exp)

    @staticmethod
    async def authenticate_user(
        db: AsyncSession,
        email_or_username: str,
        password: str,
        client_ip: Optional[str] = None,
        user_agent: Optional[str] = None,
    ) -> Tuple[User, str, str, int]:
        """
        Authenticate an existing user via email or username.
        Returns: (user, access_token, refresh_token, expires_at_ms)
        """
        identifier = email_or_username.strip()

        # Query user by email (case-insensitive) or username
        stmt = select(User).where(
            or_(
                User.email == identifier.lower(),
                User.username == identifier,
            )
        )
        result = await db.execute(stmt)
        user = result.scalar_one_or_none()

        if user is None or not verify_password(password, user.password_hash):
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Incorrect email, username, or password.",
                headers={"WWW-Authenticate": "Bearer"},
            )

        if not user.is_active:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="User account has been disabled.",
            )

        # Issue new session with a new token family
        raw_refresh_token = generate_opaque_token()
        refresh_hash = hash_token(raw_refresh_token)
        family_id = uuid.uuid4()
        now = datetime.now(timezone.utc)
        refresh_expires = now + timedelta(days=settings.REFRESH_TOKEN_EXPIRE_DAYS)

        session = UserSession(
            user_id=user.id,
            refresh_token_hash=refresh_hash,
            token_family_id=family_id,
            is_consumed=False,
            is_revoked=False,
            expires_at=refresh_expires,
            client_ip=client_ip,
            user_agent=user_agent,
        )
        db.add(session)
        await db.flush()

        access_token, access_exp = create_access_token(
            user_id=str(user.id),
            session_id=str(session.id),
        )

        await db.commit()
        await db.refresh(user)

        return user, access_token, raw_refresh_token, to_epoch_ms(access_exp)

    @staticmethod
    async def rotate_refresh_token(
        db: AsyncSession,
        raw_refresh_token: str,
        client_ip: Optional[str] = None,
        user_agent: Optional[str] = None,
    ) -> Tuple[User, str, str, int]:
        """
        Atomically rotate an opaque refresh token with concurrency protection
        and automatic token reuse detection (family revocation).
        Returns: (user, access_token, new_refresh_token, expires_at_ms)
        """
        token_hash = hash_token(raw_refresh_token.strip())
        now = datetime.now(timezone.utc)

        # 1. Attempt atomic consumption via conditional UPDATE with RETURNING
        update_stmt = (
            update(UserSession)
            .where(
                UserSession.refresh_token_hash == token_hash,
                UserSession.is_consumed == False,
                UserSession.is_revoked == False,
            )
            .values(is_consumed=True, last_used_at=now)
            .returning(
                UserSession.id,
                UserSession.user_id,
                UserSession.token_family_id,
                UserSession.expires_at,
            )
        )
        update_result = await db.execute(update_stmt)
        consumed_row = update_result.first()

        if consumed_row is None:
            # Token could not be consumed atomically: check whether it was already consumed or revoked
            check_stmt = select(UserSession).where(UserSession.refresh_token_hash == token_hash)
            check_res = await db.execute(check_stmt)
            existing_session = check_res.scalar_one_or_none()

            if existing_session is None:
                raise HTTPException(
                    status_code=status.HTTP_401_UNAUTHORIZED,
                    detail="Invalid or expired refresh token.",
                    headers={"WWW-Authenticate": "Bearer"},
                )

            if existing_session.is_consumed:
                # Check whether consumption happened within the concurrent leeway/grace window
                last_used = existing_session.last_used_at
                if last_used is not None:
                    if last_used.tzinfo is None:
                        last_used = last_used.replace(tzinfo=timezone.utc)
                    seconds_since_consumed = (now - last_used).total_seconds()
                else:
                    seconds_since_consumed = 999999.0

                if seconds_since_consumed <= settings.REFRESH_ROTATION_GRACE_SECONDS:
                    # Overlapping concurrent request or network retry within grace period.
                    # Do NOT revoke family; protect the winning request's newly issued successor.
                    raise HTTPException(
                        status_code=status.HTTP_409_CONFLICT,
                        detail="Token recently rotated. Concurrent refresh request detected; please use latest credentials.",
                        headers={"WWW-Authenticate": "Bearer"},
                    )

                # Genuine replay attack outside grace period: revoke entire lineage
                revoke_stmt = (
                    update(UserSession)
                    .where(UserSession.token_family_id == existing_session.token_family_id)
                    .values(is_revoked=True, revoked_at=now)
                )
                await db.execute(revoke_stmt)
                await db.commit()

                raise HTTPException(
                    status_code=status.HTTP_401_UNAUTHORIZED,
                    detail="Refresh token reuse detected. All sessions in this lineage have been invalidated.",
                    headers={"WWW-Authenticate": "Bearer"},
                )

            if existing_session.is_revoked:
                raise HTTPException(
                    status_code=status.HTTP_401_UNAUTHORIZED,
                    detail="Session has been revoked.",
                    headers={"WWW-Authenticate": "Bearer"},
                )

            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Invalid or expired refresh token.",
                headers={"WWW-Authenticate": "Bearer"},
            )

        session_id, user_id, token_family_id, expires_at = consumed_row

        if expires_at.tzinfo is None:
            expires_at = expires_at.replace(tzinfo=timezone.utc)

        if expires_at <= now:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Refresh token has expired. Please sign in again.",
                headers={"WWW-Authenticate": "Bearer"},
            )

        # 2. Verify user status
        user = await db.get(User, user_id)
        if user is None or not user.is_active:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="User account not found or disabled.",
                headers={"WWW-Authenticate": "Bearer"},
            )

        # 3. Issue successor token within the same token family
        new_raw_refresh_token = generate_opaque_token()
        new_refresh_hash = hash_token(new_raw_refresh_token)
        new_refresh_expires = now + timedelta(days=settings.REFRESH_TOKEN_EXPIRE_DAYS)

        new_session = UserSession(
            user_id=user.id,
            refresh_token_hash=new_refresh_hash,
            token_family_id=token_family_id,
            is_consumed=False,
            is_revoked=False,
            expires_at=new_refresh_expires,
            client_ip=client_ip,
            user_agent=user_agent,
        )
        db.add(new_session)
        await db.flush()

        # 4. Issue new access token bound to the new session
        access_token, access_exp = create_access_token(
            user_id=str(user.id),
            session_id=str(new_session.id),
        )

        await db.commit()

        return user, access_token, new_raw_refresh_token, to_epoch_ms(access_exp)

    @staticmethod
    async def revoke_session(
        db: AsyncSession,
        session_id: Optional[uuid.UUID] = None,
        raw_refresh_token: Optional[str] = None,
    ) -> bool:
        """
        Revoke an active session either by session_id or by refresh token.
        Idempotent operation.
        """
        now = datetime.now(timezone.utc)
        target_session: Optional[UserSession] = None

        if raw_refresh_token:
            token_hash = hash_token(raw_refresh_token.strip())
            stmt = select(UserSession).where(UserSession.refresh_token_hash == token_hash)
            result = await db.execute(stmt)
            target_session = result.scalar_one_or_none()
        elif session_id:
            target_session = await db.get(UserSession, session_id)

        if target_session:
            target_session.is_revoked = True
            target_session.revoked_at = now
            await db.commit()
            return True

        return False
