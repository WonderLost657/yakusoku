# #0058 Local fixture browses successfully but Anime Details hides its episodes behind the extension-source gate

- 2026-12-12T00:25:51Z `issue`: Local fixture browses successfully but Anime Details hides its episodes behind the extension-source gate [app/src/main/java/eu/kanade/presentation/entries/anime/AnimeScreen.kt]
- 2026-12-12T00:27:09Z `attempt`: Use existing local refresh when Details opens an uninitialized local entry; bypass the extension-only empty state only for LocalAnimeSource. Online source matching is unchanged. (partial)
- 2026-12-12T00:31:13Z `attempt`: Final production APK assembles and the Details test confirms the extension prompt is absent for LocalAnimeSource. Episode rendering needs the revised fixture assertion and native check. (partial)
