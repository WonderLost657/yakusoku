import asyncio
from uuid import uuid4
import pytest
from fastapi import Request
from sqlalchemy import select
from app.api.v1.account_sync_auth import Principal, journal_principal
from app.main import app
from app.models.account_sync import JournalChange


def mutation(entity="setting", key="autoplay", value=True, **changes):
    result = {"operationId": str(uuid4()), "entity": entity, "key": key, "scope": "", "generation": 0, "scopeGeneration": 0, "baseRevision": 0, "intent": "upsert", "payload": {"value": value}}
    result.update(changes)
    return result


def batch(*mutations):
    return {"schemaVersion": 1, "deviceId": "device-a", "mutations": list(mutations)}


@pytest.fixture(autouse=True)
def identities():
    async def identity(request: Request):
        return Principal("firebase", "issuer", request.headers.get("x-test-user", "alice"))
    app.dependency_overrides[journal_principal] = identity
    yield
    app.dependency_overrides.pop(journal_principal, None)


@pytest.mark.asyncio
async def test_isolation_retry_conflict_and_paging(client):
    first = mutation()
    push = await client.post('/api/v1/account-sync/push', json=batch(first))
    assert push.json()['schemaVersion'] == 1
    assert push.json()['acknowledgements'][0]['status'] == 'applied'
    assert (await client.post('/api/v1/account-sync/push', json=batch(first))).json()['acknowledgements'][0]['status'] == 'duplicate'
    reused = dict(first, payload={'value': False})
    assert (await client.post('/api/v1/account-sync/push', json=batch(reused))).status_code == 409
    stale = mutation(value=False)
    assert (await client.post('/api/v1/account-sync/push', json=batch(stale))).json()['acknowledgements'][0]['status'] == 'conflict'
    other = mutation(key='recording_enabled')
    assert (await client.post('/api/v1/account-sync/push', json=batch(other), headers={'x-test-user':'bob'})).status_code == 200
    page = (await client.get('/api/v1/account-sync/pull?categories=settings&limit=1')).json()
    assert len(page['changes']) == 1 and not page['hasMore']
    bob = (await client.get('/api/v1/account-sync/pull?categories=settings', headers={'x-test-user':'bob'})).json()
    assert [x['key'] for x in bob['changes']] == ['recording_enabled']
    assert (await client.get('/api/v1/account-sync/state', headers={'x-test-user':'charlie'})).json()['revision'] == 0


@pytest.mark.asyncio
async def test_erase_fences_scrubs_and_keeps_tombstone(client, db_session):
    first = mutation()
    assert (await client.post('/api/v1/account-sync/push', json=batch(first))).status_code == 200
    erase = {'schemaVersion': 1, 'operationId': str(uuid4()), 'category': 'settings', 'generation': 0, 'scopeGeneration': 0}
    deleted = (await client.post('/api/v1/account-sync/erase', json=erase)).json()
    assert deleted['status'] == 'applied'
    assert (await client.post('/api/v1/account-sync/erase', json=erase)).json()['status'] == 'duplicate'
    assert (await client.post('/api/v1/account-sync/push', json=batch(mutation()))).json()['acknowledgements'][0]['status'] == 'stale_generation'
    stale = mutation(generation=1, baseRevision=1)
    assert (await client.post('/api/v1/account-sync/push', json=batch(stale))).json()['acknowledgements'][0]['status'] == 'conflict'
    recreate = mutation(generation=1, baseRevision=deleted['revision'])
    assert (await client.post('/api/v1/account-sync/push', json=batch(recreate))).json()['acknowledgements'][0]['status'] == 'applied'
    rows = (await db_session.execute(select(JournalChange).order_by(JournalChange.revision))).scalars().all()
    assert rows[0].payload is None and rows[0].intent == 'delete'
    assert rows[1].entity == 'erase' and rows[1].payload is None


@pytest.mark.asyncio
async def test_scoped_erase_and_progress_intents(client):
    def progress(**kw):
        return mutation(entity='episode_progress', key='episode', scope='anime', intent='checkpoint', payload={'name':'Episode', 'number':1.0, 'sourceOrder':1, 'seen':False, 'positionMs':10, 'durationMs':100}, **kw)
    assert (await client.post('/api/v1/account-sync/push', json=batch(progress()))).status_code == 200
    reset = progress()
    reset.update(intent='reset', payload={'name':'Episode', 'number':1.0, 'sourceOrder':1, 'seen':False, 'positionMs':0, 'durationMs':100})
    assert (await client.post('/api/v1/account-sync/push', json=batch(reset))).json()['acknowledgements'][0]['status'] == 'applied'
    assert (await client.post('/api/v1/account-sync/push', json=batch(progress()))).json()['acknowledgements'][0]['status'] == 'conflict'
    erase = {'schemaVersion':1, 'operationId':str(uuid4()), 'category':'progress', 'scope':'anime', 'generation':0, 'scopeGeneration':0}
    result = (await client.post('/api/v1/account-sync/erase', json=erase)).json()
    assert result['status'] == 'applied'
    assert (await client.get('/api/v1/account-sync/state')).json()['scopeGenerations'] == {'progress': {'anime':1}}
    assert (await client.post('/api/v1/account-sync/push', json=batch(progress()))).json()['acknowledgements'][0]['status'] == 'stale_generation'


