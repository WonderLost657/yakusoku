"""Version-group paging regression; SQLite is not a PostgreSQL lock test."""
import uuid
import pytest
from app.services.sync_service import SyncService
from app.schemas.sync import SyncPushRequest, AnimeLibrarySyncItem, WatchProgressSyncItem


@pytest.mark.asyncio
async def test_pages_do_not_drop_rows_sharing_a_transaction_version(db_session):
    user, device = uuid.uuid4(), uuid.uuid4()
    service=SyncService(db_session)
    first=SyncPushRequest(device_id=device,sync_id=uuid.uuid4(),library_updates=[AnimeLibrarySyncItem(anime_key=str(i)) for i in range(3)])
    pushed=await service.push_changes(user,first)
    assert (await service.push_changes(user,first)).server_version == pushed.server_version
    await service.push_changes(user,SyncPushRequest(device_id=device,sync_id=uuid.uuid4(),progress_updates=[WatchProgressSyncItem(anime_key='0',episode_key='ep',progress_seconds=12)]))
    page=await service.pull_changes(user,uuid.uuid4(),0,limit=1)
    assert page.has_more
    assert len(page.library_changes) == 3
    assert not page.progress_changes
    page2=await service.pull_changes(user,uuid.uuid4(),page.server_version,limit=1)
    assert not page2.has_more
    assert len(page2.progress_changes) == 1


@pytest.mark.asyncio
async def test_existing_reset_rule_rejects_stale_reset_and_accepts_explicit_newer_intent(db_session):
    from datetime import datetime, timezone, timedelta
    user, device=uuid.uuid4(), uuid.uuid4()
    service=SyncService(db_session)
    now=datetime.now(timezone.utc)
    async def push(completed,progress,version,when):
        return await service.push_changes(user,SyncPushRequest(device_id=device,sync_id=uuid.uuid4(),progress_updates=[
            WatchProgressSyncItem(anime_key='anime',episode_key='episode',completed=completed,progress_seconds=progress,client_version=version,last_watched_at=when)
        ]))
    first=await push(True,100,1,now)
    stale=await push(False,0,first.server_version,now-timedelta(seconds=1))
    assert stale.accepted_progress_count == 0 and stale.conflicts
    reset=await push(False,0,stale.server_version+1,now+timedelta(seconds=1))
    assert reset.accepted_progress_count == 1
    page=await service.pull_changes(user,uuid.uuid4(),0)
    assert not page.progress_changes[0].completed
    assert page.progress_changes[0].progress_seconds == 0
    # This checks the existing version/time reset rule, not generation fencing.


@pytest.mark.asyncio
async def test_prefetch_chunks_preserve_owner_pairs_and_repeated_keys(db_session):
    from sqlalchemy import event
    engine = db_session.bind.sync_engine
    reads = []

    def count(conn, cursor, statement, params, context, many):
        if statement.startswith("SELECT") and any(t in statement for t in ("anime_library", "watch_progress")):
            reads.append(statement)

    service = SyncService(db_session)
    a, b = uuid.uuid4(), uuid.uuid4()
    keys = [str(i) for i in range(201)] + ["0"]
    request = SyncPushRequest(
        device_id=uuid.uuid4(), sync_id=uuid.uuid4(),
        library_updates=[AnimeLibrarySyncItem(anime_key=k) for k in keys],
        progress_updates=[WatchProgressSyncItem(anime_key=k, episode_key="ep") for k in keys],
    )
    await service.push_changes(b, request)
    event.listen(engine, "before_cursor_execute", count)
    try:
        result = await service.push_changes(a, request)
        assert result.accepted_library_count == result.accepted_progress_count == 202
        assert len(reads) == 4
    finally:
        event.remove(engine, "before_cursor_execute", count)
    page = await service.pull_changes(a, uuid.uuid4(), 0)
    assert len(page.library_changes) == len(page.progress_changes) == 201
