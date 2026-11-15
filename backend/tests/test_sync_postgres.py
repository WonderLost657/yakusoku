"""Opt-in concurrency checks, restricted to the disposable local remediation DB."""
import asyncio
import os
import uuid

import pytest
from sqlalchemy import text
from sqlalchemy.ext.asyncio import create_async_engine, async_sessionmaker
from app.models import Base
from app.schemas.sync import SyncPushRequest, AnimeLibrarySyncItem
from app.services.sync_service import SyncService

URL = os.environ.get('YAKUSOKU_TEST_POSTGRES_URL', '')
pytestmark = pytest.mark.skipif(not URL, reason='Disposable PostgreSQL URL not provided')


@pytest.mark.asyncio
async def test_postgres_serializes_devices_and_pull_between_commits():
    assert '@127.0.0.1:' in URL and URL.endswith('/remediation')
    engine=create_async_engine(URL)
    sessions=async_sessionmaker(engine,expire_on_commit=False)
    try:
        async with engine.begin() as db:
            await db.execute(text('CREATE SCHEMA IF NOT EXISTS yakusoku_auth'))
            await db.run_sync(Base.metadata.create_all)
        user=uuid.uuid4()
        first=SyncPushRequest(device_id=uuid.uuid4(),sync_id=uuid.uuid4(),library_updates=[AnimeLibrarySyncItem(anime_key='first')])
        second=SyncPushRequest(device_id=uuid.uuid4(),sync_id=uuid.uuid4(),library_updates=[AnimeLibrarySyncItem(anime_key='second')])
        async with sessions() as held, sessions() as writer, sessions() as reader:
            await SyncService(held)._lock_user_stream(user)
            push=asyncio.create_task(SyncService(writer).push_changes(user,second))
            pull=asyncio.create_task(SyncService(reader).pull_changes(user,uuid.uuid4(),0))
            await asyncio.sleep(.05)
            assert not push.done() and not pull.done()
            a=await SyncService(held).push_changes(user,first)
            b,page=await asyncio.wait_for(asyncio.gather(push,pull),10)
            assert b.server_version == a.server_version+1
            next_page=await SyncService(reader).pull_changes(user,uuid.uuid4(),page.server_version)
            assert {r.anime_key for r in page.library_changes+next_page.library_changes} == {'first','second'}
        async with sessions() as a, sessions() as b:
            shared='shared'
            versions=await asyncio.gather(*[
                SyncService(db).push_changes(user,SyncPushRequest(device_id=uuid.uuid4(),sync_id=uuid.uuid4(),library_updates=[AnimeLibrarySyncItem(anime_key=shared)]))
                for db in (a,b)
            ])
            assert len({r.server_version for r in versions}) == 2
    finally:
        await engine.dispose()


@pytest.mark.asyncio
async def test_postgres_username_constraint_maps_to_conflict_and_rollback():
    from fastapi import HTTPException
    from app.api.v1.users import update_my_profile
    from app.models.user import User
    from app.schemas.user import UserUpdateRequest
    assert '@127.0.0.1:' in URL and URL.endswith('/remediation')
    engine=create_async_engine(URL)
    sessions=async_sessionmaker(engine,expire_on_commit=False)
    suffix=uuid.uuid4().hex[:12]
    try:
        async with engine.begin() as connection:
            await connection.execute(text('CREATE SCHEMA IF NOT EXISTS yakusoku_auth'))
            await connection.run_sync(Base.metadata.create_all)
        async with sessions() as db:
            a=User(username='a_'+suffix,email='a_'+suffix+'@example.com',password_hash='test-only')
            b=User(username='b_'+suffix,email='b_'+suffix+'@example.com',password_hash='test-only')
            db.add_all([a,b]); await db.commit()
            with pytest.raises(HTTPException) as error:
                await update_my_profile(UserUpdateRequest(username=a.username),context=(b,None),db=db)
            assert error.value.status_code == 409
            assert (await db.execute(text('SELECT 1'))).scalar() == 1
    finally:
        await engine.dispose()
