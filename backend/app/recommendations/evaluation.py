"""
Repeatable recommendation evaluation framework.
Calculates Precision@K, Recall@K, NDCG@K, Intra-List Diversity, Catalog Coverage,
Franchise Duplicate Rates, and Confidence metrics against deterministic benchmarks.
"""

import math
from typing import Dict, List, Set, Tuple
from pydantic import BaseModel, Field
from app.recommendations.engine import RecommendationEngine
from app.recommendations.models import AnimeFeatures, TasteProfile


class EvaluationMetrics(BaseModel):
    precision_at_k: float = Field(ge=0.0, le=1.0)
    recall_at_k: float = Field(ge=0.0, le=1.0)
    ndcg_at_k: float = Field(ge=0.0, le=1.0)
    intra_list_diversity: float = Field(ge=0.0, le=1.0)
    catalog_coverage: float = Field(ge=0.0, le=1.0)
    duplicate_franchise_rate: float = Field(ge=0.0, le=1.0)
    average_metadata_confidence: float = Field(ge=0.0, le=1.0)
    evaluated_user_count: int
    k: int
    algorithm_version: str


class BenchmarkUser(BaseModel):
    user_id: str
    description: str
    taste_profile: TasteProfile
    ground_truth_relevant_ids: Set[str]
    graded_relevance: Dict[str, float] = Field(default_factory=dict)


def compute_dcg(relevances: List[float], k: int) -> float:
    """Computes Discounted Cumulative Gain at rank K."""
    dcg = 0.0
    for i in range(min(k, len(relevances))):
        rel = relevances[i]
        dcg += (math.pow(2, rel) - 1.0) / math.log2(i + 2)
    return dcg


def compute_ndcg_at_k(recommended_ids: List[str], graded_relevance: Dict[str, float], k: int) -> float:
    """Computes Normalized Discounted Cumulative Gain at rank K."""
    if not graded_relevance:
        return 1.0

    actual_rel = [graded_relevance.get(item_id, 0.0) for item_id in recommended_ids[:k]]
    actual_dcg = compute_dcg(actual_rel, k)

    ideal_rel = sorted(graded_relevance.values(), reverse=True)
    ideal_dcg = compute_dcg(ideal_rel, k)

    if ideal_dcg == 0.0:
        return 1.0 if actual_dcg == 0.0 else 0.0
    return min(1.0, actual_dcg / ideal_dcg)


def compute_intra_list_diversity(recommended_items: List[str], catalog_map: Dict[str, AnimeFeatures]) -> float:
    """Computes average pairwise genre/theme distance (1.0 - Jaccard) across recommendations."""
    items = [catalog_map[item_id] for item_id in recommended_items if item_id in catalog_map]
    n = len(items)
    if n <= 1:
        return 1.0

    total_dist = 0.0
    pair_count = 0

    for i in range(n):
        set_i = set(items[i].genres + items[i].themes)
        for j in range(i + 1, n):
            set_j = set(items[j].genres + items[j].themes)
            union = len(set_i.union(set_j))
            inter = len(set_i.intersection(set_j))
            jaccard = inter / union if union > 0 else 0.0
            total_dist += (1.0 - jaccard)
            pair_count += 1

    return total_dist / pair_count if pair_count > 0 else 1.0


