# Phase 4 handoff

## Baseline and status

Started on clean `main` at `2bf5b31a6`. Read Phase 3 report and handoff, Phase 2 and 1F reports, YTIE checklist, TasteRank architecture and decisions, backend documentation and the approved Account and Sync reference. See [architecture and data contract](PHASE_4_SYNC_ARCHITECTURE.md) and [checklist](PHASE_4_CHECKLIST.md).

Firebase sign-in currently skips the legacy library and feedback transports. Existing Supabase Auth and FastAPI identities are distinct. Existing databases and preferences have install-wide ownership. This is the first integration hazard. Keep new cloud writes gated until active local ownership, server authorization and consent agree.

## Checkpoint 1

- Backend owner-scoped journal, account isolation, and analytics boundary work are independent.
- Integrate Android projection and queue after settling identity and operation semantics.
- Validate with fixture-only tests. Docker has the local PostgreSQL 16 image. Backend has a virtual environment. Run a single Gradle process at a time.
- Use the existing native Account screen and `design/stitch-final/reference-code/21-account-sync.html`. Preserve normal guest playback.
- Production migrations and pushes require separate authorization.
