"""
Discovery Engine: Coordinates discovery, change detection, identity resolution,
incremental episode ingestion, and crawl audit lifecycle.
"""

import asyncio
from datetime import datetime, timezone
import logging
from typing import List, Optional
import uuid

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.core.config import settings
from app.crawler.change_detector import ChangeDetector
from app.crawler.identity import IdentityResolver
from app.crawler.provider import DiscoveredAnime, DiscoveredEpisode, ProviderInterface
from app.crawler.repository import CrawlRepository
from app.models.catalog import CanonicalAnime, CrawlExecution, ProviderAnimeMapping

logger = logging.getLogger(__name__)


class DiscoveryEngine:
    def __init__(
        self,
        identity_resolver: Optional[IdentityResolver] = None,
        change_detector: Optional[ChangeDetector] = None,
    ):
        self.identity_resolver = identity_resolver or IdentityResolver()
        self.change_detector = change_detector or ChangeDetector()

    async def run_anime_discovery(
        self,
        session: AsyncSession,
        provider: ProviderInterface,
        limit: int = 50,
    ) -> CrawlExecution:
        """
        Executes anime catalog discovery for the given provider.
        Normalizes items, resolves identity, detects changes, persists records,
        and logs execution metrics.
        """
        repo = CrawlRepository(session)
        execution = await repo.start_crawl_execution(provider.provider_id, "anime_discovery")
        await session.commit()

        discovered_count = 0
        updated_count = 0
        error_message: Optional[str] = None
        status = "completed"

        try:
            discovered_items = await self._retry_with_backoff(
                lambda: provider.discover_anime(limit=limit)
            )

            for item in discovered_items:
                # 1. Resolve identity
                matched_canonical = await self.identity_resolver.resolve_anime(session, item)

                # 2. Persist with idempotency
                _, is_new, is_updated = await repo.persist_discovered_anime(
                    item,
                    matched_canonical=matched_canonical,
                )
                if is_new:
                    discovered_count += 1
                elif is_updated:
                    updated_count += 1

                # 3. Rate limit delay
                if provider.rate_limit_delay_seconds > 0:
                    await asyncio.sleep(provider.rate_limit_delay_seconds)

            await session.commit()

        except Exception as exc:
            await session.rollback()
            logger.error("Anime discovery failed for %s: %s", provider.provider_id, exc)
            status = "failed"
            error_message = str(exc)

        # Update crawl execution status
        await repo.finish_crawl_execution(
            execution.id,
            status=status,
            items_discovered=discovered_count,
            items_updated=updated_count,
            error_message=error_message,
        )
        await session.commit()
        return execution

    async def run_episode_discovery(
        self,
        session: AsyncSession,
        provider: ProviderInterface,
        max_anime: int = 20,
    ) -> CrawlExecution:
        """
        Executes ongoing episode discovery for provider-mapped anime.
        Discovers new episodes, avoids duplicates, updates episode listings.
        """
        repo = CrawlRepository(session)
        execution = await repo.start_crawl_execution(provider.provider_id, "episode_discovery")
        await session.commit()

        discovered_count = 0
        updated_count = 0
        error_message: Optional[str] = None
        status = "completed"

        try:
            # Query mapped anime for this provider, ordered by oldest crawl or newest update
            stmt = (
                select(ProviderAnimeMapping)
                .where(ProviderAnimeMapping.provider_id == provider.provider_id)
                .order_by(ProviderAnimeMapping.last_crawled_at.asc().nullsfirst())
                .limit(max_anime)
            )
            res = await session.execute(stmt)
            mappings = list(res.scalars().all())

            for mapping in mappings:
                episodes = await self._retry_with_backoff(
                    lambda: provider.get_episodes(mapping.provider_anime_id)
                )

                if episodes:
                    new_cnt, upd_cnt = await repo.persist_discovered_episodes(
                        mapping.canonical_anime_id,
                        episodes,
                    )
                    discovered_count += new_cnt
                    updated_count += upd_cnt

                mapping.last_crawled_at = datetime.now(timezone.utc)
                await session.flush()

                if provider.rate_limit_delay_seconds > 0:
                    await asyncio.sleep(provider.rate_limit_delay_seconds)

            await session.commit()

        except Exception as exc:
            await session.rollback()
            logger.error("Episode discovery failed for %s: %s", provider.provider_id, exc)
            status = "failed"
            error_message = str(exc)

        await repo.finish_crawl_execution(
            execution.id,
            status=status,
            items_discovered=discovered_count,
            items_updated=updated_count,
            error_message=error_message,
        )
        await session.commit()
        return execution

    async def run_metadata_refresh(
        self,
        session: AsyncSession,
        provider: ProviderInterface,
        max_items: int = 20,
    ) -> CrawlExecution:
        """
        Refreshes metadata for existing provider mappings.
        """
        repo = CrawlRepository(session)
        execution = await repo.start_crawl_execution(provider.provider_id, "metadata_refresh")
        await session.commit()

        discovered_count = 0
        updated_count = 0
        error_message: Optional[str] = None
        status = "completed"

        try:
            stmt = (
                select(ProviderAnimeMapping)
                .where(ProviderAnimeMapping.provider_id == provider.provider_id)
                .order_by(ProviderAnimeMapping.updated_at.asc())
                .limit(max_items)
            )
            res = await session.execute(stmt)
            mappings = list(res.scalars().all())

            for mapping in mappings:
                fresh_data = await self._retry_with_backoff(
                    lambda: provider.get_anime_metadata(mapping.provider_anime_id)
                )
                if fresh_data:
                    canonical = await repo.get_canonical_anime_by_id(mapping.canonical_anime_id)
                    if canonical:
                        _, _, is_updated = await repo.persist_discovered_anime(
                            fresh_data,
                            matched_canonical=canonical,
                        )
                        if is_updated:
                            updated_count += 1

                if provider.rate_limit_delay_seconds > 0:
                    await asyncio.sleep(provider.rate_limit_delay_seconds)

            await session.commit()

        except Exception as exc:
            await session.rollback()
            logger.error("Metadata refresh failed for %s: %s", provider.provider_id, exc)
            status = "failed"
            error_message = str(exc)

        await repo.finish_crawl_execution(
            execution.id,
            status=status,
            items_discovered=discovered_count,
            items_updated=updated_count,
            error_message=error_message,
        )
        await session.commit()
        return execution

    async def _retry_with_backoff(self, func, max_retries: int = 3, backoff_factor: float = 2.0):
        """
        Executes an async callable with bounded retries and exponential backoff.
        """
        delay = 0.5
        for attempt in range(1, max_retries + 1):
            try:
                return await func()
            except Exception as exc:
                if attempt == max_retries:
                    raise exc
                logger.warning("Attempt %d failed: %s. Retrying in %.1fs...", attempt, exc, delay)
                await asyncio.sleep(delay)
                delay *= backoff_factor
