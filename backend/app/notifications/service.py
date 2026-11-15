from datetime import datetime, timezone
import json
import logging
from typing import Any, Dict, List, Optional
import uuid
from zoneinfo import ZoneInfo
from sqlalchemy import delete, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession
from app.models.notifications import (
    NotificationDevice,
    NotificationPreference,
    NotificationRecord,
)

logger = logging.getLogger(__name__)


def is_in_quiet_hours(
    now: datetime,
    quiet_start: Optional[str],
    quiet_end: Optional[str],
    user_tz_str: str = "UTC",
) -> bool:
    """Checks if the given time falls within the user's quiet hours window."""
    if not quiet_start or not quiet_end:
        return False
    try:
        tz = ZoneInfo(user_tz_str)
    except Exception:
        tz = timezone.utc

    user_time = now.astimezone(tz)
    try:
        sh, sm = map(int, quiet_start.split(":"))
        eh, em = map(int, quiet_end.split(":"))
    except Exception:
        return False

    current_minutes = user_time.hour * 60 + user_time.minute
    start_minutes = sh * 60 + sm
    end_minutes = eh * 60 + em

    if start_minutes <= end_minutes:
        return start_minutes <= current_minutes < end_minutes
    else:
        # Crosses midnight, e.g., 22:00 to 08:00
        return current_minutes >= start_minutes or current_minutes < end_minutes


