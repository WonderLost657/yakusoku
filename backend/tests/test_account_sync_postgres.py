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
