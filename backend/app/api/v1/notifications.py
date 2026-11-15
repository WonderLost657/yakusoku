import logging
from typing import Any, List, Optional
import uuid
from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.exc import SQLAlchemyError

from app.api.deps import get_current_user, get_db
from app.notifications.service import NotificationService
from app.schemas.notifications import (
    DeviceRegistrationRequest,
    DeviceUnregisterRequest,
    MarkReadRequest,
    NotificationHistoryResponse,
    NotificationItemResponse,
    NotificationPreferencesResponse,
    NotificationPreferencesUpdate,
)

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/notifications", tags=["notifications"])


async def commit_notification_mutation(db: AsyncSession) -> None:
    """Routes own notification transactions; never acknowledge an uncommitted write."""
    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise HTTPException(status_code=503, detail="Notification storage temporarily unavailable")



@router.post("/devices", status_code=status.HTTP_200_OK)
async def register_device(
    payload: DeviceRegistrationRequest,
    current_user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
):
    """Registers or updates a device token for the authenticated user."""
    user_id = current_user.id
    service = NotificationService(db)
    try:
        device = await service.register_device(
            user_id=user_id,
            device_token=payload.device_token,
            platform=payload.platform,
        )
        await commit_notification_mutation(db)
        return {"status": "registered", "device_id": str(device.id)}
    except ValueError as e:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(e))


@router.delete("/devices", status_code=status.HTTP_200_OK)
async def unregister_device(
    payload: DeviceUnregisterRequest,
    current_user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
):
    """Removes a device token on logout or account change."""
    user_id = current_user.id
    service = NotificationService(db)
    success = await service.unregister_device(user_id=user_id, device_token=payload.device_token)
    await commit_notification_mutation(db)
    return {"status": "unregistered", "success": success}


@router.get("/preferences", response_model=NotificationPreferencesResponse)
async def get_preferences(
    current_user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
):
    """Fetches user notification preferences."""
    user_id = current_user.id
    service = NotificationService(db)
    pref = await service.get_or_create_preferences(user_id)
    await commit_notification_mutation(db)
    return pref


@router.patch("/preferences", response_model=NotificationPreferencesResponse)
async def update_preferences(
    payload: NotificationPreferencesUpdate,
    current_user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
):
    """Updates user notification preferences."""
    user_id = current_user.id
    service = NotificationService(db)
    data = payload.model_dump(exclude_unset=True)
    pref = await service.update_preferences(user_id, **data)
    await commit_notification_mutation(db)
    return pref


@router.get("/history", response_model=NotificationHistoryResponse)
async def get_notification_history(
    limit: int = Query(50, ge=1, le=100),
    unread_only: bool = Query(False),
    current_user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
):
    """Retrieves in-app notification history and unread count."""
    user_id = current_user.id
    service = NotificationService(db)
    records = await service.get_history(user_id, limit=limit, unread_only=unread_only)
    unread_records = await service.get_history(user_id, limit=200, unread_only=True)
    return NotificationHistoryResponse(
        items=[
            NotificationItemResponse(
                id=r.id,
                notification_type=r.notification_type,
                title=r.title,
                body=r.body,
                anime_key=r.anime_key,
                episode_key=r.episode_key,
                payload=r.payload,
                is_read=r.is_read,
                created_at=r.created_at,
                delivered_at=r.delivered_at,
            )
            for r in records
        ],
        unread_count=len(unread_records),
    )


@router.post("/read", status_code=status.HTTP_200_OK)
async def mark_notifications_read(
    payload: MarkReadRequest,
    current_user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
):
    """Marks specific notifications as read."""
    user_id = current_user.id
    service = NotificationService(db)
    updated = await service.mark_as_read(user_id, payload.notification_ids)
    await commit_notification_mutation(db)
    return {"status": "ok", "marked_read": updated}


@router.post("/read-all", status_code=status.HTTP_200_OK)
async def mark_all_notifications_read(
    current_user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
):
    """Marks all notifications as read for the user."""
    user_id = current_user.id
    service = NotificationService(db)
    updated = await service.mark_all_as_read(user_id)
    await commit_notification_mutation(db)
    return {"status": "ok", "marked_read": updated}
