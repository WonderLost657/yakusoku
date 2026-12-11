# Stage D handoff

## What is done

Stage D refines Library, Schedule and the anime category screen with the Cinematic Noir v2 system while preserving behavior. See [STAGE_D_REPORT.md](STAGE_D_REPORT.md) for the full implementation and evidence record.

Changed source files:

- `app/src/main/java/eu/kanade/presentation/library/components/LibraryToolbar.kt`
- `app/src/main/java/eu/kanade/presentation/library/anime/AnimeLibraryEmptyState.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/schedule/ScheduleTab.kt`
- `app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt`
- `app/src/main/java/eu/kanade/presentation/category/AnimeCategoryScreen.kt`
- `i18n-aniyomi/src/commonMain/moko-resources/base/strings.xml`
- `i18n/src/commonMain/moko-resources/base/strings.xml`

## What is verified

- `:app:compileDebugKotlin` passes.
- `DestinationHeaderTest`, `HeaderOwnershipWiringTest`, `CompactScheduleTest`, `AnimeLibrarySettingsRedesignTest`, `LibraryProgressPreservationTest`, `ScheduleScreenModelTest` pass.
- `SavedLibraryUiTest` has one pre-existing failure that also fails without Stage D changes.
- ARM64 debug APK built and signed; SHA-256 in the report.

## What remains manual

1. Install the ARM64 APK on a physical device and walk Library with a populated library: category tabs, filter sheet, sort, long-press selection, select-all/invert, bulk actions, progress bars, continue-watching resume action.
2. Check Schedule across a timezone boundary and around midnight; verify week arrows, `Today`, `In library` filter, countdowns and notifications.
3. Capture the empty states: empty library, empty category, in-library-only Schedule.
4. Verify large-font and dark/light rendering of the toolbar and Schedule header.

## How to continue

- Stage E (player and playback interfaces) is next per [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md); do not start it without the user's go-ahead.
- Read [DESIGN_SYSTEM_V2.md](DESIGN_SYSTEM_V2.md), [COMPONENT_SPECIFICATION.md](COMPONENT_SPECIFICATION.md) and [FUNCTIONAL_PRESERVATION.md](FUNCTIONAL_PRESERVATION.md) before touching new screens.
- Reuse `CinematicTokens`, `CinematicTypography`, `CinematicFilterChip` and `CinematicEmptyState` rather than adding local variants.
- Build and test commands used: `./gradlew :app:compileDebugKotlin`, `./gradlew :app:testDebugUnitTest --tests <class>`, `./gradlew :app:assembleDebug`.

## Repository state

Local commits only; nothing was pushed and no backend was deployed, per the Stage D brief.
