# YAKUSOKU NAVIGATION MAP & TRANSITION ARCHITECTURE

> **Authoritative Technical Reference**  
> **Target Application:** Yakusoku (Android / Jetpack Compose / Voyager)  
> **Source Base:** `/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo`  
> **Output:** `docs/ui-audit/YAKUSOKU_NAVIGATION_MAP.md`

---

## 1. Navigation Architecture Overview

Yakusoku’s UI navigation is implemented using the **Voyager** Compose multiplatform navigation library:
- **Root Container:** [`MainActivity.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/main/MainActivity.kt) hosts a `Navigator` wrapping either `AuthScreen` (when unauthenticated) or `HomeScreen` (primary application shell).
- **Tab Navigation:** Inside [`HomeScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt), a Voyager `TabNavigator` manages the 5 primary application tabs.
- **Hierarchical Stack:** Detail screens (`AnimeScreen`, `SettingsMainScreen`, `CategoriesTab`, etc.) are pushed onto `LocalNavigator.current` or the root `Navigator`, sliding over the tab dock.
- **External Activities:** Heavyweight or isolated flows are hosted in dedicated Activities (`PlayerActivity`, `UnlockActivity`, `CrashActivity`).

---

## 2. High-Level Application Navigation Flow

```mermaid
flowchart TD
    Launcher(["Android App Launcher / Shortcut"]) --> MainAct["MainActivity.kt"]
    MainAct --> CheckLock{"Security Lock Enabled?"}
    CheckLock -- "Yes" --> UnlockAct["UnlockActivity.kt\n(Biometric / PIN)"]
    UnlockAct -- "Success" --> CheckAuth{"User Authenticated\nor Guest Mode?"}
    CheckLock -- "No" --> CheckAuth

    CheckAuth -- "No" --> AuthScr["AuthScreen.kt\n(Login / Sign Up / Guest)"]
    AuthScr -- "Auth Success / Continue as Guest" --> HomeRoot["HomeScreen.kt\n(Voyager TabNavigator Host)"]
    CheckAuth -- "Yes" --> HomeRoot

    subgraph TabDock ["StitchNavigationBar (5 Core Tabs)"]
        HomeRoot --> Tab0["HomeTab.kt\n(Spotlight, Continue Watching, Rails)"]
        HomeRoot --> Tab1["DiscoveryTab.kt\n(Categories, Trending, Seasonal, Studios)"]
        HomeRoot --> Tab2["SearchTab.kt\n(Instant Search, Filters, Franchises)"]
        HomeRoot --> Tab3["AnimeLibraryTab.kt\n(Categories, Grid/List, Tracking)"]
        HomeRoot --> Tab4["ScheduleTab.kt\n(Airing Calendar, Notification Alerts)"]
    end

    Tab0 --> AnimeDetails["AnimeScreen.kt\n(Parallax Hero, Seasons, Episodes)"]
    Tab1 --> AnimeDetails
    Tab2 --> AnimeDetails
    Tab3 --> AnimeDetails
    Tab4 --> AnimeDetails

    AnimeDetails --> PlayerAct["PlayerActivity.kt\n(Full-screen MPV + Compose Controls)"]
    Tab0 -- "Continue Watching Card" --> PlayerAct
    Tab3 -- "Resume Episode" --> PlayerAct

    Tab0 -- "Settings Icon" --> SettingsMain["SettingsMainScreen.kt"]
    Tab3 -- "Edit Categories" --> CategoriesScreen["CategoriesTab.kt"]
```

---

## 3. Detail & Video Player Navigation Graph

```mermaid
flowchart LR
    subgraph MediaDiscovery ["Discovery & Library"]
        PosterCard["CinematicPosterCard\n(Any Tab)"]
    end

    subgraph DetailsScreen ["AnimeScreen.kt"]
        PosterCard --> HeroHeader["AnimeDetailsHeroHeader"]
        HeroHeader --> ActionRow["AnimeActionRow\n(Library, Track, Favorite)"]
        HeroHeader --> ResumeBtn["AnimePlayResumeHeroButton"]
        HeroHeader --> SeasonSelector["AnimeSeasonSelector"]
        SeasonSelector --> EpisodeList["AnimeEpisodeListItem"]
        
        ActionRow -- "Track Click" --> TrackDlg["AnilistTrackingEditorDialog"]
        ActionRow -- "Overflow" --> DetailsMenu["Migrate / Duplicate / Images Dialogs"]
    end

    subgraph PlayerScreen ["PlayerActivity.kt"]
        ResumeBtn --> PlayerSurface["MPV Surface (Hardware)"]
        EpisodeList --> PlayerSurface
        
        PlayerSurface --> PlayerHUD["PlayerControls (Compose HUD)"]
        PlayerHUD --> QualitySheet["QualitySheet\n(Bitrate / Resolution)"]
        PlayerHUD --> AudioSheet["AudioTracksSheet"]
        PlayerHUD --> SubtitleSheet["SubtitleTracksSheet"]
        PlayerHUD --> SpeedSheet["PlaybackSpeedSheet"]
        PlayerHUD --> Drawer["PlayerEpisodeDrawer\n(Side Sheet)"]
        PlayerHUD --> Panels["Audio/Subtitle Delay & Video Filters Panels"]
    end

    PlayerSurface -- "Back Button / Exit" --> DetailsScreen
```

