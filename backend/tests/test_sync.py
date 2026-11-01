from datetime import datetime, timedelta, timezone
import uuid
import pytest
from httpx import AsyncClient

from tests.test_recommendation_persistence import create_test_jwt


@pytest.mark.asyncio
async def test_multi_device_push_and_incremental_pull(client: AsyncClient):
    user_id = uuid.uuid4()
    device_a = uuid.uuid4()
    device_b = uuid.uuid4()
    token = create_test_jwt(user_id)
    headers = {"Authorization": f"Bearer {token}"}

    # 1. Device A pushes library and watch progress
    push_req_1 = {
        "device_id": str(device_a),
        "sync_id": str(uuid.uuid4()),
        "device_name": "Pixel 8",
        "library_updates": [
            {
                "anime_key": "jujutsu-kaisen-s1",
                "status": "watching",
                "is_favorite": True,
                "personal_rating": 9.0,
                "notes": "Peak shonen",
                "client_version": 1,
            },
            {
                "anime_key": "frieren",
                "status": "completed",
                "is_favorite": True,
                "personal_rating": 10.0,
                "client_version": 1,
            },
        ],
        "progress_updates": [
            {
                "anime_key": "jujutsu-kaisen-s1",
                "episode_key": "ep-1",
                "progress_seconds": 1200.0,
                "duration_seconds": 1440.0,
                "completed": True,
                "client_version": 1,
            }
        ],
        "preference_updates": {
            "theme": "dark",
            "preferred_audio": "sub",
            "autoplay": True,
            "client_version": 1,
        },
    }

    res_push = await client.post("/api/v1/sync/push", headers=headers, json=push_req_1)
    assert res_push.status_code == 200
    push_data = res_push.json()
    assert push_data["server_version"] == 1
    assert push_data["accepted_library_count"] == 2
    assert push_data["accepted_progress_count"] == 1
    assert push_data["accepted_preferences"] is True

    # 2. Device B pulls all changes (since_version = 0)
    res_pull = await client.get(
        f"/api/v1/sync/pull?device_id={device_b}&since_version=0",
        headers=headers,
    )
    assert res_pull.status_code == 200
    pull_data = res_pull.json()
    assert pull_data["server_version"] == 1
    assert len(pull_data["library_changes"]) == 2
    assert len(pull_data["progress_changes"]) == 1
    assert pull_data["preference_changes"]["theme"] == "dark"

    # 3. Device B pulls again with cursor at 1: no changes returned
    res_pull_empty = await client.get(
        f"/api/v1/sync/pull?device_id={device_b}&since_version=1",
        headers=headers,
    )
    assert res_pull_empty.status_code == 200
    assert len(res_pull_empty.json()["library_changes"]) == 0
    assert len(res_pull_empty.json()["progress_changes"]) == 0

    # 4. Device A makes an incremental update to 1 anime
    push_req_2 = {
        "device_id": str(device_a),
        "sync_id": str(uuid.uuid4()),
        "library_updates": [
            {
                "anime_key": "jujutsu-kaisen-s1",
                "status": "completed",
                "is_favorite": True,
                "personal_rating": 9.5,
                "client_version": 2,
            }
        ],
    }
    res_push_2 = await client.post("/api/v1/sync/push", headers=headers, json=push_req_2)
    assert res_push_2.status_code == 200
    assert res_push_2.json()["server_version"] == 2

    # 5. Device B pulls with since_version = 1: gets ONLY the updated anime
    res_pull_inc = await client.get(
        f"/api/v1/sync/pull?device_id={device_b}&since_version=1",
        headers=headers,
    )
    assert res_pull_inc.status_code == 200
    inc_data = res_pull_inc.json()
    assert len(inc_data["library_changes"]) == 1
    assert inc_data["library_changes"][0]["anime_key"] == "jujutsu-kaisen-s1"
    assert inc_data["library_changes"][0]["status"] == "completed"
    assert inc_data["library_changes"][0]["personal_rating"] == 9.5


