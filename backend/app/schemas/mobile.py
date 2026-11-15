"""
Pydantic Schemas for Backend-for-Frontend (BFF) Mobile Endpoints.
Screen-oriented aggregated data models with per-section error handling,
freshness tracking, and bounded payload footprints.
"""

from typing import List, Optional
from pydantic import BaseModel, Field


class BFFMediaItem(BaseModel):
    id: str
    title: str
    titleNormalized: Optional[str] = None
    posterUrl: Optional[str] = None
    bannerUrl: Optional[str] = None
    synopsis: Optional[str] = None
    status: Optional[str] = None
    season: Optional[str] = None
    year: Optional[int] = None
    episodeCount: Optional[int] = None
    score: Optional[float] = None
    genres: List[str] = Field(default_factory=list)
    providers: List[str] = Field(default_factory=list)


class BFFSection(BaseModel):
    title: str
    items: List[BFFMediaItem] = Field(default_factory=list)
    freshnessSeconds: int = 300
    error: Optional[str] = None


class BFFHomeResponse(BaseModel):
    schemaVersion: str = "v1"
    timestamp: int
    cached: bool = False
    spotlight: BFFSection
    trending: BFFSection
    popular: BFFSection
    newReleases: BFFSection
    recommendations: Optional[BFFSection] = None


class BFFBrowseResponse(BaseModel):
    schemaVersion: str = "v1"
    timestamp: int
    cached: bool = False
    categories: List[str] = Field(default_factory=list)
    genres: List[str] = Field(default_factory=list)
    featured: BFFSection
    catalog: List[BFFMediaItem] = Field(default_factory=list)
    total: int = 0
    offset: int = 0
    limit: int = 50
