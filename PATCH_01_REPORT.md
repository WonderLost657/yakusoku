# Yakusoku Post-Release Candidate Patch 01 Report

- **Date:** 2026-12-14
- **Base Repository HEAD:** `377722aa6` (prior candidate `0.18.2.1-8371` from `1cb72b0f9`)
- **Patch Source Commits:**
  - `2d695059f` — `fix(auth): repair Firebase session restoration, Google Sign-In fallback, and profile editing`
  - `14adb88b2` (`14adb88b2690bd450120332c21f7c8b4b6fbc422`) — `feat(source): add adaptive preferred source selection from successful playback sessions`
- **Status Summary:** **NOT production-ready.** Local account defects, adaptive source selection, unit/UI regressions, and signed ARM64 debug APK verification are complete. Physical-device acceptance, open Stage H gates (`#0052`/`#0056` startup ANRs, `#0083` catalog latency, `#0084` D8 warnings, `#0027` two-device replay, native MPV/visuals), and authorized production backend deployment remain open.

---

## 1. Account & Production Compatibility Diagnosis

### Root Causes Found on Client (`1cb72b0f9` / `377722aa6`)
1. **Cold-Start Profile Barrier Reset Loop (`#0085`):**
   - `AuthManager.restoreSession()` falls back to cached `AuthState.FirebaseAuthenticated(user)` from `AuthPreferences` when `FirebaseAuth.getInstance().currentUser` has not yet hydrated on startup.
   - `AppModule.beforeStateChange` called `localPrincipal(state, preferences)` (`LocalPrincipalResolver.kt`), which required live `FirebaseAuthService.getCurrentFirebaseUser()?.uid == state.user.id`, returning `null` during cold start.
   - Seeing `principal == null`, `beforeStateChange` invoked `exitForProfileChange(app, profile, null)`, resetting `active_owner` back to Guest and restarting the process — leaving users trapped in the `"Account unavailable"` screen in `MainActivity.kt` on relaunch.
   - In addition, `AuthStateListener` could receive an initial `currentUser == null` callback before Firebase SDK hydration completed and clear `AuthPreferences`, and `canShowLocalProfile` (`LocalProfileGate.kt`) lacked cached Firebase principal support for `BackendUnavailable` and `RestoringSession`.
2. **Google Sign-In `NoCredentialException` Failure:**
   - `FirebaseAuthService.signInWithGoogle()` only attempted `GetGoogleIdOption` (One Tap) and mapped all `GetCredentialException` errors directly to `NETWORK_ERROR`, never falling back to `GetSignInWithGoogleOption` when no saved Google credential was pre-selected (`NoCredentialException`), and also raced with `AuthStateListener`.
3. **Broken Firebase Profile Mutations & Avatar Loads:**
   - `SettingsAccountScreen.kt` passed `AuthState.FirebaseAuthenticated` into `AccountEditor`, whose avatar fetch (`loadAvatar`), profile edit (`updateProfile` username+displayName), avatar save/remove, email change, and password change all entered `AuthManager.withAccount`, which strictly rejected any non-`AuthState.Authenticated` (Supabase) state with `"Sign in to edit your account."`
   - `FirebaseAuthService.signInWithGoogle` / email methods also lost `AuthErrorType` granularity inside `AuthManager`.

### Production Environment Compatibility Audit
- **Account Sync (`AccountSyncModule.kt`):** Release builds default `AccountSyncPreferences` server host to `AuthPreferences.DEFAULT_PROD_HOST` (`https://api.yakusoku.app`) targeting `/api/v1/account-sync/{state,push,pull,erase}`. Production deployment has **not** occurred yet: running sync against `api.yakusoku.app` requires deploying Alembic revision `0003_account_sync_journal`, setting `FIREBASE_PROJECT_ID` (`yakusoku` per `app/google-services.json`), and provisioning Firebase Admin ADC credentials on the server.
- **Auth vs. Sync Isolation:** Authentication state (`FirebaseAuthenticated`) is decoupled from optional synchronization. When sync is disabled (default) or fails against an undeployed/unreachable host, `AccountSyncCoordinator` preserves authentication and local data, surfacing `RETRYABLE` / `INCOMPATIBLE` / `AUTHENTICATION` status without signing the user out.
- **Firebase OAuth Client Binding:** `app/google-services.json` includes debug certificate SHA-1 `5c84d2e43d6c734df9b421d35eed3362fdf5babe`, matching the local `~/.android/debug.keystore`. Release signing keys must still be registered in Firebase Console before release builds.
- **Token Logging:** No tokens, emails, UIDs, or raw provider exception messages are emitted to diagnostic logs (`AuthManager`, `FirebaseAuthService`, `YakusokuAuthDiagnostics`).

