"""
Unit and Integration Tests for High-Performance CacheService.
Validates:
- Real Redis cache hit / miss semantics
- TTL calculation, jitter, and actual expiration
- Single-flight in-process coalescing (stampede prevention)
- Resilient fallback during Redis outages (zero error propagation)
- Namespacing and explicit collision prevention
- Cross-account isolation (public vs private isolation)
- Observability and telemetry
- In-process single-flight vs distributed cross-worker stampede semantics
"""

import asyncio
import time
import pytest
from app.services.cache_service import CacheService, CacheTelemetry


@pytest.mark.asyncio
async def test_cache_telemetry_initial_and_updates():
    tel = CacheTelemetry()
    assert tel.hits == 0
    assert tel.misses == 0
    data = tel.to_dict()
    assert data["total_reads"] == 0
    assert data["hit_ratio_percent"] == 0.0

    tel.hits = 7
    tel.misses = 3
    data = tel.to_dict()
    assert data["total_reads"] == 10
    assert data["hit_ratio_percent"] == 70.0


@pytest.mark.asyncio
async def test_key_building_and_namespacing():
    service = CacheService(schema_version="v2")
    key = service.build_key("catalog", "popular:page:1")
    assert key == "yakusoku:catalog:v2:popular:page:1"

    # Edge cases: leading/trailing colons
    key_padded = service.build_key(":browse:", ":action:")
    assert key_padded == "yakusoku:browse:v2:action"

    # Collision prevention between namespaces
    key_cat = service.build_key("catalog", "item1")
    key_user = service.build_key("user", "item1")
    key_v1 = CacheService(schema_version="v1").build_key("catalog", "item1")
    assert key_cat != key_user
    assert key_cat != key_v1


def test_ttl_calculation_with_jitter():
    service = CacheService(default_ttl=300)
    # With jitter_ratio=0.1, ttl should be within [270, 330]
    ttls = [service.calculate_ttl(300, jitter_ratio=0.1) for _ in range(50)]
    assert all(270 <= t <= 330 for t in ttls)
    # Ensure there is variation (not all identical)
    assert len(set(ttls)) > 1

    # Zero or negative jitter
    exact_ttl = service.calculate_ttl(300, jitter_ratio=0.0)
    assert exact_ttl == 300


@pytest.mark.asyncio
async def test_resilient_bypass_when_redis_offline():
    """
    When Redis is unreachable, CacheService must transparently execute the producer
    without raising exceptions or dropping data.
    """
    unreachable_service = CacheService(
        redis_url="redis://127.0.0.1:59999/0",
        enabled=True,
    )

    fetch_count = 0

    async def producer():
        nonlocal fetch_count
        fetch_count += 1
        return {"data": "uncached_fresh_payload", "count": fetch_count}

    # First read
    result1 = await unreachable_service.get_or_set("test", "key1", producer)
    assert result1["data"] == "uncached_fresh_payload"
    assert result1["count"] == 1

    # Second read: since Redis is offline, it cleanly invokes producer again without failure
    result2 = await unreachable_service.get_or_set("test", "key1", producer)
    assert result2["count"] == 2

    # Health probe reports unavailable but system remains functional
    health = await unreachable_service.get_health_status()
    assert health["enabled"] is True
    assert "unavailable" in health["status"]

    await unreachable_service.close()


@pytest.mark.asyncio
async def test_single_flight_coalescing():
    """
    Simulates a thundering herd with 20 concurrent coroutines requesting
    the exact same un-cached key. Exactly 1 producer call must be executed.
    """
    service = CacheService(enabled=False)

    producer_calls = 0

    async def slow_producer():
        nonlocal producer_calls
        producer_calls += 1
        await asyncio.sleep(0.05)
        return {"id": "anime-123", "title": "Solo Leveling"}

    tasks = [
        service.get_or_set("catalog", "solo-leveling", slow_producer)
        for _ in range(20)
    ]
    results = await asyncio.gather(*tasks)

    assert len(results) == 20
    assert all(r["id"] == "anime-123" for r in results)
    assert producer_calls == 1, f"Producer was called {producer_calls} times instead of 1"
    assert len(service._in_flight) == 0, "In-flight tracking must be cleaned up"

    await service.close()


@pytest.mark.asyncio
async def test_cross_account_cache_isolation():
    """
    Ensure user-scoped data never collides or leaks across tenants.
    """
    service = CacheService(enabled=False)

    user_a = "00000000-0000-0000-0000-000000000026"
    user_b = "00000000-0000-0000-0000-000000000099"

    key_a = service.build_key(f"user:{user_a}", "continue_watching")
    key_b = service.build_key(f"user:{user_b}", "continue_watching")

    assert key_a != key_b
    assert user_a in key_a and user_a not in key_b
    assert user_b in key_b and user_b not in key_a

    await service.close()


@pytest.mark.asyncio
async def test_live_redis_hit_miss_and_ttl():
    """
    Integration test against running local Redis container:
    - Real SET with TTL
    - Real GET (Hit)
    - Real GET non-existent (Miss)
    - Real TTL expiration
    - Telemetry tracking
    """
    service = CacheService(redis_url="redis://127.0.0.1:6379/0", enabled=True)
    health = await service.get_health_status()
    if health["status"] != "connected":
        pytest.skip("Local Redis container not reachable on 6379")

    # 1. Real miss
    miss_val = await service.get("test", "non_existent_key_999")
    assert miss_val is None
    assert service.telemetry.misses >= 1

    # 2. Real set and hit
    set_success = await service.set("test", "live_key", {"title": "Frieren"}, ttl_seconds=2, jitter=False)
    assert set_success is True

    hit_val = await service.get("test", "live_key")
    assert hit_val == {"title": "Frieren"}
    assert service.telemetry.hits >= 1

    # 3. Real TTL expiration
    await asyncio.sleep(2.1)
    expired_val = await service.get("test", "live_key")
    assert expired_val is None, "Key must expire after TTL"

    # 4. Clean deletion
    await service.set("test", "to_delete", "value")
    del_res = await service.delete("test", "to_delete")
    assert del_res is True
    assert await service.get("test", "to_delete") is None

    await service.close()


