from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
import uuid
from sqlalchemy import DateTime, Float, ForeignKey, Integer, JSON, String, Uuid
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base


class InteractionEventRecord(Base):
    __tablename__ = "interaction_events"
    __table_args__ = {"schema": "public"}

    id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(Uuid, nullable=False, index=True)
    anime_key: Mapped[Optional[str]] = mapped_column(String, nullable=True, index=True)
    event_type: Mapped[str] = mapped_column(String, nullable=False)
    event_value: Mapped[Dict[str, Any]] = mapped_column(JSON, default=dict, nullable=False)
    occurred_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )


class TasteProfileRecord(Base):
    __tablename__ = "taste_profiles"
    __table_args__ = {"schema": "public"}

    user_id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True)
    profile_version: Mapped[int] = mapped_column(Integer, default=1, nullable=False)
    algorithm_version: Mapped[str] = mapped_column(String, default="1.0.0", nullable=False)
    feature_scores: Mapped[Dict[str, Any]] = mapped_column(JSON, default=dict, nullable=False)
    explicit_preferences: Mapped[Dict[str, Any]] = mapped_column(JSON, default=dict, nullable=False)
    last_calculated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )


class RecommendationHistoryRecord(Base):
    __tablename__ = "recommendation_history"
    __table_args__ = {"schema": "public"}

    id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True, default=uuid.uuid4)
    user_id: Mapped[uuid.UUID] = mapped_column(Uuid, nullable=False, index=True)
    algorithm_version: Mapped[str] = mapped_column(String, nullable=False)
    context: Mapped[str] = mapped_column(String, default="home", nullable=False)
    generated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )

    items: Mapped[List["RecommendationItemRecord"]] = relationship(
        back_populates="history",
        cascade="all, delete-orphan",
    )


class RecommendationItemRecord(Base):
    __tablename__ = "recommendation_items"
    __table_args__ = {"schema": "public"}

    id: Mapped[uuid.UUID] = mapped_column(Uuid, primary_key=True, default=uuid.uuid4)
    recommendation_id: Mapped[uuid.UUID] = mapped_column(
        Uuid,
        ForeignKey("public.recommendation_history.id", ondelete="CASCADE"),
        nullable=False,
        index=True,
    )
    anime_key: Mapped[str] = mapped_column(String, nullable=False)
    position: Mapped[int] = mapped_column(Integer, nullable=False)
    score: Mapped[Optional[float]] = mapped_column(Float, nullable=True)
    explanation: Mapped[Any] = mapped_column(JSON, default=list, nullable=False)

    history: Mapped["RecommendationHistoryRecord"] = relationship(back_populates="items")