class NotificationService:
    def __init__(self, db: AsyncSession):
        self.db = db

    async def register_device(
        self,
        user_id: uuid.UUID,
        device_token: str,
        platform: str = "android",
    ) -> NotificationDevice:
        token = device_token.strip()
        if not token:
            raise ValueError("Device token cannot be empty")

        # Atomic upsert: duplicate/retried registration is safe across processes.
        if self.db.get_bind().dialect.name == "postgresql":
            from sqlalchemy.dialects.postgresql import insert
        else:
            from sqlalchemy.dialects.sqlite import insert
        now = datetime.now(timezone.utc)
        stmt = insert(NotificationDevice).values(
            id=uuid.uuid4(), user_id=user_id, device_token=token, platform=platform,
            created_at=now, updated_at=now, last_seen_at=now,
        ).on_conflict_do_update(
            index_elements=[NotificationDevice.device_token],
            set_={"user_id": user_id, "platform": platform, "updated_at": now, "last_seen_at": now},
        ).returning(NotificationDevice)
        return (await self.db.execute(stmt.execution_options(populate_existing=True))).scalar_one()

    async def unregister_device(self, user_id: uuid.UUID, device_token: str) -> bool:
        token = device_token.strip()
        stmt = delete(NotificationDevice).where(
            NotificationDevice.user_id == user_id,
            NotificationDevice.device_token == token,
        )
        res = await self.db.execute(stmt)
        return (res.rowcount or 0) > 0

    async def get_or_create_preferences(self, user_id: uuid.UUID) -> NotificationPreference:
        stmt = select(NotificationPreference).where(NotificationPreference.user_id == user_id)
        res = await self.db.execute(stmt)
        pref = res.scalar_one_or_none()
        if pref:
            return pref

        pref = NotificationPreference(
            user_id=user_id,
            episode_notifications=True,
            upcoming_anime_notifications=True,
            personalized_discovery_notifications=True,
            quiet_hours_start="22:00",
            quiet_hours_end="08:00",
            timezone="UTC",
            max_notifications_per_day=5,
            updated_at=datetime.now(timezone.utc),
        )
        self.db.add(pref)
        await self.db.flush()
        return pref

    async def update_preferences(
        self,
        user_id: uuid.UUID,
        **kwargs: Any,
    ) -> NotificationPreference:
        pref = await self.get_or_create_preferences(user_id)
        for key, value in kwargs.items():
            if hasattr(pref, key) and value is not None:
                setattr(pref, key, value)
        pref.updated_at = datetime.now(timezone.utc)
        await self.db.flush()
        return pref

    async def check_eligibility(
        self,
        user_id: uuid.UUID,
        notification_type: str,
        now: Optional[datetime] = None,
    ) -> bool:
        if now is None:
            now = datetime.now(timezone.utc)

        pref = await self.get_or_create_preferences(user_id)

        # 1. Type switch
        if notification_type == "new_episode" and not pref.episode_notifications:
            return False
        if notification_type == "upcoming_anime" and not pref.upcoming_anime_notifications:
            return False
        if notification_type == "personalized_discovery" and not pref.personalized_discovery_notifications:
            return False

        # 2. Quiet hours
        if is_in_quiet_hours(now, pref.quiet_hours_start, pref.quiet_hours_end, pref.timezone):
            return False

        # 3. Daily limit
        day_start = now.replace(hour=0, minute=0, second=0, microsecond=0)
        stmt = select(func.count(NotificationRecord.id)).where(
            NotificationRecord.user_id == user_id,
            NotificationRecord.created_at >= day_start,
        )
        res = await self.db.execute(stmt)
        today_count = res.scalar() or 0
        if today_count >= pref.max_notifications_per_day:
            return False

        return True

    async def enqueue_notification(
        self,
        user_id: uuid.UUID,
        notification_type: str,
        title: str,
        body: str,
        deduplication_key: str,
        anime_key: Optional[str] = None,
        episode_key: Optional[str] = None,
        payload: Optional[Dict[str, Any]] = None,
        bypass_eligibility: bool = False,
    ) -> Optional[NotificationRecord]:
        now = datetime.now(timezone.utc)

        if not bypass_eligibility:
            eligible = await self.check_eligibility(user_id, notification_type, now)
            if not eligible:
                logger.info(f"Notification {deduplication_key} suppressed for user {user_id} by preferences/limits.")
                return None

        # Check deduplication
        stmt = select(NotificationRecord).where(
            NotificationRecord.user_id == user_id,
            NotificationRecord.deduplication_key == deduplication_key,
        )
        res = await self.db.execute(stmt)
        existing = res.scalar_one_or_none()
        if existing:
            return existing

        record = NotificationRecord(
            id=uuid.uuid4(),
            user_id=user_id,
            notification_type=notification_type,
            title=title,
            body=body,
            anime_key=anime_key,
            episode_key=episode_key,
            payload=payload or {},
            deduplication_key=deduplication_key,
            is_read=False,
            created_at=now,
            delivered_at=None,
        )
        self.db.add(record)
        await self.db.flush()
        return record

    async def get_history(
        self,
        user_id: uuid.UUID,
        limit: int = 50,
        unread_only: bool = False,
    ) -> List[NotificationRecord]:
        query = select(NotificationRecord).where(NotificationRecord.user_id == user_id)
        if unread_only:
            query = query.where(NotificationRecord.is_read.is_(False))
        query = query.order_by(NotificationRecord.created_at.desc()).limit(limit)
        res = await self.db.execute(query)
        return list(res.scalars().all())

    async def mark_as_read(
        self,
        user_id: uuid.UUID,
        notification_ids: List[uuid.UUID],
    ) -> int:
        if not notification_ids:
            return 0
        stmt = (
            update(NotificationRecord)
            .where(
                NotificationRecord.user_id == user_id,
                NotificationRecord.id.in_(notification_ids),
            )
            .values(is_read=True)
        )
        res = await self.db.execute(stmt)
        return res.rowcount or 0

    async def mark_all_as_read(self, user_id: uuid.UUID) -> int:
        stmt = (
            update(NotificationRecord)
            .where(
                NotificationRecord.user_id == user_id,
                NotificationRecord.is_read.is_(False),
            )
            .values(is_read=True)
        )
        res = await self.db.execute(stmt)
        return res.rowcount or 0

    async def mark_delivered(self, notification_ids: List[uuid.UUID]) -> int:
        if not notification_ids:
            return 0
        now = datetime.now(timezone.utc)
        stmt = (
            update(NotificationRecord)
            .where(NotificationRecord.id.in_(notification_ids))
            .values(delivered_at=now)
        )
        res = await self.db.execute(stmt)
        return res.rowcount or 0
