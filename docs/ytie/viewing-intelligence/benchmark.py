"""Benchmark production SQL on generated data. Run from the repository root."""
import platform
import re
import sqlite3
import statistics
import tempfile
import time
from pathlib import Path

sql_dir = Path("data/src/main/sqldelightanime/dataanime")
ytie_sql = (sql_dir / "ytie_behavioural.sq").read_text()
queries = (sql_dir / "viewing_intelligence.sq").read_text()
origin = 1_600_000_000_000
day = 86_400_000


def query(name):
    return re.search(rf"^{name}:\s*([^;]+);", queries, re.MULTILINE)[1]


def measure(operation, repeats=7):
    times = []
    for _ in range(repeats):
        before = time.perf_counter()
        operation()
        times.append((time.perf_counter() - before) * 1_000)
    return round(times[0], 2), round(statistics.median(times[1:]), 2)


def workload(path, events):
    sessions = events // 10
    db = sqlite3.connect(path)
    db.executescript(ytie_sql.split("insertEvent:")[0].split("-- Queries:")[0])
    db.executemany(
        """
        INSERT INTO ytie_playback_sessions(
            playback_session_id, app_session_id, canonical_anime_key, episode_key, edition_key,
            started_at_utc, ended_at_utc, started_monotonic_ms, active_watch_ms, media_consumed_ms,
            wall_clock_ms, completion_state
        ) VALUES (?, 'app', ?, ?, 'edition', ?, ?, 0, 900000, 1100000, 1000000, 'COMPLETED')
        """,
        (
            (f"session-{i}", f"anime-{i % 3000}", f"episode-{i % 25000}", started, started + 1_000_000)
            for i in range(sessions)
            for started in [origin + i * 1_579_000]
        ),
    )
    db.executemany(
        """
        INSERT INTO ytie_events(
            event_id, event_type, schema_version, occurred_at_utc, timezone_offset_min, timezone_id,
            elapsed_realtime_ms, app_session_id, playback_session_id, origin_screen, event_origin, payload_json
        ) VALUES (?, ?, 1, ?, 0, 'UTC', 0, 'app', ?, 'PLAYER', 'SYSTEM', '{}')
        """,
        (
            (
                str(i),
                ("PLAYBACK_REQUESTED", "PLAYBACK_STARTED", "DETAILS_VISIT_START", "RECOMMENDATION_IMPRESSION")[i % 4],
                origin + (i // 10) * 1_579_000 + i % 10 * 1000,
                f"session-{i // 10}",
            )
            for i in range(events)
        ),
    )
    db.commit()
    db.execute("ANALYZE")
    db.close()
    db = sqlite3.connect(path)
    end = origin + sessions * 1_579_000
    all_time = {"startUtc": origin, "endUtc": end}
    month = {"startUtc": max(origin, end - day * 30), "endUtc": end}

    def read(name, params):
        return db.execute(query(name), params).fetchall()

    def chart():
        after = origin
        session_id = ""
        daily = {}
        while batch := read("sessionStartsPage", {"endUtc": end, "afterUtc": after, "afterId": session_id, "pageSize": 512}):
            for started, _ in batch:
                key = started // day
                daily[key] = daily.get(key, 0) + 1
            after, session_id = batch[-1]
        return daily

    def incremental():
        db.execute("UPDATE ytie_playback_sessions SET active_watch_ms = active_watch_ms + 1000 WHERE playback_session_id = 'session-0'")
        db.commit()

    results = {
        "overview_all": measure(lambda: read("overview", all_time)),
        "filter_30_days": measure(lambda: read("overview", month)),
        "events_all": measure(lambda: read("eventCounts", all_time)),
        "events_30_days": measure(lambda: read("eventCounts", month)),
        "activity_utc_days": measure(chart),
        "session_update": measure(incremental),
    }
    index_bytes = db.execute(
        "SELECT sum(pgsize) FROM dbstat WHERE name IN "
        "('ytie_pb_sessions_start_idx', 'ytie_pb_sessions_local_episode_idx', 'ytie_vi_event_range_idx')"
    ).fetchone()[0]
    db.close()
    print(events, sessions, f"{(end - origin) / day:.0f} days", results, "index_bytes", index_bytes, flush=True)


if __name__ == "__main__":
    print(platform.platform(), platform.python_version(), "SQLite", sqlite3.sqlite_version)
    with tempfile.TemporaryDirectory() as work:
        for size in (10_000, 100_000, 1_000_000):
            workload(Path(work) / f"{size}.sqlite", size)
