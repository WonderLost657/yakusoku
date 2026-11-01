import pytest
from httpx import AsyncClient

from app.recommendations.persistence import reset_global_recommendation_repository


@pytest.fixture(autouse=True)
def reset_repo():
    reset_global_recommendation_repository()
    yield
    reset_global_recommendation_repository()


async def get_authenticated_headers(client: AsyncClient, username: str = "gojo") -> dict:
    reg = await client.post(
        "/api/v1/auth/register",
        json={
            "username": username,
            "email": f"{username}@jujutsukaisen.jp",
            "password": "LimitlessHollowPurple2026!",
        },
    )
    assert reg.status_code == 201
    token = reg.json()["tokens"]["accessToken"]
    return {"Authorization": f"Bearer {token}"}


@pytest.mark.asyncio
async def test_recommendations_unauthenticated_rejected(client: AsyncClient):
    resp = await client.post("/api/v1/recommendations/", json={"k": 5})
    assert resp.status_code == 401


@pytest.mark.asyncio
async def test_record_interaction_and_get_profile(client: AsyncClient):
    headers = await get_authenticated_headers(client, "megumi")

    # Record complete watch of Jujutsu Kaisen S1
    resp = await client.post(
        "/api/v1/recommendations/interactions",
        headers=headers,
        json={
            "anime_id": "jujutsu-kaisen-s1",
            "interaction_type": "complete",
            "value": 1.0,
            "context": {"source": "player"},
        },
    )
    assert resp.status_code == 201
    data = resp.json()
    assert data["anime_id"] == "jujutsu-kaisen-s1"
    assert data["interaction_type"] == "complete"
    assert data["signal_type"] == "explicit_positive"

    # Fetch profile
    prof_resp = await client.get("/api/v1/recommendations/profile", headers=headers)
    assert prof_resp.status_code == 200
    prof = prof_resp.json()
    assert "jujutsu-kaisen-s1" in prof["completed_anime_ids"]
    assert "dark_fantasy" in prof["genres"]
    assert prof["genres"]["dark_fantasy"]["weight"] > 0


@pytest.mark.asyncio
async def test_query_recommendations_flow(client: AsyncClient):
    headers = await get_authenticated_headers(client, "yuji")

    # Seed an interaction
    await client.post(
        "/api/v1/recommendations/interactions",
        headers=headers,
        json={
            "anime_id": "jujutsu-kaisen-s1",
            "interaction_type": "complete",
            "value": 1.0,
        },
    )

    # Query recommendations
    rec_resp = await client.post(
        "/api/v1/recommendations/",
        headers=headers,
        json={"k": 5, "include_explanations": True},
    )
    assert rec_resp.status_code == 200
    rec_data = rec_resp.json()
    assert rec_data["is_personalized"] is True
    assert len(rec_data["items"]) > 0

    # Ensure Season 2 or MAPPA titles surface with explanations
    titles = [item["title"] for item in rec_data["items"]]
    assert any("Jujutsu Kaisen" in t or "Chainsaw Man" in t for t in titles)

    for item in rec_data["items"]:
        assert item["primary_reason"]
        assert len(item["explanation_factors"]) > 0


@pytest.mark.asyncio
async def test_submit_feedback_and_profile_rebuild(client: AsyncClient):
    headers = await get_authenticated_headers(client, "nobara")

    # Feedback: Not my type on Comedy
    fb_resp = await client.post(
        "/api/v1/recommendations/feedback",
        headers=headers,
        json={
            "anime_id": "bocchi-the-rock",
            "feedback_type": "not_my_type",
        },
    )
    assert fb_resp.status_code == 200
    assert fb_resp.json()["success"] is True

    # Check profile
    prof_resp = await client.get("/api/v1/recommendations/profile", headers=headers)
    prof = prof_resp.json()
    assert "bocchi-the-rock" in prof["dismissed_anime_ids"]
    assert "comedy" in prof["explicit_dislikes"]

    # Rebuild profile
    reb_resp = await client.post("/api/v1/recommendations/profile/rebuild", headers=headers)
    assert reb_resp.status_code == 200
    assert reb_resp.json()["success"] is True


@pytest.mark.asyncio
async def test_user_data_export_and_gdpr_deletion(client: AsyncClient):
    headers = await get_authenticated_headers(client, "nanami")

    # Ingest event
    await client.post(
        "/api/v1/recommendations/interactions",
        headers=headers,
        json={"anime_id": "chainsaw-man", "interaction_type": "favorite"},
    )

    # Export
    exp_resp = await client.get("/api/v1/recommendations/export", headers=headers)
    assert exp_resp.status_code == 200
    exp_data = exp_resp.json()
    assert exp_data["interaction_count"] == 1
    assert len(exp_data["interactions"]) == 1

    # GDPR Delete
    del_resp = await client.delete("/api/v1/recommendations/profile", headers=headers)
    assert del_resp.status_code == 204

    # Profile should now be clean / empty
    prof_resp = await client.get("/api/v1/recommendations/profile", headers=headers)
    assert prof_resp.status_code == 200
    assert prof_resp.json()["total_interactions"] == 0


@pytest.mark.asyncio
async def test_offline_evaluation_benchmark_endpoint(client: AsyncClient):
    resp = await client.get("/api/v1/recommendations/evaluation?k=5")
    assert resp.status_code == 200
    eval_data = resp.json()
    assert eval_data["evaluated_user_count"] >= 3
    assert eval_data["precision_at_k"] > 0.0
    assert eval_data["ndcg_at_k"] > 0.0
    assert eval_data["intra_list_diversity"] > 0.0
    assert eval_data["duplicate_franchise_rate"] == 0.0
