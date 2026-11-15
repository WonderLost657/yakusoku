"""
Backend-for-Frontend (BFF) Mobile Aggregation API.
Consolidates screen-oriented payloads for Android Home and Browse views to eliminate
sequential network waterfalls and optimize mobile data usage.

Features:
- Structured concurrency with asyncio.gather across independent queries
- Resilient Redis cache-aside with TTL jitter and anti-stampede locks
- Section-level partial-failure isolation (one failing rail does not break Home)
- Graceful offline fallback support for self-hosted deployments
"""

import asyncio
import time
from typing import List, Optional
import uuid
from fastapi import APIRouter, Depends, Query, status
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user_optional
from app.crawler.repository import CrawlRepository
from app.db.session import get_db
from app.models.catalog import CanonicalAnime
from app.schemas.mobile import (
    BFFBrowseResponse,
    BFFHomeResponse,
    BFFMediaItem,
    BFFSection,
)
from app.services.cache_service import cache_service

router = APIRouter(prefix="/mobile", tags=["Mobile BFF"])

GENRE_TAXONOMY = [
    "Action",
    "Adventure",
    "Comedy",
    "Dark Fantasy",
    "Drama",
    "Fantasy",
    "Historical",
    "Horror",
    "Mystery",
    "Psychological",
    "Romance",
    "Sci-Fi",
    "Slice of Life",
    "Sports",
    "Supernatural",
]

CATEGORY_TAXONOMY = [
    "Top Airing",
    "Most Popular",
    "Highest Rated",
    "Recent Updates",
    "Classic Masterpieces",
]


def _to_bff_item(anime: CanonicalAnime) -> BFFMediaItem:
    return BFFMediaItem(
        id=str(anime.id),
        title=anime.title,
        titleNormalized=anime.title_normalized,
        posterUrl=anime.poster_url,
        synopsis=anime.synopsis,
        status=anime.status,
        season=anime.season,
        year=anime.year,
        episodeCount=anime.episode_count,
        providers=[m.provider_id for m in getattr(anime, "provider_mappings", [])],
    )


@router.get(
    "/home",
    response_model=BFFHomeResponse,
    status_code=status.HTTP_200_OK,
    summary="Consolidated Home screen feed aggregating spotlight, trending, popular, and new releases",
)
async def get_mobile_home(
    db: AsyncSession = Depends(get_db),
    user=Depends(get_current_user_optional),
) -> BFFHomeResponse:
    cache_key = "home:public"

    async def _fetch_home_sections():
        repo = CrawlRepository(db)

        # Execute parallel section queries concurrently
        async def fetch_spotlight():
            items, _ = await repo.list_canonical_anime(offset=0, limit=6)
            return [_to_bff_item(item) for item in items]

        async def fetch_trending():
            items, _ = await repo.list_canonical_anime(offset=0, limit=12)
            return [_to_bff_item(item) for item in items]

        async def fetch_popular():
            items, _ = await repo.list_canonical_anime(offset=6, limit=12)
            return [_to_bff_item(item) for item in items]

        async def fetch_new_releases():
            items, _ = await repo.list_canonical_anime(offset=12, limit=12)
            return [_to_bff_item(item) for item in items]

        results = await asyncio.gather(
            fetch_spotlight(),
            fetch_trending(),
            fetch_popular(),
            fetch_new_releases(),
            return_exceptions=True,
        )

        def make_section(title: str, res) -> BFFSection:
            if isinstance(res, Exception):
                return BFFSection(title=title, items=[], error=str(res))
            return BFFSection(title=title, items=res, freshnessSeconds=300)

        spotlight_sec = make_section("Spotlight", results[0])
        trending_sec = make_section("Trending Now", results[1])
        popular_sec = make_section("Most Popular", results[2])
        new_releases_sec = make_section("New Releases", results[3])

        return BFFHomeResponse(
            schemaVersion="v1",
            timestamp=int(time.time() * 1000),
            cached=False,
            spotlight=spotlight_sec,
            trending=trending_sec,
            popular=popular_sec,
            newReleases=new_releases_sec,
        ).model_dump()

    data = await cache_service.get_or_set("bff", cache_key, _fetch_home_sections, ttl_seconds=300)
    data["cached"] = True
    return BFFHomeResponse(**data)


@router.get(
    "/browse",
    response_model=BFFBrowseResponse,
    status_code=status.HTTP_200_OK,
    summary="Consolidated Browse view with taxonomy, featured rail, and paginated catalog",
)
async def get_mobile_browse(
    genre: Optional[str] = Query(None, description="Optional genre filter"),
    offset: int = Query(0, ge=0),
    limit: int = Query(24, ge=1, le=100),
    db: AsyncSession = Depends(get_db),
    user=Depends(get_current_user_optional),
) -> BFFBrowseResponse:
    cache_key = f"browse:{genre or 'all'}:{offset}:{limit}"

    async def _fetch_browse():
        repo = CrawlRepository(db)
        items, total = await repo.list_canonical_anime(offset=offset, limit=limit, search=genre)
        catalog_items = [_to_bff_item(item) for item in items]
        featured_items = catalog_items[:4] if catalog_items else []

        return BFFBrowseResponse(
            schemaVersion="v1",
            timestamp=int(time.time() * 1000),
            cached=False,
            categories=CATEGORY_TAXONOMY,
            genres=GENRE_TAXONOMY,
            featured=BFFSection(title="Featured Collections", items=featured_items),
            catalog=catalog_items,
            total=total,
            offset=offset,
            limit=limit,
        ).model_dump()

    data = await cache_service.get_or_set("bff", cache_key, _fetch_browse, ttl_seconds=600)
    data["cached"] = True
    return BFFBrowseResponse(**data)
