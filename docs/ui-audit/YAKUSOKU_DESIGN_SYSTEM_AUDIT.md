# YAKUSOKU DESIGN SYSTEM & TOKEN AUDIT

> **Authoritative Technical Reference**  
> **Target Application:** Yakusoku (Android / Kotlin / Jetpack Compose)  
> **Source Base:** `/home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo`  
> **Output:** `docs/ui-audit/YAKUSOKU_DESIGN_SYSTEM_AUDIT.md`

---

## 1. Executive Summary & Design System Architecture

Yakusoku’s UI layer is currently in an architectural transition:
1. **The Legacy Foundation:** Inherited from Tachiyomi/Aniyomi, built on standard Android Material Design 3 (`androidx.compose.material3.*`) with stock theme wrappers (`eu.kanade.presentation.theme.*`).
2. **The Modern Layer ("Cinematic System"):** A custom dark, glossy, media-centric design token and component library located in:
   - [`CinematicTokens.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/theme/CinematicTokens.kt)
   - [`CinematicMotion.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/theme/CinematicMotion.kt)
   - [`CinematicComponents.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/theme/CinematicComponents.kt)
   - Custom floating dock navigation in [`HomeScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt)

This audit documents every active token, color value, type style, layout dimension, component implementation, and motion spec currently present in the codebase.

---

## 2. Color Palette & Theming Tokens

### 2.1 The Obsidian Palette (`CinematicTokens.kt`)

The primary visual foundation of Yakusoku is an ultra-deep obsidian dark palette designed to make vibrant anime key visuals and colorful episode thumbnails pop with zero competing luminance.

| Token Name | Hex Value | RGBA / Alpha | Semantic Role & Usage |
|---|---|---|---|
| `ObsidianBg` | `#111319` | `Color(0xFF111319)` | Core app background behind all scrollable lists, rails, and full-screen screens |
| `ObsidianSurface` | `#191B22` | `Color(0xFF191B22)` | Primary container background for cards, list items, search fields, bottom sheets |
| `ObsidianSurfaceElevated` | `#1E1F26` | `Color(0xFF1E1F26)` | Raised modal surfaces: floating dock, dialogs, popovers, active chip containers |
| `ObsidianBorder` | `#2A2C36` | `Color(0xFF2A2C36)` | Subtle hairline card borders, dividers, chip outlines (1dp width) |
| `ObsidianBorderSubtle` | `#22242D` | `Color(0xFF22242D)` | Inactive item borders, rail dividers |
| `ObsidianScrim` | `#000000CC` | `Color(0xCC000000)` (80% Black) | Dimming scrim for modal sheets, dialog backdrop, player overlays |
| `ObsidianGradientTop` | `#11131900` | Transparent to `ObsidianBg` | Parallax hero top-fade gradient |
| `ObsidianGradientBottom` | `#111319FF` | 100% `ObsidianBg` | Parallax hero bottom content-blending gradient |

### 2.2 Accent & Brand Colors

| Token Name | Hex Value | RGBA | Semantic Role & Usage |
|---|---|---|---|
| `IndigoAccent` | `#5D5FEF` | `Color(0xFF5D5FEF)` | Primary brand accent: CTA buttons, active dock icons, active filter chips, scrubbers |
| `IndigoAccentLight` | `#D2BBFF` | `Color(0xFFD2BBFF)` | High-contrast secondary accent for dark-mode labels, selection tags, glowing rings |
| `IndigoAccentSubtle` | `#5D5FEF26` | `Color(0x265D5FEF)` (15% Alpha) | Background fill for selected chips, highlighted episode rows, active tab pills |

### 2.3 Semantic & Functional Accents

| Token Name | Hex Value | Usage |
|---|---|---|
| `GoldRating` | `#FFB800` | Anime star ratings in `RatingBadge` and score chips |
| `SuccessGreen` | `#4CAF50` | Download completed indicators, sync success badges, verified status |
| `WarningAmber` | `#FFA000` | Missing source alerts, expiring token warnings |
| `ErrorRed` | `#FF5252` | Destructive buttons (Delete, Logout), playback error cards |
| `BroadcastAiring` | `#00E5FF` | Schedule tab live badge, upcoming broadcast indicator |

### 2.4 Text & Icon Hierarchy

| Token Name | Hex Value | Alpha | Usage |
|---|---|---|---|
| `TextPrimary` | `#E2E2EB` | ~90% White | High-emphasis headers, series titles, active tab labels |
| `TextSecondary` | `#90909A` | ~60% White | Body synopsis, metadata subtitles, studio names, episode durations |
| `TextTertiary` | `#5C5D66` | ~38% White | Inactive icons, timestamps, empty state subtitles, placeholder text |
| `TextDisabled` | `#3E404D` | ~25% White | Disabled buttons, unavailable stream sources |

---

## 3. Typography System

Yakusoku defines a unified typography system backed by the **Inter** sans-serif font family.

