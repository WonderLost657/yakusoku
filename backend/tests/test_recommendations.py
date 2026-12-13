import math
from datetime import datetime, timedelta, timezone
import pytest

from app.recommendations.config import EngineConfig
from app.recommendations.engine import RecommendationEngine
from app.recommendations.evaluation import (
    EvaluationFramework,
    build_benchmark_catalog,
    build_benchmark_users,
)
from app.recommendations.features import (
    build_anime_features,
    extract_franchise_info,
    normalize_term,
    normalize_title,
)
from app.recommendations.models import (
    FeedbackType,
    FranchiseInfo,
    InteractionEvent,
    InteractionSignal,
    InteractionType,
    RecommendationFeedback,
    TasteProfile,
)
from app.recommendations.persistence import InMemoryRecommendationRepository
from app.recommendations.profiler import TasteProfiler


def test_franchise_info_extraction():
    f1 = extract_franchise_info("Jujutsu Kaisen Season 2")
    assert f1.root_id == "jujutsu-kaisen"
    assert f1.season_number == 2

    f2 = extract_franchise_info("Attack on Titan: The Final Season Part 2")
    assert "attack-on-titan" in f2.root_id
    assert f2.season_number >= 2

    f3 = extract_franchise_info("Solo Leveling Season 2 -Arise from the Shadow-")
    assert f3.root_id == "solo-leveling"
    assert f3.season_number == 2

    f4 = extract_franchise_info("Bocchi the Rock!")
    assert f4.root_id == "bocchi-the-rock"
    assert f4.season_number == 1


def test_recency_decay_calculation():
    profiler = TasteProfiler(EngineConfig(recency_half_life_days=30.0))
    now = datetime(2026, 11, 1, 12, 0, tzinfo=timezone.utc)

    # 0 days elapsed -> decay = 1.0
    decay_0 = profiler.calculate_recency_decay(now, current_time=now)
    assert pytest.approx(decay_0, 0.01) == 1.0

    # 30 days elapsed -> decay ~ 0.5
    decay_30 = profiler.calculate_recency_decay(now - timedelta(days=30), current_time=now)
    assert pytest.approx(decay_30, 0.01) == 0.5

    # 60 days elapsed -> decay ~ 0.25
    decay_60 = profiler.calculate_recency_decay(now - timedelta(days=60), current_time=now)
    assert pytest.approx(decay_60, 0.01) == 0.25


def test_signal_classification():
    profiler = TasteProfiler()

    sig_fav = profiler.classify_interaction_signal(InteractionType.FAVORITE)
    assert sig_fav == InteractionSignal.EXPLICIT_POSITIVE

    sig_drop = profiler.classify_interaction_signal(InteractionType.DROP)
    assert sig_drop == InteractionSignal.EXPLICIT_NEGATIVE

    sig_watch_full = profiler.classify_interaction_signal(InteractionType.WATCH_EPISODE, value=0.95)
    assert sig_watch_full == InteractionSignal.EXPLICIT_POSITIVE

    sig_watch_partial = profiler.classify_interaction_signal(InteractionType.WATCH_EPISODE, value=0.50)
    assert sig_watch_partial == InteractionSignal.WEAK_POSITIVE

    sig_watch_abort = profiler.classify_interaction_signal(InteractionType.WATCH_EPISODE, value=0.08)
    assert sig_watch_abort == InteractionSignal.EXPLICIT_NEGATIVE


def test_taste_profiler_event_stream_and_dimension_weights():
    profiler = TasteProfiler()
    catalog = build_benchmark_catalog()
    catalog_map = {a.id: a for a in catalog}

    events = [
        InteractionEvent(
            id="e1",
            user_id="user-dark-fantasy",
            anime_id="jujutsu-kaisen-s1",
            interaction_type=InteractionType.COMPLETE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 20, tzinfo=timezone.utc),
        ),
        InteractionEvent(
            id="e2",
            user_id="user-dark-fantasy",
            anime_id="chainsaw-man",
            interaction_type=InteractionType.COMPLETE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 25, tzinfo=timezone.utc),
        ),
    ]

    profile = profiler.build_profile_from_events(
        "user-dark-fantasy", events, catalog_map, current_time=datetime(2026, 10, 26, tzinfo=timezone.utc),
    )

    assert "jujutsu-kaisen-s1" in profile.completed_anime_ids
    assert "chainsaw-man" in profile.completed_anime_ids
    assert profile.genres["dark_fantasy"].weight > 0.4
    assert profile.genres["action"].weight > 0.4
    assert profile.studios["mappa"].weight > 0.2
    assert profile.franchise_affinity.get("jujutsu-kaisen", 0.0) > 0.2


