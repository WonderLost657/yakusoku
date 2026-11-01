# Architecture Decision Record: Milestone 11D.1 — Synchronization Refinements & Risk Resolutions

## Status
**APPROVED / FINALIZED** (Baseline for Milestone 11E implementation)

---

## 1. Problem Statement

Following the Milestone 11D Cloud Synchronization Architecture specification, three architectural risks were identified that require definitive, unambiguous resolutions before implementation begins in Milestone 11E:

1. **Watch-Progress Conflict Resolution & Intentional Rewatches**:
   - The naive `MAX(last_second_seen)` and monotonic `seen = true` rules protect against stale offline overwrites, but make intentional rewatches (restarting a completed episode) or explicit progress resets impossible.
2. **Concurrent & Nested `Anime.memo` Metadata Merging**:
   - A shallow JSON object merge silently discards nested properties and risks overwriting independent integration namespaces (such as `yakusoku.anilist_id` vs `anidb.id`). Furthermore, key deletion cannot be distinguished from key absence.
3. **Safe Tombstone Compaction & Long-Offline Device Recovery**:
   - A fixed 90-day tombstone purge window causes "zombie records" to resurrect if an eligible device returns after 91+ days offline and submits an incremental push.

---

## 2. Decision 1: Generation-Aware Watch Progress Model

### 2.1 Alternatives Considered
- **Alternative 1A: Timestamp-Based Last-Write-Wins (LWW)**:
  - *Description*: Trust client wall-clock timestamps for progress resets.
  - *Flaws*: Client clocks drift, can be modified by users, and are unreliable across multiple Android devices.
- **Alternative 1B: Separate Viewing Session Log (Append-Only Event Sourcing)**:
  - *Description*: Store every play/pause event in an append-only log table.
  - *Flaws*: Overengineered for an anime streaming client; results in unbounded database growth and complex stream compaction.
- **Alternative 1C: Generation-Aware Monotonic Progress (Chosen)**:
  - *Description*: Introduce a scalar integer `progress_generation` (default 1) per episode record. Explicit rewatch or reset actions increment the generation. Across generations, higher generation strictly dominates. Within the same generation, monotonic progress rules apply.

### 2.2 Chosen Design
Each episode sync entity includes:
- `progress_generation: INTEGER NOT NULL DEFAULT 1`
- `seen: BOOLEAN NOT NULL DEFAULT FALSE`
- `last_second_seen: BIGINT NOT NULL DEFAULT 0`
- `total_seconds: BIGINT NOT NULL DEFAULT 0`
- `last_seen_at: BIGINT (epoch ms)`

#### Ordering & Conflict Rules:
1. **Cross-Generation Domination**:
   $$\text{Generation}(A) > \text{Generation}(B) \implies A \text{ supersedes } B$$
   If an incoming update has a higher `progress_generation`, it completely supersedes the older record. The older generation's `seen = true` or `last_second_seen` values are ignored.
2. **Within-Generation Monotonic Merge**:
   $$\text{Generation}(A) == \text{Generation}(B):$$
   - $\text{seen} = A.\text{seen} \lor B.\text{seen}$
   - $\text{last\_second\_seen} = \max(A.\text{last\_second\_seen}, B.\text{last\_second\_seen})$
   - $\text{last\_seen\_at} = \max(A.\text{last\_seen\_at}, B.\text{last\_seen\_at})$
3. **Obsolete Generation Rejection**:
   If a device submits $\text{Generation}_{\text{client}} < \text{Generation}_{\text{server}}$, the server rejects the progress update and instructs the client to adopt the newer generation.

```mermaid
flowchart TD
    Start["Receive Episode Sync Update"] --> CheckGen{"Compare progress_generation"}
    CheckGen -->|"Client Gen > Server Gen"| NewGen["Intentional Rewatch / Reset:<br/>Client Record Completely Replaces Server Record"]
    CheckGen -->|"Client Gen < Server Gen"| StaleGen["Obsolete Offline Progress:<br/>Reject Client Progress; Return Server Record"]
    CheckGen -->|"Client Gen == Server Gen"| SameGen["Same Viewing Cycle:<br/>Apply Monotonic Merge<br/>seen = Client.seen OR Server.seen<br/>position = MAX(Client.pos, Server.pos)"]
```

### 2.3 Required Conflict Scenarios & Formal Outcomes

