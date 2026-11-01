"""
Unit and Integration Tests for Catalog Continuous Discovery Engine.
Covers:
- Provider interface contracts
- Discovery normalization
- Duplicate prevention and idempotency
- Multi-provider identity matching
- Incremental episode discovery
- Scheduler concurrency and distributed locking
- Bounded retries with exponential backoff
- Database transaction failure resilience
- Provider health transitions
- Authenticated Catalog API routes and response schemas
"""

import asyncio
from datetime import datetime, timezone, timedelta
from typing import List, Optional
import uuid
import pytest
from httpx import AsyncClient
from sqlalchemy import select, update
from sqlalchemy.ext.asyncio import AsyncSession

from app.crawler.change_detector import ChangeDetector
from app.crawler.engine import DiscoveryEngine
from app.crawler.health import ProviderHealthMonitor
from app.crawler.identity import IdentityResolver, normalize_title
from app.crawler.provider import (
    DiscoveredAnime,
    DiscoveredEpisode,
    ProviderHealthStatus,
    ProviderInterface,
)
from app.crawler.registry import ProviderRegistry
from app.crawler.repository import CrawlRepository
from app.models.catalog import (
    CanonicalAnime,
    CanonicalEpisode,
    CrawlExecution,
    ProviderAnimeMapping,
    ProviderEpisodeMapping,
    ProviderHealthRecord,
    SchedulerLock,
)


class MockProvider(ProviderInterface):
    def __init__(
        self,
        provider_id: str = "mock-provider",
        display_name: str = "Mock Provider",
        rate_limit_delay: float = 0.0,
    ):
        self._provider_id = provider_id
        self._display_name = display_name
        self._rate_limit_delay = rate_limit_delay
        self.anime_items: List[DiscoveredAnime] = []
        self.episodes_map: dict[str, List[DiscoveredEpisode]] = {}
        self.health_status = ProviderHealthStatus(is_healthy=True, response_time_ms=12.5, status_code=200)

    @property
    def provider_id(self) -> str:
        return self._provider_id

    @property
    def display_name(self) -> str:
        return self._display_name

    @property
    def rate_limit_delay_seconds(self) -> float:
        return self._rate_limit_delay

    async def discover_anime(self, limit: int = 50) -> List[DiscoveredAnime]:
        return self.anime_items[:limit]

    async def get_anime_metadata(self, provider_anime_id: str) -> Optional[DiscoveredAnime]:
        for a in self.anime_items:
            if a.provider_anime_id == provider_anime_id:
                return a
        return None

    async def get_episodes(self, provider_anime_id: str) -> List[DiscoveredEpisode]:
        return self.episodes_map.get(provider_anime_id, [])

    async def check_health(self) -> ProviderHealthStatus:
        return self.health_status


# --- 1. Provider Interface Contracts & Normalization ---

def test_normalization_rules():
    assert normalize_title("Frieren: Beyond Journey's End") == "frieren beyond journey s end"
    assert normalize_title("  Steins;Gate   0  ") == "steins gate 0"
    assert normalize_title("Attack on Titan: The Final Season - Part 3") == "attack on titan the final season part 3"
    assert normalize_title("") == ""
    assert normalize_title("!!!???") == ""


def test_provider_interface_contract():
    provider = MockProvider()
    assert provider.provider_id == "mock-provider"
    assert provider.display_name == "Mock Provider"
    assert provider.rate_limit_delay_seconds == 0.0


# --- 2. Identity Resolution & Multi-Provider Matching ---

