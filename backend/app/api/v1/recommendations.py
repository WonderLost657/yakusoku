from datetime import datetime, timezone
import time
from typing import Any, List, Optional
import uuid
from fastapi import APIRouter, Depends, HTTPException, Query, Response, status
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user, get_current_user_optional
from app.core.config import settings
from app.core.rate_limit import enforce_rate_limit
from app.db.session import get_db
from app.models.catalog import CanonicalAnime
from app.recommendations.config import default_engine_config
from app.recommendations.engine import RecommendationEngine
from app.recommendations.evaluation import (
    EvaluationFramework,
    EvaluationMetrics,
    build_benchmark_catalog,
    build_benchmark_users,
)
from app.recommendations.features import build_anime_features
from app.recommendations.models import (
    AnimeFeatures,
    InteractionEvent,
    RecommendationFeedback,
    RecommendationResponse,
    TasteProfile,
)
from app.recommendations.persistence import (
    BaseRecommendationRepository,
    get_recommendation_repository,
)
from app.recommendations.profiler import TasteProfiler
from app.schemas.recommendations import (
    FeedbackCreateRequest,
    FeedbackResponse,
    InteractionCreateRequest,
    InteractionResponse,
    ProfileRebuildResponse,
    RecommendationRequest,
    UserDataExportResponse,
)

router = APIRouter(prefix="/recommendations", tags=["Recommendations"])

engine = RecommendationEngine(default_engine_config)
profiler = TasteProfiler(default_engine_config)


async def get_repo(
    db: AsyncSession = Depends(get_db),
) -> BaseRecommendationRepository:
    return get_recommendation_repository(db)


_cached_catalog_features: Optional[List[AnimeFeatures]] = None
_cached_catalog_expiry: float = 0.0


async def get_catalog_features(db: AsyncSession) -> List[AnimeFeatures]:
    global _cached_catalog_features, _cached_catalog_expiry
    now = time.time()
    if _cached_catalog_features is not None and now < _cached_catalog_expiry:
        return _cached_catalog_features

    stmt = select(CanonicalAnime).limit(200)
    res = await db.execute(stmt)
    records = res.scalars().all()
    if not records:
        return build_benchmark_catalog()

    benchmark_map = {a.title.lower(): a for a in build_benchmark_catalog()}
    features_list: List[AnimeFeatures] = []

    for r in records:
        bm = benchmark_map.get(r.title.lower())
        genres = bm.genres if bm else []
        themes = bm.themes if bm else []
        tags = bm.tags if bm else []
        studios = bm.studios if bm else []

        features_list.append(
            build_anime_features(
                id=str(r.id),
                title=r.title,
                genres=genres,
                themes=themes,
                tags=tags,
                studios=studios,
                format="TV",
                release_year=r.year or 2020,
                status=r.status or "completed",
                total_episodes=r.episode_count,
                poster_url=r.poster_url,
                synopsis=r.synopsis,
                franchise=bm.franchise if bm else None,
            )
        )
    _cached_catalog_features = features_list
    _cached_catalog_expiry = now + 60.0  # 60s cache
    return features_list


@router.post(
    "/",
    response_model=RecommendationResponse,
    status_code=status.HTTP_200_OK,
    summary="Generate personalized recommendations for authenticated user",
)
@router.post(
    "/query",
    response_model=RecommendationResponse,
    status_code=status.HTTP_200_OK,
    include_in_schema=False,
)
async def query_recommendations(
    request: RecommendationRequest,
    guest: bool = Query(default=False, description="Allow unauthenticated guest recommendations"),
    user: Optional[Any] = Depends(get_current_user_optional),
    db: AsyncSession = Depends(get_db),
    repo: BaseRecommendationRepository = Depends(get_repo),
) -> RecommendationResponse:
    catalog = await get_catalog_features(db)
    if user is None:
        if request.allow_guest or guest:
            return engine.recommend(
                profile=TasteProfile(user_id="guest"),
                catalog=catalog,
                k=request.k,
            )
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Authentication required for personalized recommendations. Pass allow_guest=true for guest access.",
            headers={"WWW-Authenticate": "Bearer"},
        )

    user_id_str = str(user.id)
    profile = await repo.get_profile(user_id_str)
    if profile is None:
        profile = TasteProfile(user_id=user_id_str)

    return engine.recommend(profile=profile, catalog=catalog, k=request.k)