---

## 2. Repairs Implemented

### Account Recovery (`2d695059f`)
- **Profile Barrier & Cold-Start Preservation:** Added `savedFirebasePrincipal(user)` and updated `canShowLocalProfile` (`LocalProfileGate.kt`) and `AppModule.beforeStateChange` so cached `FirebaseAuthenticated`, `BackendUnavailable`, and `RestoringSession` principals matching the active `LocalProfileStore` slot stay unlocked across cold starts without relaxing `localPrincipal()` cloud sync requirements or permitting cross-account mismatches.
- **AuthStateListener & Race Guards:** Added `firebaseAuthOpInFlight` and `sawLiveFirebaseUser` guards in `AuthManager` so cold `null` emissions before Firebase hydration never clear stored preferences, while explicit/external sign-out after a live session still clears cleanly. Preserved exact `AuthErrorType` values from Firebase failures.
- **Google Sign-In Fallback & Firebase Mutations:** Added `GetSignInWithGoogleOption` fallback on `NoCredentialException` and `mapFirebaseAuthException(...)` in `FirebaseAuthService`, implemented Firebase `updateDisplayName(...)` and `changePassword(...)` (re-authenticating with `EmailAuthProvider.getCredential`), added `ProfileValidation.displayName(...)`, and updated `AccountEditor` / `ProfileEditDialog` (`isFirebaseAccount`) and `rememberAccountAvatar(allowRemoteAvatar = !isFirebaseAccount)` so Supabase-only email/avatar actions are hidden for Firebase accounts while display name editing and password changes work properly.

### Adaptive Source Selection (`14adb88b2`)
- **Genuine Playback Usage Query:**
  - Fixed a latent bug in `YtieBehaviouralEngine.contentRefForEpisode` (`sourceIdOverride`) where AniList entries (`anime.source == LocalAnimeSource.ID = 0`) recorded `source_id = 0` in YTIE events instead of the active playback `sourceId`.
  - Added `SourceUsageStat` (`domain`), `YtieEventRepository.getSuccessfulSourceUsageStats()`, and indexed SQLDelight query `getSuccessfulSourceUsageStats` (`ytie_behavioural.sq`) counting `COUNT(DISTINCT playback_session_id)` for non-imported (`is_imported = 0`) `MEDIA_LOADED` events with valid non-local source IDs, tie-breaking by `max(occurred_at_utc) DESC` then `source_id ASC`. Duplicate `MEDIA_LOADED` callbacks per session, failed/error sessions, browsing, and imported records are excluded.
- **Ranking & Extension Distinction:** Added `AdaptiveSourceSelector`, keeping `AnimeExtension.Installed.pkgName` distinct from individual `AnimeSource.id` / `lang` entries. Excludes disabled sources, unsupported `libVersion`, NSFW extensions when disabled, and incompatible languages, and promotes a language-compatible sibling within a most-used extension if the directly used source is disabled/removed.
- **Precedence & Non-Blocking Anime Details Integration:** Updated `AnimeScreenModel`:
  1. Valid explicit manual override (`yakusoku.selected_source_id`) in `memo` takes immediate precedence.
  2. Most-used eligible source (or compatible source from most-used extension) via `FranchiseIdentity.matchProvider` (bounded to max 3 attempts and per-request timeouts) reusing `yakusoku.provider_url_<sourceId>` caches.
  3. Next-ranked eligible source with a reliable match.
  4. Existing `anime.source` fallback (or `null`), preserving existing cached episodes offline, episode progress, and remembered streams.
  - Cancels/discards stale async jobs on disposal (`observeSourcesJob` + `adaptiveSourceJob`), rapid navigation, or manual source override; never leaves sticky `MatchingStatus.Matched` (`"Correct entry selected"`); never writes `yakusoku.selected_source_id` or emits false `DETAILS_SOURCE_CHANGED` YTIE events on automatic selection; respects `ytiePreferences.enabled()` and `basePreferences.incognitoMode()`.