@pytest.mark.asyncio
async def test_identity_resolution_and_multi_provider(db_session: AsyncSession):
    resolver = IdentityResolver()
    repo = CrawlRepository(db_session)

    # Provider A discovers Frieren
    item_a = DiscoveredAnime(
        provider_id="anidb",
        provider_anime_id="17617",
        title="Sousou no Frieren",
        poster_url="https://images.anidb.net/frieren.jpg",
        status="Finished Airing",
        year=2023,
    )
    resolved_1 = await resolver.resolve_anime(db_session, item_a)
    assert resolved_1 is None  # Brand new title

    canonical_1, is_new, _ = await repo.persist_discovered_anime(item_a, resolved_1)
    await db_session.commit()
    assert is_new is True

    # Provider A re-discovers same item -> matches by (provider_id, provider_anime_id)
    resolved_again = await resolver.resolve_anime(db_session, item_a)
    assert resolved_again is not None
    assert resolved_again.id == canonical_1.id

    # Provider B discovers the same title -> matches by normalized title
    item_b = DiscoveredAnime(
        provider_id="mal",
        provider_anime_id="52991",
        title="Sousou no Frieren (2023)",  # Close title
        year=2023,
    )
    # Exact normalized title match test
    item_b_exact = DiscoveredAnime(
        provider_id="mal",
        provider_anime_id="52991",
        title="Sousou no Frieren",
        year=2023,
    )
    resolved_b = await resolver.resolve_anime(db_session, item_b_exact)
    assert resolved_b is not None
    assert resolved_b.id == canonical_1.id

    # Persist provider B mapping to the same canonical anime
    canonical_b, is_new_b, _ = await repo.persist_discovered_anime(item_b_exact, resolved_b)
    await db_session.commit()
    assert is_new_b is False
    assert canonical_b.id == canonical_1.id

    # Verify canonical anime now has 2 provider mappings
    mappings_stmt = select(ProviderAnimeMapping).where(
        ProviderAnimeMapping.canonical_anime_id == canonical_1.id
    )
    mappings = list((await db_session.execute(mappings_stmt)).scalars().all())
    assert len(mappings) == 2
    provider_ids = {m.provider_id for m in mappings}
    assert provider_ids == {"anidb", "mal"}


# --- 3. Duplicate Prevention & Change Detection ---

@pytest.mark.asyncio
async def test_duplicate_prevention_and_idempotency(db_session: AsyncSession):
    repo = CrawlRepository(db_session)
    item = DiscoveredAnime(
        provider_id="anidb",
        provider_anime_id="999",
        title="One Punch Man",
        episode_count=12,
    )

    # Ingest once
    c1, is_new1, is_upd1 = await repo.persist_discovered_anime(item)
    await db_session.commit()
    assert is_new1 is True
    assert is_upd1 is False

    # Ingest identical item again
    c2, is_new2, is_upd2 = await repo.persist_discovered_anime(item, matched_canonical=c1)
    await db_session.commit()
    assert is_new2 is False
    assert is_upd2 is False
    assert c1.id == c2.id

    # Ingest with update
    item_updated = DiscoveredAnime(
        provider_id="anidb",
        provider_anime_id="999",
        title="One Punch Man",
        episode_count=12,
        synopsis="A hero for fun.",
    )
    c3, is_new3, is_upd3 = await repo.persist_discovered_anime(item_updated, matched_canonical=c1)
    await db_session.commit()
    assert is_new3 is False
    assert is_upd3 is True
    assert c3.synopsis == "A hero for fun."


# --- 4. Incremental Episode Discovery ---

@pytest.mark.asyncio
async def test_incremental_episode_discovery(db_session: AsyncSession):
    repo = CrawlRepository(db_session)
    anime = CanonicalAnime(
        id=uuid.uuid4(),
        title="Chainsaw Man",
        title_normalized="chainsaw man",
        created_at=datetime.now(timezone.utc),
        updated_at=datetime.now(timezone.utc),
    )
    db_session.add(anime)
    await db_session.commit()

    # Batch 1: Episodes 1 and 2
    batch_1 = [
        DiscoveredEpisode("anidb", "csm-1", "ep-1", 1.0, "Dog & Chainsaw"),
        DiscoveredEpisode("anidb", "csm-1", "ep-2", 2.0, "Arrival in Tokyo"),
    ]
    new_cnt1, upd_cnt1 = await repo.persist_discovered_episodes(anime.id, batch_1)
    await db_session.commit()
    assert new_cnt1 == 2
    assert upd_cnt1 == 0

    # Batch 2: Episode 2 title changed + Episode 3 added
    batch_2 = [
        DiscoveredEpisode("anidb", "csm-1", "ep-1", 1.0, "Dog & Chainsaw"),
        DiscoveredEpisode("anidb", "csm-1", "ep-2", 2.0, "Arrival in Tokyo (Uncut)"),
        DiscoveredEpisode("anidb", "csm-1", "ep-3", 3.0, "Rescue"),
    ]
    new_cnt2, upd_cnt2 = await repo.persist_discovered_episodes(anime.id, batch_2)
    await db_session.commit()
    assert new_cnt2 == 1  # only ep 3 is new
    assert upd_cnt2 == 1  # ep 2 title updated

    # Total canonical episodes should be 3
    all_eps = await repo.get_episodes_for_anime(anime.id)
    assert len(all_eps) == 3
    assert all_eps[1].title == "Arrival in Tokyo (Uncut)"


