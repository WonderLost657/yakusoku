"""Versioned, account-owned synchronization journal."""
from collections import defaultdict
import hashlib
import json
import math
import re
from typing import Any, Literal
from uuid import UUID
from fastapi import APIRouter, Depends, HTTPException, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel, ConfigDict, Field, ValidationError, model_validator
from sqlalchemy import and_, select, update, text, func, tuple_, or_
from sqlalchemy.dialects.postgresql import insert as pg_insert
from sqlalchemy.dialects.sqlite import insert as sqlite_insert
from sqlalchemy.ext.asyncio import AsyncSession
from app.api.v1.account_sync_auth import Principal, journal_principal
from app.db.session import get_db
from app.models.account_sync import JournalOwner, JournalRecord, JournalChange, JournalOperation
from app.schemas.account_sync_ytie import PlaybackSession, PlaybackTimeline

router = APIRouter(prefix="/account-sync", tags=["account-sync"])
ENTITIES = {"library_entry": "library", "category": "library", "membership": "library", "episode_progress": "progress", "setting": "settings", "correction": "personalization", "feedback": "personalization", "dismissal": "personalization", "history": "history", "playback_session": "history", "playback_timeline": "timeline", "behaviour_event": "behaviour", "raw_search": "raw_search", "evaluation": "evaluation", "taste_snapshot": "derived", "model_artifact": "derived"}
CATEGORIES = set(ENTITIES.values())
OBSERVATIONS = {"playback_session", "playback_timeline", "behaviour_event", "raw_search", "evaluation"}
SCOPED = {"library_entry", "membership", "episode_progress", "history", "playback_session", "playback_timeline", "behaviour_event", "raw_search", "evaluation"}
ENUMS = {"theme_mode": {"LIGHT", "DARK", "SYSTEM"}, "stream_language": {"EnglishDub", "JapaneseSub", "OtherLanguage"}, "stream_quality": {"P1080", "P720", "P480", "Any"}, "recommendation_engine": {"ORIGINAL_LEGACY", "TASTERANK_STATISTICAL", "SHADOW_EVALUATION"}, "unknown_language_policy": {"ALLOW_WITH_NEUTRAL_SCORE", "ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH", "REQUIRE_CONFIRMED_MATCH"}}
CORRECTION_SETS = {"preferredFeatureIds", "dislikedFeatureIds", "hardExcludedFeatureIds", "preferredCharacterArchetypes", "dislikedCharacterArchetypes", "preferredCharacterIds", "dislikedCharacterIds", "strictExcludedLanguages", "confirmedInferredFeatureIds"}
CORRECTION_MAPS = {"explicitAnimeRatings"}
SETTINGS = {"theme_mode": str, "preferred_audio": str, "preferred_subtitles": str, "stream_language": str, "stream_quality": str, "remember_stream_selection": bool, "autoplay": bool, "player_speed": float, "completion_threshold": float, "recommendation_diversity": float, "recommendation_engine": str, "unknown_language_policy": str, "show_personalized_reasons": bool, "recording_enabled": bool, "retention_days": int}


class Wire(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)


class LibraryPayload(Wire):
    title: str = Field(max_length=300)
    status: int = Field(ge=-(2**63), le=2**63-1)
    addedAt: int = Field(ge=0, le=2**63-1)


class CategoryPayload(Wire):
    name: str = Field(max_length=300)
    order: int = Field(ge=-(2**63), le=2**63-1)
    flags: int = Field(ge=-(2**63), le=2**63-1)
    hidden: int = Field(ge=0, le=1)


class MembershipPayload(Wire):
    pass


class ProgressPayload(Wire):
    name: str = Field(max_length=300)
    number: float = Field(allow_inf_nan=False)
    sourceOrder: int = Field(ge=-(2**63), le=2**63-1)
    seen: bool
    positionMs: int = Field(ge=0, le=2**63-1)
    durationMs: int = Field(ge=0, le=2**63-1)


class HistoryPayload(Wire):
    lastSeen: int = Field(gt=0, le=2**63-1)