@pytest.mark.asyncio
async def test_validation_and_concurrent_writes(client):
    assert (await client.post('/api/v1/account-sync/push', json=batch(mutation(key='unknown')))).status_code == 422
    assert (await client.post('/api/v1/account-sync/push', json={**batch(mutation()), 'schemaVersion': True})).status_code == 422
    assert (await client.post('/api/v1/account-sync/push', json=batch(mutation(entity='behaviour_event', key='e', scope='anime', payload={'normalizedSearchQuery':'private'})))).status_code == 422
    assert (await client.post('/api/v1/account-sync/push', content=b'x' * (1024*1024+1))).status_code == 413
    a, b = mutation(value=True), mutation(value=False)
    responses = await asyncio.gather(*(client.post('/api/v1/account-sync/push', json=batch(x)) for x in (a,b)))
    assert sorted(r.json()['acknowledgements'][0]['status'] for r in responses) == ['applied', 'conflict']


@pytest.mark.asyncio
async def test_typed_payload_allowlist(client):
    examples = [
        mutation(entity='library_entry', key='source:item', scope='source:item', payload={'title':'Title','status':0,'addedAt':0}),
        mutation(entity='category', key='category', payload={'name':'Name','order':0,'flags':0,'hidden':0}),
        mutation(entity='membership', key='category:source:item', scope='source:item', payload={}),
        mutation(entity='history', key='history', scope='anime', payload={'lastSeen':1}),
    ]
    assert (await client.post('/api/v1/account-sync/push', json=batch(*examples))).status_code == 200
    bad = mutation(entity='library_entry', key='other', scope='other', payload={'title':'Title','status':0,'addedAt':0,'query':'secret'})
    assert (await client.post('/api/v1/account-sync/push', json=batch(bad))).status_code == 422
    disabled = mutation(entity='raw_search', key='search', scope='anime', payload={'value':'private'})
    assert (await client.post('/api/v1/account-sync/push', json=batch(disabled))).status_code == 422
    malformed = mutation(entity='category', key='invalid', payload={'name':'Name','order':0,'flags':0,'hidden':False})
    assert (await client.post('/api/v1/account-sync/push', json=batch(malformed))).status_code == 422


@pytest.mark.asyncio
async def test_bulk_same_key_retry_and_atomic_operation_id_reuse(client):
    first = mutation()
    second = mutation(value=False, baseRevision=1)
    response = await client.post('/api/v1/account-sync/push', json=batch(first, first, second))
    assert [(item['status'], item['revision']) for item in response.json()['acknowledgements']] == [('applied', 1), ('duplicate', 1), ('applied', 2)]
    fresh = mutation(key='recording_enabled')
    changed = dict(fresh, payload={'value': False})
    assert (await client.post('/api/v1/account-sync/push', json=batch(fresh, changed))).status_code == 409
    assert (await client.get('/api/v1/account-sync/state')).json()['revision'] == 2
    assert (await client.post('/api/v1/account-sync/push', json=batch(fresh))).json()['acknowledgements'][0]['status'] == 'applied'


@pytest.mark.asyncio
async def test_new_key_after_category_erase_uses_fence(client):
    erase = {'schemaVersion':1, 'operationId':str(uuid4()), 'category':'settings', 'generation':0, 'scopeGeneration':0}
    marker = (await client.post('/api/v1/account-sync/erase', json=erase)).json()
    stale = mutation(key='recording_enabled', generation=1, baseRevision=0)
    assert (await client.post('/api/v1/account-sync/push', json=batch(stale))).json()['acknowledgements'][0]['status'] == 'conflict'
    fresh = mutation(key='recording_enabled', generation=1, baseRevision=marker['revision'])
    assert (await client.post('/api/v1/account-sync/push', json=batch(fresh))).json()['acknowledgements'][0]['status'] == 'applied'


