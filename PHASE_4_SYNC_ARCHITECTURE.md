# Account synchronization 2.0

Status: implementation design. Production schemas and account access have not been verified or changed. Base: `2bf5b31a6`.

## Authority audit

- The visible Google and email sign-in routes use Firebase Authentication. Firebase returns string UIDs. Android currently stores a synthetic `firebase_` token marker. Neither the existing sync client nor the Supabase feedback RPC accepts it. The repository contains no Firestore dependency, sync implementation, or Firestore rules to deploy.
- Android also restores Supabase Auth accounts using `SupabaseAuthClient`, whose user IDs are UUIDs. Tokens are stored through Android Keystore. Legacy FastAPI authentication is a separate session system with UUID users and database-backed session revocation. The backend README predates Android's Supabase Auth integration.
- The legacy Android `SyncManager` targets FastAPI `/api/v1/sync`, which uses Supabase-hosted PostgreSQL tables `public.anime_library`, `watch_progress`, `user_preferences`, and `sync_state`. It skips Firebase, scans the device library, uses timestamps to find changes, and resolves on the server using the legacy contract. Its account screen label says Firebase despite the actual path. A configured FastAPI-compatible host is required.
- Explicit feedback and its legacy taste summary use the Supabase `sync_content_feedback` RPC and `content_feedback` / `taste_profiles`. SQL specifies account ownership with `auth.uid()` and authenticated RPC execution. Firebase feedback currently has local scope only. Rich TasteFusion data and learned models remain local. Avatar storage uses a private Supabase bucket with owner-folder policies. No cloud-account deletion workflow was found in these Android paths.
- The anime and manga databases and default preference store currently have installation-wide ownership. Auth logout clears tokens and legacy sync state. It does not change databases. YTIE is inside the anime database. Local deletion/reset epochs already protect queued YTIE work from stale writes.

## Decisions

Use FastAPI with the existing managed PostgreSQL database for the new journal. Verify Firebase ID tokens using the official Admin SDK with revocation checks and a configured project. Validate existing Supabase Auth identities using the configured Auth service and a separate provider namespace. Keep Firebase, Supabase and legacy FastAPI principals distinct by provider, issuer and verified subject. Never link by email. The server derives ownership from verified credentials. Keep v2 tables outside the client-accessible API surface. Public release builds use a trusted HTTPS sync origin. Preserve the legacy authorities until a one-way account migration with a verified cutover exists. A v2 adapter for existing Supabase authority must use the existing store or wait for cutover. Production deployment requires authorization.

Use account-scoped local persistence. Determine which database and preference namespace owns the old installation before reuse. Keep the guest and account profiles separate and retain inactive profiles. Save a transition durably before starting the new profile. Disable cloud work if current authentication and active local owner differ. Treat migration consent and private upload consent as separate decisions. Opt-in is per device and account. Uploading old private data requires a specific confirmation.

## Journal wire contract, schema 1

FastAPI endpoints under `/api/v1/account-sync`.

- `POST /push` accepts `schemaVersion`, `deviceId`, and `mutations`. Mutation fields are `operationId` (UUID), `entity`, `key`, `scope` (canonical anime key where required, otherwise empty), `generation`, `scopeGeneration`, `baseRevision`, `intent`, and `payload` (JSON object or null). Push returns `acknowledgements` with `operationId`, `revision`, and `status` (`applied`, `duplicate`, `conflict`, `stale_generation`). Retry the identical immutable operation until durable acknowledgement. Acknowledge each outcome separately.
- `GET /pull?afterRevision=0&limit=200&categories=library,settings` returns `schemaVersion`, `changes`, `nextRevision`, and `hasMore`. Change fields are `entity`, `key`, `scope`, `generation`, `scopeGeneration`, `revision`, `intent`, and `payload`. Each enabled category keeps its own cursor. Commit local projection and cursor together. Membership and progress whose parents cannot yet resolve remain pending. Unchanged pulls never reset an installation.
- `GET /state` returns `schemaVersion`, `revision`, `generations`, and known `scopeGenerations` on request. `POST /erase` accepts `schemaVersion`, `operationId`, `category`, optional `scope`, `generation`, and `scopeGeneration`. Increment the relevant generation, erase matching payloads, and publish a marker in the same transaction. Retries reuse the erase ID. Device clients apply markers before accepting later changes and invalidate derived data.
- Batch limits: 200 mutations or changes and 1 MiB request bodies. The server serializes writes per owner, assigns monotonically increasing owner revisions, and retains current records, tombstones and erase markers. Pending writes are based on the generation and revision observed when authored. Stale operations require explicit reconciliation. Rebasing an old upload onto a new deletion generation is forbidden.
- Mutable data uses independent keys for each setting, library entry, category and membership. A matching base revision permits replacement. Deletes dominate stale writes. Re-creation requires a base revision at or after the tombstone. For episode progress, a stale passive checkpoint cannot override a deliberate reset or completion. When both writers share an old base, deliberate actions outrank passive checkpoints. Other incompatible edits keep the first accepted mutation and return a conflict. The server uses commitment order and intent, independent of device wall clocks.
- Observations merge by stable record ID. An identical repeat has no side effect. Corrections require the current record revision. A distinct edition or session uses a distinct key. Server retention removes payloads and preserves anti-resurrection state. No automatic expiry of deletion markers until a minimum supported client generation has been enforced.

