# Physical-device acceptance

Run this consolidated protocol on an ARM64 Android device before accepting any release candidate. Never generate artificial consumption or test edits in a real user profile; use disposable fixtures, local archives, or synthetic test accounts for destructive or behavioral checks.

## Verified release candidate artifact

- File: `app/build/outputs/manga-m5/yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk`
- Package: `xyz.jmir.tachiyomi.mi.dev` (`versionCode = 132`, `versionName = 0.18.2.1-8406`, `arm64-v8a` only)
- SHA-256: `b9ac41642d2ddf74372fbcbd27736f44bae4626abcd61f316840f722cd3028e8`
- Signing: Android Debug certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee` (APK Signature Scheme v2; matches `stage-h` / `manga-m45` debug candidates; NOT production-distribution signed)

## A. Installation and data preservation

- Prerequisite: create a local backup (`.tachibk`) and record existing anime/manga library counts, categories, progress, history, and extension trust state.
- Steps: confirm `adb` sees a single authorized ARM64 device (`adb devices -l`), verify APK SHA-256 matches `SHA256SUMS`, install over the prior debug build with `adb install -r app/build/outputs/manga-m5/yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk` (upgrade path; never wipe app data).
- Expected: upgrade succeeds cleanly; existing anime/manga library items, categories, episodes/chapters, playback/reading progress, watch/reading history, and profile slot assignments survive intact and persist across force-stop and relaunch.

## B. Account recovery and startup

- Prerequisite: build installed cleanly on physical hardware; synthetic test account available alongside a cold-start trace.
- Steps:
  1. Launch cold; verify startup completes promptly without ANR (`#0052/#0056`), no lazy manga extension loading or YTIE startup stall blocks UI rendering.
  2. Test Patch 01 account states: cached Firebase restore on relaunch, delayed Firebase hydration, local profile access barrier while locked, explicit sign-out returning cleanly to guest slot, switching between synthetic accounts A and B, and guest adoption/separation choice.
- Expected: zero ANRs (`#0052/#0056`); locked profile blocks cross-account UI/worker access; signing out and switching accounts keeps each account's databases, preferences, and recommendation caches isolated.

## C. Core anime experience

- Prerequisite: at least one working anime extension/source and episode.
- Steps: inspect Anime Home, Explore, Search, Anime Details, Library, Schedule, Statistics/Personalization; open an episode in MPV `PlayerActivity`; adjust subtitle/audio/gesture controls and Picture-in-Picture / rotation.
- Expected: Cinematic Noir layout renders smoothly; actual MPV hardware/software video playback succeeds without crashes; episode progress (`last_second_seen`, `seen`) and YTIE playback timeline persist accurately.

## D. Manga extension installation and trust

- Prerequisite: approved HTTPS test extension repository and controlled signed test extension APK (API 1.4/1.5).
- Steps: attempt adding an unapproved or non-HTTPS repo; approve test repo explicitly; install an extension APK via Android OS package installer; inspect untrusted warning and grant explicit per-build trust; disable/revoke trust and uninstall extension via OS Settings.
- Expected: unapproved/HTTP/redirect repos and invalid packages are rejected; explicit trust is required per build `(pkgName, versionCode, signerSha256, installedAt)`; Android DEX classloader loads and executes online catalogue/chapters cleanly; revocation/uninstallation immediately removes sources cleanly with safe stub fallback.

## E. Native manga reading

- Prerequisite: both local CBZ/folder fixture (`LocalMangaSource`) and controlled online manga chapter.
- Steps: open `ReaderActivity`; navigate across multiple visible pages, zoom/pan, tap/hardware volume keys, open quick reader settings (LTR/RTL/Webtoon/Dual-page split), rotate screen, background and kill app process, then reopen from Manga Details / Continue Reading.
- Expected: native `ReaderActivity` renders sharp pages via `libimagedecoder.so` without clipping or overlapping system bars; rotation preserves reading session without creating false new sessions; process death restores exact saved `last_page_read` and `read` state.

