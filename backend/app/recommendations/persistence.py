from abc import ABC, abstractmethod
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
import uuid
from sqlalchemy import delete, desc, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.recommendations import (
    InteractionEventRecord,
    RecommendationHistoryRecord,
    RecommendationItemRecord,
    TasteProfileRecord,
)
from app.recommendations.models import (
    FeedbackType,
    InteractionEvent,
    InteractionSignal,
    InteractionType,
    PreferenceDimension,
    RecommendationFeedback,
    RecommendationItem,
    TasteProfile,
)

INTERACTION_TO_EVENT_TYPE: Dict[InteractionType, str] = {
    InteractionType.FAVORITE: "favorite_added",
    InteractionType.RATE: "rating_submitted",
    InteractionType.WATCH_PROGRESS: "watch_started",
    InteractionType.WATCH_EPISODE: "watch_started",
    InteractionType.COMPLETE: "anime_completed",
    InteractionType.BOOKMARK: "watchlist_added",
    InteractionType.LIBRARY_ADD: "watchlist_added",
    InteractionType.DROP: "anime_dropped",
    InteractionType.DISMISS: "recommendation_dismissed",
    InteractionType.FEEDBACK_MORE_LIKE_THIS: "recommendation_more_like_this",
    InteractionType.FEEDBACK_NOT_INTERESTED: "recommendation_dismissed",
    InteractionType.FEEDBACK_NOT_MY_TYPE: "recommendation_not_my_type",
    InteractionType.FEEDBACK_ALREADY_WATCHED: "recommendation_already_watched",
    InteractionType.SEARCH_SELECT: "search_select",
}

EVENT_TYPE_TO_INTERACTION: Dict[str, InteractionType] = {
    "favorite_added": InteractionType.FAVORITE,
    "favorite_removed": InteractionType.DISMISS,
    "rating_submitted": InteractionType.RATE,
    "watch_started": InteractionType.WATCH_PROGRESS,
    "anime_completed": InteractionType.COMPLETE,
    "watchlist_added": InteractionType.LIBRARY_ADD,
    "anime_dropped": InteractionType.DROP,
    "recommendation_dismissed": InteractionType.DISMISS,
    "recommendation_more_like_this": InteractionType.FEEDBACK_MORE_LIKE_THIS,
    "recommendation_not_my_type": InteractionType.FEEDBACK_NOT_MY_TYPE,
    "recommendation_already_watched": InteractionType.FEEDBACK_ALREADY_WATCHED,
    "search_select": InteractionType.SEARCH_SELECT,
}

FEEDBACK_TO_EVENT_TYPE: Dict[FeedbackType, str] = {
    FeedbackType.MORE_LIKE_THIS: "recommendation_more_like_this",
    FeedbackType.NOT_MY_TYPE: "recommendation_not_my_type",
    FeedbackType.ALREADY_WATCHED: "recommendation_already_watched",
    FeedbackType.NOT_INTERESTED: "recommendation_dismissed",
}

EVENT_TYPE_TO_FEEDBACK: Dict[str, FeedbackType] = {
    "recommendation_more_like_this": FeedbackType.MORE_LIKE_THIS,
    "recommendation_not_my_type": FeedbackType.NOT_MY_TYPE,
    "recommendation_already_watched": FeedbackType.ALREADY_WATCHED,
    "recommendation_dismissed": FeedbackType.NOT_INTERESTED,
}


class BaseRecommendationRepository(ABC):
    @abstractmethod
    async def record_interaction(self, event: InteractionEvent) -> None:
        pass

    @abstractmethod
    async def get_interactions(self, user_id: str, limit: int = 100) -> List[InteractionEvent]:
        pass

    @abstractmethod
    async def save_profile(self, profile: TasteProfile) -> None:
        pass

    @abstractmethod
    async def get_profile(self, user_id: str, include_feedback: bool = True) -> Optional[TasteProfile]:
        pass

    @abstractmethod
    async def record_feedback(self, feedback: RecommendationFeedback) -> None:
        pass

    @abstractmethod
    async def get_feedback_history(self, user_id: str) -> List[RecommendationFeedback]:
        pass

    @abstractmethod
    async def export_user_data(self, user_id: str) -> Dict[str, Any]:
        pass

    @abstractmethod
    async def delete_user_data(self, user_id: str) -> None:
        pass


