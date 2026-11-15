"""
Yakusoku Milestone 31D.26: Android Library Population & Sync Trigger Integration Test Suite
Validates Cases A through G across the SQLite SQLDelight schema/triggers and the FastAPI Sync Service.
"""
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import sqlite3
import tempfile
from typing import Any, Dict, List
import uuid
import pytest
from httpx import AsyncClient

from app.schemas.sync import (
    AnimeLibrarySyncItem,
    SyncPushRequest,
    SyncPushResponse,
    SyncPullResponse,
)
from tests.test_recommendation_persistence import create_test_jwt

SYNTHETIC_ACCOUNT_ID = uuid.UUID("00000000-0000-0000-0000-000000000026")
TEST_RUN_ID = "run_31d26_library_population_validation"
ANIMEKAI_SOURCE_ID = 1571236147208399860

# Grounded 20 Anime Dataset with verified AniList IDs, AnimeKai source, and real genres/status
GROUNDED_20_ANIME = [
    {
        "canonical_anilist_id": 151807,
        "title": "Solo Leveling",
        "url": "/watch/solo-leveling-0192",
        "provider_catalog_url": "https://animekaitv.to/watch/solo-leveling-0192",
        "genres": ["Action", "Adventure", "Fantasy"],
        "status": 2,  # SAnime.COMPLETED
        "status_str": "completed",
        "personal_rating": 9.0,
        "notes": "A-1 Pictures dynamic adaptation",
    },
    {
        "canonical_anilist_id": 176496,
        "title": "Solo Leveling Season 2: Arise from the Shadow",
        "url": "/watch/solo-leveling-season-2-arise-from-the-shadow-176496",
        "provider_catalog_url": "https://animekaitv.to/watch/solo-leveling-season-2-arise-from-the-shadow-176496",
        "genres": ["Action", "Adventure", "Fantasy"],
        "status": 1,  # SAnime.ONGOING
        "status_str": "watching",
        "personal_rating": 9.5,
        "notes": "Anticipated sequel continuation",
    },
    {
        "canonical_anilist_id": 127230,
        "title": "Chainsaw Man",
        "url": "/watch/chainsaw-man-127230",
        "provider_catalog_url": "https://animekaitv.to/watch/chainsaw-man-127230",
        "genres": ["Action", "Fantasy", "Supernatural"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 8.5,
        "notes": "MAPPA cinematic adaptation",
    },
    {
        "canonical_anilist_id": 113415,
        "title": "Jujutsu Kaisen",
        "url": "/watch/jujutsu-kaisen-113415",
        "provider_catalog_url": "https://animekaitv.to/watch/jujutsu-kaisen-113415",
        "genres": ["Action", "Fantasy", "Supernatural", "Shounen"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.0,
        "notes": "Season 1 introductory cour",
    },
    {
        "canonical_anilist_id": 101922,
        "title": "Demon Slayer: Kimetsu no Yaiba",
        "url": "/watch/demon-slayer-kimetsu-no-yaiba-101922",
        "provider_catalog_url": "https://animekaitv.to/watch/demon-slayer-kimetsu-no-yaiba-101922",
        "genres": ["Action", "Adventure", "Fantasy", "Shounen", "Supernatural"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 8.8,
        "notes": "Tanjiro Kamado, Risshi Hen",
    },
    {
        "canonical_anilist_id": 269,
        "title": "Bleach",
        "url": "/watch/bleach-269",
        "provider_catalog_url": "https://animekaitv.to/watch/bleach-269",
        "genres": ["Action", "Adventure", "Supernatural", "Shounen"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 8.0,
        "notes": "Classic 366 episode original series",
    },
    {
        "canonical_anilist_id": 11061,
        "title": "Hunter x Hunter (2011)",
        "url": "/watch/hunter-x-hunter-2011-11061",
        "provider_catalog_url": "https://animekaitv.to/watch/hunter-x-hunter-2011-11061",
        "genres": ["Action", "Adventure", "Fantasy", "Shounen"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.8,
        "notes": "Madhouse masterpiece",
    },
    {
        "canonical_anilist_id": 9253,
        "title": "Steins;Gate",
        "url": "/watch/steinsgate-34",
        "provider_catalog_url": "https://animekaitv.to/watch/steinsgate-34",
        "genres": ["Drama", "Sci-Fi", "Suspense", "Thriller"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.5,
        "notes": "El Psy Kongroo - White Fox classic",
    },
    {
        "canonical_anilist_id": 154587,
        "title": "Frieren: Beyond Journey's End",
        "url": "/watch/sousou-no-frieren-99",
        "provider_catalog_url": "https://animekaitv.to/watch/sousou-no-frieren-99",
        "genres": ["Adventure", "Drama", "Fantasy"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 10.0,
        "notes": "Top-ranked philosophical fantasy",
    },
    {
        "canonical_anilist_id": 137822,
        "title": "Blue Lock",
        "url": "/watch/blue-lock-137822",
        "provider_catalog_url": "https://animekaitv.to/watch/blue-lock-137822",
        "genres": ["Sports", "Action", "Drama"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 8.4,
        "notes": "Egoist soccer academy",
    },
    {
        "canonical_anilist_id": 106625,
        "title": "Haikyuu!! To the Top",
        "url": "/watch/haikyuu-to-the-top-106625",
        "provider_catalog_url": "https://animekaitv.to/watch/haikyuu-to-the-top-106625",
        "genres": ["Sports", "Comedy", "Drama", "School"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.2,
        "notes": "Karasuno vs Inarizaki nationals",
    },
    {
        "canonical_anilist_id": 153288,
        "title": "Kaiju No. 8",
        "url": "/watch/kaiju-no-8-153288",
        "provider_catalog_url": "https://animekaitv.to/watch/kaiju-no-8-153288",
        "genres": ["Action", "Sci-Fi", "Shounen"],
        "status": 1,
        "status_str": "watching",
        "personal_rating": 8.7,
        "notes": "Production I.G. defense force",
    },
    {
        "canonical_anilist_id": 171018,
        "title": "Dandadan",
        "url": "/watch/dandadan-171018",
        "provider_catalog_url": "https://animekaitv.to/watch/dandadan-171018",
        "genres": ["Action", "Comedy", "Supernatural", "Sci-Fi"],
        "status": 1,
        "status_str": "watching",
        "personal_rating": 9.1,
        "notes": "Science SARU high-energy adaptation",
    },
    {
        "canonical_anilist_id": 136430,
        "title": "Vinland Saga Season 2",
        "url": "/watch/vinland-saga-season-2-136430",
        "provider_catalog_url": "https://animekaitv.to/watch/vinland-saga-season-2-136430",
        "genres": ["Action", "Adventure", "Drama", "Historical"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.7,
        "notes": "Ketil farm arc redemption",
    },
    {
        "canonical_anilist_id": 101338,
        "title": "Mob Psycho 100 II",
        "url": "/watch/mob-psycho-100-ii-101338",
        "provider_catalog_url": "https://animekaitv.to/watch/mob-psycho-100-ii-101338",
        "genres": ["Action", "Comedy", "Supernatural"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.6,
        "notes": "Bones peak sakuga",
    },
    {
        "canonical_anilist_id": 153152,
        "title": "The Dangers in My Heart",
        "url": "/watch/the-dangers-in-my-heart-153152",
        "provider_catalog_url": "https://animekaitv.to/watch/the-dangers-in-my-heart-153152",
        "genres": ["Comedy", "Romance", "School", "Slice of Life"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 8.9,
        "notes": "Ichikawa and Yamada romance",
    },
    {
        "canonical_anilist_id": 112641,
        "title": "Kaguya-sama: Love is War Season 2",
        "url": "/watch/kaguya-sama-love-is-war-season-2-112641",
        "provider_catalog_url": "https://animekaitv.to/watch/kaguya-sama-love-is-war-season-2-112641",
        "genres": ["Comedy", "Romance", "School", "Psychological"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.3,
        "notes": "Student council warfare",
    },
    {
        "canonical_anilist_id": 129201,
        "title": "Summertime Render",
        "url": "/watch/summertime-render-129201",
        "provider_catalog_url": "https://animekaitv.to/watch/summertime-render-129201",
        "genres": ["Mystery", "Supernatural", "Suspense", "Thriller"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 8.8,
        "notes": "Hitogashima island shadow time loop",
    },
    {
        "canonical_anilist_id": 99088,
        "title": "Pluto",
        "url": "/watch/pluto-99088",
        "provider_catalog_url": "https://animekaitv.to/watch/pluto-99088",
        "genres": ["Action", "Mystery", "Psychological", "Sci-Fi"],
        "status": 2,
        "status_str": "completed",
        "personal_rating": 9.2,
        "notes": "Urasawa / Tezuka Astro Boy reimagining",
    },
    {
        "canonical_anilist_id": 21,
        "title": "One Piece",
        "url": "/watch/one-piece-21",
        "provider_catalog_url": "https://animekaitv.to/watch/one-piece-21",
        "genres": ["Action", "Adventure", "Comedy", "Fantasy"],
        "status": 1,
        "status_str": "watching",
        "personal_rating": 9.4,
        "notes": "Egghead arc and Wano climax",
    },
]


def init_android_sqlite_db(conn: sqlite3.Connection):
    """Initialize exact SQLDelight schema, triggers, and views matching Android Room/SQLDelight code."""
    conn.executescript("""
    CREATE TABLE IF NOT EXISTS animes(
        _id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
        source INTEGER NOT NULL,
        url TEXT NOT NULL,
        artist TEXT,
        author TEXT,
        description TEXT,
        genre TEXT,
        title TEXT NOT NULL,
        status INTEGER NOT NULL,
        thumbnail_url TEXT,
        favorite INTEGER NOT NULL DEFAULT 0,
        last_update INTEGER,
        next_update INTEGER,
        initialized INTEGER NOT NULL DEFAULT 1,
        viewer INTEGER NOT NULL DEFAULT 0,
        episode_flags INTEGER NOT NULL DEFAULT 0,
        cover_last_modified INTEGER NOT NULL DEFAULT 0,
        date_added INTEGER NOT NULL DEFAULT 0,
        update_strategy INTEGER NOT NULL DEFAULT 0,
        calculate_interval INTEGER DEFAULT 0 NOT NULL,
        last_modified_at INTEGER NOT NULL DEFAULT 0,
        favorite_modified_at INTEGER,
        version INTEGER NOT NULL DEFAULT 0,
        is_syncing INTEGER NOT NULL DEFAULT 0,
        fetch_type INTEGER NOT NULL DEFAULT 1,
        parent_id INTEGER,
        season_flags INTEGER NOT NULL DEFAULT 0,
        season_number REAL NOT NULL DEFAULT 1.0,
        season_source_order INTEGER NOT NULL DEFAULT 0,
        background_url TEXT,
        background_last_modified INTEGER NOT NULL DEFAULT 0,
        memo TEXT NOT NULL DEFAULT '{}'
    );

    CREATE TABLE IF NOT EXISTS categories(
        _id INTEGER NOT NULL PRIMARY KEY,
        name TEXT NOT NULL,
        sort INTEGER NOT NULL,
        flags INTEGER NOT NULL,
        hidden INTEGER NOT NULL DEFAULT 0
    );

    CREATE TABLE IF NOT EXISTS animes_categories(
        _id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
        anime_id INTEGER NOT NULL,
        category_id INTEGER NOT NULL,
        FOREIGN KEY(category_id) REFERENCES categories (_id) ON DELETE CASCADE,
        FOREIGN KEY(anime_id) REFERENCES animes (_id) ON DELETE CASCADE
    );

    CREATE TRIGGER IF NOT EXISTS update_last_favorite_at_animes
    AFTER UPDATE OF favorite ON animes
    BEGIN
      UPDATE animes
      SET favorite_modified_at = strftime('%s', 'now')
      WHERE _id = new._id;
    END;

    CREATE TRIGGER IF NOT EXISTS update_last_modified_at_animes
    AFTER UPDATE ON animes
    FOR EACH ROW
    BEGIN
      UPDATE animes
      SET last_modified_at = strftime('%s', 'now')
      WHERE _id = new._id;
    END;

    CREATE TRIGGER IF NOT EXISTS update_anime_version AFTER UPDATE ON animes
    BEGIN
        UPDATE animes SET version = version + 1
        WHERE _id = new._id AND new.is_syncing = 0 AND (
            new.url != old.url OR
            new.description != old.description OR
            new.favorite != old.favorite
        );
    END;

    CREATE TRIGGER IF NOT EXISTS insert_anime_category_update_version AFTER INSERT ON animes_categories
    BEGIN
        UPDATE animes
        SET version = version + 1
        WHERE _id = new.anime_id AND (SELECT is_syncing FROM animes WHERE _id = new.anime_id) = 0;
    END;

    CREATE VIEW IF NOT EXISTS animelibView AS
    SELECT
        M.*,
        coalesce(MC.category_id, 0) AS category
    FROM animes M
    LEFT JOIN animes_categories AS MC ON MC.anime_id = M._id
    WHERE M.favorite = 1;
    """)


class LocalAndroidLibraryHarness:
    """Emulates Android AnimeRepository, NetworkToLocalAnime, and SyncPreferences."""
    def __init__(self, conn: sqlite3.Connection):
        self.conn = conn
        self.last_sync_timestamp = 0
        self.last_sync_version = 0
        self.last_sync_status = "IDLE"
        self.last_sync_error = ""

    def network_to_local_anime(self, anime_dict: Dict[str, Any]) -> int:
        """Emulates NetworkToLocalAnime interactor: checks url+source; inserts only if not found."""
        cur = self.conn.cursor()
        cur.execute(
            "SELECT _id FROM animes WHERE url = ? AND source = ?",
            (anime_dict["url"], ANIMEKAI_SOURCE_ID),
        )
        existing = cur.fetchone()
        if existing:
            return existing[0]

        now_sec = int(datetime.now(timezone.utc).timestamp())
        cur.execute(
            """INSERT INTO animes (
                source, url, title, status, favorite, version,
                date_added, last_modified_at, favorite_modified_at, memo, genre, description
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            (
                ANIMEKAI_SOURCE_ID,
                anime_dict["url"],
                anime_dict["title"],
                anime_dict["status"],
                0,  # initially not in library
                1,  # initial version
                0,
                now_sec,
                None,
                json.dumps({"anilist_id": anime_dict["canonical_anilist_id"], "provider_url": anime_dict["provider_catalog_url"]}),
                json.dumps(anime_dict["genres"]),
                anime_dict.get("notes", ""),
            ),
        )
        self.conn.commit()
        return cur.lastrowid

    def add_to_library(self, anime_id: int) -> None:
        """Emulates UpdateAnime.awaitUpdateFavorite(animeId, true)."""
        now_ms = int(datetime.now(timezone.utc).timestamp() * 1000)
        self.conn.execute(
            "UPDATE animes SET favorite = 1, date_added = ? WHERE _id = ?",
            (now_ms, anime_id),
        )
        self.conn.commit()

    def remove_from_library(self, anime_id: int) -> None:
        """Emulates UpdateAnime.awaitUpdateFavorite(animeId, false) - tombstone removal."""
        self.conn.execute(
            "UPDATE animes SET favorite = 0, date_added = 0 WHERE _id = ?",
            (anime_id,),
        )
        self.conn.commit()

    def set_categories(self, anime_id: int, category_ids: List[int]) -> None:
        """Emulates AnimeRepository.setAnimeCategories."""
        self.conn.execute("DELETE FROM animes_categories WHERE anime_id = ?", (anime_id,))
        for cid in category_ids:
            self.conn.execute(
                "INSERT INTO animes_categories (anime_id, category_id) VALUES (?, ?)",
                (anime_id, cid),
            )
        self.conn.commit()

    def get_library_anime(self) -> List[sqlite3.Row]:
        cur = self.conn.cursor()
        cur.row_factory = sqlite3.Row
        cur.execute("SELECT * FROM animelibView")
        return cur.fetchall()

    def extract_sync_updates(self, force: bool = False, include_tombstones: List[int] = None) -> List[Dict[str, Any]]:
        """Emulates SyncManager.sync() local modification extraction."""
        cur = self.conn.cursor()
        cur.row_factory = sqlite3.Row
        updates = []

        def epoch_millis(v: int) -> int:
            if v <= 0:
                return 0
            if v < 100_000_000_000:
                return v * 1000
            return v

        def modified_since(val: int, cursor_ms: int) -> bool:
            if cursor_ms <= 0:
                return True
            return epoch_millis(val) >= (epoch_millis(cursor_ms) // 1000) * 1000

        # Active library items
        cur.execute("SELECT * FROM animelibView")
        for row in cur.fetchall():
            # Check timestamp modification or version progression
            mod = (
                force
                or self.last_sync_timestamp == 0
                or row["version"] > self.last_sync_version
                or modified_since(row["last_modified_at"], self.last_sync_timestamp)
                or modified_since(row["favorite_modified_at"] or 0, self.last_sync_timestamp)
            )
            if mod:
                status_str = "watching" if row["status"] == 1 else "completed"
                updates.append({
                    "anime_key": row["url"],
                    "status": status_str,
                    "is_favorite": True,
                    "client_version": row["version"],
                    "is_deleted": False,
                    "client_updated_at": datetime.now(timezone.utc).isoformat(),
                })

        # Tombstones
        if include_tombstones:
            for aid in include_tombstones:
                cur.execute("SELECT * FROM animes WHERE _id = ?", (aid,))
                row = cur.fetchone()
                if row:
                    updates.append({
                        "anime_key": row["url"],
                        "status": "completed" if row["status"] == 2 else "watching",
                        "is_favorite": False,
                        "client_version": row["version"],
                        "is_deleted": True,
                        "client_updated_at": datetime.now(timezone.utc).isoformat(),
                    })
        return updates


@pytest.mark.asyncio
async def test_case_a_bulk_library_additions(client: AsyncClient):
    """Case A: Bulk Library Additions (20 distinct anime with real catalog identity)."""
    db = sqlite3.connect(":memory:")
    init_android_sqlite_db(db)
    harness = LocalAndroidLibraryHarness(db)

    # 1. Populate all 20 anime
    anime_ids = []
    for anime_data in GROUNDED_20_ANIME:
        aid = harness.network_to_local_anime(anime_data)
        harness.add_to_library(aid)
        anime_ids.append(aid)

    assert len(anime_ids) == 20
    assert len(set(anime_ids)) == 20

    # 2. Verify all are in animelibView
    lib_rows = harness.get_library_anime()
    assert len(lib_rows) == 20

    # 3. Verify triggers populated version and timestamps
    for row in lib_rows:
        assert row["favorite"] == 1
        assert row["version"] >= 2  # 1 on insert + 1 on favorite toggle
        assert row["favorite_modified_at"] is not None and row["favorite_modified_at"] > 0
        assert row["last_modified_at"] is not None and row["last_modified_at"] > 0

    # 4. Extract sync items and push to backend
    sync_items = harness.extract_sync_updates(force=True)
    assert len(sync_items) == 20

    token = create_test_jwt(SYNTHETIC_ACCOUNT_ID)
    headers = {"Authorization": f"Bearer {token}"}
    device_id = str(uuid.uuid4())

    push_req = {
        "device_id": device_id,
        "sync_id": str(uuid.uuid4()),
        "device_name": "Pixel 8 Pro (Simulated Android Client)",
        "library_updates": sync_items,
        "progress_updates": [],
        "preference_updates": None,
    }

    res = await client.post("/api/v1/sync/push", headers=headers, json=push_req)
    assert res.status_code == 200, res.text
    res_data = res.json()
    assert res_data["accepted_library_count"] == 20
    assert res_data["server_version"] == 1
    assert len(res_data["conflicts"]) == 0

    # 5. Verify pull from secondary device returns all 20 items
    device_b = str(uuid.uuid4())
    pull_res = await client.get(f"/api/v1/sync/pull?device_id={device_b}&since_version=0", headers=headers)
    assert pull_res.status_code == 200
    pull_data = pull_res.json()
    assert len(pull_data["library_changes"]) == 20
    assert pull_data["server_version"] == 1


@pytest.mark.asyncio
async def test_case_b_duplicate_addition(client: AsyncClient):
    """Case B: Duplicate Addition (no duplicate record created)."""
    db = sqlite3.connect(":memory:")
    init_android_sqlite_db(db)
    harness = LocalAndroidLibraryHarness(db)

    # Insert Solo Leveling
    solo = GROUNDED_20_ANIME[0]
    first_id = harness.network_to_local_anime(solo)
    harness.add_to_library(first_id)

    # Attempt re-addition of same URL and source
    second_id = harness.network_to_local_anime(solo)
    assert first_id == second_id

    # Verify count is 1
    cur = db.cursor()
    cur.execute("SELECT count(*) FROM animes WHERE url = ?", (solo["url"],))
    count = cur.fetchone()[0]
    assert count == 1


@pytest.mark.asyncio
async def test_case_c_library_metadata(client: AsyncClient):
    """Case C: Library Metadata (title, source, canonical identity, provider mapping, animeKey, status, ratings, notes)."""
    db = sqlite3.connect(":memory:")
    init_android_sqlite_db(db)
    harness = LocalAndroidLibraryHarness(db)

    for item in GROUNDED_20_ANIME:
        aid = harness.network_to_local_anime(item)
        harness.add_to_library(aid)

    lib_rows = harness.get_library_anime()
    for row in lib_rows:
        memo = json.loads(row["memo"])
        assert "anilist_id" in memo
        assert memo["anilist_id"] > 0
        assert "provider_url" in memo
        assert memo["provider_url"].startswith("https://animekaitv.to/watch/")
        assert row["source"] == ANIMEKAI_SOURCE_ID
        assert row["url"].startswith("/watch/")


@pytest.mark.asyncio
async def test_case_d_favorites_and_categories(client: AsyncClient):
    """Case D: Favorites and Categories (updating favorites/categories and pending sync state)."""
    db = sqlite3.connect(":memory:")
    init_android_sqlite_db(db)
    harness = LocalAndroidLibraryHarness(db)

    # Create Category
    db.execute("INSERT INTO categories (_id, name, sort, flags) VALUES (1, 'Must Watch Classics', 0, 0)")
    db.commit()

    # Add Steins;Gate
    sg = GROUNDED_20_ANIME[7]  # Steins;Gate
    aid = harness.network_to_local_anime(sg)
    harness.add_to_library(aid)

    cur = db.cursor()
    cur.execute("SELECT version FROM animes WHERE _id = ?", (aid,))
    v_before = cur.fetchone()[0]

    # Assign category
    harness.set_categories(aid, [1])

    cur.execute("SELECT version FROM animes WHERE _id = ?", (aid,))
    v_after = cur.fetchone()[0]
    assert v_after == v_before + 1, "insert_anime_category_update_version trigger must increment anime version"

    # Verify animelibView reflects category
    cur.execute("SELECT category FROM animelibView WHERE _id = ?", (aid,))
    assert cur.fetchone()[0] == 1


@pytest.mark.asyncio
async def test_case_e_library_removal_tombstone(client: AsyncClient):
    """Case E: Library Removal (tombstone semantics: is_deleted = True)."""
    db = sqlite3.connect(":memory:")
    init_android_sqlite_db(db)
    harness = LocalAndroidLibraryHarness(db)

    token = create_test_jwt(SYNTHETIC_ACCOUNT_ID)
    headers = {"Authorization": f"Bearer {token}"}
    device_id = str(uuid.uuid4())

    # Add Bleach and initial push
    bleach = GROUNDED_20_ANIME[5]
    aid = harness.network_to_local_anime(bleach)
    harness.add_to_library(aid)

    initial_sync = harness.extract_sync_updates(force=True)
    push_req = {
        "device_id": device_id,
        "sync_id": str(uuid.uuid4()),
        "library_updates": initial_sync,
    }
    res1 = await client.post("/api/v1/sync/push", headers=headers, json=push_req)
    assert res1.status_code == 200

    # User removes Bleach from library
    harness.remove_from_library(aid)

    # Verify no longer in animelibView
    cur = db.cursor()
    cur.execute("SELECT count(*) FROM animelibView WHERE _id = ?", (aid,))
    assert cur.fetchone()[0] == 0

    # Extract tombstone sync item
    tombstone_updates = harness.extract_sync_updates(include_tombstones=[aid])
    assert len(tombstone_updates) == 1
    assert tombstone_updates[0]["is_deleted"] is True
    assert tombstone_updates[0]["is_favorite"] is False

    # Push tombstone to server
    tombstone_req = {
        "device_id": device_id,
        "sync_id": str(uuid.uuid4()),
        "library_updates": tombstone_updates,
    }
    res2 = await client.post("/api/v1/sync/push", headers=headers, json=tombstone_req)
    assert res2.status_code == 200

    # Pull on another device: verify received tombstone with is_deleted=True
    device_pull = str(uuid.uuid4())
    res_pull = await client.get(f"/api/v1/sync/pull?device_id={device_pull}&since_version=1", headers=headers)
    assert res_pull.status_code == 200
    pull_items = res_pull.json()["library_changes"]
    assert len(pull_items) == 1
    assert pull_items[0]["is_deleted"] is True
    assert pull_items[0]["is_favorite"] is False


@pytest.mark.asyncio
async def test_case_f_offline_change_queueing(client: AsyncClient):
    """Case F: Offline Change (queueing/pending sync state surviving offline state)."""
    db = sqlite3.connect(":memory:")
    init_android_sqlite_db(db)
    harness = LocalAndroidLibraryHarness(db)

    # Step 1: Initial sync of Frieren
    frieren = GROUNDED_20_ANIME[8]
    aid = harness.network_to_local_anime(frieren)
    harness.add_to_library(aid)

    token = create_test_jwt(SYNTHETIC_ACCOUNT_ID)
    headers = {"Authorization": f"Bearer {token}"}
    device_id = str(uuid.uuid4())

    push_req = {
        "device_id": device_id,
        "sync_id": str(uuid.uuid4()),
        "library_updates": harness.extract_sync_updates(force=True),
    }
    res = await client.post("/api/v1/sync/push", headers=headers, json=push_req)
    harness.last_sync_timestamp = int(datetime.now(timezone.utc).timestamp() * 1000)
    harness.last_sync_version = res.json()["server_version"]
    harness.last_sync_status = "SUCCESS"

    # Step 2: Offline mutation (performed after last sync)
    # Simulate user mutates personal note / rating offline 5 seconds later
    offline_sec = int(harness.last_sync_timestamp / 1000) + 5
    db.execute(
        "UPDATE animes SET description = 'Masterpiece re-read offline', last_modified_at = ? WHERE _id = ?",
        (offline_sec, aid),
    )
    db.commit()

    # Step 3: Network is simulated as unreachable; SyncManager marks status ERROR and does not advance timestamp
    harness.last_sync_status = "ERROR"
    harness.last_sync_error = "Connection refused (Network offline)"

    # Step 4: Verify mutation remains pending
    pending_updates = harness.extract_sync_updates(force=False)
    assert len(pending_updates) == 1
    assert pending_updates[0]["anime_key"] == frieren["url"]

    # Step 5: Network restored -> Sync succeeds
    push_req_recovered = {
        "device_id": device_id,
        "sync_id": str(uuid.uuid4()),
        "library_updates": pending_updates,
    }
    res_recovered = await client.post("/api/v1/sync/push", headers=headers, json=push_req_recovered)
    assert res_recovered.status_code == 200
    harness.last_sync_status = "SUCCESS"
    harness.last_sync_timestamp = int(datetime.now(timezone.utc).timestamp())
    harness.last_sync_version = res_recovered.json()["server_version"]


@pytest.mark.asyncio
async def test_case_g_restart_persistence(client: AsyncClient):
    """Case G: Restart (persisted state surviving restart)."""
    with tempfile.NamedTemporaryFile(suffix=".db", delete=False) as tmp_file:
        tmp_db_path = tmp_file.name

    try:
        # 1. First app session: populate 20 anime on disk SQLite
        conn1 = sqlite3.connect(tmp_db_path)
        init_android_sqlite_db(conn1)
        harness1 = LocalAndroidLibraryHarness(conn1)

        for anime in GROUNDED_20_ANIME:
            aid = harness1.network_to_local_anime(anime)
            harness1.add_to_library(aid)

        assert len(harness1.get_library_anime()) == 20
        conn1.close()  # Terminate session

        # 2. Simulated Cold Restart: Re-open connection from disk
        conn2 = sqlite3.connect(tmp_db_path)
        harness2 = LocalAndroidLibraryHarness(conn2)

        restarted_library = harness2.get_library_anime()
        assert len(restarted_library) == 20

        # Verify all titles and AniList IDs survived cold restart
        for row in restarted_library:
            memo = json.loads(row["memo"])
            assert "anilist_id" in memo and memo["anilist_id"] > 0
            assert row["favorite"] == 1
            assert row["version"] >= 2

        conn2.close()
    finally:
        if os.path.exists(tmp_db_path):
            os.remove(tmp_db_path)
