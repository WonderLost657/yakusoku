package eu.kanade.tachiyomi.ui.home

/** Keep old event/shortcut tokens readable without restoring a removed presentation surface. */
internal fun HomeScreen.Tab.withoutLegacyHistory(): HomeScreen.Tab =
    if (this == HomeScreen.Tab.History) HomeScreen.Tab.AnimeLib() else this