class SqlAlchemyRecommendationRepository(BaseRecommendationRepository):
    def __init__(self, db: AsyncSession):
        self.db = db

    async def record_interaction(self, event: InteractionEvent) -> None:
        try:
            event_uuid = uuid.UUID(event.id)
        except (ValueError, AttributeError):
            event_uuid = uuid.uuid4()

        try:
            user_uuid = uuid.UUID(event.user_id)
        except (ValueError, AttributeError):
            return

        existing = await self.db.get(InteractionEventRecord, event_uuid)
        if existing is not None:
            return

        db_event_type = INTERACTION_TO_EVENT_TYPE.get(event.interaction_type, "preference_updated")
        event_value = {
            "signal_type": event.signal_type.value,
            "value": event.value,
            "context": event.context,
            "version": event.version,
            "original_type": event.interaction_type.value,
        }

        rec = InteractionEventRecord(
            id=event_uuid,
            user_id=user_uuid,
            anime_key=event.anime_id,
            event_type=db_event_type,
            event_value=event_value,
            occurred_at=event.timestamp,
        )
        self.db.add(rec)
        await self.db.commit()

    async def get_interactions(self, user_id: str, limit: int = 100) -> List[InteractionEvent]:
        try:
            user_uuid = uuid.UUID(user_id)
        except (ValueError, AttributeError):
            return []

        stmt = (
            select(InteractionEventRecord)
            .where(InteractionEventRecord.user_id == user_uuid)
            .order_by(desc(InteractionEventRecord.occurred_at))
            .limit(limit)
        )
        res = await self.db.execute(stmt)
        records = res.scalars().all()

        events: List[InteractionEvent] = []
        for r in records:
            orig_type_str = r.event_value.get("original_type")
            interaction_type = None
            if orig_type_str:
                try:
                    interaction_type = InteractionType(orig_type_str)
                except ValueError:
                    pass
            if not interaction_type:
                interaction_type = EVENT_TYPE_TO_INTERACTION.get(r.event_type, InteractionType.DISMISS)

            sig_str = r.event_value.get("signal_type", "contextual")
            try:
                sig = InteractionSignal(sig_str)
            except ValueError:
                sig = InteractionSignal.CONTEXTUAL

            events.append(
                InteractionEvent(
                    id=str(r.id),
                    user_id=str(r.user_id),
                    anime_id=r.anime_key or "",
                    interaction_type=interaction_type,
                    signal_type=sig,
                    value=r.event_value.get("value"),
                    context=r.event_value.get("context", {}),
                    timestamp=r.occurred_at,
                    version=r.event_value.get("version", 1),
                )
            )
        return events

    async def save_profile(self, profile: TasteProfile) -> None:
        try:
            user_uuid = uuid.UUID(profile.user_id)
        except (ValueError, AttributeError):
            return

        feature_scores = {
            "genres": {k: v.model_dump(mode="json") for k, v in profile.genres.items()},
            "tags": {k: v.model_dump(mode="json") for k, v in profile.tags.items()},
            "themes": {k: v.model_dump(mode="json") for k, v in profile.themes.items()},
            "narrative": {k: v.model_dump(mode="json") for k, v in profile.narrative.items()},
            "formats": {k: v.model_dump(mode="json") for k, v in profile.formats.items()},
            "studios": {k: v.model_dump(mode="json") for k, v in profile.studios.items()},
            "franchise_affinity": profile.franchise_affinity,
            "total_interactions": profile.total_interactions,
        }
        explicit_preferences = {
            "explicit_dislikes": list(profile.explicit_dislikes),
            "completed_anime_ids": list(profile.completed_anime_ids),
            "already_watched_ids": list(profile.already_watched_ids),
            "dismissed_anime_ids": list(profile.dismissed_anime_ids),
        }

        # Serialize against the RPC's row lock and preserve its independently owned fields.
        rec = (await self.db.execute(select(TasteProfileRecord).where(
            TasteProfileRecord.user_id == user_uuid).with_for_update().execution_options(populate_existing=True))).scalar_one_or_none()
        now = datetime.now(timezone.utc)
        if rec is None:
            rec = TasteProfileRecord(
                user_id=user_uuid,
                profile_version=1,
                algorithm_version=profile.version,
                feature_scores=feature_scores,
                explicit_preferences=explicit_preferences,
                last_calculated_at=profile.last_rebuilt_at,
                updated_at=now,
            )
            self.db.add(rec)
        else:
            rec.algorithm_version = profile.version
            rec.feature_scores = {**(rec.feature_scores or {}), **feature_scores}
            rec.explicit_preferences = {**(rec.explicit_preferences or {}), **explicit_preferences}
            rec.last_calculated_at = profile.last_rebuilt_at
            rec.updated_at = now

        await self.db.commit()

    async def get_profile(self, user_id: str, include_feedback: bool = True) -> Optional[TasteProfile]:
        try:
            user_uuid = uuid.UUID(user_id)
        except (ValueError, AttributeError):
            return None

        rec = await self.db.get(TasteProfileRecord, user_uuid)
        if rec is None:
            return None

        fs = rec.feature_scores or {}
        ep = rec.explicit_preferences or {}

        def parse_dims(d: Dict[str, Any]) -> Dict[str, PreferenceDimension]:
            out = {}
            for k, v in d.items():
                if isinstance(v, dict):
                    out[k] = PreferenceDimension(**v)
            return out

        def dimensions(name: str) -> Dict[str, PreferenceDimension]:
            dims = parse_dims(fs.get(name, {}))
            if include_feedback:
                for key, value in fs.get("feedback", {}).get(name, {}).items():
                    if not isinstance(value, (int, float)):
                        continue
                    prior = dims.get(key, PreferenceDimension(name=key))
                    dims[key] = prior.model_copy(update={
                        "weight": max(-1.0, min(1.0, prior.weight + value / 5.0)),
                        "confidence": 1.0, "explicit_count": prior.explicit_count + 1,
                    })
            return dims

        return TasteProfile(
            user_id=str(rec.user_id),
            genres=dimensions("genres"),
            tags=dimensions("tags"),
            themes=dimensions("themes"),
            narrative=parse_dims(fs.get("narrative", {})),
            formats=dimensions("formats"),
            studios=dimensions("studios"),
            explicit_dislikes=set(ep.get("explicit_dislikes", [])),
            completed_anime_ids=set(ep.get("completed_anime_ids", [])),
            already_watched_ids=set(ep.get("already_watched_ids", [])),
            dismissed_anime_ids=set(ep.get("dismissed_anime_ids", [])) | (set(ep.get("feedback_dislikes", [])) if include_feedback else set()),
            franchise_affinity=fs.get("franchise_affinity", {}),
            total_interactions=fs.get("total_interactions", 0),
            last_rebuilt_at=rec.last_calculated_at,
            version=rec.algorithm_version or "1.0.0",
        )

    async def record_feedback(self, feedback: RecommendationFeedback) -> None:
        try:
            user_uuid = uuid.UUID(feedback.user_id)
        except (ValueError, AttributeError):
            return

        db_event_type = FEEDBACK_TO_EVENT_TYPE.get(feedback.feedback_type, "recommendation_dismissed")
        rec = InteractionEventRecord(
            id=uuid.uuid4(),
            user_id=user_uuid,
            anime_key=feedback.anime_id,
            event_type=db_event_type,
            event_value={"context": feedback.context, "feedback_type": feedback.feedback_type.value},
            occurred_at=feedback.timestamp,
        )
        self.db.add(rec)
        await self.db.commit()

    async def get_feedback_history(self, user_id: str) -> List[RecommendationFeedback]:
        try:
            user_uuid = uuid.UUID(user_id)
        except (ValueError, AttributeError):
            return []

        feedback_event_types = list(EVENT_TYPE_TO_FEEDBACK.keys())
        stmt = (
            select(InteractionEventRecord)
            .where(
                InteractionEventRecord.user_id == user_uuid,
                InteractionEventRecord.event_type.in_(feedback_event_types),
            )
            .order_by(desc(InteractionEventRecord.occurred_at))
        )
        res = await self.db.execute(stmt)
        records = res.scalars().all()

        out: List[RecommendationFeedback] = []
        for r in records:
            fb_type = EVENT_TYPE_TO_FEEDBACK.get(r.event_type, FeedbackType.NOT_INTERESTED)
            out.append(
                RecommendationFeedback(
                    user_id=str(r.user_id),
                    anime_id=r.anime_key or "",
                    feedback_type=fb_type,
                    context=r.event_value.get("context", {}),
                    timestamp=r.occurred_at,
                )
            )
        return out

    async def export_user_data(self, user_id: str) -> Dict[str, Any]:
        profile = await self.get_profile(user_id)
        interactions = await self.get_interactions(user_id, limit=2000)
        feedbacks = await self.get_feedback_history(user_id)

        return {
            "user_id": user_id,
            "exported_at": datetime.now(timezone.utc).isoformat(),
            "taste_profile": profile.model_dump(mode="json") if profile else None,
            "interaction_count": len(interactions),
            "interactions": [i.model_dump(mode="json") for i in interactions],
            "feedbacks": [f.model_dump(mode="json") for f in feedbacks],
        }

    async def delete_user_data(self, user_id: str) -> None:
        try:
            user_uuid = uuid.UUID(user_id)
        except (ValueError, AttributeError):
            return

        await self.db.execute(
            delete(TasteProfileRecord).where(TasteProfileRecord.user_id == user_uuid)
        )
        await self.db.execute(
            delete(InteractionEventRecord).where(InteractionEventRecord.user_id == user_uuid)
        )
        await self.db.execute(
            delete(RecommendationHistoryRecord).where(RecommendationHistoryRecord.user_id == user_uuid)
        )
        await self.db.commit()


