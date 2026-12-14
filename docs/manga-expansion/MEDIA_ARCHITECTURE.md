# Media architecture

UiPreferences.mediaMode stores ANIME or MANGA in the active profile. Existing installs default to Anime and retain StartScreen. HomeScreen.MediaNavigator wraps one Voyager TabNavigator with its existing HomeTabs key. Each mode keeps a saveable destination, including SearchTab arguments. A cold launch uses the saved mode and that mode's start destination. In-session tab state uses CinematicTabContent and Voyager screen keys.

| Position | Anime | Manga |
|---|---|---|
| Home | HomeTab | MangaHomeTab, reading history and resume |
| Explore | DiscoveryTab | MangaExploreTab, sources and global search |
| Library | AnimeLibraryTab | MangaLibraryTab |
| Fourth | ScheduleTab | MangaUpdatesTab |
| You | MoreTab | Same MoreTab |

Selector radio choices use CinematicTokens and at least 48 dp height. Compact layouts use the bar area and expanded layouts use the rail. Existing transitions and reduced-motion behavior remain. Search, details and the reader use existing pushed screens or activities. Back handles anime search first and otherwise returns to the active start tab. Child selection and search handlers retain priority. Deep links for explicit search continue on the parent navigator. Manga library IDs push MangaScreen. The old updates notification action still opens Schedule. New manga notifications have their own action.

Library display, category index, columns, filters, badges, catalogue display, result filtering and refresh timestamp use media-specific keys. The selector does not copy library data. Search queries and scroll are owned by the destination's screen model and saveable Compose state. Durable restoration of every pushed search after process death is outside M1.

## Identity and event contracts

Treat a database key as (profile slot, media, table, row). Source-local identity includes media, source ID and source URL. Source ID zero can occur on both sides. Never resolve manga via anime canonical IDs, playback editions or episode queries. Chapters reference mangas. Episodes reference anime. The reader does not invoke MPV or YTIE. HomeScreen skips YTIE tab transitions for Manga, including You, and skips unknown destinations. No new collection.

M5 should match a provider only with verified source identity, work identity, language, edition, chapter number, volume and scanlator where available. Reject ambiguous numbering, specials and mismatched translations. Keep manual choice and explicit preferences authoritative. Candidate success requires a decoded visible page associated with the intended chapter and actual reading engagement. Deduplicate by reading session. Exclude search, metadata fetches, preloads, retries, failures, imported history and incognito sessions. Define thresholds and consent before collection. Keep the evidence separate from MEDIA_LOADED and playback session IDs.

M6 may share normalized genre, theme, language and creator vocabulary. Preserve medium-specific identifiers, duration semantics, event streams, scores and evaluation. Do not infer animation viewing or seeking from page turns. M7 requires a separate ownership, conflict and migration design.
