"""
Pydantic v2 schemas for recommendation API request and response validation.
"""

import uuid
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from pydantic import BaseModel, Field
from app.recommendations.models import (
    FeedbackType,
    InteractionSignal,
    InteractionType,
    RecommendationFeedback,
    RecommendationResponse,
    TasteProfile,
)


class RecommendationRequest(BaseModel):
    k: int = Field(default=10, ge=1, le=50, description="Target number of recommended titles")
    include_explanations: bool = Field(default=True, description="Whether to include grounded rationale")
    allow_guest: bool = Field(default=False, description="Whether to allow unauthenticated guest recommendations")


class InteractionCreateRequest(BaseModel):
    event_id: Optional[uuid.UUID] = Field(default=None, description="Optional client-supplied event UUID for idempotency")
    anime_id: str = Field(description="Target anime ID")
    interaction_type: InteractionType
    value: Optional[float] = Field(default=None, description="Optional score, progress (0.0-1.0), or rating")
    context: Dict[str, Any] = Field(default_factory=dict, description="Contextual playback or session data")


class InteractionResponse(BaseModel):
    id: str
    user_id: str
    anime_id: str
    interaction_type: InteractionType
    signal_type: InteractionSignal
    timestamp: datetime


class FeedbackCreateRequest(BaseModel):
    anime_id: str
    feedback_type: FeedbackType
    context: Dict[str, Any] = Field(default_factory=dict)


class FeedbackResponse(BaseModel):
    success: bool
    message: str
    feedback: RecommendationFeedback


class ProfileRebuildResponse(BaseModel):
    success: bool
    rebuilt_at: datetime
    total_events_processed: int
    profile: TasteProfile


class UserDataExportResponse(BaseModel):
    user_id: str
    exported_at: str
    taste_profile: Optional[Dict[str, Any]] = None
    interaction_count: int
    interactions: List[Dict[str, Any]]
    feedbacks: List[Dict[str, Any]]
