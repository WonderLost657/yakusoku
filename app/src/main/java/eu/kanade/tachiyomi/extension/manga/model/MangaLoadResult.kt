package eu.kanade.tachiyomi.extension.manga.model

sealed interface MangaLoadFailure {
    val categoryLabel: String
    val userMessage: String

    data class UnsupportedApiVersion(
        val detectedVersion: Double?,
        val supportedRange: String = "1.4–1.6",
    ) : MangaLoadFailure {
        override val categoryLabel: String = "Unsupported API"
        override val userMessage: String = if (detectedVersion != null) {
            "Unsupported extension API version $detectedVersion (supported: $supportedRange)."
        } else {
            "Unsupported extension API version (supported: $supportedRange)."
        }
    }

    data class MissingRequiredMetadata(val detail: String) : MangaLoadFailure {
        override val categoryLabel: String = "Missing metadata"
        override val userMessage: String = detail
    }

    data class InvalidPackage(val detail: String) : MangaLoadFailure {
        override val categoryLabel: String = "Invalid package"
        override val userMessage: String = detail
    }

    data class UnsupportedSourceInterface(val detail: String) : MangaLoadFailure {
        override val categoryLabel: String = "Unsupported source interface"
        override val userMessage: String = detail
    }

    data class ExtensionInitFailure(val detail: String) : MangaLoadFailure {
        override val categoryLabel: String = "Initialization failed"
        override val userMessage: String = detail
    }

    data class ContentRestriction(val detail: String) : MangaLoadFailure {
        override val categoryLabel: String = "Content restriction"
        override val userMessage: String = detail
    }

    data class ExtensionDisabled(val bySystem: Boolean) : MangaLoadFailure {
        override val categoryLabel: String = if (bySystem) "Disabled by Android" else "Disabled"
        override val userMessage: String = categoryLabel
    }

    data class SourceConflict(val detail: String) : MangaLoadFailure {
        override val categoryLabel: String = "Source conflict"
        override val userMessage: String = detail
    }
}

sealed interface MangaLoadResult {
    data class Success(val extension: MangaExtension.Installed) : MangaLoadResult
    data class Untrusted(val extension: MangaExtension.Untrusted) : MangaLoadResult
    data class Error(val failure: MangaLoadFailure) : MangaLoadResult
}