class EvaluationFramework:
    def __init__(self, engine: RecommendationEngine):
        self.engine = engine

    def evaluate_user(
        self,
        user: BenchmarkUser,
        catalog: List[AnimeFeatures],
        k: int = 10,
    ) -> Tuple[float, float, float, float, float, float]:
        """Evaluates single benchmark profile and returns (P@K, R@K, NDCG@K, Diversity, Dups, Conf)."""
        catalog_map = {a.id: a for a in catalog}
        resp = self.engine.recommend(user.taste_profile, catalog, k=k)
        rec_ids = [item.anime_id for item in resp.items]

        # Precision & Recall
        hits = len(set(rec_ids).intersection(user.ground_truth_relevant_ids))
        precision = hits / k if k > 0 else 0.0
        recall = hits / len(user.ground_truth_relevant_ids) if user.ground_truth_relevant_ids else 1.0

        # NDCG
        graded = user.graded_relevance or {item_id: 1.0 for item_id in user.ground_truth_relevant_ids}
        ndcg = compute_ndcg_at_k(rec_ids, graded, k)

        # Diversity
        diversity = compute_intra_list_diversity(rec_ids, catalog_map)

        # Franchise duplicates
        roots = [item.franchise_root or item.anime_id for item in resp.items]
        dups = (len(roots) - len(set(roots))) / len(roots) if roots else 0.0

        # Confidence
        avg_conf = sum(item.metadata_confidence for item in resp.items) / len(resp.items) if resp.items else 1.0

        return precision, recall, ndcg, diversity, dups, avg_conf

    def evaluate_benchmark(
        self,
        users: List[BenchmarkUser],
        catalog: List[AnimeFeatures],
        k: int = 10,
    ) -> EvaluationMetrics:
        """Runs full offline evaluation across all benchmark profiles."""
        if not users:
            raise ValueError("Evaluation requires at least one benchmark user profile.")

        total_p = 0.0
        total_r = 0.0
        total_ndcg = 0.0
        total_div = 0.0
        total_dups = 0.0
        total_conf = 0.0
        all_recommended_ids: Set[str] = set()

        for u in users:
            p, r, ndcg, div, dups, conf = self.evaluate_user(u, catalog, k=k)
            total_p += p
            total_r += r
            total_ndcg += ndcg
            total_div += div
            total_dups += dups
            total_conf += conf

            resp = self.engine.recommend(u.taste_profile, catalog, k=k)
            all_recommended_ids.update(item.anime_id for item in resp.items)

        n = len(users)
        coverage = len(all_recommended_ids) / len(catalog) if catalog else 0.0

        return EvaluationMetrics(
            precision_at_k=round(total_p / n, 4),
            recall_at_k=round(total_r / n, 4),
            ndcg_at_k=round(total_ndcg / n, 4),
            intra_list_diversity=round(total_div / n, 4),
            catalog_coverage=round(coverage, 4),
            duplicate_franchise_rate=round(total_dups / n, 4),
            average_metadata_confidence=round(total_conf / n, 4),
            evaluated_user_count=n,
            k=k,
            algorithm_version=self.engine.config.version,
        )