| Scenario | Initial Server State | Incoming Client State | Authoritative Server Result | Rationale |
| :--- | :--- | :--- | :--- | :--- |
| **1. Standard playback progress** | Gen 1, seen=false, pos=300s | Gen 1, seen=false, pos=900s | **Gen 1, seen=false, pos=900s** | Same generation: `MAX(300, 900) = 900`. |
| **2. Completion vs stale progress** | Gen 1, seen=false, pos=300s | Gen 1, seen=true, pos=1400s | **Gen 1, seen=true, pos=1400s** | Same generation: monotonic OR sets `seen = true`. |
| **3. Intentional rewatch** | Gen 1, seen=true, pos=1400s | Gen 2, seen=false, pos=60s | **Gen 2, seen=false, pos=60s** | `Gen 2 > Gen 1`: User restarted episode. Old completion does not override new rewatch. |
| **4. Explicit progress reset** | Gen 1, seen=true, pos=1400s | Gen 2, seen=false, pos=0s | **Gen 2, seen=false, pos=0s** | `Gen 2 > Gen 1`: User clicked "Mark Unseen". Stale progress is discarded. |
| **5. Concurrent offline rewatches** | Gen 1, seen=true, pos=1400s | Device A: Gen 2, pos=120s<br/>Device B: Gen 2, pos=300s | **Gen 2, seen=false, pos=300s** | Both promoted to Gen 2 independently; within Gen 2, `MAX(120, 300) = 300`. |
| **6. Stale device submits obsolete gen** | Gen 2, seen=false, pos=180s | Device C: Gen 1, pos=900s | **Gen 2, seen=false, pos=180s** | `Gen 1 < Gen 2`: Device C's obsolete update from previous viewing cycle is rejected. |
| **7. Episode completed then reopened** | Gen 1, seen=true, pos=1400s | Gen 1, seen=true, pos=450s | **Gen 1, seen=true, pos=1400s** | Same generation; reopening to review a scene keeps `seen = true`. |

---

## 3. Decision 2: Namespace-Aware Three-Way `Anime.memo` Merging

### 3.1 Alternatives Considered
- **Alternative 2A: Full JSON Replace**:
  - *Description*: The last updated memo replaces the entire object.
  - *Flaws*: Catastrophic data loss; an AniList match on Device A wipes out AniDB relations from Device B.
- **Alternative 2B: Unconstrained Shallow Merge**:
  - *Description*: Root-level dictionary union.
  - *Flaws*: Cannot represent key deletion; clobbers nested objects; conflicts on identical keys silently pick arbitrary values.
- **Alternative 2C: Namespace-Aware Merge with Explicit Deletion List & Field LWW (Chosen)**:
  - *Description*: Treat dot-delimited top-level prefixes (`yakusoku.*`, `anidb.*`, `user.*`) as isolated namespaces. Support recursive JSON Merge Patch (RFC 7396) for nested dictionaries. Provide an explicit `deleted_memo_keys` array in sync payloads to distinguish key deletion from key absence.

### 3.2 Chosen Design

1. **Namespace Isolation**:
   - `yakusoku.*`: Owned by core application and AniList details coordinator (`yakusoku.anilist_id`).
   - `anidb.*`: Owned by AniDB extension metadata (`anidb.id`, `anidb.related_ids`).
   - `user.*`: User-authored notes, tags, and custom ratings.
   - Any unknown namespace prefix is preserved verbatim and passed through unmodified.
2. **Explicit Deletions (`deleted_memo_keys`)**:
   - Sync request payload includes:
     ```json
     {
       "memo_updates": {
         "user.notes": "Rewatching with friends",
         "user.tags": ["action", "top-tier"]
       },
       "deleted_memo_keys": ["user.legacy_rating", "anidb.temp_cache"]
     }
     ```
   - Avoids conflating `null` with absent keys.
3. **Conflict Resolution Within Namespaces**:
   - **Different Keys in Same Namespace**: Union merge.
   - **Same Key in Same Namespace**: Last-Write-Wins based on client modification timestamp, with server transaction commit sequence as final deterministic tie-breaker.
   - **Nested Dictionaries**: Recursive dictionary merge (deep merge), rather than parent replacement.

```mermaid
flowchart LR
    subgraph DeviceA ["Device A Mutations"]
        A_Memo["yakusoku.anilist_id = 269<br/>user.notes.tag = 'shounen'"]
    end
    subgraph DeviceB ["Device B Mutations"]
        B_Memo["anidb.id = 555<br/>user.notes.rating = 9.5"]
    end
    subgraph ServerMerge ["Namespace-Aware Conflict Resolver"]
        Merged["yakusoku.anilist_id = 269 (From A)<br/>anidb.id = 555 (From B)<br/>user.notes = { 'tag': 'shounen', 'rating': 9.5 } (Deep Merged)"]
    end

    DeviceA --> ServerMerge
    DeviceB --> ServerMerge
```

---

## 4. Decision 3: Safe Tombstone Compaction & Cursor Watermarks

### 4.1 Alternatives Considered
- **Alternative 3A: Indefinite Tombstone Retention**:
  - *Description*: Never delete tombstones.
  - *Flaws*: Unbounded database growth; degrades query performance over years.
- **Alternative 3B: Fixed 90-Day Retention Without Cursor Checks (Milestone 11D Draft)**:
  - *Description*: Purge all tombstones older than 90 days unconditionally.
  - *Flaws*: Zombie resurrection bug when devices returning after 91+ days offline push obsolete data.
