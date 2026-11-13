from datetime import datetime, timedelta, timezone
import uuid
import pytest
import jwt
from httpx import AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import settings
from app.models.recommendations import InteractionEventRecord, TasteProfileRecord
from app.recommendations.models import (
    FeedbackType,
    InteractionEvent,
    InteractionSignal,
    InteractionType,
    PreferenceDimension,
    RecommendationFeedback,
    TasteProfile,
)
from app.recommendations.persistence import SqlAlchemyRecommendationRepository


def create_test_jwt(user_id: uuid.UUID, expired: bool = False, bad_secret: bool = False) -> str:
    now = datetime.now(timezone.utc)
    exp = now - timedelta(hours=1) if expired else now + timedelta(hours=1)
    payload = {
        "sub": str(user_id),
        "aud": "authenticated",
        "exp": exp,
        "iat": now,
        "email": f"user_{user_id.hex[:6]}@yakusoku.app",
    }
    secret = "wrong_secret_key_12345678901234567890" if bad_secret else settings.JWT_SECRET_KEY
    return jwt.encode(payload, secret, algorithm="HS256")


@pytest.mark.asyncio
async def test_sqlalchemy_repo_lifecycle(client: AsyncClient):
    from conftest import TestingSessionLocal

    async with TestingSessionLocal() as session:
        repo = SqlAlchemyRecommendationRepository(session)
        user_id = str(uuid.uuid4())
        event_id = str(uuid.uuid4())

        # 1. Record interaction
        event = InteractionEvent(
            id=event_id,
            user_id=user_id,
            anime_id="chainsaw-man",
            interaction_type=InteractionType.FAVORITE,
            signal_type=InteractionSignal.EXPLICIT_POSITIVE,
            value=1.0,
            context={"screen": "details"},
        )
        await repo.record_interaction(event)

        # 2. Idempotent re-record with identical event_id
        await repo.record_interaction(event)

        # Verify only 1 record exists
        events = await repo.get_interactions(user_id)
        assert len(events) == 1
        assert events[0].id == event_id
        assert events[0].anime_id == "chainsaw-man"

        # 3. Save and retrieve TasteProfile
        profile = TasteProfile(
            user_id=user_id,
            genres={"action": PreferenceDimension(name="action", weight=0.9, confidence=0.8, explicit_count=1)},
            completed_anime_ids={"chainsaw-man"},
            total_interactions=1,
        )
        await repo.save_profile(profile)

        loaded_profile = await repo.get_profile(user_id)
        assert loaded_profile is not None
        assert loaded_profile.user_id == user_id
        assert "chainsaw-man" in loaded_profile.completed_anime_ids
        assert loaded_profile.genres["action"].weight == 0.9

        # 4. Record and retrieve feedback
        fb = RecommendationFeedback(
            user_id=user_id,
            anime_id="bocchi-the-rock",
            feedback_type=FeedbackType.NOT_MY_TYPE,
            context={"reason": "prefers shonen"},
        )
        await repo.record_feedback(fb)
        feedbacks = await repo.get_feedback_history(user_id)
        assert len(feedbacks) == 1
        assert feedbacks[0].feedback_type == FeedbackType.NOT_MY_TYPE

        # 5. GDPR Export
        export = await repo.export_user_data(user_id)
        assert export["interaction_count"] == 2
        assert len(export["feedbacks"]) == 1

        # 6. GDPR Delete
        await repo.delete_user_data(user_id)
        assert await repo.get_profile(user_id) is None
        assert len(await repo.get_interactions(user_id)) == 0


@pytest.mark.asyncio
async def test_cross_user_isolation(client: AsyncClient):
    user_a = uuid.uuid4()
    user_b = uuid.uuid4()

    token_a = create_test_jwt(user_a)
    token_b = create_test_jwt(user_b)

    headers_a = {"Authorization": f"Bearer {token_a}"}
    headers_b = {"Authorization": f"Bearer {token_b}"}

    # User A records interaction
    res = await client.post(
        "/api/v1/recommendations/interactions",
        headers=headers_a,
        json={"anime_id": "frieren", "interaction_type": "favorite"},
    )
    assert res.status_code == 201

    # User A has profile populated
    res_prof_a = await client.get("/api/v1/recommendations/profile", headers=headers_a)
    assert res_prof_a.status_code == 200
    prof_a = res_prof_a.json()
    assert prof_a["total_interactions"] >= 1

    # User B's profile must be clean and unpolluted
    res_prof_b = await client.get("/api/v1/recommendations/profile", headers=headers_b)
    assert res_prof_b.status_code == 200
    prof_b = res_prof_b.json()
    assert prof_b["total_interactions"] == 0
    assert len(prof_b["genres"]) == 0

    # User B exports data: must contain 0 events
    res_exp_b = await client.get("/api/v1/recommendations/export", headers=headers_b)
    assert res_exp_b.status_code == 200
    assert res_exp_b.json()["interaction_count"] == 0

    # User B deletes profile: does not affect User A
    del_b = await client.delete("/api/v1/recommendations/profile", headers=headers_b)
    assert del_b.status_code == 204

    res_prof_a_after = await client.get("/api/v1/recommendations/profile", headers=headers_a)
    assert res_prof_a_after.status_code == 200
    assert res_prof_a_after.json()["total_interactions"] >= 1


