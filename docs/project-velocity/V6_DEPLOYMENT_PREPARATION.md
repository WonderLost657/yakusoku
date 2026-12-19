# V6H · Deployment readiness

Local engineering only. Follow the [production runbook](../design/cinematic-noir-evolution/PRODUCTION_DEPLOYMENT_RUNBOOK.md)
and [release checklist](../design/cinematic-noir-evolution/RELEASE_CHECKLIST.md).
Physical local acceptance and separate authorization must precede hosted
access. #0027 remains open.

No new environment variables, dependencies, schema migration, client
minimum or protocol version. Rehearse on the Python 3.12 slim image
(itertools.batched requires 3.12+) with the actual resolved dependency
versions. Host tests ran on 3.14.4. Verify managed PostgreSQL version,
asyncpg TLS, existing public grants, Alembic head 0003, Firebase project,
revocation access and Supabase configuration on an authorized clone.
Hosted runtime, quotas, provider behavior and image build remain unverified.

Budget connections using the [pool report](BACKEND_CONCURRENCY_AND_RESOURCE_REPORT.md).
Retain the current image and restore point. Check health, authorize only
disposable identities, exercise both old and current Android clients,
compare cursors and digests before traffic expansion. Abort on isolation
failure, resurrection, lost acknowledgements, repeated timeouts or tail
regression. Revert the application image without rewriting the journal.