```kotlin
// Source: CinematicTokens.kt
val CinematicTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, // Inter
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)
```

---

## 4. Spacing Scale & Layout Grid

Yakusoku adopts an 8-point spatial grid with a 4-point half-step sub-grid:

| Token | Dimension | Applied Locations |
|---|---|---|
| `SpaceMicro` | `2.dp` | Inline icon gaps, badge internal padding |
| `SpaceXSmall` | `4.dp` | Chip vertical padding, rating star padding, metadata dot spacers |
| `SpaceSmall` | `8.dp` | Card internal item spacing, button icon gaps, rail item padding |
| `SpaceMedium` | `12.dp` | Grid column spacing, card margins, episode list row vertical padding |
| `SpaceLarge` | `16.dp` | Standard screen horizontal gutter, modal sheet interior padding |
| `SpaceXLarge` | `20.dp` | Section header top margin, hero action button padding |
| `Space2XLarge` | `24.dp` | Hero banner vertical spacing, bottom sheet header padding |
| `Space3XLarge` | `32.dp` | Screen top breathing room, empty state vertical margins |
| `DockHeight` | `64.dp` | Floating dock navigation bar fixed height |
| `ContentBottomPadding` | `80.dp` | Standard scrollable content bottom offset to prevent floating dock occlusion |

---

## 5. Shape System & Corner Radii

Corner radii are standardized to provide a modern, rounded, pill-friendly geometry:

| Token Name | Radius | Usage |
|---|---|---|
| `ShapeSmall` | `4.dp` | Small tags, timecode overlays, unread badges |
| `ShapeMedium` | `8.dp` | Filter chips, episode row thumbnails, text input fields |
| `ShapeCard` | `12.dp` | Anime poster cards, hero carousel items, settings cards |
| `ShapeLarge` | `16.dp` | Modal bottom sheets (top corners), dialog containers, hero cards |
| `ShapeDock` | `32.dp` | Floating dock bar (`StitchNavigationBar`) container |
| `ShapePill` | `999.dp` / `CircleShape` | Buttons (`CinematicPrimaryButton`), FABs, category selector pills |

---

## 6. Elevation, Scrims & Surface Hierarchy

Surface depth is managed through background tone gradation combined with backdrop blurs rather than aggressive shadows:

1. **Base Layer (Elevation 0 - `#111319`):** Full-screen scroll containers.
2. **Card Layer (Elevation 1 - `#191B22`):** Media cards, list items, search inputs. Surrounded by a 1dp border `#2A2C36`.
3. **Elevated Floating Layer (Elevation 2 - `#1E1F26`):**
   - `StitchNavigationBar`: 64dp dock floating 16dp above navigation bar, clipped with 32dp pill shape, accompanied by a subtle translucent shadow (`elevation = 8.dp`).
   - Extended Floating Action Buttons.
4. **Overlay Layer (Elevation 3 - `#1E1F26` + `#000000CC` Scrim):**
   - Modal Bottom Sheets (rounded top 16dp, drag handle).
   - Dialogs (rounded 16dp, centered).
   - Video Player HUD (pure black backdrop with gradient scrims top and bottom).

---

## 7. Motion & Interaction Specifications

### 7.1 Spring Physics & Scale Feedback

Yakusoku implements a custom pointer-input modifier: [`cinematicPressFeedback`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/theme/CinematicMotion.kt):

```kotlin
// Source: CinematicMotion.kt
fun Modifier.cinematicPressFeedback(
    enabled: Boolean = true,
    pressScale: Float = 0.98f
): Modifier = composed {
    val isReducedMotion = LocalCinematicReducedMotion.current
    if (isReducedMotion || !enabled) return@composed this

    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressScale else 1f,
        animationSpec = if (isPressed) {
            tween(durationMillis = 100, easing = FastOutSlowInEasing)
        } else {
            spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)
        },
        label = "cinematicPressScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    isPressed = true
                    tryAwaitRelease()
                    isPressed = false
                }
            )
        }
}
```

### 7.2 Motion Timing Constants

| Spec Constant | Value | Purpose |
|---|---|---|
| `DurationPressMs` | `100ms` | Instant response on pointer touch down |
| `DurationReleaseMs` | `180ms` | Bouncy rebound on touch up |
| `DurationTabMs` | `220ms` | Smooth fade-through crossfade between navigation tabs |
| `DurationNavigationMs` | `280ms` | Screen push and pop transitions |
| `DurationFastMs` | `160ms` | Micro-interactions (chip toggles, checkbox ticks, icon flips) |

### 7.3 Accessibility & Reduced Motion

The app reads the Android OS system animator duration scale via `CinematicMotionProvider`:
- If animations are disabled in Android developer settings or accessibility, `LocalCinematicReducedMotion.current` evaluates to `true`.
- When true, all scale effects (`0.98f`) snap to `1.0f` and animated crossfades resolve instantly (`snap()`).

