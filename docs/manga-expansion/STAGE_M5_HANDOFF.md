# Stage M5 Handoff

No further development stages are started. Stop here and perform physical-device acceptance before any release decision.

## Next Operator Actions

1. Install the debug candidate from `app/build/outputs/manga-m5/yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk` (`SHA-256: b9ac41642d2ddf74372fbcbd27736f44bae4626abcd61f316840f722cd3028e8`, debug-signed `xyz.jmir.tachiyomi.mi.dev`) only after backing up any existing local data.
2. Execute Sections A–J (and Section K only after explicit production deployment authorization) of [PHYSICAL_DEVICE_ACCEPTANCE.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md).
3. Do not push unreviewed local commits or deploy backend/Alembic/Firebase changes (`#0027`, deferred `#0032`, [PRODUCTION_DEPLOYMENT_RUNBOOK.md](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/docs/design/cinematic-noir-evolution/PRODUCTION_DEPLOYMENT_RUNBOOK.md)) without explicit sign-off.
4. Manga cloud synchronization remains deferred; re-authorize separately if planned later.
