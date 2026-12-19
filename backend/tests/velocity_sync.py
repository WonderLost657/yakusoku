"""Local-only V6 profile. Use fresh disposable databases per process."""
import asyncio
import json
import resource
from math import ceil
from statistics import median
from time import perf_counter as clock, process_time
from uuid import UUID

from benchmark_account_sync import (
    app, AsyncClient, ASGITransport, encode_batch, Principal, journal_principal,
    get_db, create_async_engine, async_sessionmaker,
)
from fastapi import Request
from sqlalchemy.orm import Session
from sqlalchemy import event
import logging
from app.db.session import get_engine_args
from app.schemas.sync import SyncPushRequest
from app.services.sync_service import SyncService

URL = "postgresql+asyncpg://postgres@127.0.0.1:55476/"
ROOT = "/api/v1/account-sync/"


@event.listens_for(Session, "after_transaction_create")
def acquiring(session, transaction):
    if not transaction.parent:
        asyncio.current_task().started = clock()


async def main():
    logging.disable(logging.INFO)
    for legacy in (True, False):
        url = URL + ("remediation" if legacy else "velocity_test")
        engine = create_async_engine(url, **get_engine_args(url))
        sessions = async_sessionmaker(engine, expire_on_commit=False, autoflush=False)
        pool = engine.sync_engine.pool

        @event.listens_for(pool, "checkout")
        def checkout(connection, record, proxy):
            peaks.append(pool.checkedout())

        @event.listens_for(engine.sync_engine, "before_cursor_execute")
        def before(conn, cursor, sql, params, context, many):
            context.started = clock()

        @event.listens_for(engine.sync_engine, "after_cursor_execute")
        def after(conn, cursor, sql, params, context, many):
            elapsed = clock() - context.started
            queries.append(elapsed)
            if "pg_advisory" in sql:
                locks.append(elapsed)

        async def database():
            async with sessions() as db:
                yield db

        async def identity(request: Request):
            return Principal("fixture", "fixture", request.headers["owner"])

        app.dependency_overrides.update({get_db: database, journal_principal: identity})

        async def measure(label, calls, width=1, events=0):
            nonlocal peaks, queries, locks, holds, waits
            peaks, queries, locks, holds, waits = [], [], [], [], []
            times = []
            sizes = []

            async def run(call):
                start = clock()
                sizes.append(await call())
                times.append(1000 * (clock() - start))

            cpu, start = process_time(), clock()
            for i in range(0, len(calls), width):
                await asyncio.gather(*(run(call) for call in calls[i:i+width]))
            duration = clock() - start
            cpu = process_time() - cpu
            n = len(times)
            assert pool.checkedout() == 0
            values = dict(n=n, p50=median(times), p95=sorted(times)[ceil(.95*n)-1],
                          p99=sorted(times)[ceil(.99*n)-1] if n >= 100 else None,
                          rps=n/duration, eps=n*events/duration, sql=len(queries)/n,
                          db=sum(queries)*1000/n, lock=sum(locks)*1000/n,
                          hold=sum(holds)*1000/n, acquire=sum(waits)*1000/n,
                          peak=max(peaks), idle=pool.checkedin(), cpu=cpu*1000/n,
                          cpu_pct=100*cpu/duration, rss=resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,
                          bytes=sizes[-1])
            print(label, json.dumps({k: round(v, 3) if isinstance(v, float) else v
                                     for k, v in values.items()}), flush=True)

        peaks, queries, locks, holds, waits = [], [], [], [], []

        @event.listens_for(engine.sync_engine, "begin")
        def begin(conn):
            conn.info["started"] = clock()

        @event.listens_for(pool, "checkin")
        def checkin(connection, record):
            holds.append(clock() - record.info.pop("started"))

        @event.listens_for(engine.sync_engine, "engine_connect")
        def connected(conn):
            waits.append(clock() - asyncio.current_task().started)

        if legacy:
            for size in (1, 50, 200):
                def legacy_call(i):
                    request = SyncPushRequest(device_id=UUID(int=1), sync_id=UUID(int=i+1),
                        library_updates=[dict(anime_key=str(j)) for j in range(size)],
                        progress_updates=[dict(anime_key=str(j), episode_key="1") for j in range(size)])

                    async def call():
                        async with sessions() as db:
                            result = await SyncService(db).push_changes(UUID(int=size*1000+i+1), request)
                            assert result.accepted_library_count == result.accepted_progress_count == size
                    return call
                await measure(f"legacy{size}", [legacy_call(i) for i in range(24)], events=size*2)
            await engine.dispose()
            continue

        async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
            def api(owner, body=None, cursor=0, status="applied"):
                async def call():
                    headers = {"owner": owner}
                    if body:
                        response = await client.post(ROOT+"push", content=body, headers=headers)
                    else:
                        response = await client.get(ROOT+"pull", headers=headers,
                            params={"categories": "progress", "afterRevision": cursor})
                    response.raise_for_status()
                    data = response.json()
                    if body:
                        assert {a["status"] for a in data["acknowledgements"]} == {status}
                    else:
                        assert data["nextRevision"] == min(cursor+200, 20000)
                    return [len(body or b""), len(response.content)]
                return call

            await measure("cold", [api("cold", encode_batch(1, 0, 1))])
            for size in (1, 10, 50, 200):
                # Separate streams so fresh batches never share record keys.
                calls = [api(str(size), encode_batch(size, i*size, (i+1)*size)) for i in range(100)]
                await measure(f"push{size}", calls, events=size)
            body = encode_batch(200, 0, 200)
            await measure("retry", [api("200", body, status="duplicate")]*100, events=200)
            await measure("restore", [api("200", cursor=i*200) for i in range(100)], events=200)
            await measure("empty", [api("200", cursor=20000)]*100)
            for width in (5, 10, 25, 50):
                await measure(f"clients{width}", [api(f"{width}-{i}", encode_batch(10, 0, 10))
                                                    for i in range(100)], width, 10)
            await measure("hot", [api("200", body, status="duplicate")]*100, 10, 200)
        await engine.dispose()


if __name__ == "__main__":
    asyncio.run(main())
