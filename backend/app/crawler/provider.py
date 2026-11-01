"""
Provider Interface and DTOs for Continuous Catalog Discovery.
Defines strict contracts for anime discovery, metadata retrieval, episode listings,
and health status reporting without accessing unauthorized or private services.
"""

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional
import httpx
import logging

logger = logging.getLogger(__name__)


@dataclass
class DiscoveredAnime:
    provider_id: str
    provider_anime_id: str
    title: str
    poster_url: Optional[str] = None
    synopsis: Optional[str] = None
    status: Optional[str] = None
    season: Optional[str] = None
    year: Optional[int] = None
    episode_count: Optional[int] = None
    provider_url: Optional[str] = None
    metadata_payload: Dict[str, Any] = field(default_factory=dict)


@dataclass
class DiscoveredEpisode:
    provider_id: str
    provider_anime_id: str
    provider_episode_id: str
    episode_number: float
    title: Optional[str] = None
    is_filler: bool = False


@dataclass
class ProviderHealthStatus:
    is_healthy: bool
    response_time_ms: float
    status_code: Optional[int] = None
    error_message: Optional[str] = None


class ProviderInterface(ABC):
    @property
    @abstractmethod
    def provider_id(self) -> str:
        """Unique provider identifier (e.g. 'anidb')."""
        pass

    @property
    @abstractmethod
    def display_name(self) -> str:
        """Human-readable provider name."""
        pass

    @property
    def rate_limit_delay_seconds(self) -> float:
        """Rate limit delay between requests in seconds."""
        return 1.0

    @abstractmethod
    async def discover_anime(self, limit: int = 50) -> List[DiscoveredAnime]:
        """Discover recent or trending anime from the provider."""
        pass

    @abstractmethod
    async def get_anime_metadata(self, provider_anime_id: str) -> Optional[DiscoveredAnime]:
        """Fetch rich metadata for a specific anime by provider ID."""
        pass

    @abstractmethod
    async def get_episodes(self, provider_anime_id: str) -> List[DiscoveredEpisode]:
        """Fetch episode list for a specific anime by provider ID."""
        pass

    @abstractmethod
    async def check_health(self) -> ProviderHealthStatus:
        """Check provider health and latency."""
        pass

    async def close(self) -> None:
        """Cleanup any network resources or sessions."""
        pass


def parse_premiered(premiered: Optional[str]) -> tuple[Optional[str], Optional[int]]:
    """Extracts (season, year) from premiered strings like 'Winter 2018' or 'Fall 2002'."""
    if not premiered:
        return None, None
    parts = premiered.strip().split()
    season = None
    year = None
    for p in parts:
        if p.isdigit() and len(p) == 4:
            year = int(p)
        elif p.lower() in ("winter", "spring", "summer", "fall"):
            season = p.capitalize()
    return season, year


