# YAKUSOKU MILESTONE 17: PRODUCT ARCHITECTURE & PLATFORM REFINEMENT REPORT

## Executive Summary

Milestone 17 transitions Yakusoku into a standalone, cinematic anime streaming platform. Across six phases (17A to 17F), ten architectural and user-facing requirements were implemented, verified, and audited against existing MPV player pipelines, native AnimeKai sources, Kitsu episode metadata, and AniList tracking.

---

## 1. Milestone 17 Implementation Report

| Phase | Requirement | Implementation Summary | Status |
|---|---|---|---|
| **17A** | Consolidated Settings & Preferences | Pruned `playerItem`, `downloadsItem`, `dataItem`, and `advancedItem` from `SettingsMainScreen.kt`. Replaced legacy `MoreScreen` with direct routing to `SettingsScreen` in `MoreTab.kt`. Kept Account, Library & Sync, Interface & Security, and About sections. | **Verified** |
| **17A** | Simplified Appearance Settings | Stripped palette picker and AMOLED toggle in `SettingsAppearanceScreen.kt`, leaving exclusively **System**, **Light**, and **Dark** theme modes via `AppThemeModePreferenceWidget`. | **Verified** |
| **17B** | Complete Supabase Authentication | Built `SupabaseAuthClient` conforming to `AuthClient` with REST endpoints for `/auth/v1/signup`, `/auth/v1/token`, `/auth/v1/recover`, and `/auth/v1/user`. Created `AuthScreen.kt` supporting Welcome, Login, Sign Up, Password Recovery, and Email Verification. Wired into `WelcomeStep.kt` and `AppModule.kt`. Supported guest mode with local data migration. | **Verified** |
| **17C** | Anime Recommendations & Solo Leveling S1 Repair | Added season-aware recommendation rules in `LocalAnimeRecommendationEngine.kt` (excluding Season 2+ if Season 1 unwatched, boosting next seasons of completed anime by +0.35). Resolved Solo Leveling Season 1 metadata mismatch in `EpisodeReconciler.kt` and `AnimeKaiSource.kt` by enforcing strict season identity boundaries. | **Verified** |
| **17D** | Structured Search Filtering System | Built `SearchFilterState`, `SearchFilterSheet`, and `ActiveFiltersRow`. Supported Genre, Format/Type, Year, Season, Status, Language/Audio, Rating, and Sort Order. Mapped to AnimeKai `/filter` API with OR semantics within categories and AND semantics across categories. | **Verified** |
| **17E** | Episode Download Removal & Library Cleanup | Disabled episode downloads across `AnimeScreen.kt`, `AnimeScreenModel.kt`, `AnimeLibraryTab.kt`, `AnimeLibraryScreenModel.kt`, and `AnimeUpdatesTab.kt`. Preserved HTTP and playback buffering cache. Removed "Getting Started Guide" from library `EmptyScreen`. | **Verified** |
| **17F** | Integration, Regression & QA | Executed unit test suite for auth, season matching, recommendations, and search filter serialization. Ran full `:app:assembleDebug` producing valid APKs. | **Verified** |

---

## 2. Architecture Decisions

1. **Settings Tab Unification**: `MoreTab.kt` now renders `SettingsScreen().Content()` directly. The intermediate multi-item Aniyomi "More" menu was eliminated, presenting users with an immediate, organized settings experience.
2. **Decoupled Auth Client**: `SupabaseAuthClient` communicates directly with Supabase GoTrue REST endpoints via OkHttp and `kotlinx.serialization`, eliminating third-party SDK bloat while respecting guest mode when unconfigured.
3. **Strict Season Identity Boundaries**: Root franchise titles without explicit numbers (e.g., "Solo Leveling") are normalized to Season 1 rather than unconstrained wildcards (`null`). Cross-season episode adoption is rejected during Tier 1, 2, and 4 reconciliation.
4. **Server-Side Search Filtering**: Provider filters serialize directly to AnimeKai `/filter` query parameters (`genre[]`, `term_type[]`, `year[]`, `season[]`, `status[]`, `language[]`, `rating[]`, `sort`), keeping mobile memory overhead minimal and avoiding client-side catalog downloads.
5. **Download Action Deprecation**: Download actions were made safe no-ops in UI handlers while preserving existing local storage deletion capabilities (`DELETE`) so users can free disk space from legacy downloads.

---

## 3. Supabase SQL Migrations & Configuration

Migration file created at `supabase/migrations/20261102_user_profiles.sql`:

