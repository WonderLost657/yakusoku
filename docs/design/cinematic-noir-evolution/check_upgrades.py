"""Run from the repository root with Git history available. Uses only in-memory SQLite."""
import re
import sqlite3
import subprocess
from pathlib import Path


def schema(root: Path, folders: tuple[str, ...], revision: str):
    db = sqlite3.connect(":memory:")
    db.execute("PRAGMA foreign_keys = ON")
    for folder in folders:
        paths = subprocess.check_output(
            ["git", "ls-tree", "-r", "--name-only", revision, str(root / folder)], text=True
        )
        for path in paths.splitlines():
            sql = subprocess.check_output(["git", "show", f"{revision}:{path}"], text=True)
            # Strip SQLDelight adapters and named queries. Keep triggers and seed data.
            sql = re.split(r"(?m)^\w+:\s*$", sql)[0]
            sql = re.sub(r"(?m)^import .*?;", "", sql)
            sql = re.sub(r"(INTEGER|TEXT|BLOB|REAL) AS [\w<>]+", r"\1", sql)
            db.executescript(sql)
    return db


def seed(db, table, **values):
    for _, name, kind, required, default, key in db.execute(f"PRAGMA table_info({table})"):
        if (required or key) and default is None:
            values.setdefault(name, "fixture" if kind == "TEXT" else 1)
    db.execute(
        f"INSERT INTO {table} ({','.join(values)}) VALUES ({','.join('?' * len(values))})",
        tuple(values.values()),
    )


def check(db):
    assert db.execute("PRAGMA integrity_check").fetchall() == [("ok",)]
    assert not db.execute("PRAGMA foreign_key_check").fetchall()


def objects(db):
    return set(db.execute("SELECT type,name FROM sqlite_master WHERE name NOT LIKE 'sqlite_%'"))


def verify_identical_schema(clean, db, label, expected_clean_only=None, expected_migrated_only=None, expected_extra_migrated_cols=None):
    diff = objects(clean) ^ objects(db)
    expected = set(expected_clean_only or ()) | set(expected_migrated_only or ())
    assert diff == expected, (label, diff ^ expected)
    for kind, name in objects(clean):
        if kind == "index":
            assert list(clean.execute(f"PRAGMA index_info({name})")) == list(db.execute(f"PRAGMA index_info({name})")), (label, name)
        if kind == "table":
            assert list(clean.execute(f"PRAGMA foreign_key_list({name})")) == list(db.execute(f"PRAGMA foreign_key_list({name})")), (label, name)
            clean_cols = sorted(row[1:] for row in clean.execute(f"PRAGMA table_info({name})"))
            mig_cols = sorted(row[1:] for row in db.execute(f"PRAGMA table_info({name})"))
            extra = set((expected_extra_migrated_cols or {}).get(name, ()))
            if extra:
                mig_cols = [c for c in mig_cols if c[0] not in extra]
            assert clean_cols == mig_cols, (label, name, clean_cols, mig_cols)


def apply_sqm(db, path: Path):
    sql = re.sub(r"(?m)^import .*?;", "", path.read_text())
    sql = re.sub(r"(INTEGER|TEXT|BLOB|REAL) AS [\w<>]+", r"\1", sql)
    db.executescript(sql)


def verify_anime():
    root = Path("data/src/main/sqldelightanime")
    clean = schema(root, ("dataanime", "view"), "HEAD")
    check(clean)
    db = schema(root, ("dataanime", "view"), "4f06acf3b")  # Parent of first YTIE migration, schema 139.
    seed(db, "animes", favorite=1)
    seed(db, "categories")
    seed(db, "animes_categories")
    seed(db, "episodes", seen=0, last_second_seen=360, total_seconds=1440)
    seed(db, "animehistory", last_seen=1700000000000)
    seed(db, "anime_sync")
    fixtures = {
        140: "ytie_events ytie_app_sessions ytie_playback_sessions ytie_episode_timelines",
        142: "cs_anime_profiles",
        143: "bs_personal_baselines bs_preference_evidence bs_user_corrections",
        144: "tf_profiles tf_feature_preferences tf_explicit_preferences",
        147: "account_sync_cursor account_sync_outbox account_sync_record",
        148: "ytie_reading ytie_local_choice",
    }
    for version in range(139, 148):
        if version in (143, 146):
            historical = schema(root, ("dataanime", "view"), {143: "3c09905ac", 146: "da61f9580"}[version])
            assert objects(db) == objects(historical), objects(db) ^ objects(historical)
        before = {
            name: db.execute(f'SELECT * FROM "{name}"').fetchall()
            for kind, name in objects(db)
            if kind == "table"
        }
        apply_sqm(db, root / "migrations" / f"{version}.sqm")
        for name, rows in before.items():
            after = db.execute(f'SELECT * FROM "{name}"').fetchall()
            assert len(after) == len(rows), name
            assert all(old == new[: len(old)] for old, new in zip(rows, after)), name
        for table in fixtures.get(version + 1, "").split():
            fields = {
                "tf_explicit_preferences": {"explicit_json": '{"likes":["fixture"]}'},
                "bs_user_corrections": {"kind": "REJECT_INFERENCE", "content_feature_id": "fixture"},
                "tf_feature_preferences": {"correction_status": "REJECTED"},
                "ytie_playback_sessions": {"active_watch_ms": 360000},
                "ytie_reading": {"event_key": "ev-1", "observed": 1700000001000, "work": "manga:7:1", "payload": "{}"},
                "ytie_local_choice": {"scope": "MANGA", "feature": "genre.action", "choice": "PREFERRED"},
            }
            seed(db, table, **fields.get(table, {}))
        db.commit()
        copy = sqlite3.connect(":memory:")
        db.backup(copy)
        copy.execute("PRAGMA foreign_keys = ON")
        for table in fixtures.get(version + 1, "").split():
            query = f"SELECT * FROM {table}"
            assert copy.execute(query).fetchall() == db.execute(query).fetchall(), table
        db.close()
        db = copy
        check(db)
        print("anime", version + 1, "OK")
    verify_identical_schema(clean, db, "anime")
    print("anime", sqlite3.sqlite_version, len(objects(db)), "schema objects")