- **Preference UI:** Added `SourcePreferences.autoSelectPreferredAnimeSource()` (default `true`, not synced in new sync schema) and `SettingSwitch` `"Automatically select preferred source"` under Personalization -> `More watching preferences`, asynchronously displaying the current preferred source when YTIE usage data is available.

---

## 3. Verification Results

- **Domain & Focused Android Unit Tests (after final code edits):**
  - Command: `./gradlew --offline --max-workers=2 :domain:testDebugUnitTest :app:testDebugUnitTest --tests '*AuthManagerTest' --tests '*AccountManagerTest' --tests '*LocalPrincipalResolverTest' --tests '*LocalProfileStoreTest' --tests '*Milestone35A1Test' --tests '*Milestone35A2Test' --tests '*AccountUiTest' --tests '*PremiumAccountUiTest' --tests '*AccountSyncStoreTest' --tests '*Milestone35A6Test' --tests '*YtieEngineAndStorageTest' --tests '*AdaptiveSourceSelectionTest' --tests '*AnimeDetailsMetadataAndSourceTest' --tests '*EpisodeDiscoveryIndependenceTest' --tests '*PlayerViewModel*Test'`
  - Result: **`BUILD SUCCESSFUL`** — **387 executed (`:domain` + 15 targeted `:app` suites), 0 skipped, 0 failed**.
- **Backend Unit Tests:**
  - Command: `(cd backend && .venv/bin/python -m pytest -q)`
  - Result: **123 passed, 17 skipped** (live-PostgreSQL sync integration tests skipped without running DB; 0 failures).
- **Hygiene:** `git diff --check` clean (0 issues).

---

## 4. APK Artifact Verification

- **Artifact Path:**
  - `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`
  - Staged copy: `app/build/outputs/patch-01/yakusoku-patch01-arm64-v8a-debug.apk`
- **Source Commit:** `14adb88b2690bd450120332c21f7c8b4b6fbc422` (`14adb88b2`)
- **Package ID:** `xyz.jmir.tachiyomi.mi.dev`
- **Version:** `0.18.2.1-8372` (`versionCode=132`)
- **ABI / Native Libraries:** `arm64-v8a` (verified `lib/arm64-v8a/libmpv.so`, `libavcodec.so`, `libconscrypt_jni.so`, `libffmpegkit.so`, etc.)
- **Signature (`apksigner verify --verbose --print-certs`):**
  - APK Signature Scheme v2: `true` (`Signers: 1`)
  - Certificate DN: `CN=Android Debug`
  - Certificate SHA-256: `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`
  - Certificate SHA-1: `5c84d2e43d6c734df9b421d35eed3362fdf5babe`
- **APK SHA-256:** `f8c26c9f46fa3ab91b6dfdd5df698d085e55682e222a0b300dbb02c119bf88fb` (96 MiB)
- **Open Build Note:** `#0084` D8 Kotlin metadata rewrite warnings during `dexBuilderDebug` remain open (pre-existing).

---

## 5. Pending Physical-Device & Production Acceptance Gates

1. **Physical-device acceptance (`PHYSICAL_DEVICE_ACCEPTANCE.md#d-post-release-candidate-patch-01-checks`):** Verify Google/Email sign-in, cold-start restart, offline session retention, non-destructive sync status, and Adaptive Source Selection live with real extensions and MPV playback. Not claimed from automated unit tests.
2. **Production backend rollout (`PRODUCTION_DEPLOYMENT_RUNBOOK.md`):** Authorized run of Alembic `0003_account_sync_journal`, Supabase `20261113_feedback_taste_sync.sql`, `FIREBASE_PROJECT_ID`, and Firebase Admin ADC provisioning before enabling cross-device sync on `https://api.yakusoku.app`.
3. **Existing open Stage H gates (`RELEASE_ISSUES.md`):** `#0052`/`#0056` startup ANRs, `#0083` catalog latency variability, `#0084` D8 warnings, `#0027` two-device replay, native MPV/visuals acceptance.
