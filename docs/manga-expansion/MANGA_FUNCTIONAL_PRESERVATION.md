# Preservation and acceptance

## Storage and ownership

- LocalProfileStore binds a process to a validated slot. MainActivity checks canShowLocalProfile and ReaderActivity calls BaseActivity.redirectIfProfileLocked before loading content. Keep the Patch 01 restoration barrier and explicit guest adoption. A different account must restart into its own slot.
- The original slot retains tachiyomi.db and tachiyomi.animedb. Later slots use profile_<slot>.db and profile_<slot>.animedb. The app opens separate SQLDelight schemas with foreign keys and WAL. No reset, import, rewrite or migration was added. No production data was used for validation.
- StorageManager keeps the original local directory for the legacy slot (including adoption). Other profiles use local_profile_<slot> under their selected storage root. Only the original slot resolves the old chapter download directory. Manga queue, pending deletion, index and temporary cache names are isolated. No files are moved. Existing files outside the selected directory are not imported automatically. This scopes in-app lookup, not operating-system access to external storage.
- MangaCoverCache already receives the profile directory. ChapterCache now includes the slot and separates manga ID from URL in the page-list key. Old temporary cache entries are not consulted. The existing 100 MiB bound applies per slot.
- The local source may generate a cover or .noxml marker and convert legacy details.json to ComicInfo.xml. Use disposable copies for acceptance. Existing local records that point to unavailable files or retired providers must remain intact. Never use cleanup or migration as a workaround.
- The source and download managers remain singleton factories. M1 drops explicit startup requests for both. Existing services can still resolve them. No new startup library scan or network task was added.

## Boundaries

Manga library and global search use independent settings. Anime preference keys are unchanged. New manga display keys use their own defaults. Global appearance, security, motion and You remain shared. Account authentication, account sync, YTIE scoring, anime source usage and MPV have no implementation changes. The manga worker uses a separate refresh time and notification action. No new repositories or telemetry were added. Legacy chapter download swipes are disabled without overwriting stored preferences. Download notification actions are removed.

## Acceptance protocol

Use synthetic guest and two synthetic accounts, never production libraries. Preserve prior release gates in [the register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md).

1. Record anime library, category, progress, history, profile, active edition, YTIE event totals and adaptive usage. Use overlapping numeric IDs in the manga fixture. Cold-launch with cached Firebase during delayed hydration and without sync. Check guest choice, fallback sign-in, switch and explicit sign-out.
2. Switch from anime search with query and filters to Manga. Explore the local source, pin it, disable and re-enable it. Search a known title and a miss. Open details, favorite, assign a category and check chapter ordering. Test missing and revoked folders without deleting records.
3. Read directory, archive and EPUB fixtures. Exercise each mode, navigation, brightness, zoom, orientation, spread options, transitions, background, process recreation and resume. Check completion, history duration and incognito suppression. No chapter download action should be exposed.
4. Add a chapter to an eligible favorite and refresh. Check Updates, the chapter notification, Schedule and Back. Verify the selected category, search, scroll and display independently in both modes. Test tablet rail, compact bar, TalkBack, large font and disabled animations.
5. Reopen each profile. Compare anime snapshots and verify no cross-profile titles, covers, pages, queued work or stale notification access. Check integrity and foreign keys on copies. Require zero manga-attributed anime impressions, successful playbacks, viewing sessions or seeks. Verify real anime playback still drives Adaptive Source Selection.

## M2 additions

Use [controlled APK and repository checks](STAGE_M2_HANDOFF.md) with separate disposable profiles. Capture source IDs, repository approvals, manga settings, category, chapter progress and history across disable, revoke, update, removal and restart. Confirm that lost providers preserve records and that reinstall requires review. Match anime and manga IDs deliberately. Confirm anime extension management, account recovery, playback attribution and YTIE totals independently. Preserve all earlier acceptance gates.

## M5 consolidated acceptance

Run [PHYSICAL_DEVICE_ACCEPTANCE.md](../design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md) (Sections A–J, and Section K only after authorized production deployment) against `app/build/outputs/manga-m5/yakusoku-0.18.2.1-8406-m5-arm64-v8a-debug.apk`. Verify adaptive manga source switching preserves `M1` records and chapters without destructive migration, notification routes enforce active profile slots, and all M1–M4.5 capabilities remain intact.
