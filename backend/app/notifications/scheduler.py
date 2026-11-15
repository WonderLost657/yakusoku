from datetime import datetime, timezone
import logging
from typing import List, Optional
import uuid
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.catalog import CanonicalAnime, CanonicalEpisode
from app.models.notifications import NotificationDevice, NotificationRecord
from app.models.sync import AnimeLibraryRecord, WatchProgressRecord
from app.models.recommendations import TasteProfileRecord
from app.notifications.fcm import PushDeliveryProvider, PushMessage
from app.notifications.service import NotificationService
from app.recommendations.engine import RecommendationEngine
from app.recommendations.persistence import SqlAlchemyRecommendationRepository
from app.recommendations.features import build_anime_features

logger = logging.getLogger(__name__)


class NotificationScheduler:
    """
    Coordinates detection of new episodes, upcoming releases, and personalized discovery.
    Runs periodically or on-demand without duplicating notifications.
    """
    def __init__(
        self,
        db: AsyncSession,
        push_provider: Optional[PushDeliveryProvider] = None,
        recommendation_engine: Optional[RecommendationEngine] = None,
    ):
        self.db = db
        self.service = NotificationService(db)
        self.push_provider = push_provider
        self.recommendation_engine = recommendation_engine or RecommendationEngine()

    async def process_new_episodes(self, since: datetime) -> int:
        """
        Finds episodes released since the given timestamp, checks user libraries, and creates notifications.
        Avoids notifying users about dropped or completed anime.
        """
        stmt = (
            select(CanonicalEpisode, CanonicalAnime)
            .join(CanonicalAnime, CanonicalEpisode.canonical_anime_id == CanonicalAnime.id)
            .where(CanonicalEpisode.created_at >= since)
        )
        res = await self.db.execute(stmt)
        episodes_with_anime = res.all()

        enqueued_count = 0
        for ep, anime in episodes_with_anime:
            # Sync keys are provider URLs, not titles or canonical UUIDs. Only notify
            # a library row through a persisted provider mapping for this anime.
            anime_keys = {m.provider_url for m in anime.provider_mappings if m.provider_url}
            if not anime_keys:
                continue
            lib_stmt = select(AnimeLibraryRecord).where(
                AnimeLibraryRecord.anime_key.in_(anime_keys),
                AnimeLibraryRecord.is_deleted.is_(False),
                AnimeLibraryRecord.status.in_(["watching", "planned", "paused"]),
            )
            lib_res = await self.db.execute(lib_stmt)
            for lib_entry in lib_res.scalars().all():
                anime_slug = lib_entry.anime_key
                dedup_key = f"new_ep:{anime_slug}:{ep.episode_number}"
                title = "New Episode Available"
                body = f"{anime.title} - Episode {ep.episode_number} is now available."
                payload = {
                    "destination": "anime_episode",
                    "anime_key": anime_slug,
                    "episode_key": str(ep.episode_number),
                    "episode_title": ep.title or f"Episode {ep.episode_number}",
                }
                notif = await self.service.enqueue_notification(
                    user_id=lib_entry.user_id,
                    notification_type="new_episode",
                    title=title,
                    body=body,
                    deduplication_key=dedup_key,
                    anime_key=anime_slug,
                    episode_key=str(ep.episode_number),
                    payload=payload,
                )
                if notif:
                    enqueued_count += 1

        await self.db.flush()
        return enqueued_count

    async def process_personalized_discovery(self, min_score: float = 0.70) -> int:
        """
        Uses the Python recommendation engine to discover high-affinity unwatched anime for users.
        """
        stmt = select(TasteProfileRecord)
        res = await self.db.execute(stmt)
        profiles = res.scalars().all()

        catalog_stmt = select(CanonicalAnime).limit(100)
        cat_res = await self.db.execute(catalog_stmt)
        catalog = [
            build_anime_features(
                anime_id=m.provider_url, title=a.title, release_year=a.year,
                season=a.season, status=a.status, total_episodes=a.episode_count,
                poster_url=a.poster_url, synopsis=a.synopsis,
            )
            for a in cat_res.scalars().all()
            for m in a.provider_mappings if m.provider_url
        ]
        if not catalog:
            return 0

        enqueued_count = 0
        for prof_record in profiles:
            user_id = prof_record.user_id
            user_profile = await SqlAlchemyRecommendationRepository(self.db).get_profile(str(user_id))
            if user_profile is None:
                continue

            rec_response = self.recommendation_engine.recommend(
                profile=user_profile,
                catalog=catalog,
                k=3,
            )

            for rec_item in rec_response.items:
                if rec_item.score < min_score:
                    continue
                # Skip if already in library
                lib_check = await self.db.execute(
                    select(AnimeLibraryRecord.anime_key).where(
                        AnimeLibraryRecord.user_id == user_id,
                        AnimeLibraryRecord.anime_key == rec_item.anime_id,
                        AnimeLibraryRecord.is_deleted.is_(False),
                    )
                )
                if lib_check.first() is not None:
                    continue

                dedup_key = f"rec_discovery:{user_id}:{rec_item.anime_id}"
                title = "Recommended For You"
                reason = rec_item.primary_reason or "Matches your taste in anime"
                body = f"{rec_item.title}: {reason}"
                payload = {
                    "destination": "anime_details",
                    "anime_key": rec_item.anime_id,
                    "title": rec_item.title,
                    "score": rec_item.score,
                }
                notif = await self.service.enqueue_notification(
                    user_id=user_id,
                    notification_type="personalized_discovery",
                    title=title,
                    body=body,
                    deduplication_key=dedup_key,
                    anime_key=rec_item.anime_id,
                    payload=payload,
                )
                if notif:
                    enqueued_count += 1
                    break  # One discovery item per scheduled cycle per user

        await self.db.flush()
        return enqueued_count

    async def deliver_pending_notifications(self) -> int:
        """
        Delivers pending undelivered notifications to active device tokens via the push provider.
        """
        if not self.push_provider:
            return 0

        stmt = select(NotificationRecord).where(NotificationRecord.delivered_at.is_(None)).limit(100)
        res = await self.db.execute(stmt)
        undelivered = res.scalars().all()
        if not undelivered:
            return 0

        delivered_ids = []
        for notif in undelivered:
            dev_stmt = select(NotificationDevice).where(NotificationDevice.user_id == notif.user_id)
            dev_res = await self.db.execute(dev_stmt)
            devices = dev_res.scalars().all()
            if not devices:
                continue

            push_messages = [
                PushMessage(
                    token=d.device_token,
                    title=notif.title,
                    body=notif.body,
                    data={
                        "notification_id": str(notif.id),
                        "notification_type": notif.notification_type,
                        "anime_key": notif.anime_key or "",
                        "episode_key": notif.episode_key or "",
                        "destination": notif.payload.get("destination", "notification_history"),
                    },
                    notification_id=str(notif.id),
                )
                for d in devices
            ]

            results = await self.push_provider.send_batch(push_messages)
            # Remove invalid tokens
            for r in results:
                if r.is_invalid_token:
                    await self.service.unregister_device(notif.user_id, r.token)

            if any(result.success for result in results):
                delivered_ids.append(notif.id)

        await self.service.mark_delivered(delivered_ids)
        await self.db.flush()
        return len(delivered_ids)