PAYLOAD_MODELS = {"library_entry": LibraryPayload, "category": CategoryPayload, "membership": MembershipPayload, "episode_progress": ProgressPayload, "history": HistoryPayload, "playback_session": PlaybackSession, "playback_timeline": PlaybackTimeline}


def timeline_identity(key):
    try:
        value = json.loads(key)
        if not isinstance(value, list) or len(value) != 2 or not all(isinstance(item, str) for item in value):
            raise ValueError("invalid timeline key")
        session_id, edition = value
        if str(UUID(session_id)) != session_id or not re.fullmatch(r"edition:(?:[0-9a-f]{24}|legacy_imported)", edition) or json.dumps(value, separators=(',', ':'), ensure_ascii=False) != key:
            raise ValueError("invalid timeline identity")
        return session_id, edition
    except (ValueError, TypeError):
        raise ValueError("invalid timeline identity") from None


def correction_identity(key):
    try:
        value = json.loads(key)
        if not isinstance(value, list) or len(value) != 2 or not all(isinstance(item, str) for item in value):
            raise ValueError("invalid correction key")
        field, member = value
        if json.dumps(value, separators=(',', ':'), ensure_ascii=False) != key:
            raise ValueError("noncanonical correction key")
        if field in CORRECTION_SETS:
            if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_.:-]{0,159}", member):
                raise ValueError("invalid correction member")
        elif field in CORRECTION_MAPS:
            if not re.fullmatch(r"(?:anilist:[1-9][0-9]*|provider:-?[0-9]+:[0-9a-f]{64})", member):
                raise ValueError("rating identity is not portable")
        elif field != "playbackLanguageOverride" or member:
            raise ValueError("unsupported correction field")
        return field, member
    except (ValueError, TypeError):
        raise ValueError("invalid correction identity") from None


class Mutation(Wire):
    operationId: str = Field(min_length=36, max_length=36)
    entity: str = Field(min_length=1, max_length=64)
    key: str = Field(min_length=1, max_length=512)
    scope: str = Field(max_length=512)
    generation: int = Field(ge=0, le=2**31-1)
    scopeGeneration: int = Field(ge=0, le=2**31-1)
    baseRevision: int = Field(ge=0, le=2**63-1)
    intent: Literal["upsert", "delete", "checkpoint", "reset", "complete"]
    payload: dict[str, Any] | None

    @model_validator(mode="after")
    def validate_mutation(self):
        UUID(self.operationId)
        if self.entity not in ENTITIES or (self.entity in SCOPED and not self.scope):
            raise ValueError("unknown entity or missing scope")
        if self.entity not in SCOPED and self.scope:
            raise ValueError("unexpected scope")
        if self.entity not in PAYLOAD_MODELS and self.entity not in {"setting", "correction", "dismissal"}:
            raise ValueError("entity requires a validated payload schema")
        if (self.intent == "delete") != (self.payload is None):
            raise ValueError("delete requires null payload; other intents require an object")
        if self.intent in {"checkpoint", "reset", "complete"} and self.entity != "episode_progress":
            raise ValueError("progress intent requires episode progress")
        if self.entity == "episode_progress" and self.intent == "upsert":
            raise ValueError("episode progress requires explicit intent")
        if self.entity == "playback_session":
            if str(UUID(self.key)) != self.key:
                raise ValueError("invalid session key")
            if self.payload is not None:
                session = PlaybackSession.model_validate(self.payload)
                if session.playbackSessionId != self.key or session.canonicalAnimeKey != self.scope:
                    raise ValueError("session identity mismatch")
        elif self.entity == "playback_timeline":
            session_id, edition = timeline_identity(self.key)
            if self.payload is not None:
                timeline = PlaybackTimeline.model_validate(self.payload)
                if timeline.editionKey != edition:
                    raise ValueError("timeline edition mismatch")
        elif self.payload is not None and self.entity in PAYLOAD_MODELS:
            PAYLOAD_MODELS[self.entity].model_validate(self.payload)
        if self.entity == "correction":
            field, member = correction_identity(self.key)
            if self.payload is not None:
                if set(self.payload) != {"value"}:
                    raise ValueError("invalid correction payload")
                value = self.payload["value"]
                if field in CORRECTION_SETS and value is not True:
                    raise ValueError("invalid correction member")
                if field in CORRECTION_MAPS and (type(value) not in (int, float) or not math.isfinite(value) or not 0 <= value <= 1):
                    raise ValueError("invalid correction rating")
                if field == "playbackLanguageOverride" and value not in {"SUB", "DUB", "NO_PREFERENCE"}:
                    raise ValueError("invalid playback preference")
        if self.entity == "dismissal":
            if not re.fullmatch(r"(?:anilist|anidb)_[1-9][0-9]{0,18}", self.key):
                raise ValueError("dismissal identity is not portable")
            if self.payload is not None and self.payload != {"value": True}:
                raise ValueError("invalid dismissal")
        if self.entity == "setting":
            kind = SETTINGS.get(self.key)
            if kind is None:
                raise ValueError("unsupported setting")
            if self.payload is not None:
                value = self.payload.get("value")
                if set(self.payload) != {"value"} or (kind is float and (type(value) not in (int, float) or not math.isfinite(value))) or (kind is not float and type(value) is not kind):
                    raise ValueError("invalid setting value")
                if isinstance(value, str) and (not value or len(value) > 128):
                    raise ValueError("invalid setting string")
                if self.key in ENUMS and value not in ENUMS[self.key]:
                    raise ValueError("invalid setting option")
                if self.key == "player_speed" and not 0.25 <= value <= 5 or self.key in {"completion_threshold", "recommendation_diversity"} and not 0 <= value <= 1 or self.key == "retention_days" and not 0 <= value <= 3650:
                    raise ValueError("setting out of range")
        if self.payload is not None and self.entity != "raw_search":
            def contains_search(value):
                if isinstance(value, dict):
                    for key, child in value.items():
                        normalized = ''.join(c for c in key.lower() if c.isalnum())
                        if normalized in {"query", "search", "searchtext", "searchquery", "rawsearch", "rawquery", "normalizedquery", "normalizedsearch", "normalizedsearchtext", "normalizedsearchquery"} or contains_search(child):
                            return True
                if isinstance(value, list):
                    return any(contains_search(child) for child in value)
                return False
            if contains_search(self.payload):
                raise ValueError("search text requires raw_search category")
        return self


