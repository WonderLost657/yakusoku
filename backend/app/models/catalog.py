"""
Catalog and Continuous Provider Discovery Data Models.
Maintains canonical anime and episode entities with multi-provider identity mappings,
crawl execution audit logs, provider health telemetry, and distributed scheduler locks.
"""

from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
import uuid
from sqlalchemy import (
    Boolean,
    DateTime,
    Float,
    ForeignKey,
    Integer,
    JSON,
    String,
    Text,
    UniqueConstraint,
    Uuid,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship
from app.db.base import Base


class CanonicalAnime(Base):
    __tablename__ = "canonical_anime"

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        primary_key=True,
        default=uuid.uuid4,
    )
    title: Mapped[str] = mapped_column(
        String(500),
        index=True,
        nullable=False,
    )
    title_normalized: Mapped[str] = mapped_column(
        String(500),
        index=True,
        nullable=False,
    )
    poster_url: Mapped[Optional[str]] = mapped_column(
        String(1024),
        nullable=True,
    )
    synopsis: Mapped[Optional[str]] = mapped_column(
        Text,
        nullable=True,
    )
    status: Mapped[Optional[str]] = mapped_column(
        String(50),
        nullable=True,
    )
    season: Mapped[Optional[str]] = mapped_column(
        String(50),
        nullable=True,
    )
    year: Mapped[Optional[int]] = mapped_column(
        Integer,
        nullable=True,
    )
    episode_count: Mapped[Optional[int]] = mapped_column(
        Integer,
        nullable=True,
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
        nullable=False,
    )

    provider_mappings: Mapped[List["ProviderAnimeMapping"]] = relationship(
        "ProviderAnimeMapping",
        back_populates="canonical_anime",
        cascade="all, delete-orphan",
        lazy="selectin",
    )
    episodes: Mapped[List["CanonicalEpisode"]] = relationship(
        "CanonicalEpisode",
        back_populates="canonical_anime",
        cascade="all, delete-orphan",
        order_by="CanonicalEpisode.episode_number",
        lazy="selectin",
    )


class ProviderAnimeMapping(Base):
    __tablename__ = "provider_anime_mappings"
    __table_args__ = (
        UniqueConstraint("provider_id", "provider_anime_id", name="uq_provider_anime"),
    )

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        primary_key=True,
        default=uuid.uuid4,
    )
    canonical_anime_id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        ForeignKey("canonical_anime.id", ondelete="CASCADE"),
        index=True,
        nullable=False,
    )
    provider_id: Mapped[str] = mapped_column(
        String(50),
        index=True,
        nullable=False,
    )
    provider_anime_id: Mapped[str] = mapped_column(
        String(255),
        index=True,
        nullable=False,
    )
    provider_url: Mapped[Optional[str]] = mapped_column(
        String(1024),
        nullable=True,
    )
    metadata_payload: Mapped[Optional[Dict[str, Any]]] = mapped_column(
        JSON,
        nullable=True,
    )
    last_crawled_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True),
        nullable=True,
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
        nullable=False,
    )

    canonical_anime: Mapped["CanonicalAnime"] = relationship(
        "CanonicalAnime",
        back_populates="provider_mappings",
    )


class CanonicalEpisode(Base):
    __tablename__ = "canonical_episodes"
    __table_args__ = (
        UniqueConstraint("canonical_anime_id", "episode_number", name="uq_canonical_anime_episode"),
    )

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        primary_key=True,
        default=uuid.uuid4,
    )
    canonical_anime_id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        ForeignKey("canonical_anime.id", ondelete="CASCADE"),
        index=True,
        nullable=False,
    )
    episode_number: Mapped[float] = mapped_column(
        Float,
        nullable=False,
    )
    title: Mapped[Optional[str]] = mapped_column(
        String(500),
        nullable=True,
    )
    is_filler: Mapped[bool] = mapped_column(
        Boolean,
        default=False,
        nullable=False,
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
        nullable=False,
    )

    canonical_anime: Mapped["CanonicalAnime"] = relationship(
        "CanonicalAnime",
        back_populates="episodes",
    )
    provider_mappings: Mapped[List["ProviderEpisodeMapping"]] = relationship(
        "ProviderEpisodeMapping",
        back_populates="canonical_episode",
        cascade="all, delete-orphan",
        lazy="selectin",
    )


class ProviderEpisodeMapping(Base):
    __tablename__ = "provider_episode_mappings"
    __table_args__ = (
        UniqueConstraint("provider_id", "provider_episode_id", name="uq_provider_episode"),
    )

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        primary_key=True,
        default=uuid.uuid4,
    )
    canonical_episode_id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        ForeignKey("canonical_episodes.id", ondelete="CASCADE"),
        index=True,
        nullable=False,
    )
    provider_id: Mapped[str] = mapped_column(
        String(50),
        index=True,
        nullable=False,
    )
    provider_episode_id: Mapped[str] = mapped_column(
        String(255),
        index=True,
        nullable=False,
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )

    canonical_episode: Mapped["CanonicalEpisode"] = relationship(
        "CanonicalEpisode",
        back_populates="provider_mappings",
    )


class CrawlExecution(Base):
    __tablename__ = "crawl_executions"

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        primary_key=True,
        default=uuid.uuid4,
    )
    provider_id: Mapped[str] = mapped_column(
        String(50),
        index=True,
        nullable=False,
    )
    job_type: Mapped[str] = mapped_column(
        String(50),
        nullable=False,
    )
    status: Mapped[str] = mapped_column(
        String(50),
        nullable=False,
    )
    items_discovered: Mapped[int] = mapped_column(
        Integer,
        default=0,
        nullable=False,
    )
    items_updated: Mapped[int] = mapped_column(
        Integer,
        default=0,
        nullable=False,
    )
    error_message: Mapped[Optional[str]] = mapped_column(
        Text,
        nullable=True,
    )
    started_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )
    finished_at: Mapped[Optional[datetime]] = mapped_column(
        DateTime(timezone=True),
        nullable=True,
    )
    duration_seconds: Mapped[Optional[float]] = mapped_column(
        Float,
        nullable=True,
    )


class ProviderHealthRecord(Base):
    __tablename__ = "provider_health_records"

    id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        primary_key=True,
        default=uuid.uuid4,
    )
    provider_id: Mapped[str] = mapped_column(
        String(50),
        index=True,
        nullable=False,
    )
    is_healthy: Mapped[bool] = mapped_column(
        Boolean,
        nullable=False,
    )
    response_time_ms: Mapped[float] = mapped_column(
        Float,
        nullable=False,
    )
    status_code: Mapped[Optional[int]] = mapped_column(
        Integer,
        nullable=True,
    )
    error_message: Mapped[Optional[str]] = mapped_column(
        Text,
        nullable=True,
    )
    checked_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )


class SchedulerLock(Base):
    __tablename__ = "scheduler_locks"

    lock_name: Mapped[str] = mapped_column(
        String(100),
        primary_key=True,
    )
    locked_by: Mapped[str] = mapped_column(
        String(100),
        nullable=False,
    )
    acquired_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        nullable=False,
    )
    expires_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        nullable=False,
    )
    fencing_token: Mapped[int] = mapped_column(
        Integer,
        default=1,
        nullable=False,
    )