def test_negative_signal_dampening_no_catastrophic_cancellation():
    profiler = TasteProfiler()
    catalog = build_benchmark_catalog()
    catalog_map = {a.id: a for a in catalog}

    # User loves MAPPA and Dark Fantasy, but dislikes Comedy
    events = [
        InteractionEvent(
            id="e1",
            user_id="u-tested",
            anime_id="jujutsu-kaisen-s1",
            interaction_type=InteractionType.COMPLETE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 10, tzinfo=timezone.utc),
        ),
        InteractionEvent(
            id="e2",
            user_id="u-tested",
            anime_id="bocchi-the-rock",
            interaction_type=InteractionType.FEEDBACK_NOT_MY_TYPE,
            signal_type=InteractionSignal.EXPLICIT_NEGATIVE,
            timestamp=datetime(2026, 10, 12, tzinfo=timezone.utc),
        ),
    ]

    profile = profiler.build_profile_from_events(
        "u-tested", events, catalog_map, current_time=datetime(2026, 10, 13, tzinfo=timezone.utc),
    )

    # Disliked comedy without ruining action or dark fantasy
    assert profile.genres["comedy"].weight < 0.0
    assert "comedy" in profile.explicit_dislikes
    assert profile.genres["dark_fantasy"].weight > 0.3
    assert profile.genres["action"].weight > 0.3


def test_feedback_handling_already_watched_neutral():
    profiler = TasteProfiler()
    catalog = build_benchmark_catalog()
    catalog_map = {a.id: a for a in catalog}

    profile = TasteProfile(user_id="u-fb")
    anime = catalog_map["frieren"]

    fb = RecommendationFeedback(
        id="fb1",
        user_id="u-fb",
        anime_id="frieren",
        feedback_type=FeedbackType.ALREADY_WATCHED,
        timestamp=datetime(2026, 11, 1, tzinfo=timezone.utc),
    )

    updated = profiler.apply_feedback(profile, fb, anime)
    assert "frieren" in updated.already_watched_ids
    assert "frieren" in updated.completed_anime_ids
    # Crucial: already_watched must NOT cause negative genre penalty
    assert "fantasy" not in updated.genres or updated.genres["fantasy"].weight >= 0.0


def test_season_hierarchy_prerequisite_enforcement():
    engine = RecommendationEngine()
    catalog = build_benchmark_catalog()
    catalog_map = {a.id: a for a in catalog}

    # User has NOT completed Jujutsu Kaisen S1
    profile = TasteProfile(user_id="u-newbie")
    candidates = engine.generate_candidates(profile, catalog)
    eligible = engine.filter_eligible_candidates(candidates, profile, catalog_map)
    eligible_ids = {a.id for a in eligible}

    # S2 must be filtered out because S1 is not completed
    assert "jujutsu-kaisen-s2" not in eligible_ids
    assert "demon-slayer-s2" not in eligible_ids
    assert "kaguya-sama-s2" not in eligible_ids


def test_next_season_recommendation_bonus():
    engine = RecommendationEngine()
    catalog = build_benchmark_catalog()
    catalog_map = {a.id: a for a in catalog}

    # User completed Jujutsu Kaisen S1
    profile = TasteProfile(
        user_id="u-s1-watcher",
        completed_anime_ids={"jujutsu-kaisen-s1"},
        watched_anime_ids={"jujutsu-kaisen-s1"},
    )
    profile.franchise_affinity["jujutsu-kaisen"] = 0.8

    candidates = engine.generate_candidates(profile, catalog)
    eligible = engine.filter_eligible_candidates(candidates, profile, catalog_map)
    eligible_ids = {a.id for a in eligible}

    # S2 must now be eligible!
    assert "jujutsu-kaisen-s2" in eligible_ids

    # Score S2 vs an unrelated anime
    s2_feat = catalog_map["jujutsu-kaisen-s2"]
    score_s2, reason_s2, factors_s2 = engine.score_candidate(s2_feat, profile)

    assert "Next season" in reason_s2
    assert "Next season in franchise: Jujutsu Kaisen" in factors_s2
    assert score_s2 > 0.50