class Push(Wire):
    schemaVersion: int = Field(ge=1, le=1)
    deviceId: str = Field(min_length=1, max_length=128)
    mutations: list[Mutation] = Field(min_length=1, max_length=200)


class Erase(Wire):
    schemaVersion: int = Field(ge=1, le=1)
    operationId: str = Field(min_length=36, max_length=36)
    category: str
    scope: str = Field(default="", max_length=512)
    generation: int = Field(ge=0, le=2**31-1)
    scopeGeneration: int = Field(ge=0, le=2**31-1)

    @model_validator(mode="after")
    def validate_erase(self):
        UUID(self.operationId)
        if self.category not in CATEGORIES:
            raise ValueError("unknown category")
        return self


async def parse(request: Request, model):
    content = bytearray()
    async for chunk in request.stream():
        content.extend(chunk)
        if len(content) > 1024 * 1024:
            raise HTTPException(413, "Request body exceeds 1 MiB")
    try:
        return model.model_validate_json(content)
    except (ValidationError, ValueError):
        raise HTTPException(422, "Invalid or incompatible account sync request") from None


def owner_id(principal):
    return hashlib.sha256(json.dumps([principal.provider, principal.issuer, principal.subject], separators=(',', ':'), ensure_ascii=True).encode()).hexdigest()


async def locked_owner(db, principal):
    identity = owner_id(principal)
    dialect = db.bind.dialect.name
    if dialect == "postgresql":
        lock = int(identity[:16], 16)
        if lock >= 2**63:
            lock -= 2**64
        await db.execute(text("SELECT pg_advisory_xact_lock(:key)"), {"key": lock})
        insert = pg_insert
    elif dialect == "sqlite":
        insert = sqlite_insert
    else:
        raise HTTPException(503, "Unsupported journal database")
    await db.execute(insert(JournalOwner).values(id=identity, provider=principal.provider, issuer=principal.issuer, subject=principal.subject, revision=0, generations={}, scope_generations={}).on_conflict_do_nothing(index_elements=["id"]))
    return (await db.execute(select(JournalOwner).where(JournalOwner.id == identity).with_for_update())).scalar_one()


