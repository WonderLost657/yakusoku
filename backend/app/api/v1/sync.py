from typing import Any
import uuid
from fastapi import APIRouter, Depends, Query, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.core.rate_limit import enforce_rate_limit
from app.db.session import get_db
from app.schemas.sync import (
    SyncPullResponse,
    SyncPushRequest,
    SyncPushResponse,
    SyncStateResponse,
)
from app.services.sync_service import SyncService

router = APIRouter(prefix="/sync", tags=["Multi-Device Synchronization"])


@router.post(
    "/push",
    response_model=SyncPushResponse,
    status_code=status.HTTP_200_OK,
    summary="Upload local changes to synchronize across authenticated devices",
)
async def push_sync(
    request: SyncPushRequest,
    user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> SyncPushResponse:
    user_id = user.id if isinstance(user.id, uuid.UUID) else uuid.UUID(str(user.id))
    await enforce_rate_limit(db, action="sync_push", identifier=str(user_id), max_requests=120, window_seconds=60)
    service = SyncService(db)
    return await service.push_changes(user_id, request)


@router.get(
    "/pull",
    response_model=SyncPullResponse,
    status_code=status.HTTP_200_OK,
    summary="Fetch remote changes occurred since a given version cursor",
)
async def pull_sync(
    device_id: uuid.UUID = Query(..., description="Stable device identifier"),
    since_version: int = Query(default=0, ge=0, description="Last successfully processed cursor"),
    limit: int = Query(default=200, ge=1, le=1000, description="Max batch size"),
    user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> SyncPullResponse:
    user_id = user.id if isinstance(user.id, uuid.UUID) else uuid.UUID(str(user.id))
    await enforce_rate_limit(db, action="sync_pull", identifier=str(user_id), max_requests=120, window_seconds=60)
    service = SyncService(db)
    return await service.pull_changes(user_id, device_id, since_version, limit)


@router.get(
    "/state",
    response_model=SyncStateResponse,
    status_code=status.HTTP_200_OK,
    summary="Fetch current sync state and counts for authenticated device",
)
async def get_sync_state(
    device_id: uuid.UUID = Query(..., description="Stable device identifier"),
    user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> SyncStateResponse:
    user_id = user.id if isinstance(user.id, uuid.UUID) else uuid.UUID(str(user.id))
    service = SyncService(db)
    return await service.get_sync_state(user_id, device_id)