# --- 5. Scheduler Concurrency & Distributed Locking ---

@pytest.mark.asyncio
async def test_scheduler_distributed_locking(db_session: AsyncSession):
    repo = CrawlRepository(db_session)
    lock_name = "test_discovery_lock"
    worker_1 = "worker-alpha"
    worker_2 = "worker-beta"

    # Worker 1 acquires lock
    acq1 = await repo.acquire_scheduler_lock(lock_name, worker_1, timeout_seconds=60)
    await db_session.commit()
    assert acq1 is True

    # Worker 2 tries to acquire same active lock -> fails
    acq2 = await repo.acquire_scheduler_lock(lock_name, worker_2, timeout_seconds=60)
    await db_session.commit()
    assert acq2 is False

    # Worker 1 can re-acquire / renew its own lock
    renew = await repo.acquire_scheduler_lock(lock_name, worker_1, timeout_seconds=60)
    await db_session.commit()
    assert renew is True

    # Worker 1 releases lock
    rel = await repo.release_scheduler_lock(lock_name, worker_1)
    await db_session.commit()
    assert rel is True

    # Worker 2 can now acquire lock
    acq2_post = await repo.acquire_scheduler_lock(lock_name, worker_2, timeout_seconds=60)
    await db_session.commit()
    assert acq2_post is True


# --- 6. Retry Behavior with Exponential Backoff ---

@pytest.mark.asyncio
async def test_retry_with_backoff():
    engine = DiscoveryEngine()
    attempts = 0

    async def transient_failing_task():
        nonlocal attempts
        attempts += 1
        if attempts < 3:
            raise ConnectionError("Transient network failure")
        return "success"

    result = await engine._retry_with_backoff(
        transient_failing_task,
        max_retries=3,
        backoff_factor=1.1,
    )
    assert result == "success"
    assert attempts == 3


# --- 7. Database Transaction Failure & Rollback ---

@pytest.mark.asyncio
async def test_database_transaction_failure(db_session: AsyncSession):
    engine = DiscoveryEngine()
    provider = MockProvider()

    # Create a malformed discovered anime that triggers an error during resolution
    class BrokenResolver(IdentityResolver):
        async def resolve_anime(self, session, discovered):
            raise RuntimeError("Database connection died during resolution")

    failing_engine = DiscoveryEngine(identity_resolver=BrokenResolver())
    provider.anime_items = [
        DiscoveredAnime("mock-provider", "fail-1", "Test Anime")
    ]

    exec_record = await failing_engine.run_anime_discovery(db_session, provider)
    assert exec_record.status == "failed"
    assert "Database connection died" in (exec_record.error_message or "")


# --- 8. Provider Health Transitions ---

@pytest.mark.asyncio
async def test_provider_health_monitoring_and_transitions(db_session: AsyncSession):
    provider = MockProvider()
    monitor = ProviderHealthMonitor()

    # Step 1: Record healthy state
    provider.health_status = ProviderHealthStatus(is_healthy=True, response_time_ms=45.2, status_code=200)
    rec1 = await monitor.check_provider(db_session, provider)
    assert rec1.is_healthy is True
    assert rec1.response_time_ms == 45.2

    # Step 2: Transition to degraded / unhealthy state
    provider.health_status = ProviderHealthStatus(
        is_healthy=False,
        response_time_ms=5000.0,
        status_code=503,
        error_message="Upstream 503 Service Unavailable",
    )
    rec2 = await monitor.check_provider(db_session, provider)
    assert rec2.is_healthy is False
    assert rec2.status_code == 503
    assert rec2.error_message == "Upstream 503 Service Unavailable"

    # Step 3: Transition back to healthy
    provider.health_status = ProviderHealthStatus(is_healthy=True, response_time_ms=38.0, status_code=200)
    rec3 = await monitor.check_provider(db_session, provider)
    assert rec3.is_healthy is True
    assert rec3.response_time_ms == 38.0


