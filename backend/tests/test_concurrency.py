"""
Concurrency, Token Rotation, and Theft / Reuse Mitigation Tests.
Verifies atomic refresh token rotation, grace-window preservation for overlapping requests,
and automatic family revocation upon genuine replay attempt outside the grace period.
"""

import asyncio
from datetime import datetime, timedelta, timezone
import pytest
from httpx import AsyncClient
from sqlalchemy import select, update
from app.core.security import hash_token
from app.models.session import UserSession
from tests.conftest import TestingSessionLocal


@pytest.mark.asyncio
async def test_refresh_token_reuse_detection_and_family_revocation(client: AsyncClient):
    """
    Scenario: Genuine replay attack outside grace window.
    1. User logs in -> receives Refresh Token A.
    2. Legitimate user rotates Refresh Token A -> receives Refresh Token B (A is consumed).
    3. Time passes (> grace window of 10s).
    4. Attacker replays stolen Refresh Token A.
    5. Backend detects reuse: rejects with 401 and revokes the ENTIRE token family (including B).
    6. Legitimate user attempts to use Refresh Token B -> rejected with 401 due to family revocation.
    """
    # 1. Register user
    reg_resp = await client.post(
        "/api/v1/auth/register",
        json={
            "username": "zenitsu",
            "email": "zenitsu@demon-slayer.org",
            "password": "ThunderClapAndFlash6Fold!",
        },
    )
    assert reg_resp.status_code == 201
    token_a = reg_resp.json()["tokens"]["refreshToken"]

    # 2. Legitimate rotation of Token A -> Token B
    rotate_resp = await client.post(
        "/api/v1/auth/refresh",
        json={"refreshToken": token_a},
    )
    assert rotate_resp.status_code == 200
    token_b = rotate_resp.json()["tokens"]["refreshToken"]
    assert token_b != token_a

    # 3. Simulate passage of time past grace window (e.g. 15 seconds ago)
    token_a_hash = hash_token(token_a)
    stale_time = datetime.now(timezone.utc) - timedelta(seconds=15)
    async with TestingSessionLocal() as session:
        await session.execute(
            update(UserSession)
            .where(UserSession.refresh_token_hash == token_a_hash)
            .values(last_used_at=stale_time)
        )
        await session.commit()

    # 4. Attacker attempts to replay consumed Token A outside grace window
    replay_resp = await client.post(
        "/api/v1/auth/refresh",
        json={"refreshToken": token_a},
    )
    assert replay_resp.status_code == 401
    assert "reuse detected" in replay_resp.json()["detail"].lower()

    # 5. Legitimate user attempts to use Token B -> MUST be revoked!
    user_b_resp = await client.post(
        "/api/v1/auth/refresh",
        json={"refreshToken": token_b},
    )
    assert user_b_resp.status_code == 401
    assert "revoked" in user_b_resp.json()["detail"].lower()


@pytest.mark.asyncio
async def test_concurrent_refresh_requests(client: AsyncClient):
    """
    Verifies that simultaneous refresh requests with the same token:
    1. Exactly one request succeeds with 200 and issues new credentials.
    2. The losing concurrent request is rejected with 409 Conflict.
    3. The losing request DOES NOT revoke the newly issued successor token.
    """
    # Register user
    reg_resp = await client.post(
        "/api/v1/auth/register",
        json={
            "username": "inosuke",
            "email": "inosuke@demon-slayer.org",
            "password": "BeastBreathingFangStrike!",
        },
    )
    assert reg_resp.status_code == 201
    token_target = reg_resp.json()["tokens"]["refreshToken"]

    # Launch two simultaneous refresh requests
    req1 = client.post("/api/v1/auth/refresh", json={"refreshToken": token_target})
    req2 = client.post("/api/v1/auth/refresh", json={"refreshToken": token_target})

    resps = await asyncio.gather(req1, req2)
    statuses = [r.status_code for r in resps]

    successes = [r for r in resps if r.status_code == 200]
    conflicts = [r for r in resps if r.status_code == 409]

    # Exactly one winner (200), one loser (409 Conflict)
    assert len(successes) == 1, f"Expected 1 success, got {statuses}"
    assert len(conflicts) == 1, f"Expected 1 conflict, got {statuses}"

    # Verify that the newly issued successor token from the winning request is NOT revoked
    new_token = successes[0].json()["tokens"]["refreshToken"]
    subsequent_resp = await client.post(
        "/api/v1/auth/refresh",
        json={"refreshToken": new_token},
    )
    assert subsequent_resp.status_code == 200
