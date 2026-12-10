"""Bounded ASGI + isolated SQLite benchmark for account-sync push/pull."""

from __future__ import annotations

import argparse
import asyncio
import json
import os
import resource
import sys
import tempfile
import time
from pathlib import Path
from uuid import NAMESPACE_URL, uuid5

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
os.environ["DATABASE_URL"] = "sqlite+aiosqlite:///:memory:"
os.environ["ENVIRONMENT"] = "benchmark"
os.environ["FIREBASE_PROJECT_ID"] = ""
os.environ["SUPABASE_URL"] = ""
os.environ["SUPABASE_ANON_KEY"] = ""

from httpx import ASGITransport, AsyncClient
from sqlalchemy.ext.asyncio import async_sessionmaker, create_async_engine

from app.api.v1.account_sync_auth import Principal, journal_principal
from app.core.config import settings
from app.db.session import get_db
from app.main import app
from app.models import Base


BATCH_SIZE = 200
DEVICE_ID = "fixture-benchmark-device"
OWNER = Principal("fixture", "https://fixture.invalid", "benchmark-owner")


def mutation(size: int, index: int) -> dict:
    return {
        "operationId": str(uuid5(NAMESPACE_URL, f"yakusoku-account-sync-benchmark:{size}:{index}")),
        "entity": "episode_progress",
        "key": f"episode:{index:06d}",
        "scope": "anime:fixture",
        "generation": 0,
        "scopeGeneration": 0,
        "baseRevision": 0,
        "intent": "checkpoint",
        "payload": {
            "name": f"Episode {index}",
            "number": float(index % 1000 + 1),
            "sourceOrder": index,
            "seen": False,
            "positionMs": index % 7_200_000,
            "durationMs": 7_200_000,
        },
    }


