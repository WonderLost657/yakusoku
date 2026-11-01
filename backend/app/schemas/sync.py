from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
import uuid
from pydantic import BaseModel, Field


class AnimeLibrarySyncItem(BaseModel):
    anime_key: str
    status: str = Field(default="planned", pattern="^(planned|watching|completed|paused|dropped)$")
    is_favorite: bool = False
    personal_rating: Optional[float] = Field(default=None, ge=0.0, le=10.0)
    notes: Optional[str] = None
    client_version: int = 1
    is_deleted: bool = False
    client_updated_at: Optional[datetime] = None


class WatchProgressSyncItem(BaseModel):
    anime_key: str
    episode_key: str
    progress_seconds: float = Field(default=0.0, ge=0.0)
    duration_seconds: Optional[float] = None
    completed: bool = False
    client_version: int = 1
    is_deleted: bool = False
    last_watched_at: Optional[datetime] = None


class UserPreferencesSyncItem(BaseModel):
    theme: Optional[str] = Field(default=None, pattern="^(system|light|dark)$")
    preferred_language: Optional[str] = None
    preferred_audio: Optional[str] = Field(default=None, pattern="^(sub|dub|both)$")
    autoplay: Optional[bool] = None
    client_version: int = 1
    client_updated_at: Optional[datetime] = None


class SyncConflictItem(BaseModel):
    entity_type: str
    key: str
    reason: str
    server_value: Optional[Dict[str, Any]] = None


class SyncPushRequest(BaseModel):
    device_id: uuid.UUID
    sync_id: uuid.UUID
    device_name: Optional[str] = None
    client_timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    library_updates: List[AnimeLibrarySyncItem] = Field(default_factory=list)
    progress_updates: List[WatchProgressSyncItem] = Field(default_factory=list)
    preference_updates: Optional[UserPreferencesSyncItem] = None


class SyncPushResponse(BaseModel):
    sync_id: uuid.UUID
    server_version: int
    server_timestamp: datetime
    accepted_library_count: int
    accepted_progress_count: int
    accepted_preferences: bool
    conflicts: List[SyncConflictItem] = Field(default_factory=list)


class SyncPullResponse(BaseModel):
    server_version: int
    server_timestamp: datetime
    has_more: bool
    library_changes: List[AnimeLibrarySyncItem] = Field(default_factory=list)
    progress_changes: List[WatchProgressSyncItem] = Field(default_factory=list)
    preference_changes: Optional[UserPreferencesSyncItem] = None


class SyncStateResponse(BaseModel):
    user_id: uuid.UUID
    device_id: uuid.UUID
    server_version: int
    last_synced_at: Optional[datetime] = None
    total_library_items: int = 0
    total_progress_items: int = 0
