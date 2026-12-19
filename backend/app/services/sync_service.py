from datetime import datetime, timezone
from typing import List, Optional, Tuple
import uuid
import hashlib
from itertools import batched
from sqlalchemy import func, select, text, tuple_, union
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.sync import (
    AnimeLibraryRecord,
    SyncStateRecord,
    UserPreferencesRecord,
    WatchProgressRecord,
)
from app.schemas.sync import (
    AnimeLibrarySyncItem,
    SyncConflictItem,
    SyncPullResponse,
    SyncPushRequest,
    SyncPushResponse,
    SyncStateResponse,
    UserPreferencesSyncItem,
    WatchProgressSyncItem,
)


def as_utc(value: datetime) -> datetime:
    # Legacy clients/tests may supply naive values. Their contract is UTC, never
    # server-local time; PostgreSQL normally already returns aware timestamps.
    return value.replace(tzinfo=timezone.utc) if value.tzinfo is None else value.astimezone(timezone.utc)


class SyncService:
    def __init__(self, db: AsyncSession):
        self.db = db

    async def _lock_user_stream(self, user_id: uuid.UUID) -> None:
        # Transaction-scoped, process-independent lock. Acquire BEFORE creating
        # device rows or reading the version head; commit/rollback releases it.
        if self.db.get_bind().dialect.name == "postgresql":
            key = int.from_bytes(hashlib.sha256(b"yakusoku-sync:" + user_id.bytes).digest()[:8], "big", signed=True)
            await self.db.execute(text("SELECT pg_advisory_xact_lock(:key)"), {"key": key})

    async def get_or_create_device_state(
        self, user_id: uuid.UUID, device_id: uuid.UUID, device_name: Optional[str] = None
    ) -> SyncStateRecord:
        state = await self.db.get(SyncStateRecord, (user_id, device_id), populate_existing=True)
        if state is None:
            now = datetime.now(timezone.utc)
            state = SyncStateRecord(
                user_id=user_id,
                device_id=device_id,
                device_name=device_name,
                sync_version=0,
                last_synced_at=None,
                updated_at=now,
            )
            self.db.add(state)
            await self.db.flush()
        return state

    async def push_changes(
        self, user_id: uuid.UUID, request: SyncPushRequest
    ) -> SyncPushResponse:
        await self._lock_user_stream(user_id)
        now = datetime.now(timezone.utc)
        sync_state = await self.get_or_create_device_state(
            user_id, request.device_id, request.device_name
        )

        # Idempotency check: if exact sync_id was already applied, return existing version
        if sync_state.last_sync_id == request.sync_id:
            return SyncPushResponse(
                sync_id=request.sync_id,
                server_version=sync_state.sync_version,
                server_timestamp=sync_state.updated_at,
                accepted_library_count=len(request.library_updates),
                accepted_progress_count=len(request.progress_updates),
                accepted_preferences=request.preference_updates is not None,
                conflicts=[],
            )

        # Advance server sync version monotonically
        max_ver_stmt = select(func.max(SyncStateRecord.sync_version)).where(
            SyncStateRecord.user_id == user_id
        )
        current_max = (await self.db.execute(max_ver_stmt)).scalar() or 0
        new_version = max(current_max, sync_state.sync_version) + 1

        conflicts: List[SyncConflictItem] = []
        accepted_lib = 0
        accepted_prog = 0
        accepted_pref = False

        # 1. Reconcile Library Updates
        library = {}
        for keys in batched(dict.fromkeys(item.anime_key for item in request.library_updates), 200):
            rows = await self.db.scalars(select(AnimeLibraryRecord).where(
                AnimeLibraryRecord.user_id == user_id, AnimeLibraryRecord.anime_key.in_(keys)
            ).execution_options(populate_existing=True))
            library.update((row.anime_key, row) for row in rows)
        for item in request.library_updates:
            rec = library.get(item.anime_key)
            if rec is None:
                rec = AnimeLibraryRecord(
                    user_id=user_id,
                    anime_key=item.anime_key,
                    status=item.status,
                    is_favorite=item.is_favorite,
                    personal_rating=item.personal_rating,
                    notes=item.notes,
                    version=new_version,
                    is_deleted=item.is_deleted,
                    added_at=now,
                    updated_at=now,
                )
                self.db.add(rec)
                library[item.anime_key] = rec
                accepted_lib += 1
            else:
                # Conflict resolution: version precedence and explicit user intent
                if item.client_version >= rec.version or (
                    item.client_updated_at and as_utc(item.client_updated_at) >= as_utc(rec.updated_at)
                ):
                    rec.status = item.status
                    rec.is_favorite = item.is_favorite
                    if item.personal_rating is not None:
                        rec.personal_rating = item.personal_rating
                    if item.notes is not None:
                        rec.notes = item.notes
                    rec.is_deleted = item.is_deleted
                    rec.version = new_version
                    rec.updated_at = now
                    accepted_lib += 1
                else:
                    conflicts.append(
                        SyncConflictItem(
                            entity_type="library",
                            key=item.anime_key,
                            reason="Stale library update rejected in favor of newer server version",
                            server_value={"status": rec.status, "version": rec.version},
                        )
                    )

        # 2. Reconcile Watch Progress Updates
        progress = {}
        pairs = dict.fromkeys((item.anime_key, item.episode_key) for item in request.progress_updates)
        for keys in batched(pairs, 200):
            rows = await self.db.scalars(select(WatchProgressRecord).where(
                WatchProgressRecord.user_id == user_id,
                tuple_(WatchProgressRecord.anime_key, WatchProgressRecord.episode_key).in_(keys),
            ).execution_options(populate_existing=True))
            progress.update(((row.anime_key, row.episode_key), row) for row in rows)
        for item in request.progress_updates:
            rec = progress.get((item.anime_key, item.episode_key))
            item_watched_at = as_utc(item.last_watched_at or now)

            if rec is None:
                rec = WatchProgressRecord(
                    user_id=user_id,
                    anime_key=item.anime_key,
                    episode_key=item.episode_key,
                    progress_seconds=item.progress_seconds,
                    duration_seconds=item.duration_seconds,
                    completed=item.completed,
                    version=new_version,
                    is_deleted=item.is_deleted,
                    last_watched_at=item_watched_at,
                    updated_at=now,
                )
                self.db.add(rec)
                progress[item.anime_key, item.episode_key] = rec
                accepted_prog += 1
            else:
                # Completion Protection Rule: Do not allow stale incomplete to overwrite completed
                if rec.completed and not item.completed:
                    if item.client_version > rec.version and item_watched_at > as_utc(rec.last_watched_at):
                        rec.completed = False
                        rec.progress_seconds = item.progress_seconds
                        rec.version = new_version
                        rec.last_watched_at = item_watched_at
                        rec.updated_at = now
                    else:
                        conflicts.append(
                            SyncConflictItem(
                                entity_type="progress",
                                key=f"{item.anime_key}:{item.episode_key}",
                                reason="Episode completion preserved; stale incomplete position rejected",
                                server_value={"completed": True, "version": rec.version},
                            )
                        )
                        continue

                # Progress Monotonicity & Intent Rule
                if item.progress_seconds >= rec.progress_seconds or item_watched_at >= as_utc(rec.last_watched_at):
                    rec.progress_seconds = item.progress_seconds
                    if item.duration_seconds is not None:
                        rec.duration_seconds = item.duration_seconds
                    rec.completed = item.completed or rec.completed
                    rec.is_deleted = item.is_deleted
                    rec.last_watched_at = item_watched_at
                    rec.version = new_version
                    rec.updated_at = now
                    accepted_prog += 1
                else:
                    conflicts.append(
                        SyncConflictItem(
                            entity_type="progress",
                            key=f"{item.anime_key}:{item.episode_key}",
                            reason="Older playback position ignored in favor of higher existing progress",
                            server_value={"progress_seconds": rec.progress_seconds},
                        )
                    )

        # 3. Reconcile User Preferences
        if request.preference_updates:
            pref_item = request.preference_updates
            pref_rec = await self.db.get(UserPreferencesRecord, user_id)
            if pref_rec is None:
                pref_rec = UserPreferencesRecord(
                    user_id=user_id,
                    theme=pref_item.theme or "system",
                    preferred_language=pref_item.preferred_language,
                    preferred_audio=pref_item.preferred_audio,
                    autoplay=pref_item.autoplay if pref_item.autoplay is not None else True,
                    version=new_version,
                    updated_at=now,
                )
                self.db.add(pref_rec)
                accepted_pref = True
            else:
                if pref_item.client_version >= pref_rec.version or (
                    pref_item.client_updated_at and as_utc(pref_item.client_updated_at) >= as_utc(pref_rec.updated_at)
                ):
                    if pref_item.theme is not None:
                        pref_rec.theme = pref_item.theme
                    if pref_item.preferred_language is not None:
                        pref_rec.preferred_language = pref_item.preferred_language
                    if pref_item.preferred_audio is not None:
                        pref_rec.preferred_audio = pref_item.preferred_audio
                    if pref_item.autoplay is not None:
                        pref_rec.autoplay = pref_item.autoplay
                    pref_rec.version = new_version
                    pref_rec.updated_at = now
                    accepted_pref = True
                else:
                    conflicts.append(
                        SyncConflictItem(
                            entity_type="preferences",
                            key="user_preferences",
                            reason="Stale preferences rejected in favor of newer server version",
                        )
                    )

        # Commit device sync state
        sync_state.sync_version = new_version
        sync_state.last_sync_id = request.sync_id
        sync_state.last_synced_at = now
        sync_state.updated_at = now
        if request.device_name:
            sync_state.device_name = request.device_name

        await self.db.commit()

        return SyncPushResponse(
            sync_id=request.sync_id,
            server_version=new_version,
            server_timestamp=now,
            accepted_library_count=accepted_lib,
            accepted_progress_count=accepted_prog,
            accepted_preferences=accepted_pref,
            conflicts=conflicts,
        )

    async def pull_changes(
        self, user_id: uuid.UUID, device_id: uuid.UUID, since_version: int, limit: int = 200
    ) -> SyncPullResponse:
        await self._lock_user_stream(user_id)
        now = datetime.now(timezone.utc)
        sync_state = await self.get_or_create_device_state(user_id, device_id)

        versions = union(*[
            select(model.version.label("version")).where(model.user_id == user_id, model.version > since_version)
            for model in (AnimeLibraryRecord, WatchProgressRecord, UserPreferencesRecord)
        ]).subquery()
        page_versions = list((await self.db.execute(
            select(versions.c.version).order_by(versions.c.version).limit(limit + 1)
        )).scalars())
        has_more = len(page_versions) > limit
        boundary = page_versions[limit - 1] if has_more else (page_versions[-1] if page_versions else since_version)
        lib_records = (await self.db.execute(select(AnimeLibraryRecord).where(
            AnimeLibraryRecord.user_id == user_id,
            AnimeLibraryRecord.version > since_version,
            AnimeLibraryRecord.version <= boundary,
        ).order_by(AnimeLibraryRecord.version))).scalars().all()

        library_changes = [
            AnimeLibrarySyncItem(
                anime_key=r.anime_key,
                status=r.status,
                is_favorite=r.is_favorite,
                personal_rating=r.personal_rating,
                notes=r.notes,
                client_version=r.version,
                is_deleted=r.is_deleted,
                client_updated_at=r.updated_at,
            )
            for r in lib_records
        ]

        # Fetch watch progress changes
        prog_stmt = (
            select(WatchProgressRecord)
            .where(
                WatchProgressRecord.user_id == user_id,
                WatchProgressRecord.version > since_version,
                WatchProgressRecord.version <= boundary,
            )
            .order_by(WatchProgressRecord.version.asc())
        )
        prog_records = (await self.db.execute(prog_stmt)).scalars().all()
        progress_changes = [
            WatchProgressSyncItem(
                anime_key=r.anime_key,
                episode_key=r.episode_key,
                progress_seconds=r.progress_seconds,
                duration_seconds=r.duration_seconds,
                completed=r.completed,
                client_version=r.version,
                is_deleted=r.is_deleted,
                last_watched_at=r.last_watched_at,
            )
            for r in prog_records
        ]

        # Fetch preferences if modified
        pref_rec = await self.db.get(UserPreferencesRecord, user_id)
        preference_changes = None
        if pref_rec and since_version < pref_rec.version <= boundary:
            preference_changes = UserPreferencesSyncItem(
                theme=pref_rec.theme,
                preferred_language=pref_rec.preferred_language,
                preferred_audio=pref_rec.preferred_audio,
                autoplay=pref_rec.autoplay,
                client_version=pref_rec.version,
                client_updated_at=pref_rec.updated_at,
            )

        # Current user max version
        max_ver_stmt = select(func.max(SyncStateRecord.sync_version)).where(
            SyncStateRecord.user_id == user_id
        )
        server_version = (await self.db.execute(max_ver_stmt)).scalar() or sync_state.sync_version

        # Update last_synced_at
        sync_state.last_synced_at = now
        await self.db.commit()

        return SyncPullResponse(
            server_version=boundary if has_more else server_version,
            server_timestamp=now,
            has_more=has_more,
            library_changes=library_changes,
            progress_changes=progress_changes,
            preference_changes=preference_changes,
        )

    async def get_sync_state(
        self, user_id: uuid.UUID, device_id: uuid.UUID
    ) -> SyncStateResponse:
        await self._lock_user_stream(user_id)
        sync_state = await self.get_or_create_device_state(user_id, device_id)
        lib_count = (
            await self.db.execute(
                select(func.count()).where(
                    AnimeLibraryRecord.user_id == user_id,
                    AnimeLibraryRecord.is_deleted == False,
                )
            )
        ).scalar() or 0

        prog_count = (
            await self.db.execute(
                select(func.count()).where(
                    WatchProgressRecord.user_id == user_id,
                    WatchProgressRecord.is_deleted == False,
                )
            )
        ).scalar() or 0

        return SyncStateResponse(
            user_id=user_id,
            device_id=device_id,
            server_version=sync_state.sync_version,
            last_synced_at=sync_state.last_synced_at,
            total_library_items=lib_count,
            total_progress_items=prog_count,
        )