---

## 8. Complete Reusable Component Inventory

### 8.1 Buttons & Action Triggers

1. **`CinematicPrimaryButton`:**
   - Container: `IndigoAccent` (`#5D5FEF`), full pill radius.
   - Text: `TextPrimary` (`#E2E2EB`), `FontWeight.SemiBold`, 14sp.
   - Motion: `cinematicPressFeedback(pressScale = 0.97f)`.
   - Used for: "Resume Playing", "Sign In", "Create Account", "Apply Filters".
2. **`CinematicSecondaryButton`:**
   - Container: `ObsidianSurfaceElevated` (`#1E1F26`), border 1dp `ObsidianBorder`.
   - Text: `TextPrimary`, `FontWeight.Medium`, 14sp.
   - Used for: "Cancel", "Guest Mode", "Options".
3. **`CinematicIconButton`:**
   - Container: 40dp circle, translucent obsidian or clear.
   - Icon: 24dp tint `TextPrimary`.
   - Motion: Scale down on press.
   - Used for: Back navigation, search icon, filter trigger, settings trigger.

### 8.2 Media Presentation Components

1. **`CinematicPosterCard`:**
   - Aspect ratio: Fixed 2:3 vertical.
   - Corners: 12dp rounded corners (`ShapeCard`).
   - Image loading: Coil `AsyncImage` with crossfade and obsidian skeleton shimmer.
   - Scrim: Gradient overlay at card bottom (`Color.Transparent` to `#111319DD`).
   - Badges: Optional top-right `RatingBadge` and top-left `UnreadCounterBadge`.
   - Title: 2 lines maximum, `bodyMedium`, ellipsize at end.
2. **`CinematicEpisodeCard`:**
   - Aspect ratio: 16:9 thumbnail + trailing text metadata column.
   - Thumbnail: 110dp width, 8dp corner radius.
   - Progress bar: Overlay at bottom of thumbnail (`CinematicLinearProgressIndicator`).
   - Badges: "EP 12", duration "24m", watched checkmark.
3. **`AnimeSpotlightCarousel`:**
   - Layout: Auto-scrolling horizontal pager.
   - Artwork: 16:9 widescreen backdrop with blurred reflection beneath.
   - Controls: Subtle dot indicator at bottom center.

### 8.3 Navigation Components

1. **`StitchNavigationBar`:**
   - Layout: Floating horizontal dock, width ~90% of screen width, 64dp height.
   - Background: `ObsidianSurfaceElevated` (`#1E1F26`) with 1dp border `#2A2C36`.
   - Shape: 32dp pill.
   - Items: 5 `FloatingDockItem` elements (Home, Discovery, Search, Library, Schedule).
2. **`FloatingDockItem`:**
   - Icon: Vector icon with animated color transition (`TextTertiary` -> `IndigoAccent`).
   - Dot indicator: 4dp indigo glowing pill beneath active icon.
   - Motion: 1.1x icon scale animation on select.

---

## 9. Design Debt, Inconsistencies & Legacy Drift

1. **Legacy Material 3 Drift in Dialogs:**
   - While Home, Discovery, and Search adopt the Obsidian palette, settings screens ([`SettingsAppearanceScreen.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsAppearanceScreen.kt)) and library dialogs ([`AnimeLibrarySettingsDialog.kt`](file:///home/bhaswat-pritam-kalita/Documents/Projects/yakusoku-repo/app/src/main/java/eu/kanade/presentation/library/anime/AnimeLibrarySettingsDialog.kt)) still instantiate stock M3 `AlertDialog` and `PreferenceRow` with light/dark dynamic tinting.
2. **Hardcoded Inline Dimensions:**
   - Many screens still define padding as `Modifier.padding(16.dp)` or `height(48.dp)` instead of referencing centralized `CinematicSpacing` tokens.
3. **Typography Inconsistencies:**
   - Details screen headers use custom font sizing and line heights rather than standard `CinematicTypography` styles.
4. **Missing Haptic Feedback Engine:**
   - Press feedback uses graphical scaling, but lacks tactile `HapticFeedbackType.LongPress` or `TextHandleMove` vibration integration.

---

## 10. Google Stitch Redesign Requirements

To fulfill the target vision:
- **Cinematic & Immersive:** Replace flat gray dialogs with frosted glass obsidian modals with backdrop blur (`Modifier.blur(16.dp)`).
- **Deep-dark & Glossy:** Standardize cards with subtle reflective specular borders (gradient stroke from `#5D5FEF40` to `#FFFFFF10`).
- **Spring-driven & Bouncy:** Extend `cinematicPressFeedback` across all list items, chips, and floating dock icons using damping ratio 0.65f.
- **Anime-artwork-focused:** Maximize poster real-estate with edge-to-edge bleed, hero color extraction using Android Palette API, and ambient light glow behind active media cards.
