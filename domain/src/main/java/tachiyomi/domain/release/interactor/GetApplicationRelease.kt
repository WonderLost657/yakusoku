package tachiyomi.domain.release.interactor

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService
import java.time.Instant
import java.time.temporal.ChronoUnit

class GetApplicationRelease(
    private val service: ReleaseService,
    private val preferenceStore: PreferenceStore,
) {

    private val lastChecked: Preference<Long> by lazy {
        preferenceStore.getLong(Preference.appStateKey("last_app_check"), 0)
    }

    private val skippedVersion: Preference<String> by lazy {
        preferenceStore.getString(Preference.appStateKey(PREF_SKIPPED_VERSION), "")
    }

    fun getSkippedVersion(): String = skippedVersion.get()

    fun skipVersion(version: String) {
        skippedVersion.set(version)
    }

    fun isSkipped(version: String): Boolean {
        val skipped = skippedVersion.get()
        return skipped.isNotBlank() && skipped == version
    }

    suspend fun await(arguments: Arguments): Result {
        val now = Instant.now()

        // Limit background checks to once every 24 hours at most.
        if (!arguments.forceCheck &&
            now.isBefore(
                Instant.ofEpochMilli(lastChecked.get()).plus(CHECK_INTERVAL_HOURS, ChronoUnit.HOURS),
            )
        ) {
            return Result.NoNewUpdate
        }

        val release = service.latest(arguments) ?: run {
            lastChecked.set(now.toEpochMilli())
            return Result.NoReleases
        }

        lastChecked.set(now.toEpochMilli())

        // Respect skipped version on non-forced checks until a newer release is published.
        if (!arguments.forceCheck && isSkipped(release.version)) {
            return Result.NoNewUpdate
        }

        // Check if latest version is strictly newer than current version.
        val isNewVersion = isNewVersion(
            arguments.isPreview,
            arguments.commitCount,
            arguments.versionName,
            release.version,
        )
        return when {
            isNewVersion -> Result.NewUpdate(release)
            else -> Result.NoNewUpdate
        }
    }

    data class Arguments(
        val isPreview: Boolean,
        val commitCount: Int,
        val versionName: String,
        val repository: String,
        val forceCheck: Boolean = false,
    )

    sealed interface Result {
        data class NewUpdate(val release: Release) : Result
        data object NoNewUpdate : Result
        data object NoReleases : Result
        data object OsTooOld : Result
    }

    companion object {
        const val PREF_SKIPPED_VERSION = "skipped_app_version"
        const val CHECK_INTERVAL_HOURS = 24L

        private val previewTagRegex = Regex("""^[rR](\d+)$""")
        private val semverRegex = Regex("""^[vV]?(\d+(?:\.\d+)*)(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""")

        internal fun isNewVersion(
            isPreview: Boolean,
            commitCount: Int,
            versionName: String,
            versionTag: String,
        ): Boolean {
            val tag = versionTag.trim()
            val current = versionName.trim()
            if (tag.isEmpty()) return false

            val newPreview = previewTagRegex.matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull()
            if (newPreview != null) {
                if (isPreview) {
                    return newPreview > commitCount
                }
                val currentPreview = previewTagRegex.matchEntire(current)?.groupValues?.get(1)?.toIntOrNull()
                return currentPreview != null && newPreview > currentPreview
            }

            val newSemver = parseSemVer(tag) ?: return false
            val oldSemver = parseSemVer(current) ?: run {
                val currentPreview = previewTagRegex.matchEntire(current)?.groupValues?.get(1)?.toIntOrNull()
                return isPreview && currentPreview == null && commitCount >= 0
            }

            return compareSemVer(newSemver, oldSemver) > 0
        }

        private data class ParsedVersion(
            val core: List<Int>,
            val preRelease: List<String>,
        )

        private fun parseSemVer(raw: String): ParsedVersion? {
            val match = semverRegex.matchEntire(raw.trim()) ?: return null
            val core = match.groupValues[1].split('.').map { it.toIntOrNull() ?: return null }
            val preReleaseRaw = match.groupValues[2]
            val preRelease = if (preReleaseRaw.isEmpty()) emptyList() else preReleaseRaw.split('.')
            return ParsedVersion(core = core, preRelease = preRelease)
        }

        private fun compareSemVer(a: ParsedVersion, b: ParsedVersion): Int {
            val maxLen = maxOf(a.core.size, b.core.size)
            for (i in 0 until maxLen) {
                val ai = a.core.getOrElse(i) { 0 }
                val bi = b.core.getOrElse(i) { 0 }
                if (ai != bi) return ai.compareTo(bi)
            }

            if (a.preRelease.isEmpty() && b.preRelease.isEmpty()) return 0
            if (a.preRelease.isEmpty()) return 1
            if (b.preRelease.isEmpty()) return -1

            val preLen = maxOf(a.preRelease.size, b.preRelease.size)
            for (i in 0 until preLen) {
                if (i >= a.preRelease.size) return -1
                if (i >= b.preRelease.size) return 1
                val ap = a.preRelease[i]
                val bp = b.preRelease[i]
                if (ap == bp) continue
                val an = ap.toIntOrNull()
                val bn = bp.toIntOrNull()
                return when {
                    an != null && bn != null -> an.compareTo(bn)
                    an != null -> -1
                    bn != null -> 1
                    else -> ap.compareTo(bp)
                }
            }
            return 0
        }
    }
}
