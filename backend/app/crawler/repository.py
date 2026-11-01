"""
Crawl Repository: Transactional persistence layer for catalog discovery,
canonical mappings, audit trails, and distributed scheduler locking.
"""

from datetime import datetime, timezone, timedelta
from typing import List, Optional, Tuple
import uuid
import logging

from sqlalchemy import delete, func, select, update
from sqlalchemy.exc import IntegrityError
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.crawler.identity import normalize_title
from app.crawler.provider import DiscoveredAnime, DiscoveredEpisode, ProviderHealthStatus
from app.models.catalog import (
    CanonicalAnime,
    CanonicalEpisode,
    CrawlExecution,
    ProviderAnimeMapping,
    ProviderEpisodeMapping,
    ProviderHealthRecord,
    SchedulerLock,
)

logger = logging.getLogger(__name__)


class CrawlRepository:
    def __init__(self, session: AsyncSession):
        self.session = session

    async def get_canonical_anime_by_id(self, anime_id: uuid.UUID) -> Optional[CanonicalAnime]:
        stmt = (
            select(CanonicalAnime)
            .where(CanonicalAnime.id == anime_id)
            .options(
                selectinload(CanonicalAnime.provider_mappings),
                selectinload(CanonicalAnime.episodes),
            )
        )
        result = await self.session.execute(stmt)
        return result.scalar_one_or_none()

    async def list_canonical_anime(
        self,
        offset: int = 0,
        limit: int = 50,
        search: Optional[str] = None,
    ) -> Tuple[List[CanonicalAnime], int]:
        query = select(CanonicalAnime)
        count_query = select(func.count(CanonicalAnime.id))

        if search:
            norm = normalize_title(search)
            query = query.where(CanonicalAnime.title_normalized.contains(norm))
            count_query = count_query.where(CanonicalAnime.title_normalized.contains(norm))

        total_res = await self.session.execute(count_query)
        total = total_res.scalar_one()

        query = (
            query.order_by(CanonicalAnime.updated_at.desc())
            .offset(offset)
            .limit(limit)
            .options(
                selectinload(CanonicalAnime.provider_mappings),
            )
        )
        items_res = await self.session.execute(query)
        items = list(items_res.scalars().all())
        return items, total

    async def get_episodes_for_anime(self, anime_id: uuid.UUID) -> List[CanonicalEpisode]:
        stmt = (
            select(CanonicalEpisode)
            .where(CanonicalEpisode.canonical_anime_id == anime_id)
            .order_by(CanonicalEpisode.episode_number.asc())
            .options(
                selectinload(CanonicalEpisode.provider_mappings),
            )
        )
        result = await self.session.execute(stmt)
        return list(result.scalars().all())

    async def persist_discovered_anime(
        self,
        discovered: DiscoveredAnime,
        matched_canonical: Optional[CanonicalAnime] = None,
    ) -> Tuple[CanonicalAnime, bool, bool]:
        """
        Persists a DiscoveredAnime. Idempotently creates or updates CanonicalAnime
        and associates ProviderAnimeMapping.
        Returns: (canonical_anime, is_new, is_updated)
        """
        now = datetime.now(timezone.utc)
        is_new = False
        is_updated = False

        if matched_canonical is None:
            # Create new canonical anime
            canonical = CanonicalAnime(
                id=uuid.uuid4(),
                title=discovered.title,
                title_normalized=normalize_title(discovered.title),
                poster_url=discovered.poster_url,
                synopsis=discovered.synopsis,
                status=discovered.status,
                season=discovered.season,
                year=discovered.year,
                episode_count=discovered.episode_count,
                created_at=now,
                updated_at=now,
            )
            self.session.add(canonical)
            await self.session.flush()
            is_new = True
        else:
            canonical = matched_canonical
            # Check for updates
            updated = False
            if discovered.poster_url and discovered.poster_url != canonical.poster_url:
                canonical.poster_url = discovered.poster_url
                updated = True
            if discovered.synopsis and discovered.synopsis != canonical.synopsis:
                canonical.synopsis = discovered.synopsis
                updated = True
            if discovered.status and discovered.status != canonical.status:
                canonical.status = discovered.status
                updated = True
            if discovered.season and discovered.season != canonical.season:
                canonical.season = discovered.season
                updated = True
            if discovered.year and discovered.year != canonical.year:
                canonical.year = discovered.year
                updated = True
            if discovered.episode_count and discovered.episode_count != canonical.episode_count:
                canonical.episode_count = discovered.episode_count
                updated = True

            if updated:
                canonical.updated_at = now
                is_updated = True

        # Check / create provider mapping
        map_stmt = select(ProviderAnimeMapping).where(
            ProviderAnimeMapping.provider_id == discovered.provider_id,
            ProviderAnimeMapping.provider_anime_id == discovered.provider_anime_id,
        )
        map_res = await self.session.execute(map_stmt)
        mapping = map_res.scalar_one_or_none()

        if mapping is None:
            mapping = ProviderAnimeMapping(
                id=uuid.uuid4(),
                canonical_anime_id=canonical.id,
                provider_id=discovered.provider_id,
                provider_anime_id=discovered.provider_anime_id,
                provider_url=discovered.provider_url,
                metadata_payload=discovered.metadata_payload,
                last_crawled_at=now,
                created_at=now,
                updated_at=now,
            )
            self.session.add(mapping)
        else:
            mapping.canonical_anime_id = canonical.id
            mapping.provider_url = discovered.provider_url or mapping.provider_url
            mapping.metadata_payload = discovered.metadata_payload or mapping.metadata_payload
            mapping.last_crawled_at = now
            mapping.updated_at = now

        await self.session.flush()
        return canonical, is_new, is_updated

    async def persist_discovered_episodes(
        self,
        canonical_anime_id: uuid.UUID,
        discovered_episodes: List[DiscoveredEpisode],
    ) -> Tuple[int, int]:
        """
        Idempotently persists episodes for a canonical anime.
        Prevents duplicate episodes by matching on (canonical_anime_id, episode_number).
        Returns: (new_episodes_count, updated_episodes_count)
        """
        if not discovered_episodes:
            return 0, 0

        now = datetime.now(timezone.utc)
        new_count = 0
        updated_count = 0

        # Load existing canonical episodes
        ep_stmt = (
            select(CanonicalEpisode)
            .where(CanonicalEpisode.canonical_anime_id == canonical_anime_id)
            .options(selectinload(CanonicalEpisode.provider_mappings))
        )
        ep_res = await self.session.execute(ep_stmt)
        existing_episodes = {ep.episode_number: ep for ep in ep_res.scalars().all()}

        for disc in discovered_episodes:
            canonical_ep = existing_episodes.get(disc.episode_number)
            if canonical_ep is None:
                # Create new canonical episode
                canonical_ep = CanonicalEpisode(
                    id=uuid.uuid4(),
                    canonical_anime_id=canonical_anime_id,
                    episode_number=disc.episode_number,
                    title=disc.title,
                    is_filler=disc.is_filler,
                    created_at=now,
                    updated_at=now,
                )
                self.session.add(canonical_ep)
                await self.session.flush()
                existing_episodes[disc.episode_number] = canonical_ep
                new_count += 1
            else:
                # Update title/filler if changed
                changed = False
                if disc.title and disc.title != canonical_ep.title:
                    canonical_ep.title = disc.title
                    changed = True
                if disc.is_filler != canonical_ep.is_filler:
                    canonical_ep.is_filler = disc.is_filler
                    changed = True
                if changed:
                    canonical_ep.updated_at = now
                    updated_count += 1

            # Ensure provider episode mapping exists
            map_stmt = select(ProviderEpisodeMapping).where(
                ProviderEpisodeMapping.provider_id == disc.provider_id,
                ProviderEpisodeMapping.provider_episode_id == disc.provider_episode_id,
            )
            map_res = await self.session.execute(map_stmt)
            ep_mapping = map_res.scalar_one_or_none()

            if ep_mapping is None:
                ep_mapping = ProviderEpisodeMapping(
                    id=uuid.uuid4(),
                    canonical_episode_id=canonical_ep.id,
                    provider_id=disc.provider_id,
                    provider_episode_id=disc.provider_episode_id,
                    created_at=now,
                )
                self.session.add(ep_mapping)

        await self.session.flush()
        return new_count, updated_count

    async def start_crawl_execution(self, provider_id: str, job_type: str) -> CrawlExecution:
        now = datetime.now(timezone.utc)
        execution = CrawlExecution(
            id=uuid.uuid4(),
            provider_id=provider_id,
            job_type=job_type,
            status="running",
            items_discovered=0,
            items_updated=0,
            started_at=now,
        )
        self.session.add(execution)
        await self.session.flush()
        return execution

    async def finish_crawl_execution(
        self,
        execution_id: uuid.UUID,
        status: str,
        items_discovered: int,
        items_updated: int,
        error_message: Optional[str] = None,
    ) -> None:
        now = datetime.now(timezone.utc)
        stmt = select(CrawlExecution).where(CrawlExecution.id == execution_id)
        res = await self.session.execute(stmt)
        execution = res.scalar_one_or_none()
        if execution:
            execution.status = status
            execution.items_discovered = items_discovered
            execution.items_updated = items_updated
            execution.error_message = error_message
            execution.finished_at = now
            if execution.started_at:
                started = execution.started_at
                if started.tzinfo is None:
                    started = started.replace(tzinfo=timezone.utc)
                execution.duration_seconds = max(0.0, (now - started).total_seconds())
            await self.session.flush()

    async def record_provider_health(
        self,
        provider_id: str,
        health: ProviderHealthStatus,
    ) -> ProviderHealthRecord:
        record = ProviderHealthRecord(
            id=uuid.uuid4(),
            provider_id=provider_id,
            is_healthy=health.is_healthy,
            response_time_ms=health.response_time_ms,
            status_code=health.status_code,
            error_message=health.error_message,
            checked_at=datetime.now(timezone.utc),
        )
        self.session.add(record)
        await self.session.flush()
        return record

    async def get_latest_provider_health(self, provider_id: str) -> Optional[ProviderHealthRecord]:
        stmt = (
            select(ProviderHealthRecord)
            .where(ProviderHealthRecord.provider_id == provider_id)
            .order_by(ProviderHealthRecord.checked_at.desc())
            .limit(1)
        )
        res = await self.session.execute(stmt)
        return res.scalar_one_or_none()

    async def acquire_scheduler_lock(
        self,
        lock_name: str,
        locked_by: str,
        timeout_seconds: int = 300,
    ) -> bool:
        """
        Atomically acquires or renews a distributed scheduler lock with lease fencing.
        Serializes concurrent acquisitions via row-level locking (with_for_update)
        and handles initial INSERT race conditions safely.
        Returns True if acquired/renewed, False otherwise.
        """
        now = datetime.now(timezone.utc)
        expires_at = now + timedelta(seconds=timeout_seconds)

        try:
            stmt = select(SchedulerLock).where(SchedulerLock.lock_name == lock_name).with_for_update()
            res = await self.session.execute(stmt)
            current_lock = res.scalar_one_or_none()

            if current_lock is None:
                new_lock = SchedulerLock(
                    lock_name=lock_name,
                    locked_by=locked_by,
                    acquired_at=now,
                    expires_at=expires_at,
                    fencing_token=1,
                )
                self.session.add(new_lock)
                await self.session.flush()
                return True

            curr_exp = current_lock.expires_at
            if curr_exp.tzinfo is None:
                curr_exp = curr_exp.replace(tzinfo=timezone.utc)

            # Acquire if expired (stale/crashed worker takeover) or renewed by same worker
            if curr_exp <= now or current_lock.locked_by == locked_by:
                current_lock.locked_by = locked_by
                current_lock.acquired_at = now
                current_lock.expires_at = expires_at
                current_lock.fencing_token = (current_lock.fencing_token or 1) + 1
                await self.session.flush()
                return True

            return False
        except IntegrityError:
            await self.session.rollback()
            return False

    async def get_scheduler_fencing_token(self, lock_name: str, locked_by: str) -> Optional[int]:
        """Returns the current fencing token if the lock is held by the worker and not expired."""
        now = datetime.now(timezone.utc)
        stmt = select(SchedulerLock).where(
            SchedulerLock.lock_name == lock_name,
            SchedulerLock.locked_by == locked_by,
        )
        res = await self.session.execute(stmt)
        lock = res.scalar_one_or_none()
        if lock:
            curr_exp = lock.expires_at
            if curr_exp.tzinfo is None:
                curr_exp = curr_exp.replace(tzinfo=timezone.utc)
            if curr_exp > now:
                return lock.fencing_token
        return None

    async def release_scheduler_lock(
        self,
        lock_name: str,
        locked_by: str,
        fencing_token: Optional[int] = None,
    ) -> bool:
        """
        Releases a scheduler lock held by locked_by.
        If fencing_token is provided, ensures only the active lease is removed,
        preventing stale workers from deleting a newly acquired lease.
        """
        stmt = delete(SchedulerLock).where(
            SchedulerLock.lock_name == lock_name,
            SchedulerLock.locked_by == locked_by,
        )
        if fencing_token is not None:
            stmt = stmt.where(SchedulerLock.fencing_token == fencing_token)
        res = await self.session.execute(stmt)
        await self.session.flush()
        return res.rowcount > 0
