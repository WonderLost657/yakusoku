"""
Data models and feature schemas for Yakusoku recommendation engine.
Maintains strict separation between metadata provenance, interaction signals,
taste profiles, and candidate scoring.
"""

from datetime import datetime, timezone
from enum import Enum
from typing import Any, Dict, List, Optional, Set
from pydantic import BaseModel, Field


class InteractionSignal(str, Enum):
    EXPLICIT_POSITIVE = "explicit_positive"
    EXPLICIT_NEGATIVE = "explicit_negative"
    WEAK_POSITIVE = "weak_positive"
    CONTEXTUAL = "contextual"
    UNCERTAIN = "uncertain"


class InteractionType(str, Enum):
    FAVORITE = "favorite"
    RATE = "rate"
    WATCH_PROGRESS = "watch_progress"
    WATCH_EPISODE = "watch_episode"
    COMPLETE = "complete"
    BOOKMARK = "bookmark"
    LIBRARY_ADD = "library_add"
    DROP = "drop"
    DISMISS = "dismiss"
    SEARCH_SELECT = "search_select"
    FEEDBACK_MORE_LIKE_THIS = "feedback_more_like_this"
    FEEDBACK_NOT_INTERESTED = "feedback_not_interested"
    FEEDBACK_NOT_MY_TYPE = "feedback_not_my_type"
    FEEDBACK_ALREADY_WATCHED = "feedback_already_watched"


class FeedbackType(str, Enum):
    NOT_INTERESTED = "not_interested"
    ALREADY_WATCHED = "already_watched"
    NOT_MY_TYPE = "not_my_type"
    MORE_LIKE_THIS = "more_like_this"


class AnimeProvenance(BaseModel):
    source: str = Field(description="Origin source name, e.g. anilist, kitsu, animekai")
    external_id: Optional[str] = None
    confidence: float = Field(default=1.0, ge=0.0, le=1.0)
    retrieved_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class FranchiseInfo(BaseModel):
    root_id: str
    root_title: Optional[str] = None
    title: Optional[str] = None
    season_number: Optional[int] = 1
    total_seasons: Optional[int] = 1
    order_in_franchise: Optional[int] = 1
    canonical_order: Optional[int] = 1
    is_root: bool = True
    parent_anime_id: Optional[str] = None
    child_anime_ids: List[str] = Field(default_factory=list)
    next_season_id: Optional[str] = None
    previous_season_id: Optional[str] = None

    def model_post_init(self, __context: Any) -> None:
        if not self.root_title:
            self.root_title = self.title or self.root_id.replace("-", " ").title()


class AnimeFeatures(BaseModel):
    id: str
    title: str
    title_english: Optional[str] = None
    title_japanese: Optional[str] = None
    poster_url: Optional[str] = None
    banner_url: Optional[str] = None
    synopsis: Optional[str] = None
    status: Optional[str] = None
    total_episodes: Optional[int] = None
    genres: List[str] = Field(default_factory=list)
    tags: List[str] = Field(default_factory=list)
    themes: List[str] = Field(default_factory=list)
    format: str = "TV"  # TV, Movie, OVA, ONA, Special, Music
    release_year: Optional[int] = None
    season: Optional[str] = None  # Spring, Summer, Fall, Winter
    studios: List[str] = Field(default_factory=list)
    source_material: Optional[str] = None  # Manga, Light Novel, Original, Game, Visual Novel
    narrative_characteristics: List[str] = Field(default_factory=list)
    story_progression: Optional[str] = None  # linear, episodic, multi-arc
    worldbuilding: Optional[str] = None  # high fantasy, sci-fi, modern
    franchise: Optional[FranchiseInfo] = None
    average_score: Optional[float] = None  # 0.0 to 100.0 or 0.0 to 10.0
    popularity_score: float = Field(default=0.5, ge=0.0, le=1.0)
    provenance: List[AnimeProvenance] = Field(default_factory=list)
    metadata_confidence: float = Field(default=0.8, ge=0.0, le=1.0)
    anilist_id: Optional[int] = None
    kitsu_id: Optional[str] = None
    animekai_url: Optional[str] = None


class InteractionEvent(BaseModel):
    id: str
    user_id: str
    anime_id: str
    interaction_type: InteractionType
    signal_type: InteractionSignal
    value: Optional[float] = None
    context: Dict[str, Any] = Field(default_factory=dict)
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    version: int = 1


class PreferenceDimension(BaseModel):
    name: str
    weight: float = Field(default=0.0, ge=-1.0, le=1.0)
    confidence: float = Field(default=0.0, ge=0.0, le=1.0)
    explicit_count: int = 0
    implicit_count: int = 0
    last_updated: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class TasteProfile(BaseModel):
    user_id: str
    genres: Dict[str, PreferenceDimension] = Field(default_factory=dict)
    tags: Dict[str, PreferenceDimension] = Field(default_factory=dict)
    themes: Dict[str, PreferenceDimension] = Field(default_factory=dict)
    narrative: Dict[str, PreferenceDimension] = Field(default_factory=dict)
    formats: Dict[str, PreferenceDimension] = Field(default_factory=dict)
    studios: Dict[str, PreferenceDimension] = Field(default_factory=dict)
    explicit_dislikes: Set[str] = Field(default_factory=set)
    completed_anime_ids: Set[str] = Field(default_factory=set)
    already_watched_ids: Set[str] = Field(default_factory=set)
    dismissed_anime_ids: Set[str] = Field(default_factory=set)
    franchise_affinity: Dict[str, float] = Field(default_factory=dict)
    total_interactions: int = 0
    last_rebuilt_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    version: str = "1.0.0"

    @property
    def is_empty(self) -> bool:
        return self.total_interactions == 0 and not self.genres and not self.completed_anime_ids


class RecommendationFeedback(BaseModel):
    user_id: str
    anime_id: str
    feedback_type: FeedbackType
    context: Dict[str, Any] = Field(default_factory=dict)
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class RecommendationItem(BaseModel):
    anime_id: str
    title: str
    poster_url: Optional[str] = None
    format: Optional[str] = None
    release_year: Optional[int] = None
    score: float
    rank: int
    primary_reason: str
    explanation_factors: List[str] = Field(default_factory=list)
    metadata_confidence: float
    franchise_root: Optional[str] = None


class RecommendationResponse(BaseModel):
    items: List[RecommendationItem]
    is_personalized: bool
    algorithm_version: str = "1.0.0"
    scoring_weights_version: str = "1.0.0"
    total_candidates_evaluated: int
    generated_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