@router.post(
    "/interactions",
    response_model=InteractionResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Record user interaction event and incrementally adapt taste profile",
)
async def record_interaction(
    request: InteractionCreateRequest,
    user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
    repo: BaseRecommendationRepository = Depends(get_repo),
) -> InteractionResponse:
    user_id_str = str(user.id)
    await enforce_rate_limit(db, action="interactions", identifier=user_id_str, max_requests=120, window_seconds=60)
    signal = profiler.classify_interaction_signal(request.interaction_type, request.value)
    now = datetime.now(timezone.utc)

    event_id = str(request.event_id) if request.event_id else str(uuid.uuid4())
    event = InteractionEvent(
        id=event_id,
        user_id=user_id_str,
        anime_id=request.anime_id,
        interaction_type=request.interaction_type,
        signal_type=signal,
        timestamp=now,
        value=request.value,
        context=request.context,
    )

    await repo.record_interaction(event)

    catalog = await get_catalog_features(db)
    catalog_map = {a.id: a for a in catalog}

    all_events = await repo.get_interactions(user_id_str, limit=500)
    updated_profile = profiler.build_profile_from_events(user_id_str, all_events, catalog_map)
    await repo.save_profile(updated_profile)

    return InteractionResponse(
        id=event.id,
        user_id=user_id_str,
        anime_id=event.anime_id,
        interaction_type=event.interaction_type,
        signal_type=event.signal_type,
        timestamp=event.timestamp,
    )


@router.get(
    "/profile",
    response_model=TasteProfile,
    status_code=status.HTTP_200_OK,
    summary="Fetch the current multidimensional taste profile of authenticated user",
)
async def get_profile(
    user: Any = Depends(get_current_user),
    repo: BaseRecommendationRepository = Depends(get_repo),
) -> TasteProfile:
    user_id_str = str(user.id)
    profile = await repo.get_profile(user_id_str)
    if profile is None:
        return TasteProfile(user_id=user_id_str)
    return profile


@router.post(
    "/feedback",
    response_model=FeedbackResponse,
    status_code=status.HTTP_200_OK,
    summary="Submit direct recommendation feedback",
)
async def submit_feedback(
    request: FeedbackCreateRequest,
    user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
    repo: BaseRecommendationRepository = Depends(get_repo),
) -> FeedbackResponse:
    user_id_str = str(user.id)
    await enforce_rate_limit(db, action="feedback", identifier=user_id_str, max_requests=60, window_seconds=60)
    now = datetime.now(timezone.utc)

    feedback = RecommendationFeedback(
        id=str(uuid.uuid4()),
        user_id=user_id_str,
        anime_id=request.anime_id,
        feedback_type=request.feedback_type,
        timestamp=now,
        context=request.context,
    )
    await repo.record_feedback(feedback)

    profile = await repo.get_profile(user_id_str, include_feedback=False)
    if profile is None:
        profile = TasteProfile(user_id=user_id_str)

    catalog = await get_catalog_features(db)
    catalog_map = {a.id: a for a in catalog}
    anime_feat = catalog_map.get(request.anime_id)

    updated_profile = profiler.apply_feedback(profile, feedback, anime_feat)
    await repo.save_profile(updated_profile)

    return FeedbackResponse(
        success=True,
        message=f"Feedback '{request.feedback_type.value}' recorded.",
        feedback=feedback,
    )


@router.post(
    "/profile/rebuild",
    response_model=ProfileRebuildResponse,
    status_code=status.HTTP_200_OK,
    summary="Recompute taste profile from complete interaction event history",
)
async def rebuild_profile(
    user: Any = Depends(get_current_user),
    db: AsyncSession = Depends(get_db),
    repo: BaseRecommendationRepository = Depends(get_repo),
) -> ProfileRebuildResponse:
    user_id_str = str(user.id)
    events = await repo.get_interactions(user_id_str, limit=2000)
    catalog = await get_catalog_features(db)
    catalog_map = {a.id: a for a in catalog}

    profile = profiler.build_profile_from_events(user_id_str, events, catalog_map)
    await repo.save_profile(profile)

    return ProfileRebuildResponse(
        success=True,
        rebuilt_at=datetime.now(timezone.utc),
        total_events_processed=len(events),
        profile=profile,
    )


@router.delete(
    "/profile",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Reset taste profile and interactions (GDPR right-to-be-forgotten)",
)
async def reset_profile(
    user: Any = Depends(get_current_user),
    repo: BaseRecommendationRepository = Depends(get_repo),
) -> Response:
    await repo.delete_user_data(str(user.id))
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.get(
    "/export",
    response_model=UserDataExportResponse,
    status_code=status.HTTP_200_OK,
    summary="Export all interaction and preference data for authenticated user (GDPR Article 20)",
)
async def export_user_data(
    user: Any = Depends(get_current_user),
    repo: BaseRecommendationRepository = Depends(get_repo),
) -> UserDataExportResponse:
    data = await repo.export_user_data(str(user.id))
    return UserDataExportResponse(**data)


@router.get(
    "/evaluation",
    response_model=EvaluationMetrics,
    status_code=status.HTTP_200_OK,
    summary="Run offline evaluation benchmark suite",
)
async def run_evaluation(
    k: int = Query(default=10, ge=1, le=50),
) -> EvaluationMetrics:
    if settings.ENVIRONMENT not in ("development", "test"):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Evaluation benchmark endpoint is disabled in production.",
        )
    evaluator = EvaluationFramework(engine)
    catalog = build_benchmark_catalog()
    benchmark_users = build_benchmark_users(catalog)
    return evaluator.evaluate_benchmark(benchmark_users, catalog, k=k)