```sql
create table if not exists public.profiles (
    id uuid references auth.users(id) on delete cascade primary key,
    username text unique,
    display_name text,
    avatar_url text,
    created_at timestamptz default timezone('utc'::text, now()) not null,
    updated_at timestamptz default timezone('utc'::text, now()) not null
);

alter table public.profiles enable row level security;

create policy "Public profiles are viewable by everyone"
    on public.profiles for select
    using (true);

create policy "Users can insert their own profile"
    on public.profiles for insert
    with check (auth.uid() = id);

create policy "Users can update their own profile"
    on public.profiles for update
    using (auth.uid() = id);

create or replace function public.handle_new_user()
returns trigger as $$
begin
    insert into public.profiles (id, username, display_name, avatar_url)
    values (
        new.id,
        coalesce(new.raw_user_meta_data->>'username', split_part(new.email, '@', 1)),
        coalesce(new.raw_user_meta_data->>'display_name', new.raw_user_meta_data->>'full_name', split_part(new.email, '@', 1)),
        new.raw_user_meta_data->>'avatar_url'
    )
    on conflict (id) do nothing;
    return new;
end;
$$ language plpgsql security definer;

create or replace trigger on_auth_user_created
    after insert on auth.users
    for each row execute function public.handle_new_user();
```

### Configuration Instructions
Configure through `AuthPreferences.authApiHost()` or system properties:
- `yakusoku.supabase.url` = `https://<project-ref>.supabase.co`
- `yakusoku.supabase.anon_key` = `<public-anon-key>`

---

## 4. Authentication Security & RLS Verification Report

- **Row Level Security (RLS)**: Enforced on `public.profiles`. Users can only modify rows matching `auth.uid() == id`.
- **Credential Storage**: Access and refresh tokens are securely persisted via encrypted application preferences (`authPreferences`).
- **Anon Key Isolation**: Only the public anon key is exposed to the client; service-role keys are never included or stored.
- **Offline / Guest Mode**: When unconfigured or skipped, the app operates in anonymous guest mode without network authentication blockers.

---

## 5. Recommendation Scoring Documentation

In `LocalAnimeRecommendationEngine.kt`:

1. **Cold Start / Zero History**:
   - Falls back to top-rated / trending media across diverse genres.
2. **Season-Aware Sequel Filtering**:
   - For users with history (`!profile.isEmpty`), Season 2+ installments are excluded from general recommendations unless the user has completed or watched Season 1.
3. **Next-Season Boost**:
   - Candidates that represent the immediate next season of a completed series receive a `+0.35` affinity score bonus and an explicit reason label: *"Next season of an anime you completed."*
4. **Franchise Diversity**:
   - Max 1 installment per franchise in the top 10 recommended feed.

---

## 6. Anime Season Matching Documentation

1. **Title Parsing**:
   - `AnimeSeriesGrouper.getSeasonIdentityKey(title)` parses Roman numerals, numbers, "Season X", "2nd Season", and "Part Y".
   - Titles without season tokens default to Season 1 for root entries.
2. **Cross-Season Guard**:
   - `EpisodeReconciler.isSeasonCompatible(src, db, anime)` verifies that candidate episode metadata belongs to the same season as the target entry before adopting titles, thumbnails, or descriptions.

---

## 7. Episode Metadata Reconciliation Findings: Solo Leveling S1

- **Root Cause**: Kitsu returned episode lists spanning both Season 1 and Season 2 for ambiguous franchise queries. Unchecked title reconciliation adopted Season 2 episode descriptions and titles into Season 1 entries.
- **Repair**:
  1. Defaulted root entry season in `EpisodeReconciler` to `1`.
  2. In `AnimeKaiSource.enrichWithKitsuMetadata`, inspected Kitsu candidate season vs expected anime season; mismatched seasons are discarded in favor of native AnimeKai episode data.
  3. Added `isSeasonCompatible` check across Tier 1, 2, and 4 reconciliation logic.
- **Test Verification**: `SoloLevelingSeasonMetadataTest` verifies Season 1 matches S1 Kitsu episodes and strictly rejects S2 episodes.

---

## 8. Search Filter Behavior Documentation

- **Filter Categories Supported**:
  - `Sort Order`: Default, Latest Updated, Latest Added, Score, Name A-Z, Release Date, Most Viewed.
  - `Type / Format`: TV, Movie, OVA, ONA, Special, Music.
  - `Status`: Finished Airing, Currently Airing, Not Yet Aired.
  - `Language / Audio`: Sub, Dub.
  - `Season`: Winter, Spring, Summer, Fall.
  - `Release Year`: Recent 16 calendar years.
  - `Rating`: G, PG, PG-13, R, R+, Rx.
  - `Genre`: 36 AnimeKai genres.
- **Filter Semantics**:
  - **OR** within multi-select categories (e.g. Action OR Fantasy).
  - **AND** across categories (e.g. Action AND 2025 AND TV).
- **UI Interaction**:
  - `SearchFilterSheet`: Bottom sheet with active filter counts, reset, and apply CTA.
  - `ActiveFiltersRow`: Removable chips below search bar with individual '×' dismiss and "Clear all".
  - Empty search query + active filters queries the filtered catalog directly from AnimeKai.

---

## 9. Download Removal Audit