@pytest.mark.asyncio
async def test_session_deletion_scrubs_timeline_without_timeline_consent(client, db_session):
    import json
    from test_account_sync_ytie_schema import session, timeline
    item = session()
    item_id, scope = item['playbackSessionId'], item['canonicalAnimeKey']
    timeline_key = json.dumps([item_id, item['editionKey']], separators=(',', ':'))
    session_mutation = mutation(entity='playback_session', key=item_id, scope=scope, payload=item)
    timeline_mutation = mutation(entity='playback_timeline', key=timeline_key, scope=scope, payload=timeline())
    assert (await client.post('/api/v1/account-sync/push', json=batch(timeline_mutation))).json()['acknowledgements'][0]['status'] == 'conflict'
    assert (await client.post('/api/v1/account-sync/push', json=batch(session_mutation))).json()['acknowledgements'][0]['status'] == 'applied'
    timeline_mutation['operationId'] = str(uuid4())
    timeline_ack = (await client.post('/api/v1/account-sync/push', json=batch(timeline_mutation))).json()['acknowledgements'][0]
    assert timeline_ack['status'] == 'applied'
    delete = mutation(entity='playback_session', key=item_id, scope=scope, payload=None, intent='delete', baseRevision=1)
    assert (await client.post('/api/v1/account-sync/push', json=batch(delete))).json()['acknowledgements'][0]['status'] == 'applied'
    changes = (await client.get('/api/v1/account-sync/pull?categories=timeline')).json()['changes']
    assert len(changes) == 2 and all(row['payload'] is None and row['intent'] == 'delete' for row in changes)
    other = (await client.get('/api/v1/account-sync/pull?categories=timeline', headers={'x-test-user':'bob'})).json()
    assert other['changes'] == []
    stale = dict(timeline_mutation, operationId=str(uuid4()), baseRevision=timeline_ack['revision'])
    assert (await client.post('/api/v1/account-sync/push', json=batch(stale))).json()['acknowledgements'][0]['status'] == 'conflict'


@pytest.mark.asyncio
async def test_history_erase_scrubs_dependent_timeline(client):
    import json
    from test_account_sync_ytie_schema import session, timeline
    item = session()
    scope = item['canonicalAnimeKey']
    session_mutation = mutation(entity='playback_session', key=item['playbackSessionId'], scope=scope, payload=item)
    timeline_key = json.dumps([item['playbackSessionId'], item['editionKey']], separators=(',', ':'))
    timeline_mutation = mutation(entity='playback_timeline', key=timeline_key, scope=scope, payload=timeline())
    assert (await client.post('/api/v1/account-sync/push', json=batch(session_mutation, timeline_mutation))).status_code == 200
    erase = {'schemaVersion':1, 'operationId':str(uuid4()), 'category':'history', 'scope':scope, 'generation':0, 'scopeGeneration':0}
    assert (await client.post('/api/v1/account-sync/erase', json=erase)).json()['status'] == 'applied'
    page = (await client.get('/api/v1/account-sync/pull?categories=timeline')).json()['changes']
    assert len(page) == 2 and all(row['payload'] is None and row['intent'] == 'delete' for row in page)


@pytest.mark.asyncio
async def test_replay_skips_record_reads_but_still_checks_digest(client, db_session):
    from sqlalchemy import event
    first = mutation()
    second = mutation(key="recording_enabled")
    path = "/api/v1/account-sync/push"
    assert (await client.post(path, json=batch(first))).status_code == 200
    engine = db_session.bind.sync_engine
    statements = []

    def capture(conn, cursor, sql, params, context, many):
        statements.append(sql)

    event.listen(engine, "before_cursor_execute", capture)
    try:
        assert (await client.post(path, json=batch(first))).json()["acknowledgements"][0]["status"] == "duplicate"
        assert (await client.post(path, json=batch(dict(first, payload={"value": False})))).status_code == 409
        assert not any("account_sync_records" in sql for sql in statements)
    finally:
        event.remove(engine, "before_cursor_execute", capture)
    result = await client.post(path, json=batch(first, second, second))
    assert [a["status"] for a in result.json()["acknowledgements"]] == ["duplicate", "applied", "duplicate"]


@pytest.mark.asyncio
async def test_wire_preserves_unicode_null_and_number(client):
    import json
    items = [mutation(key="preferred_audio", value="日本語 🎧"), mutation(key="player_speed", value=1.125),
             mutation(key="autoplay", intent="delete", payload=None)]
    response = await client.post("/api/v1/account-sync/push", json=batch(*items))
    assert response.headers["content-type"] == "application/json"
    assert [a["revision"] for a in response.json()["acknowledgements"]] == [1, 2, 3]
    page = await client.get("/api/v1/account-sync/pull?categories=settings")
    assert [row["payload"] for row in json.loads(page.content)["changes"]] == [m["payload"] for m in items]
