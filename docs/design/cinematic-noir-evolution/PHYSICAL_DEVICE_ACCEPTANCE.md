# Physical-device acceptance

Use one record per build and device. Record APK hash, signer, model, RAM, Android/API, locale, zone, window dp, font scale, network, free space, result and redacted evidence. Mark unavailable cases pending. Stop on data loss, wrong account, ANR or unintended upload. Keep traces private.

## A. Local APK

1. Use an isolated ARM64 phone or spare Android user with no valuable data. Check the [candidate fingerprint](RELEASE_READINESS_REPORT.md). Verify the APK with `apksigner verify --print-certs "$APK"` and `sha256sum "$APK"`. Install with `adb install "$APK"` on an unused test device. If already installed, stop and use B. The debug package is `xyz.jmir.tachiyomi.mi.dev`. Stay in guest mode. Use two permitted local episodes with multiple audio/subtitle tracks and a controlled authorized source with multiple variants.
2. Record first installation separately. Let system startup settle. In Android Studio run ColdStartupBenchmark and WarmStartupBenchmark from [StartupBenchmark.kt](../../../macrobenchmark/src/main/java/tachiyomi/macrobenchmark/StartupBenchmark.kt) on the benchmark variant. For this debug APK record three force-stop/launcher starts, then three activity recreations with process retained. Verify PID changes for cold and stays for warm. Returning from Home to an existing activity is hot. Use System Trace and a screen recording to time launch to first drawn frame, first responsive tab action and completion of each observable restore, DB migration, YTIE recovery and worker job. Report samples separately by build and guest/account state. Do not count splash or loading as usable. For a stall save timestamp, process, main and lock-owner stacks, system scheduling, I/O, ANR reason and private bug report. Compare launcher/System UI and Play Services responsiveness. Stop after one captured failure. A clean run alone cannot close #0052/#0056.
3. Visit Home, Explore, Library, Schedule and You. Test reselect, quick switches, interrupted animations, nested Back and rotation. Check search query, removed chips, filters, scroll and destination restoration. Recomposition and restoration must not emit clicks. Scroll recommendations into view once, inspect local export for duplicate or hidden impressions. Test offline, loading, retry, no results and artwork fallback. Return to a cached poster and switch titles quickly. No wrong poster or input reaching outgoing content.
4. In Library switch grid/list, search, filter, sort, create a category, select/invert and move test entries in bulk. Check progress. Change week, day, zone and library filter in Schedule near local midnight. Check actual timestamps and notification state. Restore zone. Inspect installed extensions and permitted sources, including local refresh. In Details expand synopsis, switch seasons, match and switch source, cancel and retry. Verify episode identity, watched status and progress. Source-match message must clear on dismissal or navigation and stay cleared on return.
5. Open Continue Watching body for Details. Tap Resume episode separately for one-tap playback. Verify Dub, Sub, Other, Unclassified groups in order, resolution ordering within each and selected server. Cancel, fail and retry a variant. Only successful load may replace remembered selection. Remove that option and verify fallback. Inspect test preferences/export for transient URLs or credentials. Require actual MPV picture and sound.
6. Play, pause, seek, change speed, tracks, subtitles and episode. Test gesture seek, volume/brightness, screen lock, rotation, PiP and background playback where supported. Interrupt playback, reopen and verify saved position, correct edition and recovery without double credit. Repeat local playback offline. Check explicit errors for unavailable remote media.
7. Use genuine test viewing, including pause, buffer, repeated interval and midnight crossing. Compare History and all seven Statistics groups with observed data. Verify active versus consumed, unique, repeated, paused and buffered time, completions versus sessions, unavailable legacy fields, date filters, actual calendar month, blanks, intensity key, chart units and overlapping genre denominators. Check export, pagination and per-title drill-down. Verify changes after restart and selective deletion.
8. Use an eligible populated local test profile. Check insufficient evidence separately. Clear inferred corrections with an explicit like, dislike and exclusion in turn. Preserve same-feature choices and title feedback. Clear explicit polarity independently. Cancel then confirm full feature reset. Reopen and verify rebuilt results. Check recording off, incognito, raw search default off, retention and export. Perform selective and full erasure only in this disposable profile. No stale private results after relaunch. Verify Settings persistence.
9. Run the [visual matrix](VISUAL_ACCEPTANCE_REPORT.md) including TalkBack, large fonts, reduced motion and expanded windows. Capture each failing state and the shortest reproduction.

## B. Upgrade and existing data

