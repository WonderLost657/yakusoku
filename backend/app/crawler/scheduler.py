"""
Crawler Scheduler: Periodic job scheduling, multi-worker distributed locking,
graceful shutdown, and orchestration of catalog discovery tasks.
"""

import asyncio
from datetime import datetime, timezone
import logging
from typing import Optional
import uuid

from app.core.config import settings
from app.crawler.engine import DiscoveryEngine
from app.crawler.health import ProviderHealthMonitor
from app.crawler.registry import ProviderRegistry, provider_registry
from app.crawler.repository import CrawlRepository
from app.db.session import async_session_factory

logger = logging.getLogger(__name__)


class CrawlerScheduler:
    def __init__(
        self,
        registry: Optional[ProviderRegistry] = None,
        engine: Optional[DiscoveryEngine] = None,
        health_monitor: Optional[ProviderHealthMonitor] = None,
        worker_id: Optional[str] = None,
    ):
        self.registry = registry or provider_registry
        self.engine = engine or DiscoveryEngine()
        self.health_monitor = health_monitor or ProviderHealthMonitor(self.registry)
        self.worker_id = worker_id or f"worker-{uuid.uuid4().hex[:8]}"
        self._running = False
        self._shutdown_event = asyncio.Event()
        self._tasks: list[asyncio.Task] = []

    @property
    def is_running(self) -> bool:
        return self._running

    async def start(self) -> None:
        """Starts background periodic scheduling loops."""
        if self._running:
            return
        self._running = True
        self._shutdown_event.clear()

        logger.info("Starting CrawlerScheduler [%s]", self.worker_id)
        self._tasks = [
            asyncio.create_task(self._discovery_loop(), name="crawler-discovery-loop"),
            asyncio.create_task(self._episode_loop(), name="crawler-episode-loop"),
            asyncio.create_task(self._refresh_loop(), name="crawler-refresh-loop"),
            asyncio.create_task(self._health_loop(), name="crawler-health-loop"),
        ]

    async def stop(self) -> None:
        """Gracefully halts all scheduling loops and releases any held locks."""
        if not self._running:
            return
        logger.info("Stopping CrawlerScheduler [%s]...", self.worker_id)
        self._running = False
        self._shutdown_event.set()

        for t in self._tasks:
            t.cancel()

        await asyncio.gather(*self._tasks, return_exceptions=True)
        self._tasks.clear()

        # Release any held scheduler locks
        try:
            async with async_session_factory() as session:
                repo = CrawlRepository(session)
                for lock in ("anime_discovery", "episode_discovery", "metadata_refresh", "health_check"):
                    await repo.release_scheduler_lock(lock, self.worker_id)
                await session.commit()
        except Exception as exc:
            logger.warning("Error releasing scheduler locks on shutdown: %s", exc)

        logger.info("CrawlerScheduler [%s] stopped.", self.worker_id)

    async def _run_locked_job(self, lock_name: str, timeout_seconds: int, job_coro_fn):
        """
        Guards job execution with a distributed scheduler lock to prevent overlapping
        runs and concurrent worker duplication. Enforces lease fencing on release.
        """
        fencing_token = None
        async with async_session_factory() as session:
            repo = CrawlRepository(session)
            acquired = await repo.acquire_scheduler_lock(
                lock_name=lock_name,
                locked_by=self.worker_id,
                timeout_seconds=timeout_seconds,
            )
            if acquired:
                fencing_token = await repo.get_scheduler_fencing_token(lock_name, self.worker_id)
            await session.commit()

        if not acquired:
            logger.debug("Worker [%s] skipped job %s: lock held by another worker.", self.worker_id, lock_name)
            return

        try:
            async with async_session_factory() as session:
                await job_coro_fn(session)
        finally:
            try:
                async with async_session_factory() as session:
                    repo = CrawlRepository(session)
                    await repo.release_scheduler_lock(lock_name, self.worker_id, fencing_token=fencing_token)
                    await session.commit()
            except Exception as exc:
                logger.warning("Failed to release lock %s: %s", lock_name, exc)

    async def _discovery_loop(self):
        interval = settings.CRAWLER_DISCOVERY_INTERVAL_MINUTES * 60
        while self._running:
            try:
                for provider in self.registry.list_providers():
                    await self._run_locked_job(
                        lock_name=f"discovery-{provider.provider_id}",
                        timeout_seconds=settings.CRAWLER_LOCK_TIMEOUT_SECONDS,
                        job_coro_fn=lambda s, p=provider: self.engine.run_anime_discovery(s, p),
                    )
            except asyncio.CancelledError:
                break
            except Exception as exc:
                logger.error("Error in anime discovery loop: %s", exc)

            try:
                await asyncio.wait_for(self._shutdown_event.wait(), timeout=interval)
                break
            except asyncio.TimeoutError:
                continue

    async def _episode_loop(self):
        interval = settings.CRAWLER_EPISODE_INTERVAL_MINUTES * 60
        while self._running:
            try:
                for provider in self.registry.list_providers():
                    await self._run_locked_job(
                        lock_name=f"episode-{provider.provider_id}",
                        timeout_seconds=settings.CRAWLER_LOCK_TIMEOUT_SECONDS,
                        job_coro_fn=lambda s, p=provider: self.engine.run_episode_discovery(s, p),
                    )
            except asyncio.CancelledError:
                break
            except Exception as exc:
                logger.error("Error in episode discovery loop: %s", exc)

            try:
                await asyncio.wait_for(self._shutdown_event.wait(), timeout=interval)
                break
            except asyncio.TimeoutError:
                continue

    async def _refresh_loop(self):
        interval = settings.CRAWLER_REFRESH_INTERVAL_HOURS * 3600
        while self._running:
            try:
                for provider in self.registry.list_providers():
                    await self._run_locked_job(
                        lock_name=f"refresh-{provider.provider_id}",
                        timeout_seconds=settings.CRAWLER_LOCK_TIMEOUT_SECONDS,
                        job_coro_fn=lambda s, p=provider: self.engine.run_metadata_refresh(s, p),
                    )
            except asyncio.CancelledError:
                break
            except Exception as exc:
                logger.error("Error in metadata refresh loop: %s", exc)

            try:
                await asyncio.wait_for(self._shutdown_event.wait(), timeout=interval)
                break
            except asyncio.TimeoutError:
                continue

    async def _health_loop(self):
        interval = settings.CRAWLER_HEALTH_INTERVAL_MINUTES * 60
        while self._running:
            try:
                for provider in self.registry.list_providers():
                    await self._run_locked_job(
                        lock_name=f"health-{provider.provider_id}",
                        timeout_seconds=60,
                        job_coro_fn=lambda s, p=provider: self.health_monitor.check_provider(s, p),
                    )
            except asyncio.CancelledError:
                break
            except Exception as exc:
                logger.error("Error in provider health loop: %s", exc)

            try:
                await asyncio.wait_for(self._shutdown_event.wait(), timeout=interval)
                break
            except asyncio.TimeoutError:
                continue


# Global scheduler instance
crawler_scheduler = CrawlerScheduler()