def check_memos(db):
    for table in ("mangas", "chapters"):
        fields = {"manga_id": 71} if table == "chapters" else {}
        seed(db, table, _id=71, **fields)
        seed(db, table, _id=72, memo=b"{}", **fields)
        assert db.execute(f"SELECT typeof(memo),memo FROM {table} WHERE _id IN (71,72)").fetchall() == [
            ("blob", b"{}"), ("blob", b"{}"),
        ]
        try:
            seed(db, table, _id=73, memo=None, **fields)
        except sqlite3.IntegrityError as e:
            assert "NOT NULL" in str(e)
        else:
            raise AssertionError("NULL memo accepted")
        value = b'{"page":7}'
        db.execute(f"UPDATE {table} SET memo=? WHERE _id=71", (value,))
        db.execute(f"UPDATE {table} SET memo=coalesce(NULL,memo) WHERE _id=71")
        assert db.execute(f"SELECT memo FROM {table} WHERE _id=71").fetchone() == (value,)
    for view, in db.execute("SELECT name FROM sqlite_master WHERE type='view'"):
        db.execute(f"SELECT * FROM {view} LIMIT 1")
    check(db)


def verify_manga():
    root = Path("data/src/main/sqldelight")
    clean = schema(root, ("data", "view"), "HEAD")
    check(clean)
    check_memos(clean)
    released = schema(root, ("data", "view"), "15ba8e114")
    seed(released, "mangas", favorite=1)
    seed(released, "chapters", last_page_read=12)
    seed(released, "history")
    assert released.execute("SELECT typeof(memo) FROM mangas").fetchone() == ("text",)
    released.commit()
    released.execute("PRAGMA foreign_keys = OFF")
    apply_sqm(released, root / "migrations/34.sqm")
    released.execute("PRAGMA foreign_keys = ON")
    verify_identical_schema(clean, released, "fresh 34 upgrade")
    assert released.execute("SELECT last_page_read,memo FROM chapters").fetchone() == (12, "{}")
    assert released.execute("SELECT count(*) FROM history").fetchone() == (1,)
    check_memos(released)
    db = schema(root, ("data", "view"), "6b6e24f02")  # Earliest manga commit in repo (schema 24).
    seed(db, "mangas", favorite=1, title="Fixture Manga")
    seed(db, "categories")
    seed(db, "mangas_categories")
    seed(db, "chapters", read=0, last_page_read=4)
    seed(db, "history", last_read=1700000000000)
    seed(db, "manga_sync")
    for version in range(24, 35):
        if version == 34:
            seed(db, "excluded_scanlators")
            for table in ("mangas", "chapters"):
                assert db.execute(f"SELECT typeof(memo),memo FROM {table}").fetchone() == ("blob", b"{}")
                db.execute(f"UPDATE {table} SET memo=?", (b'{"page":12}',))
        before = {
            name: db.execute(f'SELECT * FROM "{name}"').fetchall()
            for kind, name in objects(db)
            if kind == "table"
        }
        apply_sqm(db, root / "migrations" / f"{version}.sqm")
        for name, rows in before.items():
            after = db.execute(f'SELECT * FROM "{name}"').fetchall()
            assert len(after) == len(rows), name
            assert all(old == new[: len(old)] for old, new in zip(rows, after)), name
        db.commit()
        copy = sqlite3.connect(":memory:")
        db.backup(copy)
        copy.execute("PRAGMA foreign_keys = ON")
        for name in before:
            assert copy.execute(f'SELECT * FROM "{name}"').fetchall() == db.execute(f'SELECT * FROM "{name}"').fetchall(), name
        db.close()
        db = copy
        check(db)
        print("manga", version + 1, "OK")
    verify_identical_schema(
        clean,
        db,
        "manga",
        expected_migrated_only={
            ("trigger", "update_last_modified_at_mangas_categories"),
        },
        expected_extra_migrated_cols={"mangas_categories": ("last_modified_at",)},
    )
    check_memos(db)
    print("manga", sqlite3.sqlite_version, len(objects(db)), "schema objects")


verify_anime()
verify_manga()
