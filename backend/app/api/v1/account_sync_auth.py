"""Verify a journal principal without trusting client-supplied identity."""
import asyncio
from dataclasses import dataclass
from urllib.parse import urlparse
import httpx
import jwt
from fastapi import Depends, HTTPException
from fastapi.security import HTTPAuthorizationCredentials
from sqlalchemy import select
from sqlalchemy.exc import TimeoutError as PoolTimeout
from sqlalchemy.ext.asyncio import AsyncSession
from app.api.deps import bearer_scheme
from app.core.config import settings
from app.db.session import get_db
from app.models.session import UserSession
from app.models.user import User
from datetime import datetime, timezone
from uuid import UUID


@dataclass(frozen=True)
class Principal:
    provider: str
    issuer: str
    subject: str


async def journal_principal(credentials: HTTPAuthorizationCredentials = Depends(bearer_scheme), db: AsyncSession = Depends(get_db)) -> Principal:
    invalid = HTTPException(status_code=401, detail="Invalid or expired account credential")
    if not credentials:
        raise invalid
    token = credentials.credentials
    try:
        claims = jwt.decode(token, options={"verify_signature": False})
        issuer = claims.get("iss")
        subject = claims.get("sub")
        if not isinstance(subject, str) or not subject or len(subject) > 255:
            raise ValueError("invalid subject")
        firebase_issuer = f"https://securetoken.google.com/{settings.FIREBASE_PROJECT_ID}"
        if settings.FIREBASE_PROJECT_ID and issuer == firebase_issuer:
            import firebase_admin
            from firebase_admin import auth
            try:
                app = firebase_admin.get_app("account-sync")
            except ValueError:
                try:
                    app = firebase_admin.initialize_app(options={"projectId": settings.FIREBASE_PROJECT_ID}, name="account-sync")
                except ValueError:
                    app = firebase_admin.get_app("account-sync")
            verified = await asyncio.to_thread(auth.verify_id_token, token, app=app, check_revoked=True)
            if verified.get("iss") != issuer or verified.get("sub") != subject:
                raise ValueError("identity mismatch")
            return Principal("firebase", issuer, subject)
        if settings.SUPABASE_URL and settings.SUPABASE_ANON_KEY:
            base = settings.SUPABASE_URL.rstrip("/")
            parsed = urlparse(base)
            if parsed.scheme == "https" and parsed.hostname and not parsed.username and not parsed.password and not parsed.query and not parsed.fragment and issuer == base + "/auth/v1":
                async with httpx.AsyncClient(timeout=5.0, follow_redirects=False) as client:
                    response = await client.get(base + "/auth/v1/user", headers={"Authorization": f"Bearer {token}", "apikey": settings.SUPABASE_ANON_KEY})
                if response.status_code == 200 and response.json().get("id") == subject:
                    return Principal("supabase", issuer, subject)
                raise ValueError("invalid supabase identity")
        if issuer == settings.JWT_ISSUER:
            verified = jwt.decode(token, settings.JWT_SECRET_KEY, algorithms=[settings.JWT_ALGORITHM], issuer=settings.JWT_ISSUER, audience=settings.JWT_AUDIENCE, options={"require": ["exp", "sub", "sid", "iss", "aud"]})
            user_id, session_id = UUID(verified["sub"]), UUID(verified["sid"])
            session = await db.get(UserSession, session_id)
            user = await db.get(User, user_id)
            now = datetime.now(timezone.utc)
            expires = session.expires_at if session else now
            if expires.tzinfo is None:
                expires = expires.replace(tzinfo=timezone.utc)
            if not session or session.user_id != user_id or session.is_revoked or expires <= now or not user or not user.is_active:
                raise ValueError("invalid session")
            return Principal("legacy", issuer, subject)
    except PoolTimeout:
        raise
    except Exception:
        raise invalid from None
    raise invalid
