"""Optional isolated PostgreSQL journal concurrency test."""
import asyncio
import os
from uuid import uuid4
import pytest
from httpx import ASGITransport, AsyncClient
from sqlalchemy.ext.asyncio import async_sessionmaker, create_async_engine
from app.api.v1.account_sync_auth import Principal, journal_principal
from app.db.session import get_db
from app.main import app


@pytest.mark.asyncio
async def test_postgres_serializes_owner_writes():
    url = os.getenv('ACCOUNT_SYNC_TEST_POSTGRES_URL')
    if not url:
        pytest.skip('Set ACCOUNT_SYNC_TEST_POSTGRES_URL to an isolated migrated PostgreSQL database')
    engine = create_async_engine(url)
    factory = async_sessionmaker(engine, expire_on_commit=False)
    subject = str(uuid4())
    async def identity():
        return Principal('firebase', 'test-issuer', subject)
    async def database():
        async with factory() as session:
            yield session
    app.dependency_overrides[journal_principal] = identity
    app.dependency_overrides[get_db] = database
    try:
        async with AsyncClient(transport=ASGITransport(app=app), base_url='http://test') as client:
            def change(value):
                return {'schemaVersion':1, 'deviceId':str(uuid4()), 'mutations':[{'operationId':str(uuid4()), 'entity':'setting', 'key':'autoplay', 'scope':'', 'generation':0, 'scopeGeneration':0, 'baseRevision':0, 'intent':'upsert', 'payload':{'value':value}}]}
            results = await asyncio.gather(*(client.post('/api/v1/account-sync/push', json=change(x)) for x in [True, False]))
            assert sorted(r.json()['acknowledgements'][0]['status'] for r in results) == ['applied','conflict']
            assert (await client.get('/api/v1/account-sync/state')).json()['revision'] == 1
    finally:
        app.dependency_overrides.pop(journal_principal, None)
        app.dependency_overrides.pop(get_db, None)
        await engine.dispose()


@pytest.mark.asyncio
async def test_pool_backpressure_cancellation_and_reconnect(monkeypatch):
    from sqlalchemy import text
    from sqlalchemy.exc import DBAPIError
    from app.db import session

    url = os.getenv("ACCOUNT_SYNC_TEST_POSTGRES_URL")
    if not url:
        pytest.skip("Requires disposable local PostgreSQL")
    from sqlalchemy.engine import make_url
    target = make_url(url)
    if target.host != "127.0.0.1" or target.database != "velocity_test":
        pytest.skip("Connection interruption requires local velocity_test")
    engine = create_async_engine(url, pool_size=1, max_overflow=0, pool_timeout=.1, pool_pre_ping=True)
    control_engine = create_async_engine(url)
    factory = async_sessionmaker(engine, expire_on_commit=False, autoflush=False)
    monkeypatch.setattr(session, "async_session_factory", factory)
    principal = Principal("fixture", "test", str(uuid4()))
    monkeypatch.setitem(app.dependency_overrides, journal_principal, lambda: principal)
    try:
        async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
            async with engine.connect():
                response = await client.get("/api/v1/account-sync/state")
                assert response.status_code == 503
            async with factory() as db:
                await db.execute(text("SET LOCAL statement_timeout = '50ms'"))
                with pytest.raises(DBAPIError):
                    await db.execute(text("SELECT pg_sleep(2)"))
            async with factory() as db:
                pid = await db.scalar(text("SELECT pg_backend_pid()"))
                async with control_engine.connect() as control:
                    assert await control.scalar(text("SELECT pg_terminate_backend(:pid)"), {"pid": pid})
                with pytest.raises(DBAPIError):
                    await db.execute(text("SELECT 1"))
            async with factory() as db:
                task = asyncio.create_task(db.execute(text("SELECT pg_sleep(5)")))
                await asyncio.sleep(.1)
                task.cancel()
                with pytest.raises(asyncio.CancelledError):
                    await task
            assert (await client.get("/api/v1/account-sync/state")).json()["revision"] == 0
            assert engine.pool.checkedout() == 0
    finally:
        await engine.dispose()
        await control_engine.dispose()


