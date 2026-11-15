# YAKUSOKU GOOGLE STITCH REDESIGN HANDOFF SPECIFICATION

> **Authoritative Technical Brief for Google Stitch AI Redesign System**  
> **Target Application:** Yakusoku (Android Anime Entertainment Platform)  
> **Source Base:** `/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo`  
> **Output:** `docs/ui-audit/YAKUSOKU_STITCH_HANDOFF.md`

---

## 1. Executive Summary & Purpose

This handoff brief provides the Google Stitch AI design system with an exhaustive, source-grounded blueprint of Yakusoku’s active screen states, interactive components, functional invariants, and architectural constraints.

**Goal:** Transform Yakusoku from its legacy utility-derived roots into an ultra-modern, cinematic, glossy, and playful anime streaming and discovery destination without breaking any existing business logic, local caching, or video playback pipelines.

---

## 2. Architectural Boundaries & Non-Negotiable Invariants

1. **Framework:** Pure Jetpack Compose with Voyager navigation (`cafe.adriel.voyager.*`). Redesigned screens must declare standard `Screen` and `Tab` implementations.
2. **Video Playback Invariant:** The video player runs as a hardware-accelerated MPV surface via `AniyomiMPVView` hosted inside [`PlayerActivity.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt). Redesigns apply exclusively to the layered Compose HUD (`PlayerControls.kt`), panels, and sheets. The underlying rendering pipeline and libmpv integration must remain untouched.
3. **Tracking & Metadata Invariant:** AniList/MAL sync hooks, episode progress tracking, and source scraping logic (`eu.kanade.domain.*`) must remain bound to the existing ViewModel/ScreenModel state flows.
4. **Offline Resilience:** All library entries, downloaded episodes, and cached schedules must render with full offline fallback states.

---

## 3. Current Baseline vs. Target Stitch Experience

| Dimension | Current Implementation | Target Google Stitch Direction |
|---|---|---|
| **Atmosphere** | Dark obsidian backgrounds with flat cards | Deep-dark obsidian `#111319` with frosted glass morphism, specular edge highlights, and dynamic ambient color bleeding |
| **Motion** | Basic spring scale (`0.98f`) on buttons | Highly animated, bouncy spring physics (damping ratio ~0.65f), fluid shared-element hero transitions, gesture-driven dismissal |
| **Artwork Focus** | Standard 2:3 card grids with uniform borders | Rich hero backdrops, parallax artwork headers, high-fidelity episode screencaps, ambient artwork glow |
| **Navigation** | 64dp floating dock with simple icon tints | Fluid floating pill dock with animated active indicator blobs, tactile haptic clicks, and responsive expansion |
| **Dialogs & Sheets** | Mixture of Material 3 Alert dialogs and custom panels | Glassmorphic bottom sheets with smooth drag physics, unified rounded corners (16dp-24dp), and high-contrast typography |

---

## 4. Screen-by-Screen Redesign Specification Matrix

### 4.1 Authentication & Onboarding
* **Screen:** [`AuthScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/more/settings/screen/account/AuthScreen.kt)
* **Functional Roles:** Welcome splash, login, sign up, password recovery, email verification, guest mode entry.
* **Redesign Directives:**
  - Introduce an animated looping cinematic anime keyframe backdrop with a subtle obsidian dark scrim.
  - Implement fluid tab morphing between "Sign In", "Sign Up", and "Guest Mode".
  - Transform input fields into high-contrast obsidian capsules with glowing indigo focus outlines.

### 4.2 Home Tab
* **Screen:** [`HomeTab.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeTab.kt)
* **Functional Roles:** Main discovery dashboard, spotlight carousel, continue watching shelf, trending and seasonal content rails.
* **Redesign Directives:**
  - **Spotlight Carousel:** Edge-to-edge parallax artwork carousel with ambient colored drop-shadow reflecting dominant anime colors.
  - **Continue Watching Rail:** High-prominence 16:9 cards featuring clear episode progression, play overlay badge, and remaining timecode.
  - **Ranked Rails:** Giant stylized background numeric glyphs (1 through 10) rendered behind top-rated posters.

### 4.3 Discovery Tab
* **Screen:** [`DiscoveryTab.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/discovery/DiscoveryTab.kt)
* **Functional Roles:** Genre browsing, studio exploration, seasonal archives, curated collections.
* **Redesign Directives:**
  - Sticky category pill strip with smooth horizontal spring snapping.
  - Staggered poster grid with subtle entry animations and micro-zoom on card press.
  - Floating sub-filter chip row with badge counters.

### 4.4 Search Tab
* **Screen:** [`SearchTab.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt) & [`SearchFilterSheet.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchFilterSheet.kt)
* **Functional Roles:** Instant search, query debounce, active filter pills, multi-source anime series grouping.
* **Redesign Directives:**
  - Sticky frosted search header that subtly collapses on downward scroll.
  - Filter button with dynamic badge showing count of active filters.
  - Redesigned `SearchFilterSheet` with multi-column chips, dual-ended release year range slider, and instant reactive result preview.

### 4.5 Anime Details Screen
* **Screen:** [`AnimeScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreen.kt)
* **Functional Roles:** Series metadata, hero artwork, action row (Add/Track/Share), season selector tabs, episode list, multi-selection.
* **Redesign Directives:**
  - True edge-to-edge parallax hero artwork with dynamic color gradient transition into `#111319`.
  - Prominent "Resume S1 E4" floating/docked pill action button with spring press feedback.
  - Horizontal season pill selector with instant episode list swap.
  - Redesigned episode list item: 16:9 thumbnail with episode number tag, title, duration, watched state indicator, and download status.

### 4.6 Video Player HUD & Controls
* **Screen:** [`PlayerControls.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/PlayerControls.kt) & [`PlayerActivity.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerActivity.kt)
* **Functional Roles:** Gesture scrubbing, volume/brightness sliders, quality selector, subtitle customization, audio delay, episode playlist drawer.
* **Redesign Directives:**
  - Clean, cinema-grade HUD with subtle top and bottom vignette scrims.
  - Modernized scrub bar with thumbnail scrub preview popover.
  - "Skip Intro" floating pill with countdown ring.
  - Glassmorphic side drawer for instant episode jumping without leaving playback.

### 4.7 Anime Library Tab
* **Screen:** [`AnimeLibraryTab.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/library/anime/AnimeLibraryTab.kt)
* **Functional Roles:** User anime categories, watch status tracking, unread count badges, grid/list view toggle, batch editing.
* **Redesign Directives:**
  - Smooth category tabs pager with badge counters indicating unwatched episodes.
  - Fluid grid layout with customizable density (compact vs. comfortable cards).
  - Floating bottom batch-action bar appearing smoothly on entry multi-selection.

### 4.8 Airing Schedule Tab
* **Screen:** [`ScheduleTab.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/schedule/ScheduleTab.kt)
* **Functional Roles:** Daily broadcast calendar, local timezone alignment, episode countdown timers, notification bell toggles.
* **Redesign Directives:**
  - Horizontal weekday selector card carousel displaying day of week, date, and airing count dot.
  - Timeline cards displaying remaining countdown timer (e.g., "Airs in 2h 15m").
  - Quick-toggle bell icon with animated ringing state for push reminders.

### 4.9 Settings & Account Suite
* **Screens:** [`SettingsMainScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsMainScreen.kt), [`SettingsAccountScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/more/settings/screen/account/SettingsAccountScreen.kt), [`SettingsAppearanceScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsAppearanceScreen.kt), [`SettingsDataScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/more/settings/screen/data/SettingsDataScreen.kt)
* **Functional Roles:** Cloud sync status, profile avatar, theme customization, security locks, backups and offline storage.
* **Redesign Directives:**
  - Prominent Account Hero Card with user avatar, sync badge, and cloud status.
  - Replaced legacy text-based preference rows with modern grouped cards featuring leading icons, toggle switches, and subtext labels.
  - Clean backup & cache dashboard with visual storage consumption breakdown bar.

---

## 5. Stitch Deliverable Artifact Checklist

When generating the redesign assets, Google Stitch must deliver:
1. **Screen Layout Compositions:** Fully specified Composable layouts using modern Compose Material 3 and custom modifier extensions.
2. **Design Token Theme Extension:** Replacement/extension for `CinematicTokens` defining obsidian backgrounds, specular stroke gradients, and indigo accent tokens.
3. **Motion Curves:** Spring physics specifications for gestures, list entrance animations, and bottom sheet flings.
4. **Adaptive Previews:** `@Preview` definitions for phone portrait, phone landscape, foldable half-open, and tablet multi-column views.
