# YAKUSOKU: MILESTONE 18B VERIFICATION REPORT
## Supabase Schema Reconciliation & Backend Persistence Integration

---

### 1. Executive Summary

- **Objective**: Reconcile Yakusoku's recommendation engine schema with the live hosted Supabase PostgreSQL instance (`cppmzkvsnqziluiqaecg.supabase.co`), eliminate redundant table definitions, implement production-grade SQLAlchemy async persistence, enforce strict JWT identity boundaries, and verify cross-user isolation and idempotency.
- **Actions Taken**:
  - Audited all hosted PostgreSQL tables, columns, constraints, RLS policies, and triggers via direct database connection.
  - Resolved schema divergence: eliminated local parallel table definitions (`user_interactions`, `user_taste_profiles`, `user_recommendation_feedback`) in favor of canonical hosted tables (`interaction_events`, `taste_profiles`, `recommendation_history`, `recommendation_items`).
  - Created reversible migration script [20261102_reconcile_recommendations.sql](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/supabase/migrations/20261102_reconcile_recommendations.sql).
  - Implemented declarative SQLAlchemy models in [app/models/recommendations.py](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/models/recommendations.py).
  - Implemented production [`SqlAlchemyRecommendationRepository`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/recommendations/persistence.py) backed by `AsyncSession` with idempotency, JSONB profile serialization, and GDPR right-to-be-forgotten deletion.
  - Unified JWT authentication in [app/api/deps.py](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/api/deps.py) to accept Supabase GoTrue access tokens (`aud="authenticated"`), extract identity exclusively from `sub`, provide guest fallback, and reject forged/expired tokens with HTTP 401.
  - Restricted `/evaluation` benchmark endpoint to non-production environments (`HTTP 403 Forbidden` in production).
  - Verified persistence against both SQLite test suites (49 passing tests) and live Supabase PostgreSQL.

---

### 2. Hosted vs. Repository Schema Audit

The audit compared the schema of the live hosted database with repository migrations.

#### Exact Table Comparison

| Table Name | Hosted Database | Local Migration Draft | Canonical Decision | Rationale |
|---|---|---|---|---|
| `profiles` | Present (1 row) | Present | **Retain (Canonical)** | Core user identity, auto-provisioned via `on_auth_user_created` trigger |
| `user_preferences` | Present (1 row) | Not in local recs | **Retain (Canonical)** | App settings (theme, audio, language, autoplay) |
| `anime_library` | Present (0 rows) | Not in local recs | **Retain (Canonical)** | User anime list, watch status, ratings |
| `watch_progress` | Present (0 rows) | Not in local recs | **Retain (Canonical)** | Per-episode watch progress and duration |
| `sync_state` | Present (0 rows) | Not in local recs | **Retain (Canonical)** | Multi-device synchronization state |
| `interaction_events` | Present (0 rows) | Absent (used `user_interactions`) | **Adopt (Canonical)** | Hosted table covers all interaction signals with JSONB value payload |
| `taste_profiles` | Present (0 rows) | Absent (used `user_taste_profiles`) | **Adopt (Canonical)** | Hosted table covers multidimensional profile scores via JSONB |
| `recommendation_history` | Present (0 rows) | Absent | **Retain (Canonical)** | Auditable recommendation generation history |
| `recommendation_items` | Present (0 rows) | Absent | **Retain (Canonical)** | Ranked items with explanations linked to history |
| `user_interactions` | Absent | Present in local SQL draft | **Eliminate** | Redundant duplicate of `interaction_events` |
| `user_taste_profiles` | Absent | Present in local SQL draft | **Eliminate** | Redundant duplicate of `taste_profiles` |
| `user_recommendation_feedback` | Absent | Present in local SQL draft | **Eliminate** | Replaced by `interaction_events` feedback event types |

#### Hosted Table Specifications

