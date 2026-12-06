# Yakusoku UI overhaul checklist

Screen completion marks implementation only. Visual and functional verification track separately.

Streaming-only scope: exclude episode download interfaces, filters, navigation and settings from the redesign. Preserve streaming caches and backup data.

## Screens
- [ ] `eu/kanade/domain/ui/model/StartScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/domain/ui/model/TabletUiMode.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/BrowseSourceDialogs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/anime/AnimeSourcesFilterScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/anime/AnimeSourcesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/anime/BrowseAnimeSourceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/anime/GlobalAnimeSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/anime/MigrateAnimeScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/anime/MigrateAnimeSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/anime/MigrateAnimeSourceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/manga/BrowseMangaSourceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/manga/GlobalMangaSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/manga/MangaSourcesFilterScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/manga/MangaSourcesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/manga/MigrateMangaScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/manga/MigrateMangaSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/browse/manga/MigrateMangaSourceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/category/AnimeCategoryScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/category/MangaCategoryScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/category/components/CategoryDialogs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/components/AdaptiveSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/components/EmptyScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/components/TabbedDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/components/TabbedScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/components/YakusokuAccountInvitationDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/crash/CrashScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/EntryScreenConstants.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/anime/AnimeScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/anime/DuplicateAnimeDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/anime/EpisodeSettingsDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/anime/SeasonSettingsDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/anime/components/AnilistCandidatePickerDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/anime/components/AnilistTrackingEditorDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/anime/components/AnimeImagesDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/components/ItemsDialogs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/manga/ChapterSettingsDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/manga/DuplicateMangaDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/manga/MangaScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/manga/components/MangaCoverDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/entries/manga/components/ScanlatorFilterDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/history/HistoryDialogs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/history/manga/MangaHistoryScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/history/manga/MangaHistoryScreenModelStateProvider.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/library/DeleteLibraryEntryDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/library/anime/AnimeLibrarySettingsDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/library/components/LibraryTabs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/library/manga/MangaLibrarySettingsDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/MoreScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/NewUpdateScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/PreferenceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsAdvancedScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsAppearanceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsBrowseScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsDataScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsLibraryScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsMainScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsReaderScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsSecurityScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/SettingsTrackingScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/about/AboutScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/about/OpenSourceLibraryLicenseScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/about/OpenSourceLicensesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/account/FirebaseEmailAuthScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/account/SettingsAccountScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/advanced/ClearAnimeDatabaseScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/advanced/ClearDatabaseScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/appearance/AppLanguageScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/data/CreateBackupScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/data/RestoreBackupScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/debug/BackupSchemaScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/debug/DebugInfoScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/debug/WorkerInfoScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsAdvancedScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsAudioScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsDecoderScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsGesturesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsMainScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsPlaybackScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsPlayerScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/PlayerSettingsSubtitleScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/custombutton/PlayerSettingsCustomButtonScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/custombutton/PlayerSettingsCustomButtonScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/custombutton/components/CustomButtonDialogs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/custombutton/components/CustomButtonScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/editor/PlayerSettingsEditorScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/editor/PlayerSettingsEditorScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/editor/codeeditor/CodeEditScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/editor/codeeditor/CodeEditScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/editor/components/EditorDialogs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/screen/player/editor/components/EditorScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/settings/widget/TriStateListDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/stats/AnimeStatsScreenContent.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/stats/MangaStatsScreenContent.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/stats/StatsScreenState.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/storage/StorageScreenContent.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/more/storage/StorageScreenState.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/player/components/PlayerSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/reader/OrientationSelectDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/reader/ReaderPageActionsDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/reader/ReadingModeSelectDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/reader/components/ModeSelectionDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/reader/settings/ReaderSettingsDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/search/SearchFilterSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/theme/CinematicTabContent.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/track/TrackInfoDialogSelector.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/track/anime/AnimeTrackInfoDialogHome.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/track/anime/AnimeTrackInfoDialogHomePreviewProvider.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/track/manga/MangaTrackInfoDialogHome.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/track/manga/MangaTrackInfoDialogHomePreviewProvider.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/updates/UpdatesDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/updates/anime/AnimeUpdatesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/updates/manga/MangaUpdatesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/presentation/webview/WebViewScreenContent.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/BrowseTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/extension/ExtensionHubScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/extension/ExtensionHubScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/extension/details/AnimeSourcePreferencesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/anime/MigrateAnimeScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/anime/MigrateAnimeScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/anime/season/MigrateSeasonSelectScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/anime/season/MigrateSeasonSelectScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/search/AnimeMigrateSearchScreenDialogScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/search/AnimeSourceSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/search/MigrateAnimeDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/search/MigrateAnimeSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/search/MigrateAnimeSearchScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/sources/MigrateAnimeSourceScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/migration/sources/MigrateAnimeSourceTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/AnimeSourcesFilterScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/AnimeSourcesFilterScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/AnimeSourcesScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/AnimeSourcesTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/browse/BrowseAnimeSourceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/browse/BrowseAnimeSourceScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/browse/SourceFilterAnimeDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/globalsearch/AnimeSearchScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/globalsearch/GlobalAnimeSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/anime/source/globalsearch/GlobalAnimeSearchScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/extension/details/MangaSourcePreferencesScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/manga/MigrateMangaScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/manga/MigrateMangaScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/search/MangaMigrateSearchScreenDialogScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/search/MangaSourceSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/search/MigrateMangaDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/search/MigrateMangaSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/search/MigrateMangaSearchScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/sources/MigrateMangaSourceScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/migration/sources/MigrateMangaSourceTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/MangaSourcesFilterScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/MangaSourcesFilterScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/MangaSourcesScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/MangaSourcesTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/browse/BrowseMangaSourceScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/browse/BrowseMangaSourceScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/browse/SourceFilterMangaDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/globalsearch/GlobalMangaSearchScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/globalsearch/GlobalMangaSearchScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/browse/manga/source/globalsearch/MangaSearchScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/category/CategoriesTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/category/anime/AnimeCategoryScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/category/anime/AnimeCategoryTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/category/manga/MangaCategoryScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/category/manga/MangaCategoryTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/deeplink/DeepLinkScreenType.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/deeplink/anime/DeepLinkAnimeScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/deeplink/anime/DeepLinkAnimeScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/deeplink/manga/DeepLinkMangaScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/deeplink/manga/DeepLinkMangaScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/discovery/DiscoveryScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/discovery/DiscoveryTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/anime/AnimeImageScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/anime/AnimeScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/anime/AnimeScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/anime/track/AnimeTrackInfoDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/manga/MangaCoverScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/manga/MangaScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/manga/MangaScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/entries/manga/track/MangaTrackInfoDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/history/HistoriesTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/history/manga/MangaHistoryScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/history/manga/MangaHistoryTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/home/HomeScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/home/HomeScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/home/HomeTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/library/anime/AnimeLibraryScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/library/anime/AnimeLibrarySettingsScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/library/anime/AnimeLibraryTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/library/manga/MangaLibraryScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/library/manga/MangaLibrarySettingsScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/library/manga/MangaLibraryTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/more/MoreTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/more/NewUpdateScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/more/YakusokuOnboardingScreen.kt` | implementation: pending | visual: pending | functional: pending
- [x] `eu/kanade/tachiyomi/ui/player/controls/BottomLeftPlayerControls.kt` | implementation: updated pill contrast and tokens | visual: PlaybackFixtureTest passed | functional: passed
- [x] `eu/kanade/tachiyomi/ui/player/controls/BottomRightPlayerControls.kt` | implementation: updated button contrast and tokens | visual: PlaybackFixtureTest passed | functional: passed
- [ ] `eu/kanade/tachiyomi/ui/player/controls/MiddlePlayerControls.kt` | implementation: pending | visual: pending | functional: pending
- [x] `eu/kanade/tachiyomi/ui/player/controls/PlayerControls.kt` | implementation: updated unlock container contrast and tokens | visual: PlaybackFixtureTest passed | functional: passed
- [ ] `eu/kanade/tachiyomi/ui/player/controls/PlayerDialogs.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/PlayerSheets.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/TopLeftPlayerControls.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/TopRightPlayerControls.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/dialogs/EpisodeListDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/dialogs/IntegerPickerDialog.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/dialogs/PlayerDialog.kt` | implementation: pending | visual: pending | functional: pending
- [x] `eu/kanade/tachiyomi/ui/player/controls/components/dialogs/StreamSelectorDialog.kt` | implementation: CinematicCircularProgressIndicator | visual: pending | functional: StreamSelectorTest passed
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/AudioTracksSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/ChaptersSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/GenericTracksSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/MoreSheet.kt` | implementation: pending | visual: pending | functional: pending
- [x] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/PlaybackSpeedSheet.kt` | implementation: CinematicFilterChip and CinematicTextButton | visual: pending | functional: passed
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/QualitySheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/ScreenshotSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/player/controls/components/sheets/SubtitleTracksSheet.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/reader/setting/ReaderSettingsScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/schedule/ScheduleScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/schedule/ScheduleTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/search/SearchScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/search/SearchTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/setting/PlayerSettingsScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/setting/SettingsScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/stats/StatsTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/stats/anime/AnimeStatsScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/stats/anime/AnimeStatsTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/stats/manga/MangaStatsScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/stats/manga/MangaStatsTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/storage/CommonStorageScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/storage/StorageTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/storage/anime/AnimeStorageScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/storage/anime/AnimeStorageTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/storage/manga/MangaStorageScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/storage/manga/MangaStorageTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/updates/UpdatesTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/updates/anime/AnimeUpdatesScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/updates/anime/AnimeUpdatesTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/updates/manga/MangaUpdatesScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/updates/manga/MangaUpdatesTab.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/webview/WebViewScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `eu/kanade/tachiyomi/ui/webview/WebViewScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `mihon/core/migration/migrations/MigrateSecureScreenMigration.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `mihon/feature/upcoming/anime/UpcomingAnimeScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `mihon/feature/upcoming/anime/UpcomingAnimeScreenContent.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `mihon/feature/upcoming/anime/UpcomingAnimeScreenModel.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `mihon/feature/upcoming/manga/UpcomingMangaScreen.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `mihon/feature/upcoming/manga/UpcomingMangaScreenContent.kt` | implementation: pending | visual: pending | functional: pending
- [ ] `mihon/feature/upcoming/manga/UpcomingMangaScreenModel.kt` | implementation: pending | visual: pending | functional: pending