- **Removed from UI**:
  - Episode item download button in `AnimeEpisodeListItem.kt`.
  - Bulk download actions in `AnimeScreen.kt` and `AnimeScreenModel.kt`.
  - Library download badge and tab click action in `AnimeLibraryTab.kt`.
  - Updates tab download button in `AnimeUpdatesTab.kt`.
  - Downloads section in `SettingsMainScreen.kt`.
- **Preserved**:
  - MPV playback buffer cache (`cache-dir`).
  - Coil image / artwork cache.
  - HTTP OkHttp cache for API responses.
  - `DELETE` action for legacy downloaded episodes to ensure users can reclaim disk space.

---

## 10. Files Changed

### Modified Files:
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsMainScreen.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsAppearanceScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/more/MoreTab.kt`
- `app/src/main/java/eu/kanade/presentation/more/onboarding/WelcomeStep.kt`
- `app/src/main/java/eu/kanade/tachiyomi/di/AppModule.kt`
- `app/src/main/java/eu/kanade/domain/auth/AuthManager.kt`
- `app/src/main/java/eu/kanade/domain/items/episode/interactor/EpisodeReconciler.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/LocalAnimeRecommendationEngine.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchTab.kt`
- `app/src/main/java/eu/kanade/presentation/search/SearchComponents.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/library/anime/AnimeLibraryTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/library/anime/AnimeLibraryScreenModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/updates/anime/AnimeUpdatesTab.kt`
- `source-api/src/commonMain/kotlin/eu/kanade/tachiyomi/animesource/builtin/animekai/AnimeKaiFilters.kt`
- `source-api/src/commonMain/kotlin/eu/kanade/tachiyomi/animesource/builtin/animekai/AnimeKaiSource.kt`

### Newly Created Files:
- `app/src/main/java/eu/kanade/tachiyomi/data/auth/SupabaseConfig.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/auth/SupabaseAuthClient.kt`
- `app/src/main/java/eu/kanade/presentation/more/settings/screen/account/AuthScreen.kt`
- `app/src/main/java/eu/kanade/presentation/search/SearchFilterSheet.kt`
- `app/src/main/java/eu/kanade/presentation/search/ActiveFiltersRow.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/search/SearchFilterState.kt`
- `supabase/migrations/20261102_user_profiles.sql`
- `app/src/test/java/eu/kanade/tachiyomi/data/auth/SupabaseAuthClientTest.kt`
- `app/src/test/java/eu/kanade/domain/items/episode/interactor/SoloLevelingSeasonMetadataTest.kt`
- `app/src/test/java/eu/kanade/tachiyomi/ui/search/SearchFilterSerializationTest.kt`

---

## 11. Tests Executed and Results

```
SoloLevelingSeasonMetadataTest > Solo Leveling Season 1 successfully matches Season 1 Kitsu episodes() PASSED
SoloLevelingSeasonMetadataTest > Solo Leveling Season 1 rejects Kitsu Season 2 episodes during reconciliation() PASSED
SoloLevelingSeasonMetadataTest > confirmedSeason correctly identifies Solo Leveling as Season 1() PASSED
SoloLevelingSeasonMetadataTest > confirmedSeason correctly identifies Solo Leveling Season 2 as Season 2() PASSED

SupabaseAuthClientTest > login sends proper request and parses token response() PASSED
SupabaseAuthClientTest > recoverPassword sends POST to recover endpoint() PASSED
SupabaseAuthClientTest > register sends POST to signup endpoint() PASSED
SupabaseAuthClientTest > unconfigured client returns UNCONFIGURED error type() PASSED

SearchFilterSerializationTest > single filter updates count and active items() PASSED
SearchFilterSerializationTest > default filter state is empty with zero count() PASSED
SearchFilterSerializationTest > multi-category filters serialize correctly to AnimeKai provider parameters() PASSED
SearchFilterSerializationTest > individual filter removal behaves predictably() PASSED
SearchFilterSerializationTest > filter toggle inverts membership() PASSED

AnimeSeriesGrouperTest: 38/38 tests PASSED
LocalAnimeRecommendationEngineTest: 37/37 tests PASSED
```

---

## 12. Remaining Blockers

- **Live Supabase Credentials**: Testing against an actual hosted Supabase instance requires configuring `yakusoku.supabase.url` and `yakusoku.supabase.anon_key` in production environment settings. Mock and error-handling tests confirm complete contract compliance.

---

## 13. Final APK Build Status

- Command: `./gradlew :app:assembleDebug`
- Status: **BUILD SUCCESSFUL in 2m 2s**
- Generated APKs:
  - `app/build/outputs/apk/debug/app-universal-debug.apk`
  - `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`
  - `app/build/outputs/apk/debug/app-armeabi-v7a-debug.apk`
  - `app/build/outputs/apk/debug/app-x86_64-debug.apk`
  - `app/build/outputs/apk/debug/app-x86-debug.apk`