def fingerprint(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(',', ':'), ensure_ascii=True, allow_nan=False).encode()).hexdigest()


async def previous(db, owner, operation, digest):
    old = await db.get(JournalOperation, (owner.id, operation))
    if old and old.digest != digest:
        raise HTTPException(409, "Operation ID already used for different content")
    return old


def ack(operation, revision, status):
    return {"operationId": operation, "revision": revision, "status": status}


def generations(owner, category, scope):
    return owner.generations.get(category, 0), owner.scope_generations.get(category, {}).get(scope, 0) if scope else 0


def add_change(db, owner, entity, key, scope, generation, scope_generation, intent, payload, category):
    owner.revision += 1
    db.add(JournalChange(owner_id=owner.id, revision=owner.revision, category=category, entity=entity, key=key, scope=scope, generation=generation, scope_generation=scope_generation, intent=intent, payload=payload))


def timeline_parent_matches(mutation, records):
    session_id, edition = timeline_identity(mutation.key)
    parent = records.get(("playback_session", session_id))
    return bool(parent and parent.intent != "delete" and parent.scope == mutation.scope and parent.payload and
                parent.payload.get("editionKey") == edition and parent.payload.get("episodeKey") == mutation.payload.get("episodeKey"))


async def scrub_timeline(db, owner, record):
    await db.execute(update(JournalChange).where(JournalChange.owner_id == owner.id, JournalChange.entity == "playback_timeline", JournalChange.key == record.key).values(payload=None, intent="delete"))
    for pending in db.new:
        if isinstance(pending, JournalChange) and pending.entity == "playback_timeline" and pending.key == record.key:
            pending.payload, pending.intent = None, "delete"


async def tombstone_timeline(db, owner, record):
    await scrub_timeline(db, owner, record)
    generation, scope_generation = generations(owner, "timeline", record.scope)
    add_change(db, owner, "playback_timeline", record.key, record.scope, generation, scope_generation, "delete", None, "timeline")
    record.revision, record.generation, record.scope_generation = owner.revision, generation, scope_generation
    record.base_revision, record.intent, record.payload = owner.revision, "delete", None