---

## 4. Settings, Data & Account Architecture

```mermaid
flowchart TD
    HomeHeader["HomeHeader Settings Icon"] --> SettingsMain["SettingsMainScreen.kt"]

    SettingsMain --> AccountCard["SettingsAccountHeroCard"]
    AccountCard --> SettingsAccount["SettingsAccountScreen.kt"]
    SettingsAccount --> ChangePassword["ChangePasswordDialog"]
    SettingsAccount --> LogoutAction["Logout Confirmation -> AuthScreen"]

    SettingsMain --> AppearanceRow["Appearance Preference"]
    AppearanceRow --> SettingsAppearance["SettingsAppearanceScreen.kt"]
    SettingsAppearance --> AppLanguage["AppLanguageScreen.kt"]
    SettingsAppearance --> ThemeDialog["ThemePickerDialog"]

    SettingsMain --> SecurityRow["Security Preference"]
    SecurityRow --> SettingsSecurity["SettingsSecurityScreen.kt"]
    SettingsSecurity --> LockTimeout["LockTimeoutPickerDialog"]

    SettingsMain --> DataRow["Data & Storage Preference"]
    DataRow --> SettingsData["SettingsDataScreen.kt"]
    SettingsData --> CreateBackup["CreateBackupScreen.kt"]
    SettingsData --> RestoreBackup["RestoreBackupScreen.kt"]
    SettingsData --> ClearCache["ClearCacheConfirmationDialog"]

    SettingsMain --> AboutRow["About Preference"]
    AboutRow --> AboutScreen["AboutScreen.kt"]
    AboutScreen --> Licenses["OpenSourceLicensesScreen.kt"]
    AboutScreen --> Updates["NewUpdateScreen.kt"]
```

---

## 5. Overlay, Sheet & Dialog Hierarchy

```mermaid
flowchart TD
    subgraph SearchOverlays ["Search Tab Overlays"]
        SearchTab["SearchTab.kt"] --> SearchFilterSheet["SearchFilterSheet\n(Sort, Status, Genres, Season)"]
    end

    subgraph LibraryOverlays ["Library Tab Overlays"]
        AnimeLibraryTab["AnimeLibraryTab.kt"] --> LibrarySettings["AnimeLibrarySettingsDialog\n(Filter, Sort, Display)"]
        AnimeLibraryTab --> ChangeCat["ChangeCategoryDialog"]
        AnimeLibraryTab --> DeleteEntry["DeleteLibraryEntryDialog"]
        AnimeLibraryTab --> BulkMenu["SharedAnimeBottomActionMenu"]
    end

    subgraph ScheduleOverlays ["Schedule Tab Overlays"]
        ScheduleTab["ScheduleTab.kt"] --> DatePicker["ScheduleDatePickerDialog\n(Calendar Jump)"]
        ScheduleTab --> NotifDialog["ScheduleNotificationDialog\n(Broadcast Reminder)"]
    end

    subgraph CategoryOverlays ["Category Manager Overlays"]
        CategoriesTab["CategoriesTab.kt"] --> CreateCategory["CreateCategoryDialog"]
        CategoriesTab --> RenameCategory["RenameCategoryDialog"]
        CategoriesTab --> DeleteCategory["DeleteCategoryDialog"]
    end
```

---

## 6. Legacy Redirection & Shortcut Interception Map

Yakusoku cleanly reroutes all legacy Aniyomi / Tachiyomi deep links and launcher shortcuts to modern anime destinations:

