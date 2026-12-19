# V1E · Remote service audit

## Authority and query shape

FastAPI lifespan in `backend/app/main.py` optionally starts the crawler scheduler and closes providers, cache and engine. Router mounts health, auth, users, catalog, recommendations, mobile, notifications, legacy sync and journal under `/api/v1`. Keep provider IO, notifications and crawler scheduling separate from journal writes. No deployment, hosted inspection, live credentials or production data.

- `api/v1/account_sync_auth.py` reads unverified claims for routing only. Firebase verifies including revocation off-loop, Supabase checks matching HTTPS issuer through user endpoint with 5 s timeout and redirects disabled, local JWT checks signature, issuer, audience, required claims, session and user. Preserve distinct provider/issuer/subject keys. Profile local verification separately from provider latency. No authentication cache shortcuts.
- `db/session.py` uses SQLAlchemy AsyncSession per request, rollback on exceptions, close in finally, explicit commits. PostgreSQL asyncpg defaults pool 10 + 5 overflow **per process**, timeout 30 s, recycle 1800 s, pre-ping. Total worker and scheduler connection demand must fit managed capacity plus migration/admin reserve. Inspect actual deployment override and pooler mode before changes.
- `/account-sync/{push,pull,state,erase}`. Streaming body cap 1 MiB, Pydantic schema v1, 1–200 mutations, entity, key, intent, payload and privacy checks. Invalid body 422, oversized 413. Transaction advisory owner lock and row lock serialize writes. Batch preload operation IDs and compound record keys, check fingerprints and generations, append revisions and acknowledgements, commit once. Pull by owner, category and ordered revision after cursor, up to 200 plus lookahead. Android handles lost replies with idempotent replay. No reading events or projected tastes.
- `services/sync_service.py` separately locks legacy user stream. Push loops over library and progress records with individual `db.get` at lines 96 and 139. Distinct cold keys can cause O(N) round trips under lock. Pull unions version windows, then reads changed models. Preserve version boundaries and legacy Supabase authority. Do not merge feedback and journal ownership.

## Measurements

`tests/benchmark_account_sync.py` uses local in-process ASGI, fixture principal, temporary file SQLite, generated episode checkpoints and 200 per batch. Includes encoding, validation, ORM, response parsing and application traffic. Excludes provider auth, HTTP framing and WAN. One run per size, no percentile claims. Python dotenv emitted parse warnings. Benchmark overrides DB and identity explicitly. No configuration edits.

|Records|Push s / records per s|Duplicate retry s|Restore s / pages|Application bytes|Process peak MiB|
|---:|---:|---:|---:|---:|---:|
|1000|0.803 / 1245.7|0.275|0.160 / 5|1088238|105.5|
|10000|8.698 / 1149.7|5.419|2.768 / 50|11002273|113.1|

All applied, all retries duplicate, all changes restored. RSS is cumulative high water. [Benchmark commands](PERFORMANCE_BASELINE.md). From backend, `DATABASE_URL=sqlite+aiosqlite:///:memory: .venv/bin/python -m pytest -q tests/test_account_sync.py tests/test_account_sync_auth.py tests/test_account_sync_ytie_schema.py tests/test_sync_stream.py` passed 15 tests.

**Disposable PostgreSQL 16.16**. Alembic 0001–0003, three journal and legacy concurrency checks passed. One synthetic owner, 100k narrow change rows, warm buffers, cursor 50000. Progress-only pulled 201 rows with ix_account_sync_owner_category_revision in 0.201 ms, 33 hits. Two categories used account_sync_changes_pkey in 0.274 ms, 7 hits. No index addition justified by these plans. Tiny JSON, no concurrent writers during EXPLAIN. These are individual server plans, not API throughput or production P95.

Run in a subshell from root with local Docker, cached image and isolated test settings. Only the newly created container is removed.

