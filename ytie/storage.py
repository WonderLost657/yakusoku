"""V5 host SQL comparison. Run from repository root. Synthetic databases only."""
import re
import runpy
import sqlite3
import statistics
import subprocess
import tempfile
import time
from pathlib import Path

root = Path("data/src/main/sqldelightanime/dataanime")
files = [root / f"{name}.sq" for name in ("ytie_behavioural", "viewing_intelligence")]
old = "\n".join(subprocess.check_output(["git", "show", f"fd4618af6:{p}"], text=True) for p in files)
new = "\n".join(p.read_text() for p in files)


def query(source, name):
    return re.search(rf"^{name}:\s*([^;]+);", source, re.M)[1]


def run(path, n, titles, batch):
    db = sqlite3.connect(path)
    schema.backup(db)
    db.execute("PRAGMA foreign_keys=ON")
    assert db.execute(query(new, "eventWindow")).fetchone() == (0, None, None)
    for i in range(titles):
        seed(db, "animes", _id=i + 1, title=f"Title {i}", url=f"/{i}", favorite=i % 2)
        for j in range(3):
            seed(db, "bs_preference_evidence", evidence_id=f"{i}-{j}",
                 canonical_anime_key=str(i), dedup_group_id=f"{i}-{j}")
    assert db.execute(query(new, "currentLibrary")).fetchone() == (titles // 2,)
    db.executemany("""INSERT INTO ytie_events(event_id,event_type,schema_version,occurred_at_utc,
        timezone_offset_min,timezone_id,elapsed_realtime_ms,app_session_id,origin_screen,event_origin,payload_json)
        VALUES (?,'PLAYBACK_STARTED',1,?,0,'UTC',0,'app','PLAYER','SYSTEM','{}')""",
        ((str(i), i * 60000) for i in range(n)))
    db.executemany("""INSERT INTO ytie_playback_sessions(playback_session_id,app_session_id,
        canonical_anime_key,episode_key,edition_key,started_at_utc,ended_at_utc,started_monotonic_ms,
        active_watch_ms,media_consumed_ms,wall_clock_ms,completion_state)
        VALUES (?,'app',?,?,'ed',?,?,0,900000,1100000,1000000,'COMPLETED')""",
        ((str(i), None if i % 5 == 0 else str(i % titles), str(i), i // 10, i // 10 + 1000000)
         for i in range(n // 10)))
    db.executemany("INSERT INTO ytie_reading VALUES (?,?,?,?)",
                   ((str(i), i, str(i % titles), '{}') for i in range(n // 10)))
    db.executemany("INSERT INTO ytie_anime_aggregates(canonical_anime_key,last_updated_utc) VALUES (?,0)",
                   ((str(i),) for i in range(titles)))
    db.commit()
    db.execute("ANALYZE")
    db.close()
    db = sqlite3.connect(path)
    print("events titles batch", n, titles, batch)

    def compare(label, left, right):
        results = []
        for statements in (left, right):
            if n == 10000:
                for line in db.execute("EXPLAIN QUERY PLAN " + statements[0][0], statements[0][1]):
                    print(line[-1])
            times = []
            cpu = time.process_time_ns()
            for _ in range(26):
                start = time.perf_counter_ns()
                with db:
                    db.execute("BEGIN")
                    rows = [row for sql, args in statements for row in db.execute(sql, args)]
                times.append((time.perf_counter_ns() - start) / 1e6)
            mean_cpu = (time.process_time_ns() - cpu) / 26e6
            if label == "storage":
                results.append(tuple(value for row in rows for value in row))
            else:
                results.append(sorted(rows) if label == "batch" else rows)
            print(label, len(statements), len(rows), *(round(t, 4) for t in
                  (times[0], statistics.median(times[1:]), sorted(times[1:])[23], mean_cpu)))
        assert results[0] == results[1]

    compare("window", [(query(old, "eventWindow"), ())], [(query(new, "eventWindow"), ())])
    compare("storage", [(query(old, name), ()) for name in (
        "countEvents", "countAppSessions", "countPlaybackSessions", "countEpisodeTimelines",
        "countAnimeAggregates", "getEventBounds", "approxEventsPayloadBytes")],
        [(query(new, "storageSnapshot"), ())])
    args = dict(animeKey="1", localId=None, limit=40, offset=0)
    compare("page", [(query(old, "getPlaybackSessionPageForAnime"), args)],
            [(query(new, "getCanonicalPage"), args)])
    keys = list(map(str, range(batch)))
    compare("batch", [(query(old, "getAnimeAggregate"), dict(canonicalAnimeKey=key)) for key in keys],
            [(query(new, "getBatchAggregates").replace(":keys", "(" + ",".join("?" * len(part)) + ")"), part)
             for part in (keys[i:i + 200] for i in range(0, batch, 200))])
    for start in (0, max(0, n * 60000 - 30 * 86400000)):
        params = dict(startUtc=start, endUtc=n * 60000)
        assert sum(row[1] for row in db.execute(query(new, "eventCounts"), params)) == n - start // 60000
    reader = sqlite3.connect(path)
    db.execute("BEGIN IMMEDIATE")
    db.execute("DELETE FROM ytie_events WHERE event_id = '0'")
    assert db.execute(query(new, "eventWindow")).fetchone()[0] == n - 1
    assert reader.execute(query(new, "eventWindow")).fetchone()[0] == n
    db.execute("DELETE FROM ytie_events")
    db.close()  # Uncommitted deletion must roll back.
    reader.close()
    reopened = sqlite3.connect(path)
    assert reopened.execute(query(new, "storageSnapshot")).fetchone()[0] == n
    helpers["check"](reopened)
    reopened.close()


if __name__ == "__main__":
    helpers = runpy.run_path("docs/design/cinematic-noir-evolution/check_upgrades.py")
    seed = helpers["seed"]
    schema = helpers["schema"](root.parent, ("dataanime", "view"), "HEAD")
    print(sqlite3.sqlite_version, "queries rows first median p95 mean_cpu_ms")
    with tempfile.TemporaryDirectory() as folder:
        for scale in [(1000, 10, 1), (10000, 100, 50), (50000, 500, 200), (200000, 2000, 401)]:
            run(Path(folder) / str(scale[0]), *scale)
