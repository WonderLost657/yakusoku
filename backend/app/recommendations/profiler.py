"""
User taste profiler and interaction event processor.
Constructs multidimensional, recency-decayed, and bounded taste profiles from explicit and implicit signals.
"""

from datetime import datetime, timezone
import math
from typing import Dict, List, Optional, Set
from app.recommendations.config import EngineConfig, default_engine_config
from app.recommendations.models import (
    AnimeFeatures,
    FeedbackType,
    InteractionEvent,
    InteractionSignal,
    InteractionType,
    PreferenceDimension,
    RecommendationFeedback,
    TasteProfile,
)


class TasteProfiler:
    def __init__(self, config: EngineConfig = default_engine_config):
        self.config = config

    def calculate_recency_decay(self, event_time: datetime, current_time: Optional[datetime] = None) -> float:
        """Computes exponential half-life decay multiplier based on elapsed days."""
        now = current_time or datetime.now(timezone.utc)
        if event_time.tzinfo is None:
            event_time = event_time.replace(tzinfo=timezone.utc)
        if now.tzinfo is None:
            now = now.replace(tzinfo=timezone.utc)

        delta_days = max(0.0, (now - event_time).total_seconds() / 86400.0)
        # Decay formula: 2 ^ (-delta_days / half_life)
        return math.exp(-0.69314718 * delta_days / self.config.recency_half_life_days)

    def classify_interaction_signal(
        self,
        interaction_type: InteractionType,
        value: Optional[float] = None,
    ) -> InteractionSignal:
        """Maps interaction type and value to calibrated behavioral signal category."""
        if interaction_type in (
            InteractionType.FAVORITE,
            InteractionType.BOOKMARK,
            InteractionType.COMPLETE,
            InteractionType.FEEDBACK_MORE_LIKE_THIS,
        ):
            return InteractionSignal.EXPLICIT_POSITIVE

        if interaction_type == InteractionType.RATE:
            if value is not None and value >= 7.5:
                return InteractionSignal.EXPLICIT_POSITIVE
            if value is not None and value <= 4.0:
                return InteractionSignal.EXPLICIT_NEGATIVE
            return InteractionSignal.WEAK_POSITIVE

        if interaction_type in (
            InteractionType.DROP,
            InteractionType.DISMISS,
            InteractionType.FEEDBACK_NOT_INTERESTED,
            InteractionType.FEEDBACK_NOT_MY_TYPE,
        ):
            return InteractionSignal.EXPLICIT_NEGATIVE

        if interaction_type in (InteractionType.WATCH_PROGRESS, InteractionType.WATCH_EPISODE):
            if value is not None and value >= 0.85:
                return InteractionSignal.EXPLICIT_POSITIVE
            if value is not None and value >= 0.30:
                return InteractionSignal.WEAK_POSITIVE
            if value is not None and value <= 0.15:
                return InteractionSignal.EXPLICIT_NEGATIVE
            return InteractionSignal.UNCERTAIN

        if interaction_type in (InteractionType.LIBRARY_ADD, InteractionType.SEARCH_SELECT):
            return InteractionSignal.WEAK_POSITIVE

        if interaction_type == InteractionType.FEEDBACK_ALREADY_WATCHED:
            # "Already watched" is a factual signal, not a negative taste preference
            return InteractionSignal.CONTEXTUAL

        return InteractionSignal.UNCERTAIN

    def apply_dimension_update(
        self,
        target_dict: Dict[str, PreferenceDimension],
        key: str,
        delta_weight: float,
        is_explicit: bool,
        event_time: datetime,
    ) -> None:
        """Updates or creates a PreferenceDimension entry with bounding limits."""
        norm_key = key.strip().lower()
        if not norm_key:
            return

        dim = target_dict.get(norm_key)
        if dim is None:
            dim = PreferenceDimension(
                name=norm_key,
                weight=0.0,
                confidence=0.0,
                explicit_count=0,
                implicit_count=0,
                last_updated=event_time,
            )
            target_dict[norm_key] = dim

        new_weight = max(-1.0, min(1.0, dim.weight + delta_weight))
        dim.weight = round(new_weight, 4)

        if is_explicit:
            dim.explicit_count += 1
        else:
            dim.implicit_count += 1

        total_interactions = dim.explicit_count + dim.implicit_count
        # Asymptotic confidence formula: 1 - exp(-0.35 * count)
        dim.confidence = round(1.0 - math.exp(-0.35 * total_interactions), 4)
        dim.last_updated = event_time

    def build_profile(
        self,
        user_id: str,
        events: List[InteractionEvent],
        anime_catalog: Dict[str, AnimeFeatures],
        current_time: Optional[datetime] = None,
    ) -> TasteProfile:
        """Reconstructs user taste profile deterministically from interaction event stream."""
        now = current_time or datetime.now(timezone.utc)
        profile = TasteProfile(user_id=user_id, last_rebuilt_at=now)

        # Track contribution per anime and franchise to prevent long running series distortion
        anime_contributions: Dict[str, float] = {}
        franchise_contributions: Dict[str, float] = {}

        # Chronological processing
        sorted_events = sorted(events, key=lambda e: e.timestamp)

        for event in sorted_events:
            profile.total_interactions += 1
            decay = self.calculate_recency_decay(event.timestamp, now)
            anime = anime_catalog.get(event.anime_id)

            # Record exclusions & state sets
            if event.interaction_type in (
                InteractionType.COMPLETE,
                InteractionType.FEEDBACK_ALREADY_WATCHED,
            ):
                profile.completed_anime_ids.add(event.anime_id)
                profile.already_watched_ids.add(event.anime_id)

            if event.interaction_type in (
                InteractionType.DISMISS,
                InteractionType.DROP,
                InteractionType.FEEDBACK_NOT_INTERESTED,
            ):
                profile.dismissed_anime_ids.add(event.anime_id)

            if anime is None:
                continue

            franchise_root = anime.franchise.root_id if anime.franchise else anime.id
            current_anime_contrib = anime_contributions.get(anime.id, 0.0)
            current_franchise_contrib = franchise_contributions.get(franchise_root, 0.0)

            # Signal weighting
            signal = event.signal_type
            if signal == InteractionSignal.EXPLICIT_POSITIVE:
                base_delta = 0.50
                is_explicit = True
            elif signal == InteractionSignal.EXPLICIT_NEGATIVE:
                base_delta = -0.60
                is_explicit = True
            elif signal == InteractionSignal.WEAK_POSITIVE:
                base_delta = 0.25
                is_explicit = False
            elif signal == InteractionSignal.CONTEXTUAL:
                base_delta = 0.0
                is_explicit = False
            else:
                # UNCERTAIN signals do not alter taste dimensions
                continue

            if base_delta == 0.0:
                continue

            # Check caps
            effective_delta = base_delta * decay
            if current_anime_contrib + abs(effective_delta) > self.config.max_anime_dimension_contribution:
                effective_delta *= 0.3
            if current_franchise_contrib + abs(effective_delta) > self.config.max_franchise_dimension_contribution:
                effective_delta *= 0.2

            anime_contributions[anime.id] = current_anime_contrib + abs(effective_delta)
            franchise_contributions[franchise_root] = current_franchise_contrib + abs(effective_delta)

            # Update dimensions across anime features
            for genre in anime.genres:
                self.apply_dimension_update(profile.genres, genre, effective_delta, is_explicit, event.timestamp)

            for tag in anime.tags:
                self.apply_dimension_update(profile.tags, tag, effective_delta * 0.75, is_explicit, event.timestamp)

            for theme in anime.themes:
                self.apply_dimension_update(profile.themes, theme, effective_delta * 0.85, is_explicit, event.timestamp)

            for narrative in anime.narrative_characteristics:
                self.apply_dimension_update(profile.narrative, narrative, effective_delta * 0.80, is_explicit, event.timestamp)

            if anime.format:
                self.apply_dimension_update(profile.formats, anime.format, effective_delta * 0.50, is_explicit, event.timestamp)

            for studio in anime.studios:
                self.apply_dimension_update(profile.studios, studio, effective_delta * 0.40, is_explicit, event.timestamp)

            # Update franchise affinity
            if franchise_root:
                curr_aff = profile.franchise_affinity.get(franchise_root, 0.0)
                profile.franchise_affinity[franchise_root] = max(-1.0, min(1.0, curr_aff + effective_delta * 0.6))

            # Record explicit dislikes
            if signal == InteractionSignal.EXPLICIT_NEGATIVE and event.interaction_type == InteractionType.FEEDBACK_NOT_MY_TYPE:
                for g in anime.genres:
                    profile.explicit_dislikes.add(g)

        return profile

    build_profile_from_events = build_profile

    def apply_feedback(
        self,
        profile: TasteProfile,
        feedback: RecommendationFeedback,
        anime: Optional[AnimeFeatures] = None,
    ) -> TasteProfile:
        """Updates profile in place following immediate user feedback action."""
        now = feedback.timestamp
        profile.total_interactions += 1

        if feedback.feedback_type == FeedbackType.ALREADY_WATCHED:
            profile.already_watched_ids.add(feedback.anime_id)
            profile.completed_anime_ids.add(feedback.anime_id)
            # Factual acknowledgement without negative taste penalty
            return profile

        if feedback.feedback_type == FeedbackType.NOT_INTERESTED:
            profile.dismissed_anime_ids.add(feedback.anime_id)
            if anime:
                for tag in anime.tags:
                    self.apply_dimension_update(profile.tags, tag, -0.15, True, now)
            return profile

        if feedback.feedback_type == FeedbackType.NOT_MY_TYPE:
            profile.dismissed_anime_ids.add(feedback.anime_id)
            if anime:
                for genre in anime.genres:
                    self.apply_dimension_update(profile.genres, genre, -0.40, True, now)
                    profile.explicit_dislikes.add(genre)
                for theme in anime.themes:
                    self.apply_dimension_update(profile.themes, theme, -0.30, True, now)
            return profile

        if feedback.feedback_type == FeedbackType.MORE_LIKE_THIS:
            if anime:
                for genre in anime.genres:
                    self.apply_dimension_update(profile.genres, genre, 0.45, True, now)
                for theme in anime.themes:
                    self.apply_dimension_update(profile.themes, theme, 0.40, True, now)
                for narrative in anime.narrative_characteristics:
                    self.apply_dimension_update(profile.narrative, narrative, 0.35, True, now)
                if anime.franchise:
                    curr_aff = profile.franchise_affinity.get(anime.franchise.root_id, 0.0)
                    profile.franchise_affinity[anime.franchise.root_id] = min(1.0, curr_aff + 0.30)
            return profile

        return profile