## F. Manga library, history and updates

- Prerequisite: sample manga in custom categories and multi-chapter series (including decimal chapters e.g. `10.5` and multiple scanlators).
- Steps: test custom categories, display modes, unread/downloaded/bookmarked filters, bulk mark-read and category actions; open Reading History (`Continue Reading` / `Resume reading`) and verify decimal/scanlator identity; trigger Updates and delete a single history item.
- Expected: deleting history removes only history entries while leaving library membership and chapter progress intact; zero unimplemented download buttons/claims appear (`MANGA_FUNCTIONAL_PRESERVATION`).

## G. Unified recommendation intelligence

- Prerequisite: synthetic clean profile; verify `Record reading activity` starts OFF (`false`) by default.
- Steps:
  1. Keep recording OFF and browse Home/Explore; verify unpersonalized fallback labels (`Popular manga`, `Explore sources`) appear cleanly without fake personalized rails.
  2. Enable `Record reading activity` (`ytie_reading`); navigate multiple visible pages in `ReaderActivity` and trigger voluntary navigation; test with `Incognito mode` ON.
  3. Inspect `Matches your taste` in Manga Home & Explore, toggle `Use my anime and manga tastes together` (`cross_media_transfer`) ON/OFF, test explicit choices and `Statistics -> Manga` 24-hour follow-up counts, and run `Export` + `Delete all`.
- Expected: visible-page and incognito boundaries are respected cleanly; disabling transfer removes transferred anime influence immediately; `Delete all` erases `ytie_reading` and choices and clears recommendations immediately.

## H. Anime and manga Adaptive Source Selection

- Prerequisite: anime title and canonical manga title available across 2+ compatible installed sources, with prior reading sessions favoring Source A (`ENGAGED`, not merely `VISIBLE`).
- Steps: open Manga Details from Library and from `Matches your taste` (`fromSource = false`); inspect automatic source match and `MangaSourcePicker`; manually pick Source B and reopen; switch back via `Reset to original source`; test with recording disabled, Source A disabled, incognito ON, and local manga.
- Expected: manual selection overrides adaptive ranking cleanly; automatic switch to Source B loads Source B's chapters in `M2` without modifying `M1`'s library membership, categories, or chapter read states/progress; toggling `Automatically select preferred manga source` in Personalization -> Manga works independently from Anime and never silently enables `Record reading activity`.

## I. Accessibility and visual acceptance

- Steps: inspect Anime, Manga (`MangaSourcePicker`, `MangaScreen`, `ReaderActivity`), and Shared screens (`You`, `Extension Hub`, `Account`, `Settings`, dialogs/sheets, loading/empty/error states) with TalkBack ON, Android Font Scale `1.3x+`, Reduce Motion enabled, and tablet/foldable width.
- Expected: no clipped labels, 48dp+ touch targets across interactive controls, visible sheet footers on long lists, `adaptive navigation` rail on wide screens, and TalkBack announcements match media (`manga`/`chapters` vs `anime`/`episodes`).

## J. Privacy, deletion and profile isolation

- Steps: switch between synthetic Account A and Account B (with overlapping numeric IDs `1L` in DB/notifications); trigger update notification under Account A, switch to Account B, tap leftover notification; inspect `Export reading data` JSON and `accountsync` state.
- Expected: stale notification routes from Account A are ignored under Account B (`EXTRA_PROFILE_SLOT`); `CoverCache`, `ChapterCache`, `ConfigurableSource`, and databases stay isolated; local reading observations and manga preferences never leak into anime sync or account backup incorrectly.

## K. Authorized post-deployment synchronization acceptance

- Prerequisite: ONLY after explicit authorization and execution of backend deployment per `PRODUCTION_DEPLOYMENT_RUNBOOK.md`.
- Steps: run `#0027` live two-device anime account-sync replay using synthetic accounts (verify anime library, settings, watch progress, YTIE timeline parity; preserve deferred `#0032` feedback provenance boundary and verify manga & reading data stay local); verify logout/wipe isolation and BFF fallback telemetry (`0` silent failures).
- Expected: two-device anime sync converges losslessly without duplicating episodes or leaking manga/reading state.