@pytest.mark.asyncio
async def test_idempotent_interaction_submission(client: AsyncClient):
    user_id = uuid.uuid4()
    token = create_test_jwt(user_id)
    headers = {"Authorization": f"Bearer {token}"}
    client_event_id = str(uuid.uuid4())

    payload = {
        "event_id": client_event_id,
        "anime_id": "attack-on-titan",
        "interaction_type": "rate",
        "value": 9.5,
    }

    # First submission
    res1 = await client.post("/api/v1/recommendations/interactions", headers=headers, json=payload)
    assert res1.status_code == 201
    assert res1.json()["id"] == client_event_id

    # Network retry (duplicate submission with identical event_id)
    res2 = await client.post("/api/v1/recommendations/interactions", headers=headers, json=payload)
    assert res2.status_code == 201
    assert res2.json()["id"] == client_event_id

    # Verify event history contains exactly 1 entry
    export = await client.get("/api/v1/recommendations/export", headers=headers)
    assert export.status_code == 200
    assert export.json()["interaction_count"] == 1


@pytest.mark.asyncio
async def test_token_expiration_and_malformed_tokens(client: AsyncClient):
    user_id = uuid.uuid4()

    # Expired token -> 401
    expired_token = create_test_jwt(user_id, expired=True)
    res_exp = await client.post(
        "/api/v1/recommendations/interactions",
        headers={"Authorization": f"Bearer {expired_token}"},
        json={"anime_id": "naruto", "interaction_type": "complete"},
    )
    assert res_exp.status_code == 401

    # Tampered / bad secret token -> 401
    bad_token = create_test_jwt(user_id, bad_secret=True)
    res_bad = await client.get(
        "/api/v1/recommendations/profile",
        headers={"Authorization": f"Bearer {bad_token}"},
    )
    assert res_bad.status_code == 401

    # Completely malformed token string -> 401
    res_malformed = await client.get(
        "/api/v1/recommendations/profile",
        headers={"Authorization": "Bearer not-a-valid-jwt-token"},
    )
    assert res_malformed.status_code == 401

    # Missing token on mutating endpoint -> 401
    res_missing = await client.post(
        "/api/v1/recommendations/interactions",
        json={"anime_id": "naruto", "interaction_type": "complete"},
    )
    assert res_missing.status_code == 401


@pytest.mark.asyncio
async def test_guest_recommendation_fallback(client: AsyncClient):
    # Guest query without token but with allow_guest=True -> 200 unpersonalized
    res_guest = await client.post(
        "/api/v1/recommendations/",
        json={"k": 5, "allow_guest": True},
    )
    assert res_guest.status_code == 200
    data = res_guest.json()
    assert len(data["items"]) > 0
    assert data["is_personalized"] is False

    # Guest query via URL parameter
    res_guest_param = await client.post(
        "/api/v1/recommendations/?guest=true",
        json={"k": 5},
    )
    assert res_guest_param.status_code == 200
    assert res_guest_param.json()["is_personalized"] is False


@pytest.mark.asyncio
async def test_evaluation_environment_guard(client: AsyncClient, monkeypatch):
    # Allowed in development/test
    res = await client.get("/api/v1/recommendations/evaluation?k=3")
    assert res.status_code == 200

    # Blocked in production
    monkeypatch.setattr(settings, "ENVIRONMENT", "production")
    res_prod = await client.get("/api/v1/recommendations/evaluation?k=3")
    assert res_prod.status_code == 403


@pytest.mark.asyncio
async def test_feedback_namespace_survives_legacy_profile_rebuild(db_session: AsyncSession):
    """Legacy writes must not erase newer mobile reactions or double count them."""
    user_id = uuid.uuid4()
    now = datetime.now(timezone.utc)
    record = TasteProfileRecord(
        user_id=user_id, algorithm_version="local-feedback-1", profile_version=3,
        feature_scores={"feedback": {"genres": {"fantasy": 5.0}}, "local_models": {}},
        explicit_preferences={"feedback_dislikes": ["anilist:172192"]},
        last_calculated_at=now, updated_at=now,
    )
    db_session.add(record)
    await db_session.commit()
    repo = SqlAlchemyRecommendationRepository(db_session)
    loaded = await repo.get_profile(str(user_id))
    assert loaded.genres["fantasy"].weight == 1.0
    assert "anilist:172192" in loaded.dismissed_anime_ids
    base = await repo.get_profile(str(user_id), include_feedback=False)
    assert "fantasy" not in base.genres
    assert "anilist:172192" not in base.dismissed_anime_ids
    await repo.save_profile(TasteProfile(user_id=str(user_id), genres={"sports": PreferenceDimension(name="sports", weight=0.5)}))
    assert record.feature_scores["feedback"]["genres"]["fantasy"] == 5.0
    assert record.explicit_preferences["feedback_dislikes"] == ["anilist:172192"]
    restored = await repo.get_profile(str(user_id))
    assert restored.genres["fantasy"].weight == 1.0
    assert restored.genres["sports"].weight == 0.5