```mermaid
flowchart LR
    subgraph LegacyShortcuts ["Legacy Launcher Shortcuts & Intents"]
        SC_Updates["shortcut: Updates"]
        SC_History["shortcut: History"]
        SC_Browse["shortcut: Browse"]
        SC_MangaLib["shortcut: Manga Library"]
    end

    subgraph Router ["HomeScreen.kt Intent Interceptor"]
        SC_Updates --> R_Updates{"Route to ScheduleTab"}
        SC_History --> R_History{"Route to AnimeLibraryTab"}
        SC_Browse --> R_Browse{"Route to DiscoveryTab"}
        SC_MangaLib --> R_Manga{"Route to AnimeLibraryTab"}
    end

    subgraph ModernTabs ["Active Tabs"]
        R_Updates --> ScheduleTab["ScheduleTab (Tab 4)"]
        R_History --> AnimeLibraryTab["AnimeLibraryTab (Tab 3)"]
        R_Browse --> DiscoveryTab["DiscoveryTab (Tab 1)"]
        R_Manga --> AnimeLibraryTab
    end

    subgraph LegacyTabObjects ["Legacy Tab Files"]
        HistoriesTab["HistoriesTab.kt"] -- "RedirectLegacyHistoryTab()" --> AnimeLibraryTab
    end
```

---

## 7. Complete Route & Transition Specifications

| Source Route / Screen | Destination Screen | Trigger Event | Navigation Mechanism | Passed Parameters | Backstack Impact |
|---|---|---|---|---|---|
| `MainActivity` | `AuthScreen` | Fresh launch without session | `Navigator.replaceAll` | `AuthMode.WELCOME` | Root stack replaced |
| `AuthScreen` | `HomeScreen` | Auth success or Guest tap | `Navigator.replaceAll` | None | Replaces Auth, prevents back to login |
| `HomeScreen` | `HomeTab` | Dock Icon 0 Tap | `TabNavigator.current` | None | Tab switch (no stack push) |
| `HomeScreen` | `DiscoveryTab` | Dock Icon 1 Tap | `TabNavigator.current` | None | Tab switch (no stack push) |
| `HomeScreen` | `SearchTab` | Dock Icon 2 Tap | `TabNavigator.current` | None | Tab switch (no stack push) |
| `HomeScreen` | `AnimeLibraryTab`| Dock Icon 3 Tap | `TabNavigator.current` | None | Tab switch (no stack push) |
| `HomeScreen` | `ScheduleTab` | Dock Icon 4 Tap | `TabNavigator.current` | None | Tab switch (no stack push) |
| `HomeTab` / `DiscoveryTab` / `SearchTab` / `AnimeLibraryTab` / `ScheduleTab` | `AnimeScreen` | Tap any anime poster or item | `LocalNavigator.current.push` | `animeId: Long` | Pushes on top of TabNavigator; hides dock |
| `AnimeScreen` | `PlayerActivity` | Tap Play or Episode Row | `context.startActivity` | `animeId: Long`, `episodeId: Long` | Launches new Android Activity task |
| `PlayerActivity` | `AnimeScreen` | Tap Back or Player HUD Back | `activity.finish()` | Result: updated progress | Returns to existing AnimeScreen |
| `HomeTab` | `SettingsMainScreen` | Tap HomeHeader Settings icon | `LocalNavigator.current.push` | None | Pushes Settings on top of tab |
| `AnimeLibraryTab` | `CategoriesTab` | Toolbar menu -> Edit categories | `LocalNavigator.current.push` | None | Pushes Category manager on top of tab |
| `SettingsMainScreen`| `SettingsAccountScreen` | Tap Account Card | `LocalNavigator.current.push` | None | Pushed to stack |
| `SettingsMainScreen`| `SettingsAppearanceScreen` | Tap Appearance Row | `LocalNavigator.current.push` | None | Pushed to stack |
| `SettingsMainScreen`| `SettingsSecurityScreen` | Tap Security Row | `LocalNavigator.current.push` | None | Pushed to stack |
| `SettingsMainScreen`| `SettingsDataScreen` | Tap Data Row | `LocalNavigator.current.push` | None | Pushed to stack |
| `SettingsMainScreen`| `AboutScreen` | Tap About Row | `LocalNavigator.current.push` | None | Pushed to stack |

---

## 8. Adaptive Screen Layouts: Tablet, Foldable & Desktop

In [`HomeScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt), Yakusoku adaptively swaps the navigation chrome based on window size class:
- **Compact (Phones < 600dp width):** Renders bottom `StitchNavigationBar` floating dock (64dp height, 32dp pill shape).
- **Expanded / Medium (Tablets, Foldables unfolded > 600dp width):** Renders vertical `NavigationRail` on the leading screen edge, providing ample breathing room for multi-column poster grids and two-pane anime detail views.
