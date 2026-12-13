# Stage H regression ledger

Host Linux x86_64, Intel i7-5600U, OpenJDK 17, Gradle 8.13, Android debug JVM tests with Robolectric and Compose resources. Times reflect a loaded host. No instrumentation or physical playback is included. Counts from nested reruns are not additive.

## Repository commands

```sh
./gradlew --offline --no-daemon --max-workers=2 :app:testDebugUnitTest --tests '*SavedLibraryUiTest' --tests '*TasteFusionIntegrationAndBenchmarkTest' --tests '*YtieEngineAndStorageTest'
python3 docs/design/cinematic-noir-evolution/check_upgrades.py
./gradlew --offline --no-daemon --max-workers=2 --continue :domain:testDebugUnitTest :app:testDebugUnitTest
./gradlew --offline --no-daemon --max-workers=1 --continue :app:testDebugUnitTest --tests '*BehaviourSenseIntegrationAndBenchmarkTest' --tests '*AccountManagerTest' --tests '*AuthManagerTest' --tests '*RecommendationCatalogScaleTest' --tests '*LocalAnimeRecommendationEngineTest' :source-api:testDebugUnitTest :app:assembleDebug
git diff --check
```

Baseline 1c54b6ead first command ran 26 tests, 23 passed, 3 failed, 0 skipped. Failures were Resume selector, missing ytie_playback_sessions and an early checkpoint read. All three subsequently passed. Independent historical replay returned 140–147 OK and 123 objects. See [H1](STAGE_H_REPORT.md) for exact limits.

A temporary JUnitCore runner used the Gradle app test worker classpath from app/ with -Xmx512m. It ran Request.method on YtieEngineAndStorageTest for the application-session recovery, coalesced checkpoint and unclean playback recovery methods in sequence five times. All 15 passed with one test per request. For an equivalent rerun use the following from the root, with no arbitrary delay.

```sh
for pass in 1 2 3 4 5; do
  ./gradlew --offline --max-workers=2 :app:testDebugUnitTest --rerun \
    --tests '*YtieEngineAndStorageTest.application session*' \
    --tests '*YtieEngineAndStorageTest.coalesced checkpoints*' \
    --tests '*YtieEngineAndStorageTest.unclean process death*' || exit 1
done
```

## Backend

Local Python 3.14 virtual environment, SQLAlchemy SQLite fixture per test, isolated PostgreSQL 16 Alpine and Redis 7 Alpine. The following is a reproduction recipe for a **disposable isolated host only**. Check both ports are unused. Do not reuse production settings or an existing Redis instance. Trust authentication below is restricted to this loopback test setup. The local auth shim supplies synthetic UUIDs and claim lookup. It does not reproduce hosted Supabase policy configuration.

```sh
docker run --rm -d --name yak-h-redis -p 127.0.0.1:6379:6379 redis:7-alpine
docker run --rm -d --name yak-h-pg -p 127.0.0.1:32768:5432 -e POSTGRES_DB=remediation -e POSTGRES_HOST_AUTH_METHOD=trust postgres:16-alpine
# Wait for pg_isready to report accepting connections.
docker exec yak-h-pg pg_isready -U postgres
docker exec -i yak-h-pg psql -v ON_ERROR_STOP=1 -U postgres remediation <<'SQL'
create role authenticated; create role anon;
create schema auth; create table auth.users(id uuid primary key);
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
grant usage on schema auth to authenticated;
alter default privileges in schema public grant all on tables to authenticated;
SQL
cd backend
export DATABASE_URL=postgresql+asyncpg://postgres@127.0.0.1:32768/remediation
export DATABASE_MIGRATION_URL=$DATABASE_URL ACCOUNT_SYNC_TEST_POSTGRES_URL=$DATABASE_URL
export YAKUSOKU_TEST_POSTGRES_URL=$DATABASE_URL FEEDBACK_TEST_DATABASE_URL=postgresql://postgres@127.0.0.1:32768/remediation
export SUPABASE_URL=http://127.0.0.1:1 SUPABASE_ANON_KEY=fixture FIREBASE_PROJECT_ID=test
export SUPABASE_JWT_SECRET=local-only-fixture-01234567890123456789 ENVIRONMENT=development REDIS_URL=redis://127.0.0.1:1
.venv/bin/python -m alembic upgrade head
.venv/bin/python -m pytest -q -ra
.venv/bin/python -m pytest -q tests/test_feedback_rpc.py
docker stop yak-h-redis yak-h-pg
```

Redis integration tests explicitly connect to loopback 6379. The general cache URL exercises fallback. Alembic reached 0003 from empty twice. Both sets of containers were stopped.