class AniDbProvider(ProviderInterface):
    """
    Built-in AniDB catalog provider interface adapter.
    Uses the authorized public AniLab/AniDB catalog API (https://anilab2.amdapi.click).
    """

    BASE_URL = "https://anilab2.amdapi.click"

    def __init__(self, client: Optional[httpx.AsyncClient] = None):
        self._client = client
        self._owns_client = client is None

    @property
    def provider_id(self) -> str:
        return "anidb"

    @property
    def display_name(self) -> str:
        return "AniDB"

    @property
    def rate_limit_delay_seconds(self) -> float:
        return 1.0

    def _get_client(self) -> httpx.AsyncClient:
        if self._client is None or self._client.is_closed:
            self._client = httpx.AsyncClient(
                base_url=self.BASE_URL,
                timeout=httpx.Timeout(15.0, connect=5.0),
                headers={
                    "User-Agent": "YakusokuBackend/1.0",
                    "Accept": "application/json",
                },
            )
            self._owns_client = True
        return self._client

    async def close(self) -> None:
        if self._owns_client and self._client and not self._client.is_closed:
            await self._client.aclose()

    async def discover_anime(self, limit: int = 50) -> List[DiscoveredAnime]:
        client = self._get_client()
        results: List[DiscoveredAnime] = []
        try:
            resp = await client.get("/api/home")
            if resp.status_code != 200:
                logger.warning("AniDb discovery returned HTTP %s", resp.status_code)
                return results

            data = resp.json()
            if not isinstance(data, dict):
                logger.warning("AniDb discovery returned non-dictionary response")
                return results

            seen_ids = set()

            # 1. Featured anime (contains full metadata payload)
            featured = data.get("featured")
            if isinstance(featured, dict):
                fid = str(featured.get("id") or "")
                ftitle = featured.get("title") or featured.get("name")
                if fid and ftitle:
                    season, year = parse_premiered(featured.get("premiered"))
                    results.append(
                        DiscoveredAnime(
                            provider_id=self.provider_id,
                            provider_anime_id=fid,
                            title=str(ftitle).strip(),
                            poster_url=featured.get("poster") or featured.get("image"),
                            synopsis=featured.get("overview") or featured.get("synopsis"),
                            status=featured.get("status"),
                            season=season,
                            year=year,
                            provider_url=f"{self.BASE_URL}/anime/{fid}",
                            metadata_payload=featured,
                        )
                    )
                    seen_ids.add(fid)

            # 2. Section post IDs (Spotlight, Trending, Most Popular, etc.)
            sections = data.get("sections")
            post_ids_to_fetch: List[str] = []
            if isinstance(sections, list):
                for sec in sections:
                    if not isinstance(sec, dict):
                        continue
                    posts = sec.get("posts") or []
                    for p in posts:
                        if not isinstance(p, dict):
                            continue
                        pid = str(p.get("id") or "")
                        if pid and pid not in seen_ids:
                            seen_ids.add(pid)
                            post_ids_to_fetch.append(pid)

            # Fetch details for discovered IDs up to limit
            for pid in post_ids_to_fetch:
                if len(results) >= limit:
                    break
                meta = await self.get_anime_metadata(pid)
                if meta:
                    results.append(meta)

        except Exception as exc:
            logger.error("Failed to discover anime from AniDB: %s", exc)
        return results

    async def get_anime_metadata(self, provider_anime_id: str) -> Optional[DiscoveredAnime]:
        client = self._get_client()
        try:
            # Query with 'id' parameter as expected by /api/post
            resp = await client.get("/api/post", params={"id": provider_anime_id})
            if resp.status_code != 200:
                return None
            data = resp.json()
            if not isinstance(data, dict):
                return None

            post_data = data.get("post") if isinstance(data.get("post"), dict) else data
            title = post_data.get("title") or post_data.get("name")
            if not title:
                return None

            poster = post_data.get("poster") or post_data.get("image")
            season, year = parse_premiered(post_data.get("premiered"))

            # Parse episode count if present
            ep_count = None
            if post_data.get("episodes") is not None:
                eps_val = post_data["episodes"]
                if isinstance(eps_val, list):
                    ep_count = len(eps_val)
                elif str(eps_val).isdigit():
                    ep_count = int(eps_val)

            return DiscoveredAnime(
                provider_id=self.provider_id,
                provider_anime_id=provider_anime_id,
                title=str(title).strip(),
                poster_url=str(poster) if poster else None,
                synopsis=post_data.get("overview") or post_data.get("synopsis") or post_data.get("description"),
                status=post_data.get("status"),
                season=season,
                year=year,
                episode_count=ep_count,
                provider_url=f"{self.BASE_URL}/anime/{provider_anime_id}",
                metadata_payload=post_data,
            )
        except Exception as exc:
            logger.error("Failed to fetch anime metadata for %s: %s", provider_anime_id, exc)
            return None

    async def get_episodes(self, provider_anime_id: str) -> List[DiscoveredEpisode]:
        """
        Episode ingestion handler. AniDB catalog upstream serves catalog/metadata;
        returns empty list when upstream catalog post has no inline episodes.
        """
        client = self._get_client()
        episodes: List[DiscoveredEpisode] = []
        try:
            resp = await client.get("/api/post", params={"id": provider_anime_id})
            if resp.status_code != 200:
                return episodes
            data = resp.json()
            if not isinstance(data, dict):
                return episodes

            post_data = data.get("post") if isinstance(data.get("post"), dict) else data
            ep_list = post_data.get("episodes") or []
            if not isinstance(ep_list, list):
                return episodes

            for ep in ep_list:
                if not isinstance(ep, dict):
                    continue
                epid = str(ep.get("id") or ep.get("episode_id") or "")
                num_raw = ep.get("number") or ep.get("episode_no") or ep.get("ep") or "1"
                try:
                    ep_num = float(num_raw)
                except (ValueError, TypeError):
                    ep_num = 1.0

                if not epid:
                    epid = f"{provider_anime_id}-{ep_num}"

                episodes.append(
                    DiscoveredEpisode(
                        provider_id=self.provider_id,
                        provider_anime_id=provider_anime_id,
                        provider_episode_id=epid,
                        episode_number=ep_num,
                        title=ep.get("title") or ep.get("name"),
                        is_filler=bool(ep.get("filler", False)),
                    )
                )
        except Exception as exc:
            logger.error("Failed to fetch episodes for %s: %s", provider_anime_id, exc)
        return episodes

    async def check_health(self) -> ProviderHealthStatus:
        """
        Semantic health check against AniDB/AniLab public catalog API.
        Validates HTTP status, JSON schema, and presence of catalog feed keys.
        """
        import time

        client = self._get_client()
        start = time.perf_counter()
        try:
            resp = await client.get("/api/home")
            latency_ms = (time.perf_counter() - start) * 1000.0

            if resp.status_code != 200:
                return ProviderHealthStatus(
                    is_healthy=False,
                    response_time_ms=round(latency_ms, 2),
                    status_code=resp.status_code,
                    error_message=f"HTTP status {resp.status_code}",
                )

            # Semantic validation: verify response is a JSON dictionary containing feed keys
            try:
                data = resp.json()
                if not isinstance(data, dict) or ("featured" not in data and "sections" not in data):
                    return ProviderHealthStatus(
                        is_healthy=False,
                        response_time_ms=round(latency_ms, 2),
                        status_code=resp.status_code,
                        error_message="Semantic validation failure: Missing 'featured' or 'sections' in response payload",
                    )
            except Exception as json_err:
                return ProviderHealthStatus(
                    is_healthy=False,
                    response_time_ms=round(latency_ms, 2),
                    status_code=resp.status_code,
                    error_message=f"JSON decoding error: {json_err}",
                )

            return ProviderHealthStatus(
                is_healthy=True,
                response_time_ms=round(latency_ms, 2),
                status_code=resp.status_code,
                error_message=None,
            )
        except Exception as exc:
            latency_ms = (time.perf_counter() - start) * 1000.0
            return ProviderHealthStatus(
                is_healthy=False,
                response_time_ms=round(latency_ms, 2),
                status_code=None,
                error_message=str(exc),
            )
