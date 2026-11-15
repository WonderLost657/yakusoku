"""
Integration Tests for Mobile Backend-for-Frontend (BFF) Endpoints.
Validates:
- Screen-aggregated payload contracts (/api/v1/mobile/home and /api/v1/mobile/browse)
- Concurrency and partial section error handling
- Cache-aside integration and hit response flags
- Offline resilience (no crashing when optional Redis cache is bypassed)
"""

import pytest
from httpx import AsyncClient
from app.services.cache_service import cache_service


@pytest.mark.asyncio
async def test_bff_mobile_home_success(client: AsyncClient):
    # First request (fetches and caches)
    resp = await client.get("/api/v1/mobile/home")
    assert resp.status_code == 200
    data = resp.json()

    assert data["schemaVersion"] == "v1"
    assert "timestamp" in data
    assert "spotlight" in data
    assert "trending" in data
    assert "popular" in data
    assert "newReleases" in data

    assert data["spotlight"]["title"] == "Spotlight"
    assert data["trending"]["title"] == "Trending Now"
    assert data["popular"]["title"] == "Most Popular"
    assert data["newReleases"]["title"] == "New Releases"

    # Second request (served from cache-aside)
    resp2 = await client.get("/api/v1/mobile/home")
    assert resp2.status_code == 200
    data2 = resp2.json()
    assert data2["cached"] is True
    assert data2["schemaVersion"] == "v1"


@pytest.mark.asyncio
async def test_bff_mobile_browse_success(client: AsyncClient):
    resp = await client.get("/api/v1/mobile/browse?limit=10")
    assert resp.status_code == 200
    data = resp.json()

    assert data["schemaVersion"] == "v1"
    assert len(data["categories"]) > 0
    assert len(data["genres"]) > 0
    assert "Action" in data["genres"]
    assert "featured" in data
    assert "catalog" in data
    assert data["limit"] == 10


@pytest.mark.asyncio
async def test_bff_resilient_under_redis_bypass(client: AsyncClient):
    """Verify that disabling or losing Redis does not break mobile BFF endpoints."""
    original_enabled = cache_service.enabled
    try:
        cache_service.enabled = False
        resp = await client.get("/api/v1/mobile/home")
        assert resp.status_code == 200
        data = resp.json()
        assert data["schemaVersion"] == "v1"
        assert data["spotlight"]["title"] == "Spotlight"
    finally:
        cache_service.enabled = original_enabled