1. `public.interaction_events`
   - `id`: `uuid`, PRIMARY KEY, default `gen_random_uuid()`
   - `user_id`: `uuid`, NOT NULL, FOREIGN KEY `auth.users(id)` ON DELETE CASCADE
   - `anime_key`: `text`, NULLABLE, indexed via `(user_id, anime_key)`
   - `event_type`: `text`, NOT NULL, CHECK constraint `ANY ('favorite_added', 'favorite_removed', 'rating_submitted', 'watchlist_added', 'watch_started', 'anime_completed', 'anime_dropped', 'recommendation_dismissed', 'recommendation_more_like_this', 'recommendation_not_my_type', 'recommendation_already_watched', 'preference_updated')`
   - `event_value`: `jsonb`, default `'{}'::jsonb`, NOT NULL
   - `occurred_at`: `timestamptz`, default `now()`, NOT NULL, indexed via `(user_id, occurred_at DESC)`
   - RLS: Enabled. Policies for SELECT, INSERT, DELETE where `auth.uid() = user_id`.

2. `public.taste_profiles`
   - `user_id`: `uuid`, PRIMARY KEY, FOREIGN KEY `auth.users(id)` ON DELETE CASCADE
   - `profile_version`: `integer`, default 1, NOT NULL
   - `algorithm_version`: `text`, NOT NULL
   - `feature_scores`: `jsonb`, default `'{}'::jsonb`, NOT NULL
   - `explicit_preferences`: `jsonb`, default `'{}'::jsonb`, NOT NULL
   - `last_calculated_at`: `timestamptz`, default `now()`, NOT NULL
   - `updated_at`: `timestamptz`, default `now()`, NOT NULL
   - RLS: Enabled. Existing policy: SELECT where `auth.uid() = user_id`.

3. `public.recommendation_history` & `public.recommendation_items`
   - `recommendation_history`: `id` (UUID PK), `user_id` (UUID FK), `algorithm_version` (TEXT), `context` (TEXT), `generated_at` (TIMESTAMPTZ).
   - `recommendation_items`: `id` (UUID PK), `recommendation_id` (UUID FK ON DELETE CASCADE), `anime_key` (TEXT), `position` (INT >= 0), `score` (FLOAT), `explanation` (JSONB).

4. `public.profiles`
   - `id`: `uuid`, PRIMARY KEY, FOREIGN KEY `auth.users(id)` ON DELETE CASCADE
   - `username`: `text`, UNIQUE, NULLABLE
   - `display_name`: `text`, NULLABLE
   - `avatar_url`: `text`, NULLABLE
   - Trigger: `on_auth_user_created` executing `public.handle_new_user()` on `auth.users` INSERT.

---

### 3. Canonical Schema Definition & Model Mapping

#### Domain Model to Database Schema Mapping

| Python Domain Model | Target Hosted Table | Column Mapping | Serialization / Strategy |
|---|---|---|---|
| `InteractionEvent` | `public.interaction_events` | `id` -> `id`<br>`user_id` -> `user_id`<br>`anime_id` -> `anime_key`<br>`interaction_type` -> `event_type`<br>`timestamp` -> `occurred_at` | `event_value` JSONB payload stores `signal_type`, `value`, `context`, `version`, and `original_type`. |
| `RecommendationFeedback` | `public.interaction_events` | `id` -> `id`<br>`user_id` -> `user_id`<br>`anime_id` -> `anime_key`<br>`feedback_type` -> `event_type`<br>`timestamp` -> `occurred_at` | Mapped to `recommendation_more_like_this`, `recommendation_not_my_type`, `recommendation_already_watched`, `recommendation_dismissed`. |
| `TasteProfile` | `public.taste_profiles` | `user_id` -> `user_id`<br>`version` -> `algorithm_version`<br>`last_rebuilt_at` -> `last_calculated_at` | `feature_scores` stores `genres`, `tags`, `themes`, `narrative`, `formats`, `studios`, `franchise_affinity`, and `total_interactions`.<br>`explicit_preferences` stores `explicit_dislikes`, `completed_anime_ids`, `already_watched_ids`, and `dismissed_anime_ids`. |
| `RecommendationItem` | `public.recommendation_items` | `anime_id` -> `anime_key`<br>`rank` -> `position`<br>`score` -> `score`<br>`explanation` -> `explanation` | Explanation stored as JSONB with `primary_reason` and `explanation_factors`. |

