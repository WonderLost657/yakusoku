from datetime import datetime
from typing import Any, Dict, List, Optional
import uuid
from pydantic import BaseModel, Field


class DeviceRegistrationRequest(BaseModel):
    device_token: str = Field(..., min_length=1, max_length=512)
    platform: str = Field(default="android", max_length=32)


class DeviceUnregisterRequest(BaseModel):
    device_token: str = Field(..., min_length=1, max_length=512)


class NotificationPreferencesUpdate(BaseModel):
    episode_notifications: Optional[bool] = None
    upcoming_anime_notifications: Optional[bool] = None
    personalized_discovery_notifications: Optional[bool] = None
    quiet_hours_start: Optional[str] = Field(None, pattern=r"^\d{2}:\d{2}$")
    quiet_hours_end: Optional[str] = Field(None, pattern=r"^\d{2}:\d{2}$")
    timezone: Optional[str] = None
    max_notifications_per_day: Optional[int] = Field(None, ge=1, le=50)


class NotificationPreferencesResponse(BaseModel):
    user_id: uuid.UUID
    episode_notifications: bool
    upcoming_anime_notifications: bool
    personalized_discovery_notifications: bool
    quiet_hours_start: Optional[str]
    quiet_hours_end: Optional[str]
    timezone: str
    max_notifications_per_day: int
    updated_at: datetime


class NotificationItemResponse(BaseModel):
    id: uuid.UUID
    notification_type: str
    title: str
    body: str
    anime_key: Optional[str] = None
    episode_key: Optional[str] = None
    payload: Dict[str, Any]
    is_read: bool
    created_at: datetime
    delivered_at: Optional[datetime] = None


class NotificationHistoryResponse(BaseModel):
    items: List[NotificationItemResponse]
    unread_count: int


class MarkReadRequest(BaseModel):
    notification_ids: List[uuid.UUID]