## Implementation and verification

| Area | Implementation | Visual verification | Functional verification | Remaining work |
| --- | --- | --- | --- | --- |
| Anime Details | Cinematic hero retained, accurate Watch/Resume action, flat episode rows with progress, restored summary previews, and streamlined season settings | Pending current-build device review | Anime Details tab regression passed | Verify source switching, selection, tablet layout and playback on device. Review nested tracking and source surfaces. |
| Explore and Search | Direct search and source entry, catalog-first layout, native input, persisted recent searches and live suggestions | Pending | Search and Discovery model regressions passed | Verify history and filter interactions on device. Review inherited source discovery and migration routes. |
| Navigation | Flat tab bar with leading selection rule and adaptive rail retained. Queue entry points removed. | Pending | Destination header and navigation regressions passed | Audit compact and expanded layouts, large fonts and app bars. |
| Library | Poster and list progress, flat category tabs, and stable item identity. Anime library ignores obsolete downloaded-only filters. | Pending | Library progress and legacy-filter regressions passed | Verify category switching, save/remove, selection and legacy preferences on device. |
| Schedule | Time-led release rows, date tabs and AniList-backed library indicators | Pending | Schedule model and compact layout tests passed | Verify date scrolling, library markers and notification flows. |
| Video player | Full-width timeline, chapter markers, labeled buffering, grouped settings, accessible track rows, preset management, playback error dialog, high-contrast translucent HUD pills, and updated speed sheet. Legacy download flags no longer change the play queue. | Verified landscape playback, HUD reveal, and episode switch on emulator with local fixture media (`PlaybackFixtureTest`) | Playback routing, selector, and emulator fixture playback tests passed | Verify touch gestures, track sheets, subtitles, and PiP manually on device. |
| Stream selector | Grouped variant rows retained with full-width Play action, explicit confirmation, accessible row targets, and `CinematicCircularProgressIndicator` | Pending | Selector unit tests passed | Verify first play, remembered variants and recovery on device. |
| You | Personal hub backed by saved library, watch history and taste data, with account, extension, playback and backup access | Pending | Pending | Verify personal data, recommendation controls and adaptive layouts. |
| Extension Hub | Available extensions open into search, flat update rows, empty `CinematicSurface`, and `KineticDialog` repo/trust modals | Pending | ExtensionHubScreenModel tests passed | Review installed, updates and repository actions visually on device. |
| Account and Firebase | Removed hardcoded service status, show recorded library sync state, existing account actions, and `KineticDialog` / `KineticDialogSurface` modals | Pending | Account UI (`Milestone35A1Test`) and mock sync tests passed | Verify sign-in, sync errors, recovery, backup and restore with configured services. |
| Settings | Viewing and app groups, scrollable destinations, shared section headings, updated `SettingsDataScreen` / `SettingsTrackingScreen` / `ClearAnimeDatabaseScreen` dialogs, and obsolete download settings removed | Pending | Settings navigation and account UI tests passed | Review all nested preferences and legacy preference widgets on device. |
| Onboarding | Native setup progress, focused welcome and updated setup screens | Pending | Onboarding regression passed | Review every step at large font scale. Verify configuration, trust, installation and exit paths. |
| Remaining interfaces | Removed download queue, settings, indexing banner and removal options. Migrated source, browse, migration, tracking, updates, history, library settings, storage, and main changelog dialogs/loading indicators to `KineticDialog`, `KineticDialogSurface`, `CinematicFilterChip`, and `CinematicCircularProgressIndicator`. | Pending | UI and presentation regression suite passed (657/657) | Audit remaining legacy manga/reader screens, stats, and settings preference widgets visually on device. |
| Home | Continue Watching leads when unfinished episodes exist. Featured artwork follows, and the brand header keeps a readable background during scroll. | Historical device verification only. Current build pending. | HomeScreenModel and recommendation regressions passed | Review empty, populated, and scrolled states on device. |

