package eu.kanade.domain.ui.model

import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.home.HomeTab
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.schedule.ScheduleTab
import eu.kanade.tachiyomi.ui.search.SearchTab
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR

enum class StartScreen(val titleRes: StringResource, val tab: Tab) {
    HOME(AYMR.strings.label_home, HomeTab),
    SCHEDULE(AYMR.strings.label_schedule, ScheduleTab),
    SEARCH(MR.strings.action_search, SearchTab()),
    LIBRARY(MR.strings.label_library, AnimeLibraryTab),
}
