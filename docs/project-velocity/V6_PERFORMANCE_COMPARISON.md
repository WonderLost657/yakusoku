# V6H · Local measurements

[Four runs including tails, resources and bytes](V6_METRICS.csv).
Intel Core i7-5600U, Linux x86-64, Python 3.14.4, FastAPI 0.162.0,
SQLAlchemy 2.1.6, asyncpg 0.32.0, Pydantic 2.14.2, PostgreSQL 16.16
Alpine over Docker loopback. One asyncio process with default pool.
Two fresh Python processes per revision, disposable tables cleared between
runs, shared host and OS caches. Some background development and tests
overlapped. No CPU pinning. Interpret ranges, especially tails, cautiously.

Median milliseconds in run order. Legacy N means N Library plus N progress
items. Push N means N journal mutations.

|Workload|Base 1|Base 2|V6 1|V6 2|
|---|---:|---:|---:|---:|
|Legacy 1|13.33|13.67|10.30|15.71|
|Legacy 50|150.42|130.31|18.85|52.78|
|Legacy 200|393.31|420.45|54.48|46.33|
|Push 1|20.12|21.63|27.93|15.62|
|Push 10|18.43|19.18|35.79|19.13|
|Push 50|54.81|49.12|47.16|54.39|
|Push 200|197.59|376.13|189.13|108.24|
|Retry 200|38.68|50.54|27.09|30.11|
|Restore page|14.85|32.33|12.32|12.22|
|Empty pull|6.84|5.84|5.08|5.38|
|50 distinct clients|533.17|905.77|529.31|676.07|
|10 clients retrying one owner|319.30|340.81|240.04|316.68|

Legacy 400-item throughput rose from 778–811 to 7337–7886 items/s.
CPU per call fell from 330–336 to 31–37 ms. Read batching removed 398
driver calls. Fresh max journal pushes still use nine driver calls.
First-run P95 went from 377 to 418 ms despite higher throughput (963 to
1045 events/s). Second-run same-owner retry P95 rose from 1287 to 2711 ms
and throughput dropped from 12.94 to 6.37 requests/s. Push 10 and
five-client P95 regressed in both pairs. Small requests, process RSS and
tail latency do not support broad target claims. No production extrapolation.

## Measurement boundaries

Legacy times start after request construction and include service commit.
Journal uses HTTPX ASGITransport, synthetic Principal, real routes and DB,
including client response decoding. No real provider, TLS, WAN, scheduler
or simulated delay. Cold is first journal request after legacy work. Each
journal group has 100 calls except cold. Restore reads 100 consecutive
200-row pages of a 20000-row account. Clients fire in synchronized waves
of 5/10/25/50 with 10 mutations per distinct owner. Hot replays one
200-item body ten at a time. All completed runs had zero request errors.
Errors fail the script. Legacy uses 24 calls per size and no P99.

CSV times are ms. p50 is median, tails nearest rank, rps and eps are
requests and items per elapsed second including duplicates. Ignore eps
for cold. sql counts cursor executions including executemany once, a
round-trip proxy excluding protocol setup, pre-ping and commit packets.
db sums cursor wall time per request, lock is its advisory subset, acquire
is transaction creation to engine connection, hold is begin to checkin
including commit or rollback. These overlap under concurrency. CPU is
process ms/request, cpu_pct is one-core utilization, rss is process high
water KiB, peak/idle count connections. bytes is last request/response
body size excluding URL and headers. No packet or DB CPU attribution.

## Reproduce

Use a clean backend export without .env and the same virtualenv for both.
Use application code from 8557812a1 (d0264ef1f plus probes) and 253b36ba2.
The timed optimized runs used V6B–D with test session overrides, independent
of the subsequent 503 mapping. Run from backend with dependencies installed.
Use a fresh isolated local Docker host per run, fixed port free. The
loopback-only fixture trusts local clients, so use a private single-user host.

```sh
set -e
export PYTHONPATH="$PWD" ENVIRONMENT=test DEBUG=false
export DATABASE_URL=postgresql+asyncpg://postgres@127.0.0.1:55476/velocity_test
export DATABASE_MIGRATION_URL="$DATABASE_URL" ACCOUNT_SYNC_TEST_POSTGRES_URL="$DATABASE_URL"
export YAKUSOKU_TEST_POSTGRES_URL=postgresql+asyncpg://postgres@127.0.0.1:55476/remediation
id=$(docker run -d --rm -p 127.0.0.1:55476:5432 -e POSTGRES_HOST_AUTH_METHOD=trust -e POSTGRES_DB=velocity_test postgres:16-alpine)
trap 'docker stop "$id" >/dev/null' EXIT
for i in $(seq 1 30); do
  if docker exec "$id" pg_isready -h 127.0.0.1 -U postgres -d velocity_test >/dev/null; then break; fi
  sleep 1
done
docker exec "$id" createdb -U postgres remediation
python -m alembic upgrade head
python -m pytest -q tests/test_sync_postgres.py
python tests/velocity_sync.py
python tests/velocity_wire.py
```

For the full suite first provision feedback_test in that container with
roles anon and authenticated, schema auth, table auth.users(id uuid primary
key), and stable SQL auth.uid() returning
`nullif(current_setting('request.jwt.claim.sub',true),'')::uuid`.
Grant both roles usage on auth. Export FEEDBACK_TEST_DATABASE_URL using
the same local port and postgresql:// scheme with database feedback_test.
Run python -m pytest -q -rs from the full checkout for sibling SQL fixtures.