@pytest.mark.asyncio
async def test_live_redis_single_flight_coalescing():
    """
    Tests thundering herd coalescing against live Redis.
    20 concurrent coroutines request the same key simultaneously.
    Producer is executed exactly once, and Redis is populated.
    """
    service = CacheService(redis_url="redis://127.0.0.1:6379/0", enabled=True)
    health = await service.get_health_status()
    if health["status"] != "connected":
        pytest.skip("Local Redis container not reachable on 6379")

    # Ensure key is absent
    await service.delete("catalog", "thundering_herd_test")

    producer_calls = 0

    async def expensive_query():
        nonlocal producer_calls
        producer_calls += 1
        await asyncio.sleep(0.05)
        return {"id": "anime-live", "title": "Attack on Titan"}

    tasks = [
        service.get_or_set("catalog", "thundering_herd_test", expensive_query, ttl_seconds=10)
        for _ in range(20)
    ]
    results = await asyncio.gather(*tasks)

    assert len(results) == 20
    assert all(r["id"] == "anime-live" for r in results)
    assert producer_calls == 1, f"Expected 1 producer execution, got {producer_calls}"

    # Subsequent call immediately hits Redis without running producer
    cached_direct = await service.get("catalog", "thundering_herd_test")
    assert cached_direct["id"] == "anime-live"

    await service.delete("catalog", "thundering_herd_test")
    await service.close()


def test_single_flight_vs_distributed_semantics():
    """
    Architecture Documentation & Invariant Test:
    - CacheService implements in-process single-flight coalescing via asyncio.Future.
    - This coalesces concurrent tasks within the same Python process.
    - Across distributed workers (e.g. multi-process Gunicorn/Uvicorn),
      the first worker to complete populates Redis, so other workers hit Redis cache.
    - Distributed cross-worker mutex would require Redis SETNX distributed locking.
    """
    service = CacheService(enabled=True)
    assert hasattr(service, "_in_flight"), "In-process single-flight future map must exist"
    assert hasattr(service, "_locks_guard"), "Lock guard for in-flight map must exist"


@pytest.mark.asyncio
async def test_single_flight_follower_cancellation_isolation():
    """
    Verifies that when one follower task cancels while awaiting an in-flight Future,
    the leader and other followers are unharmed and receive the result.
    """
    service = CacheService(enabled=False)
    leader_started = asyncio.Event()

    async def slow_producer():
        leader_started.set()
        await asyncio.sleep(0.1)
        return {"data": "success"}

    # Launch leader
    leader_task = asyncio.create_task(service.get_or_set("test", "key_cancel", slow_producer))
    await leader_started.wait()

    # Launch two followers
    follower1_task = asyncio.create_task(service.get_or_set("test", "key_cancel", slow_producer))
    follower2_task = asyncio.create_task(service.get_or_set("test", "key_cancel", slow_producer))

    # Give followers a tick to register
    await asyncio.sleep(0.01)

    # Cancel follower1
    follower1_task.cancel()

    # follower1 should raise CancelledError
    with pytest.raises(asyncio.CancelledError):
        await follower1_task

    # Leader and follower2 must complete successfully
    leader_result = await leader_task
    follower2_result = await follower2_task

    assert leader_result == {"data": "success"}
    assert follower2_result == {"data": "success"}
    assert len(service._in_flight) == 0, "In-flight future must be cleaned up"
    await service.close()


@pytest.mark.asyncio
async def test_single_flight_exception_propagation():
    """
    Verifies that if the producer raises an exception, the exception propagates
    to the leader and all waiting followers, and cleans up the in-flight map.
    """
    service = CacheService(enabled=False)

    async def failing_producer():
        await asyncio.sleep(0.05)
        raise ValueError("Database connection lost")

    tasks = [
        asyncio.create_task(service.get_or_set("test", "key_fail", failing_producer))
        for _ in range(5)
    ]

    for t in tasks:
        with pytest.raises(ValueError, match="Database connection lost"):
            await t

    assert len(service._in_flight) == 0, "In-flight map must be empty after exception"
    await service.close()


@pytest.mark.asyncio
async def test_single_flight_independent_keys_concurrency():
    """
    Verifies that different cache keys execute concurrently and do not block each other.
    """
    service = CacheService(enabled=False)

    key1_started = asyncio.Event()
    key2_started = asyncio.Event()

    async def producer_key1():
        key1_started.set()
        await key2_started.wait()  # ensures key2 has also started before key1 finishes
        return {"key": 1}

    async def producer_key2():
        key2_started.set()
        await key1_started.wait()  # ensures key1 has also started before key2 finishes
        return {"key": 2}

    task1 = asyncio.create_task(service.get_or_set("test", "k1", producer_key1))
    task2 = asyncio.create_task(service.get_or_set("test", "k2", producer_key2))

    res1, res2 = await asyncio.gather(task1, task2)

    assert res1 == {"key": 1}
    assert res2 == {"key": 2}
    assert len(service._in_flight) == 0
    await service.close()

