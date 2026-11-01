"""
Pydantic schemas for Catalog Discovery API contracts.
"""

from typing import Any, Dict, List, Optional
import uuid
from pydantic import BaseModel, Field


class ProviderMappingResponse(BaseModel):
    id: uuid.UUID
    providerId: str
    providerAnimeId: str
    providerUrl: Optional[str] = None
    lastCrawledAt: Optional[int] = None


class CanonicalAnimeSummaryResponse(BaseModel):
    id: uuid.UUID
    title: str
    titleNormalized: str
    posterUrl: Optional[str] = None
    status: Optional[str] = None
    season: Optional[str] = None
    year: Optional[int] = None
    episodeCount: Optional[int] = None
    providers: List[str] = Field(default_factory=list)
    updatedAt: int


class CanonicalAnimeDetailResponse(BaseModel):
    id: uuid.UUID
    title: str
    titleNormalized: str
    posterUrl: Optional[str] = None
    synopsis: Optional[str] = None
    status: Optional[str] = None
    season: Optional[str] = None
    year: Optional[int] = None
    episodeCount: Optional[int] = None
    providerMappings: List[ProviderMappingResponse] = Field(default_factory=list)
    createdAt: int
    updatedAt: int


class CanonicalAnimeListResponse(BaseModel):
    items: List[CanonicalAnimeSummaryResponse]
    total: int
    offset: int
    limit: int


class ProviderEpisodeMappingResponse(BaseModel):
    id: uuid.UUID
    providerId: str
    providerEpisodeId: str


class CanonicalEpisodeResponse(BaseModel):
    id: uuid.UUID
    animeId: uuid.UUID
    episodeNumber: float
    title: Optional[str] = None
    isFiller: bool = False
    providerMappings: List[ProviderEpisodeMappingResponse] = Field(default_factory=list)


class CanonicalEpisodeListResponse(BaseModel):
    items: List[CanonicalEpisodeResponse]
    total: int


class ProviderResponse(BaseModel):
    id: str
    name: str
    rateLimitDelaySeconds: float


class ProviderHealthResponse(BaseModel):
    providerId: str
    isHealthy: bool
    responseTimeMs: float
    statusCode: Optional[int] = None
    errorMessage: Optional[str] = None
    checkedAt: Optional[int] = None