---

### 4. Database Migration Plan

The reconciliation script has been generated at [supabase/migrations/20261102_reconcile_recommendations.sql](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/supabase/migrations/20261102_reconcile_recommendations.sql).

#### Manual Deployment Checklist for Supabase Dashboard

1. Log in to the [Supabase Dashboard](https://supabase.com/dashboard/project/cppmzkvsnqziluiqaecg).
2. Navigate to **SQL Editor**.
3. Open or paste the contents of `supabase/migrations/20261102_reconcile_recommendations.sql`.
4. Click **Run**.
5. Verify execution output reports `Success. No rows returned`.

#### Post-Migration Verification Queries

Execute in Supabase SQL Editor:
```sql
-- 1. Verify constraint includes extended event types
SELECT conname, pg_get_constraintdef(oid)
FROM pg_constraint
WHERE conname = 'interaction_events_event_type_check';

-- 2. Verify taste_profiles policies (Select, Insert, Update, Delete)
SELECT polname, polcmd FROM pg_policy WHERE polrelid = 'public.taste_profiles'::regclass;

-- 3. Verify redundant draft tables are absent
SELECT table_name FROM information_schema.tables
WHERE table_schema = 'public' AND table_name IN ('user_interactions', 'user_taste_profiles', 'user_recommendation_feedback');
```

#### Rollback Script

```sql
-- Rollback constraint to original 12 values
ALTER TABLE public.interaction_events DROP CONSTRAINT IF EXISTS interaction_events_event_type_check;
ALTER TABLE public.interaction_events ADD CONSTRAINT interaction_events_event_type_check
    CHECK (event_type = ANY (ARRAY[
        'favorite_added'::text, 'favorite_removed'::text, 'rating_submitted'::text,
        'watchlist_added'::text, 'watch_started'::text, 'anime_completed'::text,
        'anime_dropped'::text, 'recommendation_dismissed'::text,
        'recommendation_more_like_this'::text, 'recommendation_not_my_type'::text,
        'recommendation_already_watched'::text, 'preference_updated'::text
    ]));

-- Drop added mutation policies
DROP POLICY IF EXISTS "Users can insert own taste profile" ON public.taste_profiles;
DROP POLICY IF EXISTS "Users can update own taste profile" ON public.taste_profiles;
DROP POLICY IF EXISTS "Users can delete own taste profile" ON public.taste_profiles;
DROP POLICY IF EXISTS "Users can insert own recommendation history" ON public.recommendation_history;
DROP POLICY IF EXISTS "Users can delete own recommendation history" ON public.recommendation_history;
DROP POLICY IF EXISTS "Users can insert own recommendation items" ON public.recommendation_items;
DROP POLICY IF EXISTS "Users can delete own recommendation items" ON public.recommendation_items;
```

---

### 5. Backend Persistence Architecture

- **Declarative ORM**: Models inherit from `app.db.base.Base` with `__table_args__ = {"schema": "public"}` to map cleanly to Supabase's public schema.
- **SQLite In-Memory Schema Translation**: `schema_translate_map = {settings.DB_SCHEMA: None, "public": None}` allows running hermetic unit and integration tests against in-memory SQLite without schema translation errors.
- **Repository Interface**: [`SqlAlchemyRecommendationRepository`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/recommendations/persistence.py) conforms strictly to [`BaseRecommendationRepository`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend/app/recommendations/persistence.py).
- **Idempotency**: `record_interaction` checks for existing records by `event_id` before inserting. Network retries with duplicate client event IDs are idempotent no-ops.
- **GDPR Compliance**:
  - `export_user_data(user_id)` returns an auditable snapshot of taste profile, interaction events, and feedback.
  - `delete_user_data(user_id)` cascades deletes across `taste_profiles`, `interaction_events`, and `recommendation_history`.

---

### 6. Authentication and Identity Flow

- **Token Decoding**: Supports dual verification modes:
  1. Supabase JWTs signed via HMAC-SHA256 (`aud="authenticated"`), using `SUPABASE_JWT_SECRET` when configured.
  2. Development/internal access tokens signed via `JWT_SECRET_KEY`.
- **Identity Enforcement**: User identity is derived strictly from verified JWT claims (`payload["sub"]`). Client-supplied `user_id` fields are not accepted.
- **Guest Access**:
  - `POST /recommendations/` or `POST /recommendations/query` allows unauthenticated access when `allow_guest=true` (or `?guest=true`), returning unpersonalized recommendations without writing to the database.
  - Calling without `allow_guest=true` or accessing mutating endpoints (`/interactions`, `/feedback`, `/profile`, `/export`) without a valid token returns `HTTP 401 Unauthorized`.
- **Security Boundaries**:
  - Expired tokens (`exp` in past) -> `HTTP 401 Unauthorized`.
  - Malformed or tampered signatures -> `HTTP 401 Unauthorized`.
  - Production `/evaluation` endpoint -> `HTTP 403 Forbidden`.

---

### 7. Android Client Audit Findings

1. **Token Propagation**:
   - `SupabaseAuthClient.kt` automatically sets `Authorization: Bearer <accessToken>` and `apikey: <anonKey>` on all requests.
   - `AuthPreferences` securely persists session credentials.
2. **Error Handling**:
   - `AuthManager` handles `401 Unauthorized` by invoking `refresh(refreshToken)` and transitions to `Guest` if refresh fails.
   - Network timeouts and 5xx errors transition to `BackendUnavailable` while preserving user state.
3. **Identity Derivation**:
   - The Android client does not send user-identifying parameters to recommendation mutation endpoints.
4. **Recommendation for Multi-Device Sync**:
   - The future sync service should read `sync_state` and push local `anime_library` and `watch_progress` deltas using the authenticated Bearer token.

---

### 8. Test Results

#### Unit & Integration Suite Summary

```
============================= test session starts ==============================
platform linux -- Python 3.14.4, pytest-8.4.2, pluggy-1.7.0
rootdir: /home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/backend
configfile: pytest.ini
plugins: anyio-4.15.1, asyncio-0.26.0

backend/tests/test_auth.py .                                             [  2%]
backend/tests/test_catalog_discovery.py ..............                   [ 30%]
backend/tests/test_concurrency.py ..                                     [ 34%]
backend/tests/test_rate_limit.py .                                       [ 36%]
backend/tests/test_recommendation_persistence.py ......                  [ 48%]
backend/tests/test_recommendations.py ............                       [ 73%]
backend/tests/test_recommendations_api.py ......                         [ 85%]
backend/tests/test_security.py .....                                     [ 95%]
backend/tests/test_users_and_health.py ..                                [100%]

============================== 49 passed in 9.34s ==============================
```

#### Android Auth Test Suite Summary

```
BUILD SUCCESSFUL in 26s
206 actionable tasks: 11 executed, 195 up-to-date
40 unit tests in eu.kanade.tachiyomi.data.auth.* PASSED
```

#### Live Supabase PostgreSQL Verification

Executed end-to-end against `cppmzkvsnqziluiqaecg.supabase.co:5432/postgres`:
1. `SqlAlchemyRecommendationRepository.record_interaction()` -> Verified insert in live `interaction_events`.
2. `SqlAlchemyRecommendationRepository.get_interactions()` -> Verified retrieval.
3. `SqlAlchemyRecommendationRepository.save_profile()` -> Verified upsert into live `taste_profiles`.
4. `SqlAlchemyRecommendationRepository.get_profile()` -> Verified multidimensional reconstruction.
5. `SqlAlchemyRecommendationRepository.delete_user_data()` -> Verified clean GDPR erasure.
