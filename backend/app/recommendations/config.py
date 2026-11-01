"""
Configurable scoring weights and algorithmic hyper-parameters for recommendation engine.
Prevents scattered magic constants across candidate generation, scoring, and diversity re-ranking.
"""

from pydantic import BaseModel, Field


class EngineConfig(BaseModel):
    version: str = "1.0.0"

    # Multi-signal scoring weights (sum to 1.0)
    weight_taste_similarity: float = Field(default=0.35, ge=0.0, le=1.0)
    weight_genre_theme_match: float = Field(default=0.25, ge=0.0, le=1.0)
    weight_behavioral_affinity: float = Field(default=0.15, ge=0.0, le=1.0)
    weight_freshness: float = Field(default=0.10, ge=0.0, le=1.0)
    weight_discovery_diversity: float = Field(default=0.10, ge=0.0, le=1.0)
    weight_metadata_confidence: float = Field(default=0.05, ge=0.0, le=1.0)

    # Penalties and bonuses
    penalty_negative_match: float = Field(default=0.50, ge=0.0, le=2.0)
    penalty_franchise_repeat: float = Field(default=0.40, ge=0.0, le=1.0)
    bonus_next_season: float = Field(default=0.35, ge=0.0, le=1.0)

    # Time decay and bounding limits
    recency_half_life_days: float = Field(default=45.0, gt=0.0)
    max_anime_dimension_contribution: float = Field(default=3.0, gt=0.0)
    max_franchise_dimension_contribution: float = Field(default=6.0, gt=0.0)
    max_franchise_recommendations: int = Field(default=1, ge=1)

    # Diversity & Ranking
    mmr_lambda: float = Field(default=0.70, ge=0.0, le=1.0)
    default_k: int = Field(default=10, ge=1, le=100)
    reference_year: int = 2026


default_engine_config = EngineConfig()
