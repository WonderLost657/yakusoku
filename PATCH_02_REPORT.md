# Yakusoku Patch 02

The user confirmed Manga Repair 01 on their phone. Starting HEAD was `175e723a7`, two documentation commits after the reported 8414 source `cc1a34a08`. All Patch 02 commits are local. Project Velocity remains deferred.

## P2A · account initialization

Both the You profile header and “Account and Firebase sync” push `SettingsAccountScreen`. Settings and the invitation use it too. The email route is a separate guest action. These composables observe the shared AuthManager directly. MoreTab uses the same routes for both media.

Before repair, two Robolectric checks failed using production preference and journal registration with isolated database, network and auth dependencies. One resolved the coordinator directly. The other composed the route, moved from RestoringSession to FirebaseAuthenticated without live Firebase and used a user with no display name or avatar. Relevant trace excerpt, with Kotlin inline line numbers as reported:

```text
uy.kohesive.injekt.api.InjektionException: No registered instance or factory for type interface eu.kanade.tachiyomi.data.accountsync.AccountSyncPolicy
    PatchedDefaultRegister.getInstance(PatchedDefaultRegister.kt:109)
    AccountSyncModuleKt.registerAccountSync$lambda$3(AccountSyncModule.kt:93)
    ...
    AccountJournalSectionKt.AccountJournalSection(AccountJournalSection.kt:283)
    ...
    SettingsAccountScreenKt.AccountEditor(SettingsAccountScreen.kt:457)
    SettingsAccountScreen.Content$lambda$20(SettingsAccountScreen.kt:141)
```

The coordinator constructor takes AccountSyncPolicy. The inferred Injekt lookup used this interface while the module registered FirebaseAccountSyncPolicy under its concrete type. The crash occurs while constructing the journal before token acquisition, network access or synchronization. The fix explicitly resolves that registered singleton. No fallback policy, data clearing, auth changes, configuration edits or exception suppression.

Patch 01 cached restoration and the M5 profile gate remain intact. A cached identity may retain matching local access. Journal availability still requires a live matching principal and owner. Loading, offline retry, sign-out, guest actions and unavailable journal messaging use existing UI. No evidence implicated the guest email form. No phone stack was available to establish whether every reported incident has this cause.

## P2B and P2C · media

The selector remains above the phone bar and in the rail. See [motion specification](CINEMATIC_DUALITY_MOTION_SPEC.md). The existing Voyager host retains tab state. Primary tabs map by purpose, with the pre-existing independent search return taking priority. The same You destination remains mounted. No extra player, reader, extension or discovery initialization was added.

Manga Explore previously kept its page number and rows only in composition. Returning could drop later pages while restoring filters. The active query and pages now live in a Voyager screen model. Home uses its own overview model. Both use the existing shared repository, concurrency limit, cache and offline handling. A filter change cancels the obsolete job. Results return to the model on the main dispatcher. No catalogue rows enter Android saved state. After process death, saved controls and tab state restore while data reloads. Native scroll restoration after process death needs verification.

## P2D · verification

Before repair, AccountRouteTest failed twice as described above. All four post-fix cases passed. New selector checks initially failed twice per run across three frozen-clock runs. The tests now drive the production navigator, drain pending events and retain the mid-motion assertions. The first catalogue interruption check timed out waiting for a main-thread callback. Draining Robolectric's paused looper fixed the wait. The focused P2C rerun passed 11/11. No existing assertion was removed.

### Signed ARM64 artifact

