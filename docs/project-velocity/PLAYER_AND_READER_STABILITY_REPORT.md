# V8D player and reader loader lifecycle

#0102 PlayerActivity copied scripts, script options, shaders and fonts without closing stream pairs, and ran font copy and custom-button scripting in detached IO scopes that could write MPV state after activity destruction.

- All four copy loops now call shared `copyUniFileContents` in `PlayerFileCopy.kt`, which closes the source stream and then the target stream with `use` even when opening the target or copying fails.
- `copyFontsDirectory` and `setupCustomButtons` run on `lifecycleScope`, guard a null `scriptsDir()?.filePath` before building the Lua loader path, and skip late MPV property/command writes when `isDestroyed || player.isExiting`.
- `PlayerFileCopyTest` verifies stream closure on successful copy, copy failure and target-open failure. Host tests passed; physical descriptor growth, destroy during setup and late MPV callbacks remain unverified because no reliable device or emulator is available.
- Residual: `copyFontsDirectory` is still launched before `player.initialize` finishes, so the guard prevents late writes but does not change setup ordering. IO failures from copy loops still propagate from their coroutine/caller instead of being silently suppressed. Treat these as native verification items, not covered by the host helper test.

#0129 ChapterLoader assigned a loader before page loading succeeded, left it assigned on failure, replaced it without recycling on retry and published `State.Error` for cancellation.

- `loadChapter` now recycles and clears a failed loader, recycles any stale loader when replacing it or when loader lookup itself fails, and rethrows `CancellationException` without setting `State.Error`.
- `ChapterLoader` is `open` with a `protected open getPageLoader` test seam used only to inject loader behavior in the regression test.
- `MangaReaderStageM3Test.chapterLoaderRecyclesFailedAndReplacedLoadersAndKeepsCancellationOutOfErrorState` checks failure recycling and state, stale-loader cleanup on lookup failure, replacement cleanup, and cancellation recycling with the chapter left `Loading`. Host test passed.
- Cancellation is not claimed to interrupt native work; existing reader generation fences still decide stale publication. Native reader and archive teardown were not exercised on a device.

Verification command:

```sh
./gradlew :app:testDebugUnitTest \
  --tests "eu.kanade.tachiyomi.ui.player.PlayerFileCopyTest" \
  --tests "eu.kanade.tachiyomi.ui.reader.MangaReaderStageM3Test.chapterLoaderRecyclesFailedAndReplacedLoadersAndKeepsCancellationOutOfErrorState" \
  --tests "eu.kanade.tachiyomi.data.library.UpdateFailureTest"
```

Result: 5 tests passed, 0 failed (`PlayerFileCopyTest` 3, `MangaReaderStageM3Test` 1, `UpdateFailureTest` 1) with Gradle 8.13 and OpenJDK 17.0.21. No production APK was rebuilt or signed for this source change.
