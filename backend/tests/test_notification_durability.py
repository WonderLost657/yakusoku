"""Endpoint durability must be asserted from independent sessions."""
import uuid
from unittest.mock import AsyncMock

import pytest
from sqlalchemy import select
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.ext.compiler import compiles
from sqlalchemy.dialects.postgresql import JSONB
from fastapi import HTTPException

from conftest import TestingSessionLocal
from app.api.v1.notifications import commit_notification_mutation
from app.models.notifications import NotificationDevice, NotificationPreference, NotificationRecord
from app.models.catalog import CanonicalAnime, CanonicalEpisode, ProviderAnimeMapping
from app.models.sync import AnimeLibraryRecord
from app.models.recommendations import TasteProfileRecord
from app.notifications.scheduler import NotificationScheduler
from tests.test_recommendation_persistence import create_test_jwt


@compiles(JSONB, 'sqlite')
def sqlite_jsonb(type_, compiler, **kw):
    return 'JSON'


@pytest.mark.asyncio
async def test_notification_mutations_are_durable_and_retryable(client):
    user = uuid.uuid4()
    headers = {'Authorization': f'Bearer {create_test_jwt(user)}'}
    url = '/api/v1/notifications'
    for _ in range(2):
        assert (await client.post(url+'/devices', headers=headers, json={'device_token':'durable-token'})).status_code == 200
    async with TestingSessionLocal() as db:
        assert len((await db.execute(select(NotificationDevice))).scalars().all()) == 1
    assert (await client.patch(url+'/preferences', headers=headers, json={'episode_notifications':False})).status_code == 200
    async with TestingSessionLocal() as db:
        assert (await db.get(NotificationPreference,user)).episode_notifications is False
        n = NotificationRecord(user_id=user,notification_type='new_episode', title='T',body='B',deduplication_key='durable',payload={})
        db.add(n)
        await db.commit()
        nid = n.id
    for path, payload in [('/read',{'notification_ids':[str(nid)]}),('/read-all',{})]:
        assert (await client.post(url+path,headers=headers,json=payload)).status_code == 200
        async with TestingSessionLocal() as db:
            assert (await db.get(NotificationRecord,nid)).is_read
    for _ in range(2):
        assert (await client.request('DELETE',url+'/devices',headers=headers,json={'device_token':'durable-token'})).status_code == 200
    async with TestingSessionLocal() as db:
        assert not (await db.execute(select(NotificationDevice))).scalars().all()


@pytest.mark.asyncio
async def test_commit_failure_rolls_back_and_cannot_acknowledge_success():
    db = AsyncMock()
    db.commit.side_effect = SQLAlchemyError('private detail')
    with pytest.raises(HTTPException) as error:
        await commit_notification_mutation(db)
    assert error.value.status_code == 503
    assert 'private' not in error.value.detail
    db.rollback.assert_awaited_once()


@pytest.mark.asyncio
async def test_scheduler_uses_actual_catalog_and_profile_contracts(db_session):
    from datetime import datetime, timezone, timedelta
    user=uuid.uuid4()
    anime=CanonicalAnime(title='Fixture',title_normalized='fixture')
    db_session.add(anime)
    await db_session.flush()
    db_session.add_all([
        ProviderAnimeMapping(canonical_anime_id=anime.id,provider_id='fixture',provider_anime_id='a',provider_url='/anime/fixture'),
        CanonicalEpisode(canonical_anime_id=anime.id,episode_number=7.5,title='Recap'),
        AnimeLibraryRecord(user_id=user,anime_key='/anime/fixture',status='watching'),
        NotificationPreference(user_id=user,quiet_hours_start="",quiet_hours_end=""),
        TasteProfileRecord(user_id=user,feature_scores={},explicit_preferences={}),
    ])
    await db_session.commit()
    scheduler=NotificationScheduler(db_session)
    assert await scheduler.process_new_episodes(datetime.now(timezone.utc)-timedelta(days=1)) == 1
    await scheduler.process_personalized_discovery(min_score=0)
    await db_session.commit()
    async with TestingSessionLocal() as check:
        n=(await check.execute(select(NotificationRecord))).scalars().first()
        assert n.anime_key == '/anime/fixture'
        assert n.episode_key == '7.5'


@pytest.mark.asyncio
async def test_route_commit_failure_rolls_back_database_write(client, monkeypatch):
    from sqlalchemy.ext.asyncio import AsyncSession
    async def fail_commit(self):
        raise SQLAlchemyError('test commit failure')
    monkeypatch.setattr(AsyncSession,'commit',fail_commit)
    headers={'Authorization':f'Bearer {create_test_jwt(uuid.uuid4())}'}
    response=await client.post('/api/v1/notifications/devices',headers=headers,json={'device_token':'must-rollback'})
    assert response.status_code == 503
    async with TestingSessionLocal() as db:
        assert not (await db.execute(select(NotificationDevice))).scalars().all()


@pytest.mark.asyncio
async def test_failed_push_is_not_marked_delivered(db_session):
    from app.notifications.fcm import PushResult
    class FailingProvider:
        async def send_batch(self,messages):
            return [PushResult(token=m.token,success=False,error='transient') for m in messages]
    user=uuid.uuid4()
    record=NotificationRecord(user_id=user,notification_type='new_episode',title='T',body='B',deduplication_key='failed-push',payload={})
    db_session.add_all([record,NotificationDevice(user_id=user,device_token='failure-token')])
    await db_session.commit()
    assert await NotificationScheduler(db_session,push_provider=FailingProvider()).deliver_pending_notifications() == 0
    await db_session.commit()
    async with TestingSessionLocal() as check:
        assert (await check.get(NotificationRecord,record.id)).delivered_at is None