```bash
(
set -eu
cd backend
export POSTGRES_PASSWORD="$(openssl rand -hex 24)"
id=$(docker run --pull=never --rm -d -p 127.0.0.1::5432 -e POSTGRES_PASSWORD -e POSTGRES_DB=remediation postgres:16-alpine)
trap 'docker rm -f "$id" >/dev/null' EXIT
for i in $(seq 1 30); do docker exec "$id" pg_isready -h 127.0.0.1 -U postgres -d remediation >/dev/null && break; sleep 1; done
port=$(docker port "$id" 5432/tcp | cut -d: -f2)
export DATABASE_URL="postgresql+asyncpg://postgres:$POSTGRES_PASSWORD@127.0.0.1:$port/remediation"
export DATABASE_MIGRATION_URL="$DATABASE_URL" ACCOUNT_SYNC_TEST_POSTGRES_URL="$DATABASE_URL" YAKUSOKU_TEST_POSTGRES_URL="$DATABASE_URL" DB_SCHEMA=yakusoku_auth ENVIRONMENT=test
.venv/bin/python -m alembic upgrade head
.venv/bin/python -m pytest -q tests/test_account_sync_postgres.py tests/test_sync_postgres.py
docker exec -i "$id" psql -X -v ON_ERROR_STOP=1 -U postgres -d remediation <<'SQL'
SHOW server_version;
SET search_path=yakusoku_auth;
BEGIN;
INSERT INTO account_sync_changes(owner_id,revision,category,entity,key,scope,generation,scope_generation,intent,payload)
SELECT 'synthetic',i,case when i%10=0 then 'progress' else 'library' end,'fixture',i::text,'',0,0,'upsert','{}'::json FROM generate_series(1,100000) i;
ANALYZE account_sync_changes;
EXPLAIN (ANALYZE,BUFFERS) SELECT * FROM account_sync_changes WHERE owner_id='synthetic' AND revision>50000 AND category IN ('progress') ORDER BY revision LIMIT 201;
EXPLAIN (ANALYZE,BUFFERS) SELECT * FROM account_sync_changes WHERE owner_id='synthetic' AND revision>50000 AND category IN ('progress','library') ORDER BY revision LIMIT 201;
ROLLBACK;
SQL
)
```

## V6 experiment order

1. Repeat with synthetic narrow and near-limit payloads, 1/20/100/200 records, 1/4/16 clients, shared and independent owners. After warmup collect ≥100 requests/cell. Measure completed records/s, P50/P95, error/retry counts, CPU, RSS, event-loop lag, pool checkout, advisory wait and transaction duration. Profile JSON validation, digest construction, ORM and response serialization separately. Keep only aggregate diagnostics.
2. Count SQL statements and inspect EXPLAIN ANALYZE BUFFERS on isolated data for sparse categories, late cursors, initial restore, scope/erase and timeline dependencies. Include dead tuples and cold reads. Inspect `account_sync.py` dependent record loop per deleted session and unpaged erase path. Validate lock ordering, cascade correctness and concurrent replay before optimizing. Do not extend transactions around provider IO.
3. First compare bounded compound key prefetch for legacy sync against current lookup loops, preserving in-batch duplicate ordering, tombstones and conflict rules. Consider indexes only with demonstrated plan and write-cost improvement. Check connection waits before resizing. Reuse async clients only with isolated auth headers and lifecycle cleanup.
4. Retain Python. If a pure transform dominates CPU after SQL and serialization fixes, compare a bounded in-process extension with buffer copy and GIL costs included. No separate service justified. Require same response/status/cursors, retry and deletion semantics, no tail or isolation regression. Deployment remains separately authorized under the [runbook](../design/cinematic-noir-evolution/PRODUCTION_DEPLOYMENT_RUNBOOK.md).

[V6 results](V6_PERFORMANCE_COMPARISON.md) supersede the proposed experiments for measured paths. See the [execution audit](V6_BACKEND_EXECUTION_AUDIT.md) for remaining risks.
