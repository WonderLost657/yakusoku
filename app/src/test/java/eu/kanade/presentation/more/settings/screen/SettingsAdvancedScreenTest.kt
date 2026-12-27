package eu.kanade.presentation.more.settings.screen

import eu.kanade.domain.source.service.SourcePreferences.DataSaver
import eu.kanade.tachiyomi.network.PREF_DOH_360
import eu.kanade.tachiyomi.network.PREF_DOH_ADGUARD
import eu.kanade.tachiyomi.network.PREF_DOH_ALIDNS
import eu.kanade.tachiyomi.network.PREF_DOH_CLOUDFLARE
import eu.kanade.tachiyomi.network.PREF_DOH_CONTROLD
import eu.kanade.tachiyomi.network.PREF_DOH_DNSPOD
import eu.kanade.tachiyomi.network.PREF_DOH_GOOGLE
import eu.kanade.tachiyomi.network.PREF_DOH_LIBREDNS
import eu.kanade.tachiyomi.network.PREF_DOH_MULLVAD
import eu.kanade.tachiyomi.network.PREF_DOH_NJALLA
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD101
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD9
import eu.kanade.tachiyomi.network.PREF_DOH_SHECAN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsAdvancedScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `settingsAdvancedScreen contains no Cinematic Noir copy or legacy aniyomi urls`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsAdvancedScreen.kt",
        ).readText()

        assertFalse("SettingsAdvancedScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
        assertFalse("SettingsAdvancedScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
    }

    @Test
    fun `formatDohProviderLabel and pill cover all 14 options`() {
        val expected = listOf(
            -1 to "Off",
            PREF_DOH_CLOUDFLARE to "Cloudflare",
            PREF_DOH_GOOGLE to "Google",
            PREF_DOH_ADGUARD to "AdGuard",
            PREF_DOH_QUAD9 to "Quad9",
            PREF_DOH_ALIDNS to "AliDNS",
            PREF_DOH_DNSPOD to "DNSPod",
            PREF_DOH_360 to "360",
            PREF_DOH_QUAD101 to "Quad 101",
            PREF_DOH_MULLVAD to "Mullvad",
            PREF_DOH_CONTROLD to "Control D",
            PREF_DOH_NJALLA to "Njalla",
            PREF_DOH_SHECAN to "Shecan",
            PREF_DOH_LIBREDNS to "LibreDNS",
        )
        expected.forEach { (id, label) ->
            assertEquals(label, formatDohProviderLabel(id))
            assertEquals("DoH: $label", formatDohStatusPill(id))
        }
    }

    @Test
    fun `formatLoggingStatusPill covers verbose and standard states`() {
        assertEquals("Logs: Verbose", formatLoggingStatusPill(verbose = true))
        assertEquals("Logs: Standard", formatLoggingStatusPill(verbose = false))
    }

    @Test
    fun `formatDataSaverLabel and pill cover all modes`() {
        assertEquals("Off", formatDataSaverLabel(DataSaver.NONE))
        assertEquals("Bandwidth Hero", formatDataSaverLabel(DataSaver.BANDWIDTH_HERO))
        assertEquals("wsrv.nl", formatDataSaverLabel(DataSaver.WSRV_NL))
        assertEquals("resmush.it", formatDataSaverLabel(DataSaver.RESMUSH_IT))

        assertEquals("Data Saver: Off", formatDataSaverStatusPill(DataSaver.NONE))
        assertEquals("Data Saver: Bandwidth Hero", formatDataSaverStatusPill(DataSaver.BANDWIDTH_HERO))
        assertEquals("Data Saver: wsrv.nl", formatDataSaverStatusPill(DataSaver.WSRV_NL))
        assertEquals("Data Saver: resmush.it", formatDataSaverStatusPill(DataSaver.RESMUSH_IT))
    }

    @Test
    fun `isValidUserAgent accepts standard header and rejects control chars or non-ascii`() {
        assertTrue(isValidUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"))
        assertFalse(isValidUserAgent("Bad\nUserAgent"))
        assertFalse(isValidUserAgent("Bad\u0000Agent"))
        assertFalse(isValidUserAgent("Invalid\u00E9Agent"))
    }
}
