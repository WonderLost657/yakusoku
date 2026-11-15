"""
User Management API Endpoints.
"""

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.exc import IntegrityError
from app.api.deps import get_current_user_and_session
from app.db.session import get_db
from app.schemas.user import UserProfileResponse, UserUpdateRequest
from app.services.auth_service import to_epoch_ms

router = APIRouter(prefix="/users", tags=["Users"])


@router.get(
    "/me",
    response_model=UserProfileResponse,
    status_code=status.HTTP_200_OK,
    summary="Get current user details",
)
async def get_my_profile(
    context=Depends(get_current_user_and_session),
) -> UserProfileResponse:
    user, _ = context
    return UserProfileResponse(
        id=str(user.id),
        username=user.username,
        email=user.email,
        avatarUrl=user.avatar_url,
        createdAt=to_epoch_ms(user.created_at),
        isActive=user.is_active,
    )


@router.patch(
    "/me",
    response_model=UserProfileResponse,
    status_code=status.HTTP_200_OK,
    summary="Update current user profile",
)
async def update_my_profile(
    payload: UserUpdateRequest,
    context=Depends(get_current_user_and_session),
    db: AsyncSession = Depends(get_db),
) -> UserProfileResponse:
    user, _ = context

    if payload.username is not None:
        user.username = payload.username.strip()
    if payload.avatarUrl is not None:
        user.avatar_url = payload.avatarUrl.strip()

    try:
        await db.commit()
    except IntegrityError as error:
        await db.rollback()
        # Only the username uniqueness contract maps to 409. Do not mask other
        # integrity failures (or expose driver/database details to clients).
        cause = getattr(error.orig, "__cause__", None)
        constraint = getattr(cause, "constraint_name", None) or getattr(error.orig, "constraint_name", None)
        username_conflict = constraint == "ix_yakusoku_auth_users_username" or (
            db.get_bind().dialect.name == "sqlite" and "UNIQUE constraint failed: users.username" in str(error.orig)
        )
        if username_conflict:
            raise HTTPException(status_code=409, detail="Username is already in use") from error
        raise
    await db.refresh(user)

    return UserProfileResponse(
        id=str(user.id),
        username=user.username,
        email=user.email,
        avatarUrl=user.avatar_url,
        createdAt=to_epoch_ms(user.created_at),
        isActive=user.is_active,
    )
