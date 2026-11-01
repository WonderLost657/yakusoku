"""
User Management API Endpoints.
"""

from fastapi import APIRouter, Depends, status
from sqlalchemy.ext.asyncio import AsyncSession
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

    await db.commit()
    await db.refresh(user)

    return UserProfileResponse(
        id=str(user.id),
        username=user.username,
        email=user.email,
        avatarUrl=user.avatar_url,
        createdAt=to_epoch_ms(user.created_at),
        isActive=user.is_active,
    )
