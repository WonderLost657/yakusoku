# Yakusoku Milestone 21: Smart Personalized Anime Notification System

**Status**: COMPLETED  
**Target Milestone**: 21  
**Verification Date**: November 2026  
**Artifacts Generated**: `app-universal-debug.apk` (225 MB), `app-arm64-v8a-debug.apk` (92 MB)  
**Test Status**: Backend (62/62 passed), Android Domain & App Unit Tests (100% passed)

---

## 1. Architecture Implemented

Milestone 21 delivers an extensible, provider-independent smart notification engine for Yakusoku:

- **Provider Independence**: Initialized with a `NoOpPushDeliveryProvider` for environments without Firebase Cloud Messaging (FCM). An extensible `FCMPushDeliveryProvider` is provided that initializes lazily only if Firebase credentials and the library are available, guaranteeing zero crashes or blocked application startup.
- **Dual Delivery Strategy**:
  1. **In-App Notification Management**: REST endpoints on FastAPI for device token registration, notification preferences, in-app notification history, and read-state management.
  2. **Local Scheduled Notifications (WorkManager)**: Android `SmartNotificationPollWorker` runs periodic background tasks (respecting Doze, network constraints, and battery restrictions) to fetch unread notifications, display high-priority Android system notifications, and mark them delivered/read.
- **Architectural Boundaries Preserved**:
  - FastAPI owns notification generation, eligibility evaluation (quiet hours, daily caps, type preferences), scheduling, and deduplication.
  - Supabase PostgreSQL manages notification history, device registries, and user preferences secured by Row Level Security (RLS).
  - Android handles local system notification presentation and channel grouping.
  - Python recommendation engine provides high-affinity candidate discovery without duplicating recommendation algorithms.

---

## 2. Database Migration

Reversible migration script created at `supabase/migrations/20261103_m21_notifications.sql`:

1. **`notification_devices`**: Maps authenticated `user_id` to unique `device_token`, platform, and timestamps.
2. **`notification_preferences`**: Stores user toggles for episode, upcoming, and recommendation discovery notifications, quiet hours (`quiet_hours_start`, `quiet_hours_end`), timezone, and daily notification caps (`max_notifications_per_day`).
3. **`notifications`**: Stores notification history, deep-link payloads, delivery timestamps, read state, and unique deduplication keys (`uq_user_dedup`).
4. **Row Level Security (RLS)**: Enforces `auth.uid() = user_id` across `SELECT`, `INSERT`, `UPDATE`, and `DELETE` on all 3 tables.
5. **Indexes**: Added B-Tree indexes on user IDs, created dates, deduplication keys, and unread flags for fast queries.

---

## 3. Environment Variables & Push Setup

### Current Immediate State (No Firebase Required)
- In-app notification history and WorkManager background notification polling operate out-of-the-box without external credentials or Firebase account configuration.

### Future FCM Setup (Optional)
When integrating Google Firebase Cloud Messaging:
1. Place the Firebase service account JSON in the backend deployment directory (e.g., `backend/secrets/firebase-service-account.json`).
2. Set the environment variable:
   ```bash
   FCM_SERVICE_ACCOUNT_PATH=/path/to/firebase-service-account.json
   ```
3. Add `google-services.json` to `app/` in Android for FCM push registration.

---

## 4. Android Changes

- **Models**: Created `eu.kanade.tachiyomi.data.notification.smart.SmartNotificationModels` (`DeviceRegistrationPayload`, `NotificationPreferencesPayload`, `SmartNotificationItem`, `SmartNotificationHistoryResponse`, `MarkReadPayload`).
- **REST Client**: Implemented `SmartNotificationClient` managing authenticated API calls for device tokens, preferences, and unread history.
- **Periodic Worker**: Implemented `SmartNotificationPollWorker` scheduled via Android `WorkManager` with exponential retry backoff, quiet execution, and notification channel dispatching (`Notifications.CHANNEL_NEW_CHAPTERS_EPISODES` and `CHANNEL_AIRING_EPISODES`).
- **App Lifecycle Integration**: Enqueued `SmartNotificationPollWorker.setupPeriodicWork(this)` during application startup in `App.kt`.
- **Navigation Handler**: Extended `NotificationHandler` with `openMainActivityPendingActivity` to handle notification tap navigation cleanly.

---

## 5. Backend Changes

- **Database Models** (`backend/app/models/notifications.py`):
  - `NotificationDevice`, `NotificationPreference`, `NotificationRecord`.
- **Pydantic Schemas** (`backend/app/schemas/notifications.py`):
  - Strict input/output validation models for device tokens, preference updates, and paginated history.
- **Notification Service** (`backend/app/notifications/service.py`):
  - Device token registration & unregistration.
  - Quiet hours evaluation (`is_in_quiet_hours`) across timezones.
  - Daily limit rate-capping.
  - Idempotent notification enqueueing with deduplication keys.
- **Provider Layer** (`backend/app/notifications/fcm.py`):
  - `PushDeliveryProvider` abstraction.
  - `NoOpPushDeliveryProvider` (default active).
  - `FCMPushDeliveryProvider` (gracefully skips when unconfigured).
- **Notification Scheduler** (`backend/app/notifications/scheduler.py`):
  - `process_new_episodes`: Queries recent episodes and alerts users with matching active library items (excluding dropped/completed anime).
  - `process_personalized_discovery`: Evaluates catalog items against user `TasteProfile` using the Python recommendation engine.
- **API Endpoints** (`backend/app/api/v1/notifications.py`):
  - `POST /api/v1/notifications/devices`
  - `DELETE /api/v1/notifications/devices`
  - `GET /api/v1/notifications/preferences`
  - `PATCH /api/v1/notifications/preferences`
  - `GET /api/v1/notifications/history`
  - `POST /api/v1/notifications/read`
  - `POST /api/v1/notifications/read-all`

---

## 6. Tests and Verification

- **Backend Pytest**:
  - `backend/tests/test_notifications.py`: 4 dedicated tests covering quiet hours calculation, push provider fallbacks, service idempotency, deduplication, unread queries, and authenticated API endpoints.
  - Full backend test suite: **62/62 passed in 11.33s** (100% pass rate).
- **Android Unit Tests**:
  - `./gradlew :domain:testDebugUnitTest :app:testDebugUnitTest`: **BUILD SUCCESSFUL in 3m 54s** (all 211 tasks passed).
- **Android APK Assembly**:
  - `./gradlew assembleDebug`: **BUILD SUCCESSFUL in 1m 21s**.

---

## 7. Manual Deployment Steps

1. **Database Migration**: Apply `supabase/migrations/20261103_m21_notifications.sql` to your Supabase PostgreSQL instance.
2. **Backend**: Restart the FastAPI container/service; the `/api/v1/notifications` routes are active immediately.
3. **Android Client**: Install the generated debug APK (`app/build/outputs/apk/debug/app-universal-debug.apk`).