@pytest.mark.asyncio
async def test_sync_idempotency(client: AsyncClient):
    user_id = uuid.uuid4()
    device_id = uuid.uuid4()
    token = create_test_jwt(user_id)
    headers = {"Authorization": f"Bearer {token}"}
    sync_id = str(uuid.uuid4())

    payload = {
        "device_id": str(device_id),
        "sync_id": sync_id,
        "library_updates": [
            {
                "anime_key": "chainsaw-man",
                "status": "watching",
                "is_favorite": True,
                "client_version": 1,
            }
        ],
    }

    # Initial submission
    res1 = await client.post("/api/v1/sync/push", headers=headers, json=payload)
    assert res1.status_code == 200
    ver1 = res1.json()["server_version"]

    # Duplicate submission with identical sync_id (network retry)
    res2 = await client.post("/api/v1/sync/push", headers=headers, json=payload)
    assert res2.status_code == 200
    ver2 = res2.json()["server_version"]

    # Version must not inflate, must return identical response
    assert ver1 == ver2


@pytest.mark.asyncio
async def test_watch_progress_completion_protection_and_conflicts(client: AsyncClient):
    user_id = uuid.uuid4()
    device_a = uuid.uuid4()
    device_b = uuid.uuid4()
    token = create_test_jwt(user_id)
    headers = {"Authorization": f"Bearer {token}"}

    # Device A marks episode completed
    now = datetime.now(timezone.utc)
    await client.post(
        "/api/v1/sync/push",
        headers=headers,
        json={
            "device_id": str(device_a),
            "sync_id": str(uuid.uuid4()),
            "progress_updates": [
                {
                    "anime_key": "demon-slayer",
                    "episode_key": "ep-1",
                    "progress_seconds": 1400.0,
                    "completed": True,
                    "last_watched_at": now.isoformat(),
                    "client_version": 2,
                }
            ],
        },
    )

    # Device B (stale offline device) attempts to push uncompleted progress with older timestamp
    older_time = now - timedelta(hours=2)
    res_b = await client.post(
        "/api/v1/sync/push",
        headers=headers,
        json={
            "device_id": str(device_b),
            "sync_id": str(uuid.uuid4()),
            "progress_updates": [
                {
                    "anime_key": "demon-slayer",
                    "episode_key": "ep-1",
                    "progress_seconds": 300.0,
                    "completed": False,
                    "last_watched_at": older_time.isoformat(),
                    "client_version": 1,
                }
            ],
        },
    )
    assert res_b.status_code == 200
    b_data = res_b.json()
    assert len(b_data["conflicts"]) == 1
    assert "completion preserved" in b_data["conflicts"][0]["reason"].lower()

    # Pull to verify completion state was preserved
    res_pull = await client.get(
        f"/api/v1/sync/pull?device_id={device_b}&since_version=0",
        headers=headers,
    )
    assert res_pull.status_code == 200
    prog = res_pull.json()["progress_changes"][0]
    assert prog["completed"] is True
    assert prog["progress_seconds"] == 1400.0


@pytest.mark.asyncio
async def test_cross_user_isolation(client: AsyncClient):
    user_a = uuid.uuid4()
    user_b = uuid.uuid4()
    dev_a = uuid.uuid4()
    dev_b = uuid.uuid4()

    token_a = create_test_jwt(user_a)
    token_b = create_test_jwt(user_b)

    # User A pushes
    await client.post(
        "/api/v1/sync/push",
        headers={"Authorization": f"Bearer {token_a}"},
        json={
            "device_id": str(dev_a),
            "sync_id": str(uuid.uuid4()),
            "library_updates": [{"anime_key": "naruto", "status": "completed"}],
        },
    )

    # User B pulls -> must receive 0 items
    res_b = await client.get(
        f"/api/v1/sync/pull?device_id={dev_b}&since_version=0",
        headers={"Authorization": f"Bearer {token_b}"},
    )
    assert res_b.status_code == 200
    assert len(res_b.json()["library_changes"]) == 0


@pytest.mark.asyncio
async def test_sync_state_and_auth_rejection(client: AsyncClient):
    # Unauthenticated -> 401
    res_unauth = await client.get(f"/api/v1/sync/state?device_id={uuid.uuid4()}")
    assert res_unauth.status_code == 401

    # Authenticated
    user_id = uuid.uuid4()
    dev_id = uuid.uuid4()
    token = create_test_jwt(user_id)
    headers = {"Authorization": f"Bearer {token}"}

    res_state = await client.get(f"/api/v1/sync/state?device_id={dev_id}", headers=headers)
    assert res_state.status_code == 200
    state_data = res_state.json()
    assert state_data["user_id"] == str(user_id)
    assert state_data["device_id"] == str(dev_id)
    assert state_data["server_version"] == 0