| Run | Total | Pass | Fail | Skip | Finding |
|---|---:|---:|---:|---:|---|
| Initial backend | 136 | 132 | 2 | 2 | Separate conftest SQLite DB and recency drift. Redis unavailable. |
| Concurrency and recommendations | 14 | 14 | 0 | 0 | Shared db_session and fixed current_time. |
| Reused PostgreSQL with Redis | 136 | 129 | 7 | 0 | Legacy metadata created taste_profiles without server defaults. RPC failed profile_version NOT NULL. |
| Feedback only | 10 | 10 | 0 | 0 | Explicit INSERT values on the same schema. |
| Backend after RPC repair | 136 | 136 | 0 | 0 | All integration flags active. |
| Security focused | 9 | 9 | 0 | 0 | Production signing default rejected. |
| Final clean backend | 140 | 140 | 0 | 0 | 217.78 s including four additional privacy/security cases. |
| Final feedback repeat | 10 | 10 | 0 | 0 | Same DB after ORM setup, 5.13 s. |

Focused commands used `.venv/bin/python -m pytest -q tests/test_concurrency.py tests/test_recommendations.py` and `.venv/bin/python -m pytest -q tests/test_security.py`. No live credentials or cloud writes were needed.

## Android results

The unfiltered Gradle run took 30m 35s. Domain ran 272/272 with zero failures or skips. App ran 1,131 tests in 138 classes. 1,126 passed, 3 failed and 2 skipped. Both skips were opt-in LiveAccountPersistenceTest cases for password and profile/avatar writes. Real account access was outside scope. The initial run was red. [Per-class results](ANDROID_RESULTS.csv) preserve that run separately from targeted results.

1. BehaviourSenseIntegrationAndBenchmarkTest.kt:160 failed on the same missing ytie_playback_sessions index dependency as TasteFusion. It migrated a two-table stub through head. Replayed generated 139–142 migrations, checked 142–143 and then head, including the original anime row. The old test name was one revision behind.
2. AccountManagerTest.kt:40 expected Guest but observed Loading. Commit 1915e2d4d introduced the transition barrier. AppModule publishes Guest through exitForProfileChange, which terminates the process when leaving an owned slot. The test now verifies immediate local token and preference removal during Loading, rejection of the late update, actual remote logout and final Guest with no restored credentials. No change to the production logout sequence.
3. RecommendationCatalogScaleTest.kt:564 measured 314.052 ms median at 500 candidates against a strict 250 ms ceiling. Cold was 259.857 ms and p95 was 1,465.357 ms. A separate JVM invocation during the full suite hit 1,874.187 ms cold even at 29 candidates. Host load exceeded 15 on four logical CPUs. Samples included mock setup and the engine's per-candidate parsing paths. Eight repeated pattern compilations now use shared immutable regexes and the season guard computes the franchise root only when needed. Scoring, sample counts and 250/500/1000 ms median/p95/cold limits are unchanged.

### Host measurements from the comprehensive run

- YTIE, synthetic 200-anime workload. Enqueue 1,000 events 111.02 ms, flush 447.47 ms, batch 5,000 events 6,900.90 ms, save 500 sessions and timelines 3,615.88 ms. DB growth 4,300,800 bytes. The final counts were 5,200 events, 500 sessions, 300 timelines and 200 aggregates.
- BehaviourSense, 60 anime. Rebuild 2,679.82 ms, incremental no-op 99.53 ms, single update 592.45 ms.
- TasteFusion, 200 anime. Rebuild 2,627.55 ms, no-op 835.76 ms, single update 1,376.42 ms, profile read 46.25 ms.
- TasteRank, 1,000 candidates. Ranking median 120.33 ms and p95 173.35 ms. Coordinator cold/warm medians 705.33/9.68 ms. These timings describe the statistical engine separately from the legacy catalog benchmark. No quality or physical latency inference follows.

## Targeted verification at 1cb72b0f9

Five app classes, 74 tests, 73 passed, 1 failed and 0 skipped. Both migration and account regressions passed. All 57 source API tests passed with no skips, including matching, AniList, AniZip and Kitsu. The Gradle process exited 1 solely for the catalog assertion. Packaging completed independently under --continue.

| Candidates | Initial warm median / p95 (ms) | Targeted warm median / p95 (ms) |
|---:|---:|---:|
| 29 | 65.200 / 345.591 | 23.104 / 159.140 |
| 50 | 30.185 / 306.208 | 21.736 / 75.218 |
| 100 | 78.948 / 399.367 | 43.608 / 279.111 |
| 200 | 81.023 / 331.515 | 73.922 / 555.642 |
| 500 | 314.052 / 1465.357 | Not printed after the 200-item assertion |

Different load and worker settings prevent a causal speedup claim. No assertion or iteration count was changed. Repeat the original class under controlled CPU load before closing #0083.

After packaging, the same compiled LATENCY BENCHMARK method was invoked in a fresh JVM with no concurrent Gradle work, using `java -Xmx512m @<app-worker-classpath> /tmp/HLatency.java` from app/. The temporary launcher instantiated RecommendationCatalogScaleTest and invoked the method by reflection. It passed all original assertions. At N=200 median/p95 were 64.469/236.531 ms. At N=500 cold/median/p95 were 120.454/111.082/325.905 ms. The largest individual 500-item sample was 1,610.182 ms. This single lower-load result does not replace the failed Gradle run.
