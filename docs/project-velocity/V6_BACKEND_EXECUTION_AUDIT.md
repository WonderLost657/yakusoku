# V6A · Execution audit

Started on clean main d0264ef1f. [V1 architecture](PYTHON_BACKEND_OPTIMIZATION_PLAN.md)
and [V5 handoff](STAGE_V5_HANDOFF.md) still describe the two independent paths.
Docker uses Python 3.12 slim, one Uvicorn process and /health. The Compose
cache sidecar is separate. No hosted configuration or credentials inspected.

* /api/v1/account-sync resolves one dependency per request. Unverified
  claims only select the verifier. Firebase Admin uses the configured
  project and Application Default Credentials, checks revocation off the
  event loop and matches issuer and subject. Supabase calls the configured
  HTTPS user endpoint with a five-second timeout and no redirects. Legacy
  signed access tokens require audience, issuer, expiry, active user and
  matching live session. No identity cache. External latency and Firebase
  initialization contention are unmeasured.
* Push and erase validate streamed JSON before taking the owner lock.
  SQLAlchemy AsyncSession shares the request transaction. Owner identity
  includes provider, issuer and subject. PostgreSQL uses transaction
  advisory locking, conflict-safe insertion and row locking. State reads
  generations and head. Pull uses an owner-filtered ordered page. History
  erase can still load all dependent timelines and scrub each key. Measure
  fan-out separately before changing tombstone ordering.
* Legacy /api/v1/sync uses a different user lock and public tables.
  Per-key reads dominated large pushes. Version-group pull may exceed its
  nominal page size to preserve atomic groups. Legacy lists have no journal
  count cap. Chunking bounds SQL parameters, not total request memory.
* Confirmed costs include composite predicate planning, redundant replay
  reads, JSON traversal and pool queueing. PostgreSQL I/O is asynchronous.
  Validation, fingerprints, ORM work and serialization run on the event
  loop. No evidence for more workers, a token cache or another service.
  Background scheduler interaction and hosted quotas remain unmeasured.
  /health/live, /health/ready and /health retain their existing contracts.

[Results and reproduction](V6_PERFORMANCE_COMPARISON.md) ·
[Android contract](SYNCHRONIZATION_BATCH_OPTIMIZATION.md)
