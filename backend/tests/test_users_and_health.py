"""
User Profile and Health Endpoint Integration Tests.
"""

import pytest
from httpx import AsyncClient


@pytest.mark.asyncio
async def test_health_check_endpoint(client: AsyncClient):
    resp = await client.get("/health")
    assert resp.status_code == 200
    data = resp.json()
    assert data["status"] == "healthy"
    assert data["database"] == "connected"


@pytest.mark.asyncio
async def test_user_profile_and_patch(client: AsyncClient):
    # Register user
    reg = await client.post(
        "/api/v1/auth/register",
        json={
            "username": "nezuko",
            "email": "nezuko@kamado.org",
            "password": "BloodDemonArtExplodingBlood1!",
        },
    )
    assert reg.status_code == 201
    token = reg.json()["tokens"]["accessToken"]

    # GET /api/v1/users/me
    profile_resp = await client.get(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {token}"},
    )
    assert profile_resp.status_code == 200
    assert profile_resp.json()["username"] == "nezuko"
    assert profile_resp.json()["email"] == "nezuko@kamado.org"
    assert profile_resp.json()["isActive"] is True

    # PATCH /api/v1/users/me
    patch_resp = await client.patch(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {token}"},
        json={
            "avatarUrl": "https://images.yakusoku.app/avatars/nezuko.png",
        },
    )
    assert patch_resp.status_code == 200
    assert patch_resp.json()["avatarUrl"] == "https://images.yakusoku.app/avatars/nezuko.png"