class InMemoryRecommendationRepository(BaseRecommendationRepository):
    def __init__(self):
        self.interactions: Dict[str, List[InteractionEvent]] = {}
        self.profiles: Dict[str, TasteProfile] = {}
        self.feedbacks: Dict[str, List[RecommendationFeedback]] = {}
        self.history: Dict[str, List[RecommendationItem]] = {}

    async def record_interaction(self, event: InteractionEvent) -> None:
        if event.user_id not in self.interactions:
            self.interactions[event.user_id] = []
        self.interactions[event.user_id].append(event)

    async def get_interactions(self, user_id: str, limit: int = 100) -> List[InteractionEvent]:
        events = self.interactions.get(user_id, [])
        return sorted(events, key=lambda e: e.timestamp, reverse=True)[:limit]

    async def save_profile(self, profile: TasteProfile) -> None:
        self.profiles[profile.user_id] = profile

    async def get_profile(self, user_id: str, include_feedback: bool = True) -> Optional[TasteProfile]:
        return self.profiles.get(user_id)

    async def record_feedback(self, feedback: RecommendationFeedback) -> None:
        if feedback.user_id not in self.feedbacks:
            self.feedbacks[feedback.user_id] = []
        self.feedbacks[feedback.user_id].append(feedback)

    async def get_feedback_history(self, user_id: str) -> List[RecommendationFeedback]:
        return self.feedbacks.get(user_id, [])

    async def export_user_data(self, user_id: str) -> Dict[str, Any]:
        profile = self.profiles.get(user_id)
        interactions = self.interactions.get(user_id, [])
        feedbacks = self.feedbacks.get(user_id, [])

        return {
            "user_id": user_id,
            "exported_at": datetime.now(timezone.utc).isoformat(),
            "taste_profile": profile.model_dump(mode="json") if profile else None,
            "interaction_count": len(interactions),
            "interactions": [i.model_dump(mode="json") for i in interactions],
            "feedbacks": [f.model_dump(mode="json") for f in feedbacks],
        }

    async def delete_user_data(self, user_id: str) -> None:
        self.profiles.pop(user_id, None)
        self.interactions.pop(user_id, None)
        self.feedbacks.pop(user_id, None)
        self.history.pop(user_id, None)


_global_recommendation_repo: Optional[BaseRecommendationRepository] = None


def get_recommendation_repository(
    db: Optional[AsyncSession] = None,
) -> BaseRecommendationRepository:
    global _global_recommendation_repo
    if _global_recommendation_repo is not None:
        return _global_recommendation_repo
    if db is not None:
        return SqlAlchemyRecommendationRepository(db)
    return InMemoryRecommendationRepository()


def set_global_recommendation_repository(repo: Optional[BaseRecommendationRepository]) -> None:
    global _global_recommendation_repo
    _global_recommendation_repo = repo


def reset_global_recommendation_repository() -> None:
    global _global_recommendation_repo
    _global_recommendation_repo = None