def build_benchmark_catalog() -> List[AnimeFeatures]:
    """Provides a deterministic reference catalog of diverse canonical anime."""
    from app.recommendations.features import build_anime_features
    from app.recommendations.models import FranchiseInfo

    return [
        build_anime_features(
            id="jujutsu-kaisen-s1",
            title="Jujutsu Kaisen",
            genres=["action", "dark_fantasy", "supernatural", "shounen"],
            themes=["demons", "martial_arts"],
            tags=["curse", "sorcery"],
            studios=["MAPPA"],
            format="TV",
            release_year=2020,
            status="completed",
            total_episodes=24,
            score_mean=8.6,
            popularity=96.0,
            franchise=FranchiseInfo(
                root_id="jujutsu-kaisen",
                title="Jujutsu Kaisen",
                season_number=1,
                total_seasons=2,
                child_anime_ids=["jujutsu-kaisen-s2"],
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="jujutsu-kaisen-s2",
            title="Jujutsu Kaisen 2nd Season",
            genres=["action", "dark_fantasy", "supernatural", "shounen"],
            themes=["demons", "martial_arts"],
            tags=["curse", "sorcery", "shibuya_incident"],
            studios=["MAPPA"],
            format="TV",
            release_year=2023,
            status="completed",
            total_episodes=23,
            score_mean=8.8,
            popularity=95.0,
            franchise=FranchiseInfo(
                root_id="jujutsu-kaisen",
                title="Jujutsu Kaisen",
                season_number=2,
                total_seasons=2,
                parent_anime_id="jujutsu-kaisen-s1",
                canonical_order=2,
            ),
        ),
        build_anime_features(
            id="chainsaw-man",
            title="Chainsaw Man",
            genres=["action", "dark_fantasy", "supernatural", "shounen"],
            themes=["demons", "gore"],
            tags=["devil_hunter", "chainsaw"],
            studios=["MAPPA"],
            format="TV",
            release_year=2022,
            status="completed",
            total_episodes=12,
            score_mean=8.5,
            popularity=93.0,
            franchise=FranchiseInfo(
                root_id="chainsaw-man",
                title="Chainsaw Man",
                season_number=1,
                total_seasons=1,
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="demon-slayer-s1",
            title="Kimetsu no Yaiba",
            genres=["action", "supernatural", "historical", "shounen"],
            themes=["demons", "swords"],
            tags=["swordsman", "taisho"],
            studios=["ufotable"],
            format="TV",
            release_year=2019,
            status="completed",
            total_episodes=26,
            score_mean=8.5,
            popularity=97.0,
            franchise=FranchiseInfo(
                root_id="demon-slayer",
                title="Demon Slayer",
                season_number=1,
                total_seasons=2,
                child_anime_ids=["demon-slayer-s2"],
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="demon-slayer-s2",
            title="Kimetsu no Yaiba: Yuukaku-hen",
            genres=["action", "supernatural", "historical", "shounen"],
            themes=["demons", "swords"],
            tags=["entertainment_district", "swordsman"],
            studios=["ufotable"],
            format="TV",
            release_year=2021,
            status="completed",
            total_episodes=11,
            score_mean=8.7,
            popularity=94.0,
            franchise=FranchiseInfo(
                root_id="demon-slayer",
                title="Demon Slayer",
                season_number=2,
                total_seasons=2,
                parent_anime_id="demon-slayer-s1",
                canonical_order=2,
            ),
        ),
        build_anime_features(
            id="bocchi-the-rock",
            title="Bocchi the Rock!",
            genres=["comedy", "slice_of_life"],
            themes=["music", "school"],
            tags=["band", "guitar", "social_anxiety"],
            studios=["CloverWorks"],
            format="TV",
            release_year=2022,
            status="completed",
            total_episodes=12,
            score_mean=8.8,
            popularity=89.0,
            franchise=FranchiseInfo(
                root_id="bocchi-the-rock",
                title="Bocchi the Rock!",
                season_number=1,
                total_seasons=1,
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="kaguya-sama-s1",
            title="Kaguya-sama: Love Is War",
            genres=["comedy", "romance", "psychological"],
            themes=["school", "mind_games"],
            tags=["student_council", "pride"],
            studios=["A-1 Pictures"],
            format="TV",
            release_year=2019,
            status="completed",
            total_episodes=12,
            score_mean=8.4,
            popularity=91.0,
            franchise=FranchiseInfo(
                root_id="kaguya-sama",
                title="Kaguya-sama: Love Is War",
                season_number=1,
                total_seasons=2,
                child_anime_ids=["kaguya-sama-s2"],
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="kaguya-sama-s2",
            title="Kaguya-sama: Love Is War Season 2",
            genres=["comedy", "romance", "psychological"],
            themes=["school", "mind_games"],
            tags=["student_council", "confession"],
            studios=["A-1 Pictures"],
            format="TV",
            release_year=2020,
            status="completed",
            total_episodes=12,
            score_mean=8.6,
            popularity=90.0,
            franchise=FranchiseInfo(
                root_id="kaguya-sama",
                title="Kaguya-sama: Love Is War",
                season_number=2,
                total_seasons=2,
                parent_anime_id="kaguya-sama-s1",
                canonical_order=2,
            ),
        ),
        build_anime_features(
            id="frieren",
            title="Frieren: Beyond Journey's End",
            genres=["adventure", "drama", "fantasy"],
            themes=["magic", "time"],
            tags=["elf", "aftermath", "journey"],
            studios=["Madhouse"],
            format="TV",
            release_year=2023,
            status="completed",
            total_episodes=28,
            score_mean=9.3,
            popularity=96.0,
            franchise=FranchiseInfo(
                root_id="frieren",
                title="Frieren",
                season_number=1,
                total_seasons=1,
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="vinland-saga-s1",
            title="Vinland Saga",
            genres=["action", "adventure", "drama"],
            themes=["historical", "vikings"],
            tags=["revenge", "warfare"],
            studios=["WIT Studio"],
            format="TV",
            release_year=2019,
            status="completed",
            total_episodes=24,
            score_mean=8.7,
            popularity=92.0,
            franchise=FranchiseInfo(
                root_id="vinland-saga",
                title="Vinland Saga",
                season_number=1,
                total_seasons=2,
                child_anime_ids=["vinland-saga-s2"],
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="vinland-saga-s2",
            title="Vinland Saga Season 2",
            genres=["drama", "historical", "psychological"],
            themes=["growth", "pacifism"],
            tags=["farm", "atonement"],
            studios=["MAPPA"],
            format="TV",
            release_year=2023,
            status="completed",
            total_episodes=24,
            score_mean=8.8,
            popularity=90.0,
            franchise=FranchiseInfo(
                root_id="vinland-saga",
                title="Vinland Saga",
                season_number=2,
                total_seasons=2,
                parent_anime_id="vinland-saga-s1",
                canonical_order=2,
            ),
        ),
        build_anime_features(
            id="cyberpunk-edgerunners",
            title="Cyberpunk: Edgerunners",
            genres=["action", "sci-fi"],
            themes=["cyberpunk", "tragedy"],
            tags=["dystopia", "prosthetics"],
            studios=["Trigger"],
            format="ONA",
            release_year=2022,
            status="completed",
            total_episodes=10,
            score_mean=8.6,
            popularity=91.0,
            franchise=FranchiseInfo(
                root_id="cyberpunk-edgerunners",
                title="Cyberpunk: Edgerunners",
                season_number=1,
                total_seasons=1,
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="steins-gate",
            title="Steins;Gate",
            genres=["drama", "sci-fi", "thriller", "psychological"],
            themes=["time_travel", "conspiracy"],
            tags=["mad_scientist", "timeline"],
            studios=["White Fox"],
            format="TV",
            release_year=2011,
            status="completed",
            total_episodes=24,
            score_mean=9.1,
            popularity=95.0,
            franchise=FranchiseInfo(
                root_id="steins-gate",
                title="Steins;Gate",
                season_number=1,
                total_seasons=1,
                canonical_order=1,
            ),
        ),
        build_anime_features(
            id="spy-x-family-s1",
            title="Spy x Family",
            genres=["action", "comedy"],
            themes=["family", "espionage"],
            tags=["spy", "telepathy", "fake_family"],
            studios=["WIT Studio", "CloverWorks"],
            format="TV",
            release_year=2022,
            status="completed",
            total_episodes=12,
            score_mean=8.5,
            popularity=93.0,
            franchise=FranchiseInfo(
                root_id="spy-x-family",
                title="Spy x Family",
                season_number=1,
                total_seasons=1,
                canonical_order=1,
            ),
        ),
    ]


def build_benchmark_users(catalog: List[AnimeFeatures]) -> List[BenchmarkUser]:
    """Generates synthetic benchmark users with clear taste profiles and ground truth relevance."""
    from datetime import datetime, timezone
    from app.recommendations.models import InteractionEvent, InteractionSignal, InteractionType
    from app.recommendations.profiler import TasteProfiler

    profiler = TasteProfiler()
    catalog_map = {a.id: a for a in catalog}

    # User 1: Action & Dark Fantasy fan who completed Jujutsu Kaisen S1
    u1_events = [
        InteractionEvent(
            id="u1-e1",
            user_id="benchmark-u1",
            anime_id="jujutsu-kaisen-s1",
            interaction_type=InteractionType.COMPLETE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 1, tzinfo=timezone.utc),
        ),
        InteractionEvent(
            id="u1-e2",
            user_id="benchmark-u1",
            anime_id="chainsaw-man",
            interaction_type=InteractionType.COMPLETE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 15, tzinfo=timezone.utc),
        ),
    ]
    u1_profile = profiler.build_profile_from_events("benchmark-u1", u1_events, catalog_map)

    # User 2: Comedy & Romance fan who completed Kaguya-sama S1
    u2_events = [
        InteractionEvent(
            id="u2-e1",
            user_id="benchmark-u2",
            anime_id="kaguya-sama-s1",
            interaction_type=InteractionType.COMPLETE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 1, tzinfo=timezone.utc),
        ),
        InteractionEvent(
            id="u2-e2",
            user_id="benchmark-u2",
            anime_id="bocchi-the-rock",
            interaction_type=InteractionType.FAVORITE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 20, tzinfo=timezone.utc),
        ),
    ]
    u2_profile = profiler.build_profile_from_events("benchmark-u2", u2_events, catalog_map)

    # User 3: Cold-start user
    u3_profile = TasteProfile(user_id="benchmark-u3")

    return [
        BenchmarkUser(
            user_id="benchmark-u1",
            description="Dark fantasy & MAPPA shounen enthusiast",
            taste_profile=u1_profile,
            ground_truth_relevant_ids={"jujutsu-kaisen-s2", "demon-slayer-s1", "vinland-saga-s1", "cyberpunk-edgerunners"},
            graded_relevance={
                "jujutsu-kaisen-s2": 3.0,
                "demon-slayer-s1": 2.0,
                "vinland-saga-s1": 2.0,
                "cyberpunk-edgerunners": 1.5,
                "frieren": 1.0,
            },
        ),
        BenchmarkUser(
            user_id="benchmark-u2",
            description="Comedy, romance & slice of life fan",
            taste_profile=u2_profile,
            ground_truth_relevant_ids={"kaguya-sama-s2", "spy-x-family-s1", "frieren"},
            graded_relevance={
                "kaguya-sama-s2": 3.0,
                "spy-x-family-s1": 2.0,
                "frieren": 1.5,
            },
        ),
        BenchmarkUser(
            user_id="benchmark-u3",
            description="Cold-start newcomer with no interaction history",
            taste_profile=u3_profile,
            ground_truth_relevant_ids={"frieren", "steins-gate", "jujutsu-kaisen-s1", "demon-slayer-s1"},
            graded_relevance={
                "frieren": 3.0,
                "steins-gate": 2.5,
                "jujutsu-kaisen-s1": 2.0,
                "demon-slayer-s1": 2.0,
            },
        ),
    ]