@router.post("/push")
async def push(request: Request, principal: Principal = Depends(journal_principal), db: AsyncSession = Depends(get_db)):
    body = await parse(request, Push)
    owner = await locked_owner(db, principal)
    operation_ids = {mutation.operationId for mutation in body.mutations}
    operations = {row.operation_id: row for row in (await db.execute(
        select(JournalOperation).where(JournalOperation.owner_id == owner.id, JournalOperation.operation_id.in_(operation_ids))
    )).scalars()}
    # Replays still pass the digest check below, but need no current record or fence.
    pending = [m for m in body.mutations if m.operationId not in operations]
    keys = defaultdict(set)
    for mutation in pending:
        keys[mutation.entity].add(mutation.key)
        if mutation.entity == "playback_timeline":
            keys["playback_session"].add(timeline_identity(mutation.key)[0])
    records = {}
    if keys:
        rows = await db.scalars(select(JournalRecord).where(
            JournalRecord.owner_id == owner.id,
            or_(*(and_(JournalRecord.entity == entity, JournalRecord.key.in_(values))
                  for entity, values in keys.items())),
        ))
        records = {(row.entity, row.key): row for row in rows}
    deleted_sessions = {m.key for m in pending if m.entity == "playback_session" and m.intent == "delete"}
    if deleted_sessions:
        dependent = (await db.execute(select(JournalRecord).where(
            JournalRecord.owner_id == owner.id, JournalRecord.entity == "playback_timeline",
            or_(*(JournalRecord.key.like('["' + session_id + '",%') for session_id in deleted_sessions)),
        ))).scalars()
        records.update({(row.entity, row.key): row for row in dependent})
    fence_keys = set()
    for mutation in pending:
        category = ENTITIES[mutation.entity]
        if any(generations(owner, category, mutation.scope)):
            fence_keys.add((category, ""))
            fence_keys.add((category, mutation.scope))
    fences = {}
    if fence_keys:
        rows = await db.execute(select(JournalChange.category, JournalChange.scope, func.max(JournalChange.revision)).where(
            JournalChange.owner_id == owner.id, JournalChange.entity == "erase",
            tuple_(JournalChange.category, JournalChange.scope).in_(fence_keys),
        ).group_by(JournalChange.category, JournalChange.scope))
        fences = {(category, scope): revision for category, scope, revision in rows}
    result = []
    for mutation in body.mutations:
        data = mutation.model_dump()
        digest = fingerprint({"kind": "push", **data})
        old = operations.get(mutation.operationId)
        if old and old.digest != digest:
            raise HTTPException(409, "Operation ID already used for different content")
        if old:
            result.append(ack(mutation.operationId, old.revision, "duplicate" if old.status == "applied" else old.status))
            continue
        category = ENTITIES[mutation.entity]
        generation, scope_generation = generations(owner, category, mutation.scope)
        record = records.get((mutation.entity, mutation.key))
        status = "applied"
        if (mutation.generation, mutation.scopeGeneration) != (generation, scope_generation):
            status = "stale_generation"
        elif record and record.scope != mutation.scope:
            status = "conflict"
        elif mutation.entity == "playback_session" and mutation.intent != "delete" and record and record.intent != "delete" and record.payload and any(record.payload.get(field) != mutation.payload.get(field) for field in ("canonicalAnimeKey", "episodeKey", "editionKey")):
            status = "conflict"
        elif mutation.entity == "playback_timeline" and mutation.intent != "delete" and not timeline_parent_matches(mutation, records):
            status = "conflict"
        elif record and mutation.baseRevision > record.revision:
            status = "conflict"
        elif record and mutation.entity in OBSERVATIONS and record.intent == mutation.intent and record.payload == mutation.payload:
            status = "duplicate"
        elif record and mutation.baseRevision != record.revision:
            if record.intent == "delete" or mutation.baseRevision > record.revision:
                status = "conflict"
            elif mutation.intent == "delete":
                pass
            elif mutation.entity == "episode_progress" and mutation.intent in {"reset", "complete"} and record.intent == "checkpoint" and record.base_revision == mutation.baseRevision:
                pass
            else:
                status = "conflict"
        elif not record:
            fence = max(fences.get((category, ""), 0), fences.get((category, mutation.scope), 0))
            if mutation.baseRevision < fence or mutation.baseRevision > owner.revision:
                status = "conflict"
        revision = record.revision if record else owner.revision
        if status == "applied":
            add_change(db, owner, mutation.entity, mutation.key, mutation.scope, generation, scope_generation, mutation.intent, mutation.payload, category)
            revision = owner.revision
            if record is None:
                record = JournalRecord(owner_id=owner.id, entity=mutation.entity, key=mutation.key)
                db.add(record)
                records[(mutation.entity, mutation.key)] = record
            record.scope, record.revision, record.generation, record.scope_generation, record.intent, record.payload, record.base_revision = mutation.scope, revision, generation, scope_generation, mutation.intent, mutation.payload, mutation.baseRevision
            if mutation.entity == "playback_timeline" and mutation.intent == "delete":
                await scrub_timeline(db, owner, record)
            if mutation.entity == "playback_session" and mutation.intent == "delete":
                for (entity, key), dependent in list(records.items()):
                    if entity == "playback_timeline" and dependent.scope == mutation.scope and timeline_identity(key)[0] == mutation.key and dependent.intent != "delete":
                        await tombstone_timeline(db, owner, dependent)
        operation = JournalOperation(owner_id=owner.id, operation_id=mutation.operationId, digest=digest, revision=revision, status=status)
        db.add(operation)
        operations[mutation.operationId] = operation
        result.append(ack(mutation.operationId, revision, status))
    await db.commit()
    return JSONResponse({"schemaVersion": 1, "acknowledgements": result})


