"""
Authentication API Endpoints.
Full contract compatibility with Yakusoku Android application:
- POST /api/v1/auth/register
- POST /api/v1/auth/login
- POST /api/v1/auth/refresh
- POST /api/v1/auth/logout
- GET  /api/v1/auth/me
"""

from typing import Optional
from fastapi import APIRouter, Depends, Header, Request, status
from fastapi.security import HTTPAuthorizationCredentials
from sqlalchemy.ext.asyncio import AsyncSession
from app.api.deps import bearer_scheme, get_client_ip, get_current_user_and_session
from app.core.config import settings
from app.core.rate_limit import enforce_rate_limit
from app.core.security import decode_access_token
from app.db.session import get_db
from app.models.user import User
from app.schemas.auth import (
    AuthResponse,
    AuthTokensResponse,
    AuthUserResponse,
    LoginRequest,
    LogoutRequest,
    MessageResponse,
    RefreshRequest,
    RegisterRequest,
)
from app.services.auth_service import AuthService, to_epoch_ms

router = APIRouter(prefix="/auth", tags=["Authentication"])


def build_auth_response(user: User, access_token: str, refresh_token: str, expires_at_ms: int) -> AuthResponse:
    """Helper to format response according to Android contract."""
    return AuthResponse(
        user=AuthUserResponse(
            id=str(user.id),
            username=user.username,
            email=user.email,
            avatarUrl=user.avatar_url,
            createdAt=to_epoch_ms(user.created_at),
        ),
        tokens=AuthTokensResponse(
            accessToken=access_token,
            refreshToken=refresh_token,
            expiresAt=expires_at_ms,
        ),
    )


@router.post(
    "/register",
    response_model=AuthResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Register a new user account",
)
async def register(
    request: Request,
    payload: RegisterRequest,
    db: AsyncSession = Depends(get_db),
    user_agent: Optional[str] = Header(None),
) -> AuthResponse:
    client_ip = get_client_ip(request)
    await enforce_rate_limit(
        db=db,
        action="register",
        identifier=client_ip,
        max_requests=settings.RATE_LIMIT_REGISTER_MAX,
        window_seconds=settings.RATE_LIMIT_WINDOW_SECONDS,
    )

    user, access_token, refresh_token, expires_at_ms = await AuthService.register_user(
        db=db,
        username=payload.username,
        email=payload.email,
        password=payload.password,
        client_ip=client_ip,
        user_agent=user_agent,
    )

    return build_auth_response(user, access_token, refresh_token, expires_at_ms)


@router.post(
    "/login",
    response_model=AuthResponse,
    status_code=status.HTTP_200_OK,
    summary="Log in with email or username",
)
async def login(
    request: Request,
    payload: LoginRequest,
    db: AsyncSession = Depends(get_db),
    user_agent: Optional[str] = Header(None),
) -> AuthResponse:
    client_ip = get_client_ip(request)
    await enforce_rate_limit(
        db=db,
        action="login",
        identifier=client_ip,
        max_requests=settings.RATE_LIMIT_LOGIN_MAX,
        window_seconds=settings.RATE_LIMIT_WINDOW_SECONDS,
    )

    user, access_token, refresh_token, expires_at_ms = await AuthService.authenticate_user(
        db=db,
        email_or_username=payload.emailOrUsername,
        password=payload.password,
        client_ip=client_ip,
        user_agent=user_agent,
    )

    return build_auth_response(user, access_token, refresh_token, expires_at_ms)


@router.post(
    "/refresh",
    response_model=AuthResponse,
    status_code=status.HTTP_200_OK,
    summary="Rotate refresh token and obtain new credentials",
)
async def refresh(
    request: Request,
    payload: RefreshRequest,
    db: AsyncSession = Depends(get_db),
    user_agent: Optional[str] = Header(None),
) -> AuthResponse:
    client_ip = get_client_ip(request)
    await enforce_rate_limit(
        db=db,
        action="refresh",
        identifier=client_ip,
        max_requests=settings.RATE_LIMIT_REFRESH_MAX,
        window_seconds=settings.RATE_LIMIT_WINDOW_SECONDS,
    )

    user, access_token, new_refresh_token, expires_at_ms = await AuthService.rotate_refresh_token(
        db=db,
        raw_refresh_token=payload.refreshToken,
        client_ip=client_ip,
        user_agent=user_agent,
    )

    return build_auth_response(user, access_token, new_refresh_token, expires_at_ms)


@router.post(
    "/logout",
    response_model=MessageResponse,
    status_code=status.HTTP_200_OK,
    summary="Revoke user session",
)
async def logout(
    payload: Optional[LogoutRequest] = None,
    credentials: Optional[HTTPAuthorizationCredentials] = Depends(bearer_scheme),
    db: AsyncSession = Depends(get_db),
) -> MessageResponse:
    # 1. If explicit refresh token provided in body, revoke by token
    if payload and payload.refreshToken:
        await AuthService.revoke_session(db=db, raw_refresh_token=payload.refreshToken)
        return MessageResponse(message="Session successfully revoked.")

    # 2. If Bearer token provided in header, revoke by session id
    if credentials:
        try:
            token_claims = decode_access_token(credentials.credentials)
            session_id_str = token_claims.get("sid")
            if session_id_str:
                import uuid
                await AuthService.revoke_session(db=db, session_id=uuid.UUID(session_id_str))
        except Exception:
            pass  # Fail gracefully on expired/malformed token during logout

    return MessageResponse(message="Logged out successfully.")


@router.get(
    "/me",
    response_model=AuthUserResponse,
    status_code=status.HTTP_200_OK,
    summary="Retrieve authenticated user profile",
)
async def get_me(
    context=Depends(get_current_user_and_session),
) -> AuthUserResponse:
    user, _ = context
    return AuthUserResponse(
        id=str(user.id),
        username=user.username,
        email=user.email,
        avatarUrl=user.avatar_url,
        createdAt=to_epoch_ms(user.created_at),
    )