## L. Manga Repair 01

Use a disposable test profile and authorized fixtures. Record Android version, build, source language, displayed diagnostic and redacted screenshots.

1. With no online manga extensions installed, open Manga Home and Explore. Check the featured work and each section. Search, switch Manga/Manhwa/Manhua, choose a genre, paginate and return from Details. Repeat offline after loading a feed. Confirm local folders still work.
2. Open a work with unknown totals. Check cover, creators, synopsis and missing counts. Verify the unavailable source action. Save it, reopen from Library, then remove it. Switch profiles and confirm isolation.
3. Compare both Extension Hub tabs, including search, language, updates, repositories, empty results, TalkBack, large fonts and retained filters. Add only a verified repository. Check its fingerprint, counts and errors.
4. On a test device, install controlled fixture 1, review its signer, trust it and open its catalogue. Update to 2 then 3, approving each build. Refresh the fixture chapter before opening it with build 3. Reopen after a restart and verify its memo and page progress. Build 4 must be reported as unsupported. Check disable, revoke, uninstall and anime regression.
5. With an authorized source that carries the selected AniList work, test manual selection, automatic selection after consent, a tied match, a disabled source and no results. Confirm only the chosen edition opens, no automatic reading starts and progress remains independent. The synthetic Orbit fixture is for source-local reading only.
6. Verify reading consent defaults off. Check explicit preferences, hard exclusions, transfer, deletion and incognito behavior. Compare Anime Explore before and after.

Do not start Project Velocity until the user confirms all three reported problems are resolved on their phone.

## M. Patch 02 · phone confirmation required

Use a disposable profile, authorized test accounts and the ARM64 APK identified in PATCH_02_REPORT.md. Record build, Android version, device, font scale and animation settings. Redact identities and all credentials.

1. In Anime, open You. Tap the profile header, go back, then tap Account and Firebase sync. Repeat in Manga and from the Settings profile. As Guest open email sign-in, registration and recovery, then back out. Capture the account and email screens.
2. Sign in to test account A. Repeat both entries. Confirm the account editor, sync status and Back. Cold start offline with cached A, open while restoration is pending, reconnect, then retry. Test unavailable sync and expired credentials on a controlled fixture. Check authorized local access, no forced logout and no other profile's data.
3. Switch to B, then explicitly sign out. Check both entries at each step. Verify no A photo, profile, library or sync authority appears under B. If a crash occurs, retain the redacted exception class, cause chain, first app frames and state.
4. Record both selector states and a short switch in each direction. Check Home, Explore, Library, Schedule/Updates and You. Scroll deeply, filter and paginate in each medium. Switch away and back, including during loading and offline. Confirm position, results, filters, Back and Anime search return. Check for flashes, jumps, stale taps and duplicate requests.
5. Tap rapidly, rotate mid-switch, background and resume, then recreate the process from Recents. Confirm the final selection and restored tab. Open and return from reader and player. Verify progress and audio lifecycle.
6. Repeat on a tablet and with large type, TalkBack, minimal app motion and Android animator scale zero. Verify one selected item, readable labels, reachable rail items, no directional motion when disabled and no focus on outgoing content.

Keep Project Velocity blocked until the user confirms account entry and media switching on their phone.

## Velocity V7

- [ ] Run [V7 device procedure](../../project-velocity/STAGE_V7_HANDOFF.md) with authorized fixtures. Attach redacted startup, scrolling, switching, PSS, 4/16 KiB, JNI, upgrade and shrunk runtime results.

## Velocity V8

Run [candidate protocol](../../project-velocity/STAGE_V8_HANDOFF.md) before acceptance. Record each device, variant, signer, APK hash and outcome separately. Use synthetic profiles for failure injection. Preserve redacted traces privately and stop on data loss, wrong owner, crash or ANR.
