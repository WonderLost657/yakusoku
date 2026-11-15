"""
Catalog API Endpoints.
Authenticated endpoints for querying canonical anime, episodes, provider mappings,
and provider health telemetry.
"""

from typing import List, Optional
import uuid
from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.crawler.health import ProviderHealthMonitor
from app.crawler.registry import provider_registry
from app.crawler.repository import CrawlRepository
from app.db.session import get_db
from app.models.user import User
from app.schemas.catalog import (
    CanonicalAnimeDetailResponse,
    CanonicalAnimeListResponse,
    CanonicalAnimeSummaryResponse,
    CanonicalEpisodeListResponse,
    CanonicalEpisodeResponse,
    ProviderEpisodeMappingResponse,
    ProviderHealthResponse,
    ProviderMappingResponse,
    ProviderResponse,
)
from app.services.auth_service import to_epoch_ms
from app.services.cache_service import cache_service

router = APIRouter(prefix="/catalog", tags=["Catalog"])


@router.get(
    "/anime",
    response_model=CanonicalAnimeListResponse,
    status_code=status.HTTP_200_OK,
    summary="List canonical anime titles with search and pagination",
)
async def list_canonical_anime(
    offset: int = Query(0, ge=0),
    limit: int = Query(50, ge=1, le=100),
    search: Optional[str] = Query(None),
    user: User = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> CanonicalAnimeListResponse:
    cache_key = f"list:{offset}:{limit}:{search or 'all'}"

    async def _fetch():
        repo = CrawlRepository(db)
        items, total = await repo.list_canonical_anime(offset=offset, limit=limit, search=search)
        summaries = [
            CanonicalAnimeSummaryResponse(
                id=item.id,
                title=item.title,
                titleNormalized=item.title_normalized,
                posterUrl=item.poster_url,
                status=item.status,
                season=item.season,
                year=item.year,
                episodeCount=item.episode_count,
                providers=[m.provider_id for m in item.provider_mappings],
                updatedAt=to_epoch_ms(item.updated_at),
            )
            for item in items
        ]
        return CanonicalAnimeListResponse(
            items=summaries,
            total=total,
            offset=offset,
            limit=limit,
        ).model_dump()

    data = await cache_service.get_or_set("catalog", cache_key, _fetch, ttl_seconds=300)
    return CanonicalAnimeListResponse(**data)


@router.get(
    "/anime/{anime_id}",
    response_model=CanonicalAnimeDetailResponse,
    status_code=status.HTTP_200_OK,
    summary="Get detailed canonical anime metadata and provider mappings",
)
async def get_canonical_anime(
    anime_id: uuid.UUID,
    user: User = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> CanonicalAnimeDetailResponse:
    cache_key = f"detail:{anime_id}"

    async def _fetch():
        repo = CrawlRepository(db)
        anime = await repo.get_canonical_anime_by_id(anime_id)
        if anime is None:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail=f"Canonical anime with id '{anime_id}' not found.",
            )

        mappings = [
            ProviderMappingResponse(
                id=m.id,
                providerId=m.provider_id,
                providerAnimeId=m.provider_anime_id,
                providerUrl=m.provider_url,
                lastCrawledAt=to_epoch_ms(m.last_crawled_at) if m.last_crawled_at else None,
            )
            for m in anime.provider_mappings
        ]

        return CanonicalAnimeDetailResponse(
            id=anime.id,
            title=anime.title,
            titleNormalized=anime.title_normalized,
            posterUrl=anime.poster_url,
            synopsis=anime.synopsis,
            status=anime.status,
            season=anime.season,
            year=anime.year,
            episodeCount=anime.episode_count,
            providerMappings=mappings,
            createdAt=to_epoch_ms(anime.created_at),
            updatedAt=to_epoch_ms(anime.updated_at),
        ).model_dump()

    data = await cache_service.get_or_set("catalog", cache_key, _fetch, ttl_seconds=600)
    return CanonicalAnimeDetailResponse(**data)


@router.get(
    "/anime/{anime_id}/episodes",
    response_model=CanonicalEpisodeListResponse,
    status_code=status.HTTP_200_OK,
    summary="List canonical episodes for an anime",
)
async def get_canonical_episodes(
    anime_id: uuid.UUID,
    user: User = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> CanonicalEpisodeListResponse:
    repo = CrawlRepository(db)
    anime = await repo.get_canonical_anime_by_id(anime_id)
    if anime is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Canonical anime with id '{anime_id}' not found.",
        )

    episodes = await repo.get_episodes_for_anime(anime_id)
    ep_responses = [
        CanonicalEpisodeResponse(
            id=ep.id,
            animeId=ep.canonical_anime_id,
            episodeNumber=ep.episode_number,
            title=ep.title,
            isFiller=ep.is_filler,
            providerMappings=[
                ProviderEpisodeMappingResponse(
                    id=pm.id,
                    providerId=pm.provider_id,
                    providerEpisodeId=pm.provider_episode_id,
                )
                for pm in ep.provider_mappings
            ],
        )
        for ep in episodes
    ]

    return CanonicalEpisodeListResponse(
        items=ep_responses,
        total=len(ep_responses),
    )


@router.get(
    "/providers",
    response_model=List[ProviderResponse],
    status_code=status.HTTP_200_OK,
    summary="List registered catalog providers",
)
async def list_providers(
    user: User = Depends(get_current_user),
) -> List[ProviderResponse]:
    providers = provider_registry.list_providers()
    return [
        ProviderResponse(
            id=p.provider_id,
            name=p.display_name,
            rateLimitDelaySeconds=p.rate_limit_delay_seconds,
        )
        for p in providers
    ]


@router.get(
    "/providers/{provider_id}/health",
    response_model=ProviderHealthResponse,
    status_code=status.HTTP_200_OK,
    summary="Get health status and response telemetry for a provider",
)
async def get_provider_health(
    provider_id: str,
    user: User = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
) -> ProviderHealthResponse:
    provider = provider_registry.get(provider_id)
    if provider is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Provider '{provider_id}' is not registered.",
        )

    repo = CrawlRepository(db)
    latest_record = await repo.get_latest_provider_health(provider_id)

    if latest_record is None:
        # Perform on-demand probe if no record exists yet
        monitor = ProviderHealthMonitor(provider_registry)
        latest_record = await monitor.check_provider(db, provider)

    return ProviderHealthResponse(
        providerId=latest_record.provider_id,
        isHealthy=latest_record.is_healthy,
        responseTimeMs=latest_record.response_time_ms,
        statusCode=latest_record.status_code,
        errorMessage=latest_record.error_message,
        checkedAt=to_epoch_ms(latest_record.checked_at),
    )
