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
    assert "X-Process-Time" in resp.headers


@pytest.mark.asyncio
async def test_liveness_and_readiness_probes(client: AsyncClient):
    live_resp = await client.get("/health/live")
    assert live_resp.status_code == 200
    assert live_resp.json() == {"status": "alive"}

    ready_resp = await client.get("/health/ready")
    assert ready_resp.status_code == 200
    assert ready_resp.json() == {"status": "ready", "database": "connected"}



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


@pytest.mark.asyncio
@pytest.mark.parametrize("path", ["/health", "/health/ready"])
async def test_database_error_is_private(client, monkeypatch, path):
    from sqlalchemy.ext.asyncio import AsyncSession

    async def fail(*args, **kwargs):
        raise RuntimeError("private connection details")

    monkeypatch.setattr(AsyncSession, "execute", fail)
    response = await client.get(path)
    assert response.status_code == 503
    assert "private connection details" not in response.text


@pytest.mark.asyncio
async def test_validation_does_not_echo_private_input(client):
    response = await client.post("/api/v1/auth/register", json={"password": "private fixture"})
    assert response.status_code == 400
    assert "private fixture" not in response.text
    assert all("input" not in error and "ctx" not in error for error in response.json()["errors"])