def encode_batch(size: int, start: int, stop: int) -> bytes:
    payload = {
        "schemaVersion": 1,
        "deviceId": DEVICE_ID,
        "mutations": [mutation(size, index) for index in range(start, stop)],
    }
    return json.dumps(payload, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


async def run_size(size: int) -> dict:
    with tempfile.TemporaryDirectory(prefix="account-sync-benchmark-") as temp_dir:
        db_path = Path(temp_dir) / "fixture.db"
        engine = create_async_engine(
            f"sqlite+aiosqlite:///{db_path}",
            connect_args={"check_same_thread": False},
            execution_options={"schema_translate_map": {settings.DB_SCHEMA: None, "public": None}},
        )
        sessions = async_sessionmaker(engine, expire_on_commit=False, autoflush=False)

        async with engine.begin() as connection:
            await connection.run_sync(Base.metadata.create_all)

        async def fixture_db():
            async with sessions() as session:
                try:
                    yield session
                except Exception:
                    await session.rollback()
                    raise

        async def fixture_principal():
            return OWNER

        app.dependency_overrides[get_db] = fixture_db
        app.dependency_overrides[journal_principal] = fixture_principal
        transport = ASGITransport(app=app)
        result = {
            "records": size,
            "entity": "episode_progress",
            "category": "progress",
            "batch_size": BATCH_SIZE,
            "batches": (size + BATCH_SIZE - 1) // BATCH_SIZE,
        }
        try:
            async with AsyncClient(transport=transport, base_url="http://fixture") as client:
                push_bytes = 0
                response_bytes = 0
                status_counts: dict[str, int] = {}
                start_time = time.perf_counter()
                for start in range(0, size, BATCH_SIZE):
                    stop = min(start + BATCH_SIZE, size)
                    body = encode_batch(size, start, stop)
                    response = await client.post("/api/v1/account-sync/push", content=body, headers={"content-type": "application/json"})
                    if response.status_code != 200:
                        raise RuntimeError(f"push failed at {start}: HTTP {response.status_code}: {response.text[:300]}")
                    acknowledgements = response.json()["acknowledgements"]
                    if len(acknowledgements) != stop - start:
                        raise RuntimeError(f"push returned {len(acknowledgements)} acknowledgements for {stop - start} mutations")
                    for acknowledgement in acknowledgements:
                        status = acknowledgement["status"]
                        status_counts[status] = status_counts.get(status, 0) + 1
                    push_bytes += len(body)
                    response_bytes += len(response.content)
                push_seconds = time.perf_counter() - start_time

                retry_request_bytes = 0
                retry_response_bytes = 0
                retry_status_counts: dict[str, int] = {}
                start_time = time.perf_counter()
                for start in range(0, size, BATCH_SIZE):
                    stop = min(start + BATCH_SIZE, size)
                    body = encode_batch(size, start, stop)
                    response = await client.post("/api/v1/account-sync/push", content=body, headers={"content-type": "application/json"})
                    if response.status_code != 200:
                        raise RuntimeError(f"idempotent retry failed at {start}: HTTP {response.status_code}: {response.text[:300]}")
                    for acknowledgement in response.json()["acknowledgements"]:
                        status = acknowledgement["status"]
                        retry_status_counts[status] = retry_status_counts.get(status, 0) + 1
                    retry_request_bytes += len(body)
                    retry_response_bytes += len(response.content)
                retry_seconds = time.perf_counter() - start_time

                restored = 0
                pull_pages = 0
                pull_query_bytes = 0
                pull_response_bytes = 0
                after_revision = 0
                start_time = time.perf_counter()
                while True:
                    response = await client.get(
                        "/api/v1/account-sync/pull",
                        params={"afterRevision": after_revision, "limit": BATCH_SIZE, "categories": "progress"},
                    )
                    if response.status_code != 200:
                        raise RuntimeError(f"pull failed at revision {after_revision}: HTTP {response.status_code}: {response.text[:300]}")
                    page = response.json()
                    changes = page["changes"]
                    restored += len(changes)
                    pull_pages += 1
                    pull_query_bytes += len(str(response.request.url).encode("utf-8"))
                    pull_response_bytes += len(response.content)
                    if not page["hasMore"]:
                        break
                    if not changes or page["nextRevision"] <= after_revision:
                        raise RuntimeError("pull cursor did not advance")
                    after_revision = page["nextRevision"]
                restore_seconds = time.perf_counter() - start_time

            if status_counts != {"applied": size}:
                raise RuntimeError(f"unexpected initial push statuses: {status_counts}")
            if retry_status_counts != {"duplicate": size}:
                raise RuntimeError(f"unexpected retry statuses: {retry_status_counts}")
            if restored != size:
                raise RuntimeError(f"incremental restore returned {restored} changes; expected {size}")

            async with engine.connect() as connection:
                page_count = (await connection.exec_driver_sql("PRAGMA page_count")).scalar_one()
                page_size = (await connection.exec_driver_sql("PRAGMA page_size")).scalar_one()
            await engine.dispose()
            database_bytes = db_path.stat().st_size if db_path.exists() else 0
            result.update(
                {
                    "push_seconds": round(push_seconds, 3),
                    "push_records_per_second": round(size / push_seconds, 1),
                    "push_status_counts": status_counts,
                    "push_request_body_bytes": push_bytes,
                    "push_response_body_bytes": response_bytes,
                    "retry_seconds": round(retry_seconds, 3),
                    "retry_duplicate_count": retry_status_counts.get("duplicate", 0),
                    "retry_request_body_bytes": retry_request_bytes,
                    "retry_response_body_bytes": retry_response_bytes,
                    "incremental_restore_seconds": round(restore_seconds, 3),
                    "restored_changes": restored,
                    "pull_pages": pull_pages,
                    "pull_query_bytes": pull_query_bytes,
                    "pull_response_body_bytes": pull_response_bytes,
                    "serialized_application_bytes": push_bytes + response_bytes + retry_request_bytes + retry_response_bytes + pull_query_bytes + pull_response_bytes,
                    "sqlite_database_file_bytes": database_bytes,
                    "sqlite_page_count_bytes": page_count * page_size,
                    "peak_rss_mib_process_high_water": round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024, 1),
                    "traffic_scope": "serialized JSON request/response bodies and pull URL; excludes HTTP headers and framing",
                },
            )
            return result
        finally:
            app.dependency_overrides.pop(get_db, None)
            app.dependency_overrides.pop(journal_principal, None)
            await engine.dispose()


async def main(args: argparse.Namespace) -> None:
    results = []
    for size in args.sizes:
        result = await asyncio.wait_for(run_size(size), timeout=args.timeout_seconds)
        results.append(result)
        print(json.dumps(result, sort_keys=True), flush=True)
    print(json.dumps({"benchmark": "ASGI FastAPI account-sync; isolated SQLite; typed episode_progress fixtures", "results": results}, sort_keys=True), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sizes", type=lambda value: [int(item) for item in value.split(",")], default=[1_000, 10_000, 100_000])
    parser.add_argument("--timeout-seconds", type=float, default=1800)
    asyncio.run(main(parser.parse_args()))