- Built locally from `204363f8b440e154da8c041b7f89ee3df2e77b33`. Generated BuildConfig contains commit count 8419 and SHA `204363f8b`. The same abbreviated SHA occurs in classes26.dex. Production sources match this commit.
- Gradle output `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`. Byte-identical copy in `~/Downloads/Yakusoku-0.18.2.1-8419-arm64-v8a-debug.apk`, 100,494,195 bytes.
- Android build tools 35.0.1 aapt reports package `xyz.jmir.tachiyomi.mi.dev`, debuggable, version `0.18.2.1-8419`, code 132, arm64-v8a only.
- APK SHA-256 `0488ca43c9ce67bc12fbf49d6da2839ef0c57d62f92be9b3c30677f9c3c27cf6`.
- apksigner verified v2. Debug certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee` matches Repair 01.
- All ZIP entries passed CRC verification. All 21 native libraries were ELF64 AArch64, including libmpv, libplayer, libimagedecoder, libarchive-jni, FFmpeg, libsqlite3x and libquickjs.

### Remaining gates

D8 repeated Kotlin metadata rewriting warnings (#0084), including HomeScreen classes. Native startup, reflection, account recovery, actual motion, accessibility, reader and player behavior remain unverified. No phone was attached. The only AVD was stopped after previous agent failure. No recovery loop, screenshots, recording, live account access or production sync. Use [physical acceptance section M](docs/design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md) and the [handoff](PATCH_02_HANDOFF.md). Keep #0097 open for phone confirmation.

### Final regression command

```sh
./gradlew --offline --max-workers=3 --continue :app:assembleDebug :app:testDebugUnitTest \
  --tests '*AccountRouteTest' \
  --tests '*AccountUiTest' \
  --tests '*PremiumAccountUiTest' \
  --tests '*AuthManagerTest' \
  --tests '*AccountManagerTest' \
  --tests '*AccountSyncStoreTest' \
  --tests '*LocalPrincipalResolverTest' \
  --tests '*LocalProfileStoreTest' \
  --tests '*MangaProfileAndSyncIsolationTest' \
  --tests '*MediaSelectorTest' \
  --tests '*MangaRestorationTest' \
  --tests '*MangaExploreModelTest' \
  --tests '*MangaCatalogueTest' \
  --tests '*CinematicMotionInteractionTest' \
  --tests '*AdaptiveNavigationAndLayoutTest' \
  --tests '*MangaReaderStageM3Test' \
  --tests '*MangaDiscoveryStageM3Test' \
  --tests '*MangaPersonalStageM4Test' \
  --tests '*PlaybackRoutingRegressionTest' \
  --tests '*PlaybackEngineCapabilityTest' \
  --tests '*DiscoveryScreenModelTest' \
  --tests '*MangaExtensionTest' \
  --tests '*UnifiedReadingIntegrationTest'
```

The first broad run completed APK assembly and passed 178/179 tests, with one failure and no skips. The existing M4 library test failed at the unread-filter assertion (original line 401), also reported in Repair 01. The unchanged 23-suite rerun passed 179/179 with no skips.

The library model reads the filter on IO and on the initiating thread. The test's InMemoryPreferenceStore uses an unsynchronized map and getOrPut. A separate two-thread probe against the compiled LibraryPreferences and InMemoryPreferenceStore found one divergent value in 2,000 concurrent first reads versus zero in 2,000 with prior initialization. This demonstrates a fixture race. The exact interleaving in the failure was not captured. Initializing just the unread key before model creation proved insufficient. A third run passed 178/179 with no skips. The active flag was true but the filtered category still held one item instead of zero. P2D therefore runs this fixture against the production AndroidPreferenceStore backed by isolated Robolectric preferences, avoiding concurrent initialization in the test map. All assertions, deadlines and production code remain unchanged.

**Final result** — 23 suites, 179 passed, 0 failed, 0 errors, 0 skipped. The three repeat runs used the same command without `:app:assembleDebug`. The final run included the isolated Android preference fixture and the selector's production child transition. Watch the M4 assertion in subsequent runs. The APK still contains all final production code.

These are selected host suites. Live Firebase persistence, backend interaction and device tests were excluded. Selector and mapping fixtures run without extension registration. The catalogue fixture verifies no request at construction, exact page calls and rejection of a delayed response. Device startup extension counts, rendering and real session continuity were not measured.
