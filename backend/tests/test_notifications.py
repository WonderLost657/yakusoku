from datetime import datetime, timezone
import uuid
import pytest
from httpx import ASGITransport, AsyncClient

from tests.test_recommendation_persistence import create_test_jwt
from app.main import app
from app.models.notifications import NotificationDevice, NotificationPreference, NotificationRecord
from app.notifications.fcm import FCMPushDeliveryProvider, NoOpPushDeliveryProvider, PushMessage
from app.notifications.service import NotificationService, is_in_quiet_hours


def test_quiet_hours_calculation():
    # 22:00 to 08:00 UTC
    dt_night = datetime(2026, 11, 3, 23, 30, tzinfo=timezone.utc)
    assert is_in_quiet_hours(dt_night, "22:00", "08:00", "UTC") is True

    dt_early_morning = datetime(2026, 11, 3, 5, 0, tzinfo=timezone.utc)
    assert is_in_quiet_hours(dt_early_morning, "22:00", "08:00", "UTC") is True

    dt_day = datetime(2026, 11, 3, 14, 0, tzinfo=timezone.utc)
    assert is_in_quiet_hours(dt_day, "22:00", "08:00", "UTC") is False


@pytest.mark.asyncio
async def test_noop_and_fcm_providers():
    noop = NoOpPushDeliveryProvider()
    res = await noop.send_batch([
        PushMessage(token="test-token-1", title="Hello", body="World", data={"destination": "home"})
    ])
    assert len(res) == 1
    assert res[0].success is True

    # FCM without creds gracefully reports not configured instead of crashing
    fcm = FCMPushDeliveryProvider(service_account_path="/nonexistent/creds.json")
    res_fcm = await fcm.send_batch([
        PushMessage(token="test-token-2", title="Hello", body="World", data={})
    ])
    assert len(res_fcm) == 1
    assert res_fcm[0].success is False
    assert "FCM not configured" in (res_fcm[0].error or "")


@pytest.mark.asyncio
async def test_notification_service_and_api(db_session):
    user_id = uuid.uuid4()
    service = NotificationService(db_session)

    # 1. Device registration
    dev = await service.register_device(user_id, "device-fcm-token-123", "android")
    assert dev.device_token == "device-fcm-token-123"
    assert dev.user_id == user_id

    # 2. Duplicate device token update
    dev2 = await service.register_device(user_id, "device-fcm-token-123", "android")
    assert dev2.id == dev.id

    # 3. Preferences default & update
    pref = await service.get_or_create_preferences(user_id)
    assert pref.episode_notifications is True
    assert pref.max_notifications_per_day == 5

    updated_pref = await service.update_preferences(user_id, max_notifications_per_day=3)
    assert updated_pref.max_notifications_per_day == 3

    # 4. Enqueue & Deduplication
    notif1 = await service.enqueue_notification(
        user_id=user_id,
        notification_type="new_episode",
        title="New Episode",
        body="Episode 1 is here",
        deduplication_key="ep:anime1:1",
        anime_key="anime1",
        episode_key="1",
        bypass_eligibility=True,
    )
    assert notif1 is not None

    notif_dup = await service.enqueue_notification(
        user_id=user_id,
        notification_type="new_episode",
        title="New Episode",
        body="Episode 1 is here",
        deduplication_key="ep:anime1:1",
        bypass_eligibility=True,
    )
    assert notif_dup.id == notif1.id

    # 5. History and Read Status
    history = await service.get_history(user_id)
    assert len(history) == 1
    assert history[0].is_read is False

    read_count = await service.mark_as_read(user_id, [notif1.id])
    assert read_count == 1

    unread = await service.get_history(user_id, unread_only=True)
    assert len(unread) == 0

    # 6. Unregister
    unreg = await service.unregister_device(user_id, "device-fcm-token-123")
    assert unreg is True


@pytest.mark.asyncio
async def test_notification_endpoints(client: AsyncClient):
    user_id = uuid.uuid4()
    token = create_test_jwt(user_id)
    headers = {"Authorization": f"Bearer {token}"}

    # Register device
    reg_resp = await client.post(
        "/api/v1/notifications/devices",
        headers=headers,
        json={"device_token": "client-token-abc-456", "platform": "android"},
    )
    assert reg_resp.status_code == 200

    # Get preferences
    pref_resp = await client.get("/api/v1/notifications/preferences", headers=headers)
    assert pref_resp.status_code == 200
    assert pref_resp.json()["episode_notifications"] is True

    # Patch preferences
    patch_resp = await client.patch(
        "/api/v1/notifications/preferences",
        headers=headers,
        json={"episode_notifications": False, "max_notifications_per_day": 8},
    )
    assert patch_resp.status_code == 200
    assert patch_resp.json()["episode_notifications"] is False
    assert patch_resp.json()["max_notifications_per_day"] == 8

    # Get history
    hist_resp = await client.get("/api/v1/notifications/history", headers=headers)
    assert hist_resp.status_code == 200
    assert "items" in hist_resp.json()

    # Unregister device
    unreg_resp = await client.request(
        "DELETE",
        "/api/v1/notifications/devices",
        headers=headers,
        json={"device_token": "client-token-abc-456"},
    )
    assert unreg_resp.status_code == 200
