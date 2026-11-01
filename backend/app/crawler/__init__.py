"""
Crawler package for continuous provider catalog discovery.
"""

from app.crawler.change_detector import ChangeDetector
from app.crawler.engine import DiscoveryEngine
from app.crawler.health import ProviderHealthMonitor
from app.crawler.identity import IdentityResolver, normalize_title
from app.crawler.provider import (
    AniDbProvider,
    DiscoveredAnime,
    DiscoveredEpisode,
    ProviderHealthStatus,
    ProviderInterface,
)
from app.crawler.registry import ProviderRegistry, provider_registry
from app.crawler.repository import CrawlRepository
from app.crawler.scheduler import CrawlerScheduler, crawler_scheduler

__all__ = [
    "ChangeDetector",
    "DiscoveryEngine",
    "ProviderHealthMonitor",
    "IdentityResolver",
    "normalize_title",
    "AniDbProvider",
    "DiscoveredAnime",
    "DiscoveredEpisode",
    "ProviderHealthStatus",
    "ProviderInterface",
    "ProviderRegistry",
    "provider_registry",
    "CrawlRepository",
    "CrawlerScheduler",
    "crawler_scheduler",
]