# --- 9. Catalog API Authentication & Schema Contracts ---

@pytest.mark.asyncio
async def test_catalog_api_routes(client: AsyncClient, db_session: AsyncSession):
    # 1. Unauthenticated requests must return 401
    unauth_resp = await client.get("/api/v1/catalog/anime")
    assert unauth_resp.status_code == 401

    unauth_providers = await client.get("/api/v1/catalog/providers")
    assert unauth_providers.status_code == 401

    # 2. Register user to get JWT token
    reg = await client.post(
        "/api/v1/auth/register",
        json={
            "username": "tanjirou",
            "email": "tanjirou@kamado.org",
            "password": "WaterBreathingEleventhForm1!",
        },
    )
    assert reg.status_code == 201
    token = reg.json()["tokens"]["accessToken"]
    headers = {"Authorization": f"Bearer {token}"}

    # 3. List providers
    prov_resp = await client.get("/api/v1/catalog/providers", headers=headers)
    assert prov_resp.status_code == 200
    providers = prov_resp.json()
    assert isinstance(providers, list)
    assert any(p["id"] == "anidb" for p in providers)

    # 4. Check provider health
    health_resp = await client.get("/api/v1/catalog/providers/anidb/health", headers=headers)
    assert health_resp.status_code == 200
    h_data = health_resp.json()
    assert h_data["providerId"] == "anidb"
    assert "isHealthy" in h_data
    assert "responseTimeMs" in h_data

    # Non-existent provider health returns 404
    non_prov_resp = await client.get("/api/v1/catalog/providers/unknown-prov/health", headers=headers)
    assert non_prov_resp.status_code == 404

    # 5. Populate sample catalog anime and episodes
    repo = CrawlRepository(db_session)
    sample_anime = DiscoveredAnime(
        provider_id="anidb",
        provider_anime_id="1001",
        title="Demon Slayer: Kimetsu no Yaiba",
        poster_url="https://images.yakusoku.app/posters/ds.jpg",
        synopsis="A boy becomes a demon slayer after his family is slaughtered.",
        status="Finished Airing",
        year=2019,
        episode_count=26,
    )
    canonical, _, _ = await repo.persist_discovered_anime(sample_anime)
    await repo.persist_discovered_episodes(
        canonical.id,
        [
            DiscoveredEpisode("anidb", "1001", "ep-1", 1.0, "Cruelty"),
            DiscoveredEpisode("anidb", "1001", "ep-2", 2.0, "Trainer Sakonji Urokodaki"),
        ],
    )
    await db_session.commit()

    # 6. GET /api/v1/catalog/anime
    list_resp = await client.get("/api/v1/catalog/anime", headers=headers)
    assert list_resp.status_code == 200
    catalog = list_resp.json()
    assert catalog["total"] >= 1
    assert len(catalog["items"]) >= 1
    item = catalog["items"][0]
    assert item["title"] == "Demon Slayer: Kimetsu no Yaiba"
    assert "anidb" in item["providers"]

    # 7. GET /api/v1/catalog/anime/{anime_id}
    detail_resp = await client.get(f"/api/v1/catalog/anime/{canonical.id}", headers=headers)
    assert detail_resp.status_code == 200
    detail = detail_resp.json()
    assert detail["id"] == str(canonical.id)
    assert detail["title"] == "Demon Slayer: Kimetsu no Yaiba"
    assert len(detail["providerMappings"]) == 1
    assert detail["providerMappings"][0]["providerId"] == "anidb"

    # Non-existent anime returns 404
    missing_resp = await client.get(f"/api/v1/catalog/anime/{uuid.uuid4()}", headers=headers)
    assert missing_resp.status_code == 404

    # 8. GET /api/v1/catalog/anime/{anime_id}/episodes
    eps_resp = await client.get(f"/api/v1/catalog/anime/{canonical.id}/episodes", headers=headers)
    assert eps_resp.status_code == 200
    eps_data = eps_resp.json()
    assert eps_data["total"] == 2
    assert len(eps_data["items"]) == 2
    assert eps_data["items"][0]["episodeNumber"] == 1.0
    assert eps_data["items"][0]["title"] == "Cruelty"
    assert eps_data["items"][1]["episodeNumber"] == 2.0


