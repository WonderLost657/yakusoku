"""
Persistent Rate Limiting Integration Tests.
Verifies quota exhaustion, HTTP 429 response, and Retry-After header.
"""

import pytest
from httpx import AsyncClient
from app.core.config import settings


@pytest.mark.asyncio
async def test_rate_limiting_exhaustion(client: AsyncClient):
    # Attempt registrations up to limit
    limit = settings.RATE_LIMIT_REGISTER_MAX

    for i in range(limit):
        payload = {
            "username": f"user_limit_{i}",
            "email": f"user_limit_{i}@test.com",
            "password": "Password12345!",
        }
        resp = await client.post("/api/v1/auth/register", json=payload)
        assert resp.status_code == 201

    # Next attempt should be blocked with 429
    blocked_payload = {
        "username": "user_limit_blocked",
        "email": "user_limit_blocked@test.com",
        "password": "Password12345!",
    }
    blocked_resp = await client.post("/api/v1/auth/register", json=blocked_payload)
    assert blocked_resp.status_code == 429
    assert "Retry-After" in blocked_resp.headers
    assert int(blocked_resp.headers["Retry-After"]) > 0