def test_mmr_diversity_and_franchise_deduplication():
    engine = RecommendationEngine()
    catalog = build_benchmark_catalog()

    # User likes Action & Dark Fantasy
    profiler = TasteProfiler()
    catalog_map = {a.id: a for a in catalog}
    events = [
        InteractionEvent(
            id="e1",
            user_id="u-diver",
            anime_id="jujutsu-kaisen-s1",
            interaction_type=InteractionType.COMPLETE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            timestamp=datetime(2026, 10, 15, tzinfo=timezone.utc),
        ),
    ]
    profile = profiler.build_profile_from_events("u-diver", events, catalog_map)

    response = engine.recommend(profile=profile, catalog=catalog, k=5)
    rec_items = response.items

    # No franchise appears twice in top recommendations
    franchise_roots = [item.franchise_root for item in rec_items if item.franchise_root]
    assert len(franchise_roots) == len(set(franchise_roots))

    # All items have grounded explanations
    for item in rec_items:
        assert item.primary_reason is not None and len(item.primary_reason) > 0
        assert len(item.explanation_factors) > 0


def test_cold_start_recommendations():
    engine = RecommendationEngine()
    catalog = build_benchmark_catalog()

    cold_profile = TasteProfile(user_id="u-cold")
    response = engine.recommend(profile=cold_profile, catalog=catalog, k=6)

    assert len(response.items) == 6
    assert response.is_personalized is False
    # High popularity/quality titles surface
    titles = [item.title for item in response.items]
    assert any("Frieren" in t or "Steins;Gate" in t for t in titles)


def test_evaluation_framework_metrics():
    engine = RecommendationEngine()
    catalog = build_benchmark_catalog()
    users = build_benchmark_users(catalog)
    evaluator = EvaluationFramework(engine)

    metrics = evaluator.evaluate_benchmark(users, catalog, k=5)

    assert metrics.precision_at_k > 0.4
    assert metrics.ndcg_at_k > 0.5
    assert metrics.intra_list_diversity > 0.4
    assert metrics.catalog_coverage > 0.3
    assert metrics.duplicate_franchise_rate == 0.0
    assert metrics.evaluated_user_count == len(users)


@pytest.mark.asyncio
async def test_gdpr_data_erasure_and_export():
    repo = InMemoryRecommendationRepository()
    now = datetime(2026, 11, 1, tzinfo=timezone.utc)

    # Record data
    event = InteractionEvent(
        id="evt-1",
        user_id="gdpr-user",
        anime_id="jujutsu-kaisen-s1",
        interaction_type=InteractionType.COMPLETE,
        signal_type=InteractionSignal.EXPLICIT_POSITIVE,
        timestamp=now,
    )
    await repo.record_interaction(event)

    profile = TasteProfile(user_id="gdpr-user", completed_anime_ids={"jujutsu-kaisen-s1"})
    await repo.save_profile(profile)

    fb = RecommendationFeedback(
        id="fb-1",
        user_id="gdpr-user",
        anime_id="chainsaw-man",
        feedback_type=FeedbackType.MORE_LIKE_THIS,
        timestamp=now,
    )
    await repo.record_feedback(fb)

    # Export
    export_data = await repo.export_user_data("gdpr-user")
    assert export_data["user_id"] == "gdpr-user"
    assert export_data["interaction_count"] == 1
    assert len(export_data["feedbacks"]) == 1

    # Right to be forgotten (Delete)
    await repo.delete_user_data("gdpr-user")
    assert await repo.get_profile("gdpr-user") is None
    assert len(await repo.get_interactions("gdpr-user")) == 0
    assert len(await repo.get_feedback_history("gdpr-user")) == 0