# --- 10. Milestone 12 Audited Reliability Tests ---

@pytest.mark.asyncio
async def test_identity_resolution_sequels_remakes_and_safety_guards(db_session: AsyncSession):
    resolver = IdentityResolver()
    repo = CrawlRepository(db_session)

    # Ingest original Fruits Basket (2001)
    fb_2001 = DiscoveredAnime(
        provider_id="provider_a",
        provider_anime_id="fb-1",
        title="Fruits Basket",
        year=2001,
        season="Summer",
        episode_count=26,
    )
    canon_2001, _, _ = await repo.persist_discovered_anime(fb_2001)
    await db_session.commit()

    # Case A: Remake with same title but different year (2019) -> MUST NOT merge
    fb_2019 = DiscoveredAnime(
        provider_id="provider_b",
        provider_anime_id="fb-2",
        title="Fruits Basket",
        year=2019,
        season="Spring",
        episode_count=25,
    )
    res_2019 = await resolver.resolve_anime(db_session, fb_2019)
    assert res_2019 is None  # Safe: rejected automatic merge

    canon_2019, is_new_2019, _ = await repo.persist_discovered_anime(fb_2019, res_2019)
    await db_session.commit()
    assert is_new_2019 is True
    assert canon_2019.id != canon_2001.id

    # Provider mapping preserved for fb-2
    mapping_b = (
        await db_session.execute(
            select(ProviderAnimeMapping).where(ProviderAnimeMapping.provider_anime_id == "fb-2")
        )
    ).scalar_one()
    assert mapping_b.canonical_anime_id == canon_2019.id

    # Case B: Ambiguous match: multiple existing canonical records share normalized title
    fb_3 = DiscoveredAnime(
        provider_id="provider_c",
        provider_anime_id="fb-3",
        title="Fruits Basket",
        year=None,  # No year to disambiguate
    )
    res_ambiguous = await resolver.resolve_anime(db_session, fb_3)
    assert res_ambiguous is None  # Aversion to ambiguous guessing

    # Case C: Media format conflict: Movie vs TV series
    tv_show = DiscoveredAnime(
        provider_id="prov_x",
        provider_anime_id="demon-tv",
        title="Kimetsu no Yaiba",
        year=2019,
        episode_count=26,
        metadata_payload={"type": "TV"},
    )
    canon_tv, _, _ = await repo.persist_discovered_anime(tv_show)
    await db_session.commit()

    movie = DiscoveredAnime(
        provider_id="prov_y",
        provider_anime_id="demon-movie",
        title="Kimetsu no Yaiba",
        year=2020,
        episode_count=1,
        metadata_payload={"type": "Movie"},
    )
    res_movie = await resolver.resolve_anime(db_session, movie)
    assert res_movie is None  # Discards movie from merging into TV series


