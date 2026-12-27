package eu.kanade.presentation.more.settings.screen

import eu.kanade.tachiyomi.core.security.SecurityPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class SettingsSecurityScreenTest {

    private val repoRoot: File
        get() = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "app/src/main/AndroidManifest.xml").exists() }

    @Test
    fun `settingsSecurityScreen contains no Cinematic Noir copy or legacy aniyomi urls`() {
        val source = File(
            repoRoot,
            "app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsSecurityScreen.kt",
        ).readText()

        assertFalse("SettingsSecurityScreen must not expose Cinematic Noir copy", source.contains("Cinematic Noir"))
        assertFalse("SettingsSecurityScreen must not reference aniyomi.org", source.contains("aniyomi.org"))
    }

    @Test
    fun `formatAppLockStatusPill covers unsupported off and on states`() {
        assertEquals("Lock unavailable", formatAppLockStatusPill(authSupported = false, useAuth = false))
        assertEquals("Lock unavailable", formatAppLockStatusPill(authSupported = false, useAuth = true))
        assertEquals("App Lock: Off", formatAppLockStatusPill(authSupported = true, useAuth = false))
        assertEquals("App Lock: On", formatAppLockStatusPill(authSupported = true, useAuth = true))
    }

    @Test
    fun `formatSecureScreenStatusPill and mode label cover all modes`() {
        assertEquals("Always", formatSecureScreenModeLabel(SecurityPreferences.SecureScreenMode.ALWAYS))
        assertEquals("Incognito", formatSecureScreenModeLabel(SecurityPreferences.SecureScreenMode.INCOGNITO))
        assertEquals("Never", formatSecureScreenModeLabel(SecurityPreferences.SecureScreenMode.NEVER))

        assertEquals("Screen: Always", formatSecureScreenStatusPill(SecurityPreferences.SecureScreenMode.ALWAYS))
        assertEquals("Screen: Incognito", formatSecureScreenStatusPill(SecurityPreferences.SecureScreenMode.INCOGNITO))
        assertEquals("Screen: Off", formatSecureScreenStatusPill(SecurityPreferences.SecureScreenMode.NEVER))
    }

    @Test
    fun `formatNotificationPrivacyPill covers private and standard states`() {
        assertEquals("Notifications: Private", formatNotificationPrivacyPill(hideContent = true))
        assertEquals("Notifications: Standard", formatNotificationPrivacyPill(hideContent = false))
    }

    @Test
    fun `formatLockAfterLabel covers all LockAfterValues`() {
        assertEquals("Always", formatLockAfterLabel(0))
        assertEquals("After 1 min", formatLockAfterLabel(1))
        assertEquals("After 2 mins", formatLockAfterLabel(2))
        assertEquals("After 5 mins", formatLockAfterLabel(5))
        assertEquals("After 10 mins", formatLockAfterLabel(10))
        assertEquals("Never", formatLockAfterLabel(-1))
    }
}