## Registry

All rows are account-owned, schema 1. Authoritative sources refer to Android semantics before projection. Every cloud key excludes device-local row IDs. Source-specific identities include the stable extension source ID and source entry key. Canonical YTIE keys remain the observation identity. Unknown references remain intact while mappings resolve. Deleted data carries a tombstone or generation marker.

| Entity | Category | Authority and stable key | Conflict and restore |
| --- | --- | --- | --- |
| `library_entry` | library | Anime library and favourite state, source ID plus source key | Revision per entry. Restore safe metadata and mark unavailable sources. |
| `category` | library | Custom category UUID | Revision per category. Restore before memberships. |
| `membership` | library | Category UUID plus source entry identity | Independent revision per association. Apply only to existing parents. |
| `episode_progress` | progress | Anime source identity plus episode source identity | Revision and intent. Respect explicit reset and completion. Preserve unresolved records. |
| `setting` | settings | Per-field allowlist | Independent field revision. Explicit clear restores local default. Validate type and range. |
| `correction` | personalization | Explicit TasteFusion correction ID or target field key | Revision. Restore before reconstruction. |
| `feedback` | personalization | Explicit feedback content and episode key | Revision. Supabase explicit feedback remains in its legacy RPC until a migration is verified. |
| `dismissal` | personalization | Canonical recommendation identity | Revision. Invalidate recommendation caches. |
| `history` | history | Stable legacy history entry identity | Revision. Restore history after source mapping. |
| `playback_session` | history | YTIE session UUID, canonical anime/episode and edition | Observation. Preserve original time and replay identity. Exact recorded active windows may accompany the observation. |
| `playback_timeline` | timeline | Session UUID plus edition key | Private opt-in. Observation. Restore edition-matched intervals after sessions. |
| `behaviour_event` | behaviour | YTIE event UUID and canonical scope | Private opt-in. Observation. Strip raw search text. |
| `raw_search` | raw_search | Behavioural event UUID | Separate opt-in and behavioural dependency. On-device and remote removal must remain independent of redacted observations. |
| `evaluation` | evaluation | Stable evaluation/evidence ID | Private opt-in. Restore valid observed outcomes. Recompute aggregates. |
| `taste_snapshot` | derived | Profile revision and source-data fingerprint | Optional accelerator. Validate algorithm, schema, taxonomy, timestamp and dependencies. Local output stays authoritative for current evidence. |
| `model_artifact` | derived | Model version and integrity checksum | Contract only until genuine validation. Require architecture, feature schema, preprocessing, profile revision, training fingerprint, validation and checksum. Keep statistical ranking. |

Basic data remains until explicitly removed. History and private data obey explicit deletion and applicable retention. A missing retention range, unresolved dependency, unrecognized schema, or unverified snapshot must remain unavailable with honest status. Credentials, temporary URLs, headers, traffic, caches, unrelated activity, device paths and tracker secrets are outside the registry.

## Performance and deployment

Use bounded worker batches over TLS. Measure real serialized fixture payloads before estimating egress. Supabase publishes Free limits of 500 MB database storage per project and 5 GB uncached egress per organization. Verify actual project usage separately. Firebase Auth is in scope. Firestore document quotas do not govern this design. The repository cannot verify current production usage or hosting encryption settings. Evaluate client-side encryption separately with key recovery and multi-device deletion requirements. No end-to-end encryption claim.

Sources: [Supabase pricing](https://supabase.com/pricing), [Supabase egress](https://supabase.com/kb/faqs/platform/egress-cost).

## Velocity V6 implementation note

The authority audit above records the original design baseline. Current
Android account sync uses the durable profile outbox and category cursors.
The versioned journal authenticates Firebase, Supabase or legacy principals
and scopes keys by provider, issuer and subject. Legacy /sync retains its
separate user version stream. [V6 execution audit](docs/project-velocity/V6_BACKEND_EXECUTION_AUDIT.md)
and [batch contract](docs/project-velocity/SYNCHRONIZATION_BATCH_OPTIMIZATION.md)
describe current processing. No new account data or manga scope.
