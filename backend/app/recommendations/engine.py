"""
Core Hybrid Anime Recommendation Engine.
Executes multi-channel candidate generation, weighted multi-signal scoring,
grounded explanation synthesis, and diversity re-ranking.
"""

from datetime import datetime, timezone
import math
from typing import Dict, List, Optional, Set, Tuple
from app.recommendations.config import EngineConfig, default_engine_config
from app.recommendations.models import (
    AnimeFeatures,
    RecommendationItem,
    RecommendationResponse,
    TasteProfile,
)


class RecommendationEngine:
    def __init__(self, config: EngineConfig = default_engine_config):
        self.config = config

    def compute_jaccard_similarity(self, set_a: Set[str], set_b: Set[str]) -> float:
        """Computes Jaccard similarity index between two string sets."""
        if not set_a or not set_b:
            return 0.0
        intersection = len(set_a.intersection(set_b))
        union = len(set_a.union(set_b))
        return intersection / union if union > 0 else 0.0

    def compute_anime_similarity(self, a: AnimeFeatures, b: AnimeFeatures) -> float:
        """Computes multi-attribute similarity between two anime items for diversity re-ranking."""
        if a.id == b.id:
            return 1.0

        # Franchise match check
        if a.franchise and b.franchise and a.franchise.root_id == b.franchise.root_id:
            return 0.95

        genre_sim = self.compute_jaccard_similarity(set(a.genres), set(b.genres))
        theme_sim = self.compute_jaccard_similarity(set(a.themes), set(b.themes))
        tag_sim = self.compute_jaccard_similarity(set(a.tags), set(b.tags))
        studio_sim = self.compute_jaccard_similarity(set(a.studios), set(b.studios))

        return 0.40 * genre_sim + 0.30 * theme_sim + 0.20 * tag_sim + 0.10 * studio_sim

    def generate_candidates(
        self,
        profile: TasteProfile,
        catalog: List[AnimeFeatures],
    ) -> List[AnimeFeatures]:
        """Multi-channel candidate generation combining affinity retrieval and curated fallbacks."""
        candidates: Dict[str, AnimeFeatures] = {}

        # 1. Next-season sequels of completed series
        for anime in catalog:
            if anime.franchise and not anime.franchise.is_root:
                prev_id = anime.franchise.previous_season_id
                root_id = anime.franchise.root_id
                has_watched_root = any(
                    (catalog_item.franchise and catalog_item.franchise.root_id == root_id and catalog_item.id in profile.completed_anime_ids)
                    or (catalog_item.id == prev_id and catalog_item.id in profile.completed_anime_ids)
                    for catalog_item in catalog
                )
                if has_watched_root and anime.id not in profile.completed_anime_ids and anime.id not in profile.already_watched_ids:
                    candidates[anime.id] = anime

        # 2. Genre, theme, and tag affinity retrieval
        top_positive_genres = {
            g: dim.weight for g, dim in profile.genres.items() if dim.weight > 0.0
        }
        top_positive_themes = {
            th: dim.weight for th, dim in profile.themes.items() if dim.weight > 0.0
        }

        for anime in catalog:
            # Check genre overlap
            if any(g in top_positive_genres for g in anime.genres):
                candidates[anime.id] = anime
            # Check theme overlap
            elif any(th in top_positive_themes for th in anime.themes):
                candidates[anime.id] = anime
            # Check studio affinity
            elif any(s in profile.studios and profile.studios[s].weight > 0.2 for s in anime.studios):
                candidates[anime.id] = anime

        # 3. Popularity / discovery backfill (always add top trending/popular for catalog coverage)
        popular_sorted = sorted(catalog, key=lambda a: (a.popularity_score, a.average_score or 0.0), reverse=True)
        for anime in popular_sorted[:50]:
            if anime.id not in candidates:
                candidates[anime.id] = anime

        return list(candidates.values())

    def filter_eligible_candidates(
        self,
        candidates: List[AnimeFeatures],
        profile: TasteProfile,
        catalog_map: Dict[str, AnimeFeatures],
    ) -> List[AnimeFeatures]:
        """Eliminates ineligible candidates according to completion status and season prerequisites."""
        eligible: List[AnimeFeatures] = []

        for anime in candidates:
            # Rule 1: Exclude explicitly dismissed and already watched titles
            if anime.id in profile.dismissed_anime_ids or anime.id in profile.already_watched_ids:
                continue

            # Rule 2: Exclude completed titles unless explicitly re-recommended
            if anime.id in profile.completed_anime_ids:
                continue

            # Rule 3: Season awareness prerequisite
            # Candidates that are Season 2 or later require the user to have completed Season 1 / prequel
            if anime.franchise and anime.franchise.season_number and anime.franchise.season_number > 1:
                root_id = anime.franchise.root_id
                has_watched_root = any(
                    (item.franchise and item.franchise.root_id == root_id and item.id in profile.completed_anime_ids)
                    or (anime.franchise.parent_anime_id and anime.franchise.parent_anime_id in profile.completed_anime_ids)
                    for item in catalog_map.values()
                )
                if not has_watched_root:
                    continue

            # Rule 4: Exclude heavy explicit negative matches
            if any(g in profile.explicit_dislikes for g in anime.genres):
                continue

            eligible.append(anime)

        return eligible

    def score_candidate(
        self,
        anime: AnimeFeatures,
        profile: TasteProfile,
    ) -> Tuple[float, str, List[str]]:
        """
        Evaluates multi-signal recommendation score for a candidate against the user taste profile.
        Returns: (final_score, primary_reason, explanation_factors).
        """
        explanation_factors: List[str] = []

        # 1. Taste similarity (weighted preference dot product)
        positive_genre_score = 0.0
        matched_genres: List[str] = []
        for g in anime.genres:
            dim = profile.genres.get(g)
            if dim and dim.weight > 0.0:
                positive_genre_score += dim.weight * dim.confidence
                matched_genres.append(dim.name.title())

        taste_sim = min(1.0, positive_genre_score / max(1, min(len(anime.genres), 3))) if anime.genres else 0.5
        if matched_genres:
            explanation_factors.append(f"Genres: {', '.join(matched_genres[:2])}")

        # 2. Genre / Theme match
        matched_themes: List[str] = []
        theme_score = 0.0
        for th in anime.themes:
            dim = profile.themes.get(th)
            if dim and dim.weight > 0.0:
                theme_score += dim.weight * dim.confidence
                matched_themes.append(dim.name.title())

        theme_match = (theme_score / max(1, min(len(anime.themes), 3))) if anime.themes else 0.0
        genre_theme_match = min(1.0, 0.6 * taste_sim + 0.4 * theme_match)
        if matched_themes:
            explanation_factors.append(f"Themes: {', '.join(matched_themes[:2])}")

        # 3. Behavioral affinity (Format & Studios)
        format_dim = profile.formats.get(anime.format.upper())
        format_match = (format_dim.weight * format_dim.confidence) if format_dim else 0.0

        studio_match = 0.0
        matched_studios: List[str] = []
        for s in anime.studios:
            dim = profile.studios.get(s)
            if dim and dim.weight > 0.0:
                studio_match = max(studio_match, dim.weight * dim.confidence)
                matched_studios.append(dim.name.title())

        behavioral_affinity = min(1.0, max(0.0, 0.5 * format_match + 0.5 * studio_match))
        if matched_studios:
            explanation_factors.append(f"Studio {matched_studios[0]}")

        # 4. Freshness (normalized relative to current year)
        if anime.release_year:
            age = max(0, self.config.reference_year - anime.release_year)
            freshness = math.exp(-0.15 * age)
        else:
            freshness = 0.5

        # 5. Discovery & Popularity
        discovery = anime.popularity_score

        # 6. Metadata Confidence
        metadata_conf = anime.metadata_confidence

        # Combine weighted score
        raw_score = (
            self.config.weight_taste_similarity * taste_sim
            + self.config.weight_genre_theme_match * genre_theme_match
            + self.config.weight_behavioral_affinity * behavioral_affinity
            + self.config.weight_freshness * freshness
            + self.config.weight_discovery_diversity * discovery
            + self.config.weight_metadata_confidence * metadata_conf
        )

        # 7. Next-season bonus
        is_next_season = False
        if anime.franchise and anime.franchise.season_number and anime.franchise.season_number > 1:
            root_id = anime.franchise.root_id
            if root_id in profile.franchise_affinity and profile.franchise_affinity[root_id] > 0.1:
                raw_score += self.config.bonus_next_season
                is_next_season = True
                explanation_factors.append(f"Next season in franchise: {anime.franchise.root_title}")

        # Synthesize primary explanation
        if is_next_season:
            primary_reason = f"Next season of {anime.franchise.root_title}."
        elif matched_themes and matched_genres:
            primary_reason = f"Matches your interest in {matched_genres[0]} and {matched_themes[0]} anime."
        elif matched_genres:
            primary_reason = f"Popular in {matched_genres[0]}, aligning with your preferences."
        elif matched_studios:
            primary_reason = f"From {matched_studios[0]}, which you rated highly."
        elif profile.is_empty:
            primary_reason = "Top-rated community highlight."
        else:
            primary_reason = "Curated based on your viewing patterns."

        if not explanation_factors:
            if anime.format:
                explanation_factors.append(f"Format: {anime.format}")
            if anime.release_year:
                explanation_factors.append(f"Released: {anime.release_year}")

        final_score = max(0.0, min(1.0, raw_score))
        return final_score, primary_reason, explanation_factors

    def select_diverse_top_k(
        self,
        scored_candidates: List[Tuple[AnimeFeatures, float, str, List[str]]],
        k: int,
    ) -> List[RecommendationItem]:
        """
        Applies Maximal Marginal Relevance (MMR) and franchise deduplication
        to select diverse, high-quality recommendations.
        """
        if not scored_candidates:
            return []

        selected: List[RecommendationItem] = []
        selected_anime: List[AnimeFeatures] = []
        seen_franchises: Set[str] = set()

        candidates_pool = list(scored_candidates)

        while candidates_pool and len(selected) < k:
            best_idx = -1
            best_mmr_score = -float("inf")

            for idx, (cand, score, reason, factors) in enumerate(candidates_pool):
                franchise_root = cand.franchise.root_id if cand.franchise else cand.id

                # Enforce franchise diversity limit
                if franchise_root in seen_franchises:
                    continue

                if not selected_anime:
                    mmr_score = score
                else:
                    max_sim = max(self.compute_anime_similarity(cand, s) for s in selected_anime)
                    mmr_score = self.config.mmr_lambda * score - (1.0 - self.config.mmr_lambda) * max_sim

                if mmr_score > best_mmr_score:
                    best_mmr_score = mmr_score
                    best_idx = idx

            if best_idx == -1:
                # If all remaining candidates violate franchise cap, relax in second pass
                break

            chosen_cand, chosen_score, chosen_reason, chosen_factors = candidates_pool.pop(best_idx)
            franchise_root = chosen_cand.franchise.root_id if chosen_cand.franchise else chosen_cand.id

            seen_franchises.add(franchise_root)
            selected_anime.append(chosen_cand)

            selected.append(
                RecommendationItem(
                    anime_id=chosen_cand.id,
                    title=chosen_cand.title,
                    poster_url=chosen_cand.poster_url,
                    format=chosen_cand.format,
                    release_year=chosen_cand.release_year,
                    score=round(chosen_score, 4),
                    rank=len(selected) + 1,
                    primary_reason=chosen_reason,
                    explanation_factors=chosen_factors,
                    metadata_confidence=chosen_cand.metadata_confidence,
                    franchise_root=franchise_root,
                )
            )

        # Pass 2: If target k not reached due to strict franchise cap, backfill with remaining best candidates
        while candidates_pool and len(selected) < k:
            best_idx = -1
            best_mmr_score = -float("inf")
            for idx, (cand, score, reason, factors) in enumerate(candidates_pool):
                max_sim = max(self.compute_anime_similarity(cand, s) for s in selected_anime) if selected_anime else 0.0
                mmr_score = self.config.mmr_lambda * score - (1.0 - self.config.mmr_lambda) * max_sim
                if mmr_score > best_mmr_score:
                    best_mmr_score = mmr_score
                    best_idx = idx

            if best_idx == -1:
                break

            chosen_cand, chosen_score, chosen_reason, chosen_factors = candidates_pool.pop(best_idx)
            franchise_root = chosen_cand.franchise.root_id if chosen_cand.franchise else chosen_cand.id
            selected_anime.append(chosen_cand)
            selected.append(
                RecommendationItem(
                    anime_id=chosen_cand.id,
                    title=chosen_cand.title,
                    poster_url=chosen_cand.poster_url,
                    format=chosen_cand.format,
                    release_year=chosen_cand.release_year,
                    score=round(chosen_score, 4),
                    rank=len(selected) + 1,
                    primary_reason=chosen_reason,
                    explanation_factors=chosen_factors,
                    metadata_confidence=chosen_cand.metadata_confidence,
                    franchise_root=franchise_root,
                )
            )

        return selected

    def recommend(
        self,
        profile: TasteProfile,
        catalog: List[AnimeFeatures],
        k: Optional[int] = None,
    ) -> RecommendationResponse:
        """Full end-to-end recommendation pipeline returning top-K diverse recommendations."""
        target_k = k or self.config.default_k
        catalog_map = {a.id: a for a in catalog}

        # 1. Candidate Generation
        candidates = self.generate_candidates(profile, catalog)

        # 2. Eligibility Filtering
        eligible = self.filter_eligible_candidates(candidates, profile, catalog_map)

        # 3. Scoring
        scored: List[Tuple[AnimeFeatures, float, str, List[str]]] = []
        for anime in eligible:
            score, reason, factors = self.score_candidate(anime, profile)
            scored.append((anime, score, reason, factors))

        # Sort by score descending prior to MMR selection
        scored.sort(key=lambda x: x[1], reverse=True)

        # 4. Diversity Re-ranking & Selection
        top_items = self.select_diverse_top_k(scored, target_k)

        return RecommendationResponse(
            items=top_items,
            is_personalized=not profile.is_empty,
            algorithm_version=self.config.version,
            scoring_weights_version=self.config.version,
            total_candidates_evaluated=len(eligible),
        )
