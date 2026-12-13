"""Run from the repository root with Git history available. Uses only in-memory SQLite."""
import re
import sqlite3
import subprocess
from pathlib import Path

root = Path("data/src/main/sqldelightanime")


def schema(revision):
    db = sqlite3.connect(":memory:")
    db.execute("PRAGMA foreign_keys = ON")
    for folder in ("dataanime", "view"):
        paths = subprocess.check_output(
            ["git", "ls-tree", "-r", "--name-only", revision, root / folder], text=True
        )
        for path in paths.splitlines():
            sql = subprocess.check_output(["git", "show", f"{revision}:{path}"], text=True)
            # Strip SQLDelight adapters and named queries. Keep triggers and seed data.
            sql = re.split(r"(?m)^\w+:\s*$", sql)[0]
            sql = re.sub(r"(?m)^import .*?;", "", sql)
            sql = re.sub(r"(INTEGER|TEXT|BLOB) AS [\w<>]+", r"\1", sql)
            db.executescript(sql)
    return db


def seed(db, table, **values):
    for _, name, kind, required, default, key in db.execute(f"PRAGMA table_info({table})"):
        if (required or key) and default is None:
            values.setdefault(name, "fixture" if kind == "TEXT" else 1)
    db.execute(f"INSERT INTO {table} ({','.join(values)}) VALUES ({','.join('?' * len(values))})",
               tuple(values.values()))


def check(db):
    assert db.execute("PRAGMA integrity_check").fetchall() == [("ok",)]
    assert not db.execute("PRAGMA foreign_key_check").fetchall()


def objects(db):
    return set(db.execute("SELECT type,name FROM sqlite_master WHERE name NOT LIKE 'sqlite_%'"))


clean = schema("HEAD")
check(clean)
db = schema("4f06acf3b")  # Parent of the first YTIE migration, schema 139.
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
}
for version in range(139, 147):
    if version in (143, 146):
        historical = schema({143: "3c09905ac", 146: "da61f9580"}[version])
        assert objects(db) == objects(historical), objects(db) ^ objects(historical)
    before = {name: db.execute(f'SELECT * FROM "{name}"').fetchall()
              for kind, name in objects(db) if kind == "table"}
    db.executescript((root / "migrations" / f"{version}.sqm").read_text())
    for name, rows in before.items():
        after = db.execute(f'SELECT * FROM "{name}"').fetchall()
        assert len(after) == len(rows), name
        assert all(old == new[:len(old)] for old, new in zip(rows, after)), name
    for table in fixtures.get(version + 1, "").split():
        fields = {
            "tf_explicit_preferences": {"explicit_json": '{"likes":["fixture"]}'},
            "bs_user_corrections": {"kind": "REJECT_INFERENCE", "content_feature_id": "fixture"},
            "tf_feature_preferences": {"correction_status": "REJECTED"},
            "ytie_playback_sessions": {"active_watch_ms": 360000},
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
    print(version + 1, "OK")
assert objects(clean) == objects(db), objects(clean) ^ objects(db)
for kind, name in objects(clean):
    if kind == "index":
        assert list(clean.execute(f"PRAGMA index_info({name})")) == list(db.execute(f"PRAGMA index_info({name})")), name
    if kind == "table":
        assert list(clean.execute(f"PRAGMA foreign_key_list({name})")) == list(db.execute(f"PRAGMA foreign_key_list({name})")), name
        assert sorted(row[1:] for row in clean.execute(f"PRAGMA table_info({name})")) == sorted(
            row[1:] for row in db.execute(f"PRAGMA table_info({name})")), name
print(sqlite3.sqlite_version, len(objects(db)), "schema objects")