## Shared components

- [x] Home hero | implementation: full-bleed artwork, oversized title and one viewing action | visual: historical verification | functional: pending
- [x] Continue watching and content rows | implementation: landscape progress cards, varied lead artwork and poster composition | visual: historical verification | functional: pending
- [ ] Poster and landscape content rows | implementation: pending | visual: pending | functional: pending
- [x] Dialogs, sheets, menus, empty and error states | implementation: nested browse, migration, tracking, history, updates, library, and settings dialogs migrated to `KineticDialog` / `KineticDialogSurface` | visual: pending device sweep | functional: unit/presentation regressions passed (657/657)
- [x] Typography, buttons, fields, selection controls, progress and motion | implementation: aligned `CinematicFilterChip`, `CinematicPrimaryButton`/`SecondaryButton`/`TextButton`, `CinematicCircularProgressIndicator`, and radio/checkbox semantics | visual: Player HUD verified on emulator | functional: passed

## Verified checkpoint

- Commits `8071fc121` (player HUD contrast & `PlaybackFixtureTest`), `e9a3871e6` (nested browse/source/extension/tracking/library/settings dialogs and components), and `b686f93af` (UI test assertions & scope isolation).
- Broad UI & presentation unit suite (`./gradlew :app:testDebugUnitTest --max-workers=2 --tests "eu.kanade.tachiyomi.ui.*" --tests "eu.kanade.presentation.*"`) passed all 657 checks (0 failures, 0 errors, 0 skipped).
- Emulator fixture playback (`PlaybackFixtureTest` on `Medium_Phone_API_37.0` x86_64) passed (`1/1` in `55.989s`) with local HTTP MP4 fixture media; visually inspected `player-01-playing.png`, `player-02-controls.png`, and `player-03-episode2.png`.
- Final signed ARM64 debug APK (`app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`) built and signature-verified on top of the final checklist commit. Live provider playback, Firebase account operations, and end-to-end backup and restore remain unverified.