@pytest.mark.asyncio
async def test_scheduler_expired_worker_takeover_and_lease_fencing(db_session: AsyncSession):
    repo = CrawlRepository(db_session)
    lock_name = "fencing_test_lock"
    worker_1 = "worker-1"
    worker_2 = "worker-2"

    # Worker 1 acquires lock with 1-second timeout
    acq1 = await repo.acquire_scheduler_lock(lock_name, worker_1, timeout_seconds=1)
    await db_session.commit()
    assert acq1 is True
    token_1 = await repo.get_scheduler_fencing_token(lock_name, worker_1)
    assert token_1 == 1

    # Simulate passage of time past expiration
    stmt = (
        update(SchedulerLock)
        .where(SchedulerLock.lock_name == lock_name)
        .values(expires_at=datetime.now(timezone.utc) - timedelta(seconds=10))
    )
    await db_session.execute(stmt)
    await db_session.commit()

    # Worker 2 takes over expired lock
    acq2 = await repo.acquire_scheduler_lock(lock_name, worker_2, timeout_seconds=60)
    await db_session.commit()
    assert acq2 is True
    token_2 = await repo.get_scheduler_fencing_token(lock_name, worker_2)
    assert token_2 == 2  # Fencing token incremented

    # Worker 1 attempts to release lock with its obsolete fencing token -> fails
    rel_stale = await repo.release_scheduler_lock(lock_name, worker_1, fencing_token=token_1)
    await db_session.commit()
    assert rel_stale is False

    # Verify Worker 2's active lock was protected from stale deletion
    current_token = await repo.get_scheduler_fencing_token(lock_name, worker_2)
    assert current_token == 2

    # Worker 2 releases with correct fencing token -> succeeds
    rel_valid = await repo.release_scheduler_lock(lock_name, worker_2, fencing_token=token_2)
    await db_session.commit()
    assert rel_valid is True


@pytest.mark.asyncio
async def test_provider_semantic_health_validation():
    from app.crawler.provider import AniDbProvider
    import httpx

    # 1. HTML response instead of JSON -> unhealthy
    transport_html = httpx.MockTransport(lambda req: httpx.Response(200, text="<html><body>Cloudflare 521</body></html>", headers={"content-type": "text/html"}))
    async with httpx.AsyncClient(transport=transport_html, base_url="https://mock.anidb") as c1:
        p1 = AniDbProvider(client=c1)
        h1 = await p1.check_health()
        assert h1.is_healthy is False
        assert "JSON decoding error" in (h1.error_message or "") or "Semantic validation failure" in (h1.error_message or "")

    # 2. Empty JSON dict -> unhealthy
    transport_empty = httpx.MockTransport(lambda req: httpx.Response(200, json={}))
    async with httpx.AsyncClient(transport=transport_empty, base_url="https://mock.anidb") as c2:
        p2 = AniDbProvider(client=c2)
        h2 = await p2.check_health()
        assert h2.is_healthy is False
        assert "Semantic validation failure" in (h2.error_message or "")

    # 3. Missing feed keys -> unhealthy
    transport_missing = httpx.MockTransport(lambda req: httpx.Response(200, json={"status": "ok", "other": 123}))
    async with httpx.AsyncClient(transport=transport_missing, base_url="https://mock.anidb") as c3:
        p3 = AniDbProvider(client=c3)
        h3 = await p3.check_health()
        assert h3.is_healthy is False
        assert "Semantic validation failure" in (h3.error_message or "")

    # 4. Valid feed keys -> healthy
    transport_valid = httpx.MockTransport(lambda req: httpx.Response(200, json={"featured": None, "sections": []}))
    async with httpx.AsyncClient(transport=transport_valid, base_url="https://mock.anidb") as c4:
        p4 = AniDbProvider(client=c4)
        h4 = await p4.check_health()
        assert h4.is_healthy is True
        assert h4.error_message is None


@pytest.mark.asyncio
async def test_live_anidb_provider_validation():
    """
    Live upstream provider contract validation using bounded requests against
    AniLab/AniDB public catalog API (https://anilab2.amdapi.click).
    """
    from app.crawler.provider import AniDbProvider

    provider = AniDbProvider()
    try:
        # 1. Live semantic health check
        health = await provider.check_health()
        assert health.is_healthy is True
        assert health.status_code == 200
        assert health.response_time_ms > 0

        # 2. Live metadata retrieval for known title (Violet Evergarden, post id 1000006003)
        meta = await provider.get_anime_metadata("1000006003")
        assert meta is not None
        assert meta.provider_id == "anidb"
        assert meta.provider_anime_id == "1000006003"
        assert meta.title == "Violet Evergarden"
        assert meta.year == 2018
        assert meta.season == "Winter"
        assert meta.status == "Finished Airing"
        assert meta.poster_url is not None

        # 3. Live non-existent ID returns None gracefully without throwing
        missing = await provider.get_anime_metadata("999999999999")
        assert missing is None

    finally:
        await provider.close()

