# V6G · Integrity evidence

Full backend pytest on PostgreSQL 16.16 plus hermetic SQLite passed 144,
failed 0 and skipped 2 optional live Redis checks (test_redis_cache.py
lines 165 and 204). Focused runs overlap this total. No Redis introduced.

* test_account_sync_auth exercises Firebase SDK arguments, verified
  subject, revocation rejection, configured Supabase user lookup and
  mismatched identity. Missing, invalid, expired and malformed legacy
  credentials return the same 401 across push, erase, pull and state.
  Provider tests use doubles. No live token verification claimed.
* test_account_sync and test_account_sync_ytie_schema cover the 1 MiB
  barrier, strict payloads, private search suppression, conflicting
  operation IDs, mixed duplicates, stale generations, scope and category
  erasure, session-dependent timeline scrubbing and stale replay.
* Real PostgreSQL test_atomic_retry_reconnect_erase_and_resume injects
  division by zero after SQL flush and confirms no committed owner head.
  Invalid second item also leaves revision zero. Two owners submit identical
  IDs concurrently. After disposal, replay returns duplicate, restoration
  resumes after revision one and an erase races a second device. Every
  erased payload stays null. The other owner's settings remain intact.
  Another test serializes simultaneous changes to the same setting.
  [Pool recovery](BACKEND_CONCURRENCY_AND_RESOURCE_REPORT.md) covers
  temporary resource failures. Schema tests and feedback RPC owner/RLS
  tests ran on disposable databases with synthetic auth.uid().
* Separate process test used a fresh synthetic principal. Check state zero,
  post one autoplay mutation and have an ASGI send wrapper exit the process
  with code 42 on the first successful http.response.start before forwarding
  it. A new Python process sent the identical body and got duplicate,
  revision one. This simulates losing a committed response. It does not
  cover a database crash during commit or hosted failover.
* Android host selection passed 13 with no failures or skips. AccountSyncStoreTest
  (4) covers reopen after lost acknowledgement, newer local edits, erasure and
  disabled categories. YtieSessionSyncProjectionTest (1), AccountRouteTest
  (4) and LocalProfileStoreTest (4) cover projection and profile boundaries.

No changes to guest access, incognito, correction watermarks, retention,
independent reading consent, manga locality, outbox, settings allowlist,
local account removal, feedback provenance or learned ranking. These
unchanged paths were not all exercised end to end. No server account
destruction endpoint added. Real token expiry, offline transport, 429,
timeouts, interrupted physical restore and two-device deletion remain
acceptance cases. Never restore credentials or data across owners.
