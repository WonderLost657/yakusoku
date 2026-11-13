package eu.kanade.tachiyomi.data.download.manga

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.i18n.MR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

class MangaDownloadNotifierTest {
    private val context = mockk<Context>()
    private val builder = mockk<NotificationCompat.Builder>(relaxed = true)
    private val notification = mockk<Notification>()
    private val preferences = SecurityPreferences(InMemoryPreferenceStore())
    private val manga = Manga.create().copy(id = 1, title = "Test manga")
    private val chapter = Chapter.create().copy(id = 2, name = "Chapter 1")
    private val download = MangaDownload(mockk(), manga, chapter).apply {
        pages = listOf(Page(0).apply { status = Page.State.READY }, Page(1))
    }

    @BeforeEach
    fun setUp() {
        Injekt.addSingleton(preferences)
        mockkStatic("eu.kanade.tachiyomi.util.system.NotificationExtensionsKt")
        mockkStatic("tachiyomi.core.common.i18n.LocalizeKt")
        mockkObject(NotificationHandler, NotificationReceiver)
        every { context.notificationBuilder(any(), any()) } returns builder
        every { builder.build() } returns notification
        every { context.notify(any(), notification) } returns Unit
        every { context.cancelNotification(any()) } returns Unit
        every { context.stringResource(any()) } returns "Action"
        every { context.stringResource(MR.strings.chapter_downloading_progress, 1, 2) } returns "1 / 2"
        every { NotificationHandler.openDownloadManagerPendingActivity(context) } returns mockk()
        every { NotificationReceiver.pauseDownloadsPendingBroadcast(context) } returns mockk()
        every { NotificationReceiver.resumeDownloadsPendingBroadcast(context) } returns mockk()
        every { NotificationReceiver.clearDownloadsPendingBroadcast(context) } returns mockk()
        every { NotificationReceiver.openMangaEntryPendingActivity(context, manga.id) } returns mockk()
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(NotificationHandler, NotificationReceiver)
        unmockkStatic("eu.kanade.tachiyomi.util.system.NotificationExtensionsKt")
        unmockkStatic("tachiyomi.core.common.i18n.LocalizeKt")
    }

    @Test
    fun `progress notification retains chapter counts and pause action`() {
        MangaDownloadNotifier(context).onProgressChange(download)
        verify { builder.setProgress(2, 1, false) }
        verify { builder.setContentText("1 / 2") }
        verify { NotificationReceiver.pauseDownloadsPendingBroadcast(context) }
        verify { context.notify(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS, notification) }
    }

    @Test
    fun `paused queue notification retains resume and clear actions`() {
        MangaDownloadNotifier(context).onPaused()
        verify { builder.setOngoing(false) }
        verify { NotificationReceiver.resumeDownloadsPendingBroadcast(context) }
        verify { NotificationReceiver.clearDownloadsPendingBroadcast(context) }
        verify { context.notify(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS, notification) }
    }

    @Test
    fun `completion dismisses the manga progress notification`() {
        MangaDownloadNotifier(context).onComplete()
        verify(exactly = 1) { context.cancelNotification(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS) }
    }
}