@router.post("/erase")
async def erase(request: Request, principal: Principal = Depends(journal_principal), db: AsyncSession = Depends(get_db)):
    body = await parse(request, Erase)
    owner = await locked_owner(db, principal)
    digest = fingerprint({"kind": "erase", **body.model_dump()})
    old = await previous(db, owner, body.operationId, digest)
    if old:
        return ack(body.operationId, old.revision, "duplicate" if old.status == "applied" else old.status)
    generation, scope_generation = generations(owner, body.category, body.scope)
    if (body.generation, body.scopeGeneration) != (generation, scope_generation):
        db.add(JournalOperation(owner_id=owner.id, operation_id=body.operationId, digest=digest, revision=owner.revision, status="stale_generation"))
        await db.commit()
        return ack(body.operationId, owner.revision, "stale_generation")
    if body.scope:
        all_scopes = dict(owner.scope_generations)
        category_scopes = dict(all_scopes.get(body.category, {}))
        category_scopes[body.scope] = scope_generation + 1
        all_scopes[body.category] = category_scopes
        owner.scope_generations = all_scopes
        scope_generation += 1
    else:
        all_generations = dict(owner.generations)
        all_generations[body.category] = generation + 1
        owner.generations = all_generations
        generation += 1
    if body.category == "history":
        dependent_query = select(JournalRecord).where(JournalRecord.owner_id == owner.id, JournalRecord.entity == "playback_timeline")
        if body.scope:
            dependent_query = dependent_query.where(JournalRecord.scope == body.scope)
        for dependent in (await db.execute(dependent_query)).scalars():
            if dependent.intent == "delete":
                await scrub_timeline(db, owner, dependent)
            else:
                await tombstone_timeline(db, owner, dependent)
    entities = [entity for entity, category in ENTITIES.items() if category == body.category]
    records = update(JournalRecord).where(JournalRecord.owner_id == owner.id, JournalRecord.entity.in_(entities))
    changes = update(JournalChange).where(JournalChange.owner_id == owner.id, JournalChange.category == body.category, JournalChange.entity != "erase")
    if body.scope:
        records = records.where(JournalRecord.scope == body.scope)
        changes = changes.where(JournalChange.scope == body.scope)
    await db.execute(changes.values(payload=None, intent="delete"))
    add_change(db, owner, "erase", body.category, body.scope, generation, scope_generation, "erase", None, body.category)
    await db.execute(records.values(payload=None, intent="delete", revision=owner.revision, generation=generation, scope_generation=scope_generation))
    db.add(JournalOperation(owner_id=owner.id, operation_id=body.operationId, digest=digest, revision=owner.revision, status="applied"))
    await db.commit()
    return ack(body.operationId, owner.revision, "applied")


@router.get("/state")
async def state(principal: Principal = Depends(journal_principal), db: AsyncSession = Depends(get_db)):
    owner = await db.get(JournalOwner, owner_id(principal))
    return {"schemaVersion": 1, "revision": owner.revision if owner else 0, "generations": owner.generations if owner else {}, "scopeGenerations": owner.scope_generations if owner else {}}


@router.get("/pull")
async def pull(afterRevision: int = 0, limit: int = 200, categories: str = "", principal: Principal = Depends(journal_principal), db: AsyncSession = Depends(get_db)):
    selected = categories.split(',') if categories else []
    if not 0 <= afterRevision <= 2**63-1 or not 1 <= limit <= 200 or not selected or len(set(selected)) != len(selected) or any(c not in CATEGORIES for c in selected):
        raise HTTPException(422, "Invalid account sync cursor, limit, or categories")
    rows = (await db.execute(select(JournalChange).where(JournalChange.owner_id == owner_id(principal), JournalChange.revision > afterRevision, JournalChange.category.in_(selected)).order_by(JournalChange.revision).limit(limit + 1))).scalars().all()
    page = rows[:limit]
    return JSONResponse({"schemaVersion": 1, "changes": [{"entity": row.entity, "key": row.key, "scope": row.scope, "generation": row.generation, "scopeGeneration": row.scope_generation, "revision": row.revision, "intent": row.intent, "payload": row.payload} for row in page], "nextRevision": page[-1].revision if page else afterRevision, "hasMore": len(rows) > limit})
