"""
Provider Health Monitor: Observes provider health status, measures latency,
detects state transitions, and records telemetry.
"""

from typing import Dict, List, Optional
import logging
from sqlalchemy.ext.asyncio import AsyncSession

from app.crawler.provider import ProviderHealthStatus, ProviderInterface
from app.crawler.registry import ProviderRegistry, provider_registry
from app.crawler.repository import CrawlRepository
from app.models.catalog import ProviderHealthRecord

logger = logging.getLogger(__name__)


class ProviderHealthMonitor:
    def __init__(self, registry: Optional[ProviderRegistry] = None):
        self.registry = registry or provider_registry

    async def check_provider(
        self,
        session: AsyncSession,
        provider: ProviderInterface,
    ) -> ProviderHealthRecord:
        """
        Runs health check on provider and persists telemetry record.
        """
        repo = CrawlRepository(session)
        health = await provider.check_health()
        record = await repo.record_provider_health(provider.provider_id, health)
        await session.commit()

        if not health.is_healthy:
            logger.warning(
                "Provider %s is UNHEALTHY: %s (latency: %.1fms)",
                provider.provider_id,
                health.error_message,
                health.response_time_ms,
            )
        else:
            logger.info(
                "Provider %s is HEALTHY (latency: %.1fms)",
                provider.provider_id,
                health.response_time_ms,
            )

        return record

    async def check_all_providers(
        self,
        session: AsyncSession,
    ) -> List[ProviderHealthRecord]:
        """
        Runs health check on all registered providers.
        """
        records: List[ProviderHealthRecord] = []
        for provider in self.registry.list_providers():
            try:
                rec = await self.check_provider(session, provider)
                records.append(rec)
            except Exception as exc:
                logger.error("Error checking health for provider %s: %s", provider.provider_id, exc)
        return records
