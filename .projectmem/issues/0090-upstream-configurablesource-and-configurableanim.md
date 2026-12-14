# #0090 Upstream ConfigurableSource and ConfigurableAnimeSource use identical source_ID storage across profiles and media.

- 2026-12-14T08:01:18Z `issue`: Upstream ConfigurableSource and ConfigurableAnimeSource use identical source_ID storage across profiles and media.
- 2026-12-14T08:02:02Z `attempt`: Resolve portable manga_source_ID keys through injected active slot. Preserve source_ID for anime. Reject arbitrary preference filenames on backup restore. (partial)
- 2026-12-14T08:55:00Z `fix`: Verified `MangaSourcePreferenceScope` profile/media isolation (`MangaExtensionTest.duplicateIdsAndMediaPreferences`, `BackupSourceMappingTest`) across clean Gradle build.