@pytest.mark.asyncio
async def test_atomic_retry_reconnect_erase_and_resume(monkeypatch):
    from fastapi import Request
    from sqlalchemy import event, text
    from sqlalchemy.exc import DBAPIError
    from app.db import session
    from test_account_sync import mutation, batch

    url = os.getenv("ACCOUNT_SYNC_TEST_POSTGRES_URL")
    if not url:
        pytest.skip("Requires disposable migrated PostgreSQL")
    engine = create_async_engine(url)
    factory = async_sessionmaker(engine, expire_on_commit=False, autoflush=False)
    monkeypatch.setattr(session, "async_session_factory", factory)
    prefix = str(uuid4())

    async def identity(request: Request):
        return Principal("fixture", "test", prefix + request.headers.get("device-owner", "A"))

    monkeypatch.setitem(app.dependency_overrides, journal_principal, identity)
    root = "http://test/api/v1/account-sync/"
    other = {"device-owner": "B"}
    first, second = mutation(), mutation(key="recording_enabled")
    data = batch(first, second)

    def fail_after_flush(db, context):
        db.execute(text("SELECT 1 / 0"))

    try:
        async with AsyncClient(transport=ASGITransport(app=app), base_url=root) as client:
            async with factory() as db:
                event.listen(db.sync_session, "after_flush", fail_after_flush)

                async def broken():
                    yield db

                with monkeypatch.context() as scoped:
                    scoped.setitem(app.dependency_overrides, get_db, broken)
                    with pytest.raises(DBAPIError):
                        await client.post("push", json=data)
            assert (await client.get("state")).json()["revision"] == 0
            assert (await client.post("push", json=batch(first, dict(second, key="unknown")))).status_code == 422
            assert (await client.get("state")).json()["revision"] == 0
            results = await asyncio.gather(client.post("push", json=data),
                                           client.post("push", json=data, headers=other))
            assert all(r.status_code == 200 for r in results)
            # Discard the successful acknowledgements and reconnect at the last applied page.
            page = (await client.get("pull?categories=settings&limit=1")).json()
            assert page["nextRevision"] == 1 and page["hasMore"]
        await engine.dispose()
        async with AsyncClient(transport=ASGITransport(app=app), base_url=root) as client:
            retry = await client.post("push", json=data)
            assert [a["status"] for a in retry.json()["acknowledgements"]] == ["duplicate"] * 2
            page = (await client.get("pull?categories=settings&afterRevision=1")).json()
            assert [row["key"] for row in page["changes"]] == ["recording_enabled"]
            erase = dict(schemaVersion=1, category="settings", generation=0, scopeGeneration=0,
                         operationId=str(uuid4()))
            change = batch(mutation(value=False, baseRevision=1))
            change["deviceId"] = "second-device"
            removed, updated = await asyncio.gather(client.post("erase", json=erase),
                                                    client.post("push", json=change))
            assert removed.json()["status"] == "applied"
            assert updated.json()["acknowledgements"][0]["status"] in ("applied", "stale_generation")
            stale = await client.post("push", json=batch(mutation()))
            assert stale.json()["acknowledgements"][0]["status"] == "stale_generation"
            assert (await client.post("push", json=data)).status_code == 200
            rows = (await client.get("pull?categories=settings")).json()["changes"]
            assert rows[-1]["intent"] == "erase" and all(row["payload"] is None for row in rows)
            page = (await client.get("pull?categories=settings", headers=other)).json()
            assert [row["payload"] for row in page["changes"]] == [first["payload"], second["payload"]]
            assert (await client.get("pull?categories=settings&afterRevision=-1")).status_code == 422
            assert engine.pool.checkedout() == 0
    finally:
        await engine.dispose()
