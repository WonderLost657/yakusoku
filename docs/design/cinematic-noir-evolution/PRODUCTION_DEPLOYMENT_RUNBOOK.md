# Production deployment runbook

**Authorization required.** No production commands were run during Stage H or Stage M5 (`54e47830e`). Backend deployment applies only to anime account sync (`#0027`), keeping `#0032` feedback provenance deferred and manga/reading state strictly local. Obtain owner approval and complete physical-device acceptance (Sections A–J of [PHYSICAL_DEVICE_ACCEPTANCE.md](PHYSICAL_DEVICE_ACCEPTANCE.md)) before any hosted access, backup, DDL, grants, secrets, deployment, traffic changes, account tests and rollback. Rehearse on an isolated clone first. Never run pytest, fixture SQL or benchmarks against hosted customer data.

## 1. Preconditions and recovery point

- Record current image digest, Git revision, Alembic revision, provider projects, DB roles, API origin, quota, restore point and responsible operator. Confirm TLS, monitoring, maintenance window, write freeze and recovery objectives. Take a managed snapshot with point-in-time recovery. Save schema, grants, policies and functions as well as data. Restore into an isolated DB, compare counts and verify test logins before proceeding.
- FastAPI uses managed PostgreSQL. The private journal is in yakusoku_auth. Legacy /api/v1/sync uses public library, progress and preference tables. Supabase Auth and its owner-scoped feedback RPC remain separate from Firebase. See [authority and wire schema](../../../PHASE_4_SYNC_ARCHITECTURE.md). Never join accounts by email.
- Provision server secrets through the host secret manager. Set ENVIRONMENT=production, DEBUG=false, DEV_ALLOW_HTTP=false, a unique random JWT_SECRET_KEY of at least 32 characters, matching JWT_ISSUER and JWT_AUDIENCE, DB_SCHEMA=yakusoku_auth, DATABASE_URL (least-privilege postgresql+asyncpg over TLS), restricted CORS_ORIGINS and explicit crawler settings. Supply DATABASE_MIGRATION_URL only to the migration job. Confirm pool size across replicas. Use REDIS_ENABLED=false unless an isolated protected cache and REDIS_URL are configured.
- Set FIREBASE_PROJECT_ID and server-only Application Default Credentials with revocation-check access. Confirm Android Firebase project, package and signing certificate. Set SUPABASE_URL to the approved HTTPS origin, SUPABASE_ANON_KEY and any server-side legacy verification secret required by the configured auth path. No service-role or signing keys in Android. Verify actual Android journal origin (default https://api.yakusoku.app), TLS and provider redirects before connecting a device. Disable request-body and authorization logging at the proxy.

## 2. Stage and migrate

Run from repository root using approved environment injection. Use the same pinned source for rehearsal and deployment. Build from a clean tree without local secrets. The commands below show the Docker host path. Use equivalent managed jobs when the service runs under an orchestrator.

```sh
docker build -t yakusoku-api:"$REV" backend
cd backend
python3 -m venv /tmp/yakusoku-migrate
. /tmp/yakusoku-migrate/bin/activate
python -m pip install -r requirements.txt
python -m alembic heads
python -m alembic current
python -m alembic history
```

1. Expect head 0003. Verify existing Supabase auth schema, roles, public legacy tables and deployment ledger. Stop on unknown revisions, missing baselines or schema drift. Never stamp an existing schema blindly. Do not replay the whole Supabase directory. The reconciliation script includes destructive drops. Legacy prerequisites must be reconciled from the project's verified baseline before cutover.
2. Use the dedicated migration role. Apply `python -m alembic upgrade 0003` once. Verify `python -m alembic current`. Order is 0001 auth, 0002 catalog, 0003 journal. Check owner uniqueness, revision indexes and all four account_sync tables (owners, records, changes, operations). Confirm existing counts and foreign keys.
3. Review the separate feedback SQL against the installed definitions. For a compatible schema apply `psql "$MIGRATION_PSQL_DSN" -X -v ON_ERROR_STOP=1 --single-transaction -f ../supabase/migrations/20261113_feedback_taste_sync.sql` using protected libpq credentials. For a previously applied file use the approved function replacement and grants under change control. This revision supplies explicit profile defaults for ORM-created tables. Verify auth.uid(), ownership policies, RLS, table grants and RPC execution as authenticated and anonymous roles. Reject missing owner constraints or public access. Keep private schema outside PostgREST. Revoke public, anon and authenticated access to journal tables. Grant only needed schema usage, table DML and sequence rights to runtime. Test as runtime, never solely as owner.
4. Run the read-only schema check with **runtime** settings and no migration credentials.

```sh
python - <<'PY'
import asyncio
from app.db.session import engine
from app.db.schema_check import missing_schema_objects
async def check():
    async with engine.connect() as conn:
        missing = await missing_schema_objects(conn)
        if missing:
            raise SystemExit(missing)
    await engine.dispose()
asyncio.run(check())
PY
```

## 3. Canary and verification

Start a separate instance with approved runtime injection, including ADC via workload identity or protected mount. Example for a host with a protected runtime environment file and workload identity:

```sh
docker run -d --name yakusoku-canary --env-file "$RUNTIME_ENV" -p 127.0.0.1:18000:8000 yakusoku-api:"$REV"
for path in health/live health/ready health; do curl -fsS "http://127.0.0.1:18000/$path" || exit 1; done
curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:18000/api/v1/account-sync/state
```

Expect 200 and connected DB, then unauthenticated denial. Verify the same through the HTTPS gateway. Confirm old clients still use legacy sync and feedback. With isolated accounts check Firebase revoked/expired/wrong-project rejection, Supabase user verification and provider separation. Exercise schema 1 state, push, pull and erase using the app. Require invalid types and unsupported versions to fail safely. Check partial retry, duplicate operation, stale revision, category consent, tombstones, reconstruction and generation fences with [device acceptance C](PHYSICAL_DEVICE_ACCEPTANCE.md#c-after-authorized-deployment). Keep #0027 open until recorded.

Promote only after approval and successful smoke checks. Monitor 401/403, 5xx, DB lock time, connection saturation, replication lag, queue age, duplicate rate and quota without logging payloads. Redis is optional. Learned ranking and #0032 are deferred.

## 4. Abort and recover

On ownership failure, data loss, unexplained count mismatch, replay divergence or sustained errors, freeze writes and remove canary traffic. Preserve audit times, cursors and affected operation IDs securely. Route to the previous compatible image and secret versions. Keep additive tables in place. **Downgrading 0003 drops journal data.** Do not downgrade populated databases or reset device cursors. For corruption restore to a separate instance at the verified point, reconcile later writes, deletions and erasure generations, then repeat role, count and device checks before an approved switch. Rotate exposed secrets through the provider and invalidate affected sessions. Record the final revision and recovery evidence.

## V6 backend compatibility gate

Apply sections 1–4 in order after physical acceptance and separate approval.
[V6 evidence](../../project-velocity/V6_DEPLOYMENT_PREPARATION.md) adds no
dependencies, secrets, Android rollout, DDL or new environment settings.
Confirm Python 3.12+, Alembic 0003 and separately provisioned public tables
before an API-only canary. Use existing Firebase ADC and revocation access.
Reserve DB capacity for operations and jobs before sizing DB_POOL_SIZE and
DB_MAX_OVERFLOW across every worker and replica. Rehearse DB_POOL_TIMEOUT
below the remaining client deadline. Monitor 503, lock time and P95 by
batch size without payloads or account identifiers.

Check /health/live, /health/ready and /health. With disposable A and B,
submit and retry a 200-item batch, interrupt a paged pull and resume.
Confirm B sees no A rows, erase A, reconnect a stale client and verify
no resurrection. Force pool exhaustion only on the isolated clone.
A 503 must retain the outbox. Stop rollout on a failed check, restore
the prior image and verify the same head and cursors. No schema downgrade.