Use a disposable clone or prior signed debug installation with synthetic records. Keep the original untouched. Obtain a verified encrypted backup and prove restoration on a spare device before any migration. An application export may omit private history, account keys and pending operations. Never uninstall, clear data, force a downgrade or bypass a signer mismatch. If a safe clone is unavailable, defer.

Record package, certificate, version, schema and counts. Include a pre-YTIE database and later profiles with categories, history, partial progress, editions, timelines, explicit feedback, corrections and pending sync where supported. Disable network. Install the same-signer update with `adb install -r "$APK"`. Compare counts, IDs, settings, slot ownership and resume points after two launches. Inspect copied databases with SQLite integrity_check and foreign_key_check. Check older sessions have no invented active windows. On failure preserve the failing copy and restore the isolated backup on compatible software.

## C. After authorized deployment

Use two isolated installations and test-only accounts A and B. Repeat for each configured provider. Never merge by matching email.

1. Decline guest adoption, verify isolation, then test explicit adoption in a separate guest slot. Switch A/B and sign out while offline. No prior library, history, credentials or private recommendations may appear.
2. With consent disabled verify absence of private uploads. Enable only intended categories. Edit library, categories, settings and progress offline on device 1. Interrupt delivery, reconnect and retry. Verify outbox drains, duplicate acknowledgments have no extra effect, device 2 restores all batches and cursor survives restart.
3. Compare session and edition IDs, timeline totals and locally reconstructed YTIE results after reopening device 2. Separate server-synced projections from local-only corrections and the Supabase feedback RPC. Check independent concurrent edits and expired/revoked credentials. Verify no cross-owner reads or writes.
4. Disconnect device 2, delete a test record and erase a consented category on device 1. Reconnect stale device 2. Check tombstone, generation fence, no resurrection and refreshed reports. Close #0027 only with real restore and replay evidence.

## D. Post-Release Candidate Patch 01 checks

Record APK SHA-256, signer, model, Android API, build date, and pass/fail per item on an isolated ARM64 test device (do not use production accounts with unsaved data).

### Account recovery checks

1. Open Settings / More -> Account while in Guest mode. Verify `GuestAccountPanel` renders without errors.
2. Test Google Sign-In (`Sign in with Google`) and/or Firebase Email Sign-In / Account Creation (`Sign in with email`). Verify login completes and lands on `AccountEditor` showing read-only Email, Sign-in method, and Edit profile (Display name). Verify `Change password` appears only for Email/password accounts and no broken Supabase avatar/email actions appear.
3. Force-close and cold-launch the application (`am force-stop xyz.jmir.tachiyomi.mi.dev` or swipe away from recents and relaunch). Verify the signed-in Firebase account restores cleanly without triggering the "Account unavailable" lockout or resetting to Guest, and verify local library/watch progress/settings remain intact.
4. Enable Airplane Mode / go offline and cold-launch again. Verify local authentication state and all local data remain accessible without erasing history or preferences.
5. Verify Account Sync status displays accurately (disabled by default until enabled; if enabled against undeployed `https://api.yakusoku.app`, reports a recoverable sync error without signing the user out).
6. If any physical-device authentication error persists, capture redacted diagnostics via `adb logcat -d -v time | grep -iE "YK_AUTH|FirebaseAuth|CredentialManager|LocalProfile"` (no tokens or emails are logged by Yakusoku).

### Adaptive source selection checks

1. Verify Settings -> Personalization -> `More watching preferences` -> `Automatically select preferred source` is ON by default.
2. Successfully play at least one episode from Extension/Source A (wait for video picture & audio to start loading). Optionally open `More watching preferences` and verify `Current preferred:` reflects Extension A.
3. Open a different anime (from Home/Explore/Search) that has NO manual source selection. Verify Anime Details opens immediately without blocking, resolves and selects Extension A automatically, loads episodes cleanly, and leaves no persistent `"Correct entry selected"` banner.
4. Open an anime unavailable on Extension A (or temporarily disable Extension A in Browse). Verify safe fallback to the next-ranked matching source or existing fallback without crashing or losing watch progress.
5. Manually change the source on an anime via the source selector, play/browse, then leave and reopen the anime. Verify the manual source choice is preserved over the adaptive default and remembered stream / episode progress stays intact.
6. Successfully play from another source until it becomes most-used, and confirm subsequent unconfigured titles follow updated session usage.
7. Disable `Automatically select preferred source`, open a new unconfigured anime, and verify original fallback selection returns.