- **Alternative 3C: Dynamic Watermark with Compaction Horizon & Rejection of Stale Cursors (Chosen)**:
  - *Description*: Track `min_retained_version` per user. Do not compact tombstones needed by active devices. If a device's cursor falls behind `min_retained_version`, reject incremental sync with HTTP 409 `CURSOR_EXPIRED` and require full baseline reconciliation (`POST /sync/reset`).

### 4.2 Chosen Design

1. **User Sync Sequence Watermarks**:
   In `yakusoku_sync.user_sync_sequences`:
   - `current_version BIGINT NOT NULL DEFAULT 0`
   - `min_retained_version BIGINT NOT NULL DEFAULT 0`
2. **Dynamic Compaction Rule**:
   - Let $\mathcal{D}_{\text{active}}$ be the set of registered devices for a user that have synced within the last 90 days and are not revoked.
   - If $\mathcal{D}_{\text{active}}$ is non-empty:
     $$\text{Safe Horizon} = \min_{d \in \mathcal{D}_{\text{active}}} (d.\text{last\_sync\_server\_version})$$
   - Tombstones with $\text{server\_version} < \text{Safe Horizon}$ can be safely purged.
   - If a device remains inactive for $> 90$ days, it is flagged `is_dormant = true` and excluded from holding back the compaction watermark. The server advances `min_retained_version`.
3. **Stale Cursor Rejection**:
   When a device initiates `/sync/exchange` or `/sync/pull`:
   ```python
   if request.since_version < user_sequence.min_retained_version:
       raise HTTPException(
           status_code=status.HTTP_409_CONFLICT,
           detail={
               "error_code": "CURSOR_EXPIRED",
               "min_retained_version": user_sequence.min_retained_version,
               "current_version": user_sequence.current_version,
               "message": "Device cursor is older than retained tombstones. Full reconciliation required."
           }
       )
   ```
4. **Full Baseline Reconciliation (`POST /api/v1/sync/reset`)**:
   - Client downloads the authoritative set of active cloud entity IDs.
   - Any local entity absent from the server that was created *before* the device went offline is safely deleted locally (preventing zombie resurrection).
   - Any local entity created *after* the device went offline is pushed as a new addition.
   - Device cursor is reset to `current_version`.

```mermaid
sequenceDiagram
    autonumber
    participant D as Device (Offline 95 Days)
    participant API as FastAPI Backend
    participant DB as PostgreSQL (yakusoku_sync)

    Note over D: Device reconnects with since_version = 12
    D->>API: POST /api/v1/sync/exchange (since_version=12)
    API->>DB: Query min_retained_version
    Note over DB: min_retained_version = 40 (Tombstones 1-39 compacted)
    API-->>D: HTTP 409 Conflict (CURSOR_EXPIRED, min_retained=40)
    Note over D: Halts incremental sync; Triggers Baseline Protocol
    D->>API: POST /api/v1/sync/reset
    API->>DB: Fetch complete active catalog for user
    API-->>D: HTTP 200 OK (Full active catalog, current_version=85)
    Note over D: Local reconciliation: removes records deleted while away; uploads newly added records
    D->>D: Set local cursor = 85
```

---

## 5. Summary of API & Schema Refinements

1. **Schema Additions**:
   - `yakusoku_sync.sync_episodes`: Added `progress_generation INTEGER NOT NULL DEFAULT 1`.
   - `yakusoku_sync.user_sync_sequences`: Added `min_retained_version BIGINT NOT NULL DEFAULT 0`.
   - `yakusoku_sync.sync_devices`: Added `is_dormant BOOLEAN NOT NULL DEFAULT FALSE`.
2. **Exchange Request Schema**:
   - `EpisodeMutation`: Added `progress_generation: int`.
   - `AnimeMutation`: Added `deleted_memo_keys: List[str]`.
3. **Response Status Codes**:
   - Added HTTP 409 `CURSOR_EXPIRED` to `/sync/exchange` and `/sync/pull`.

---

## 6. Migration Implications for Milestone 11E

- When Milestone 11E.1 creates the database schema, `progress_generation` and `min_retained_version` will be included in the initial migration (`0002_sync_tables.py`).
- No backward compatibility migration for sync tables is required, as sync tables do not yet exist in production.
- Existing Android local SQLite database already stores `episodes.last_second_seen` and `episodes.seen`. Milestone 11E.3 will add a column `progress_generation INTEGER NOT NULL DEFAULT 1` to `episodes` via an SQLDelight migration (`137.sqm`).

---

## 7. Open Questions Requiring Product Input

1. **Explicit vs Implicit Rewatch UI**:
   - Should rewinding an episode to 0:00 automatically increment `progress_generation`, or should a new generation require an explicit "Restart Episode" / "Mark as Unwatched" action?
   - *Recommendation*: Explicit action or seek-to-beginning from finished state (> 95% complete) triggers Generation increment.
2. **Compaction Inactivity Interval**:
   - Is 90 days of complete inactivity an appropriate threshold before marking a device dormant and forcing full resync?
   - *Recommendation*: 90 days balances server storage efficiency with seamless multi-device user convenience.
