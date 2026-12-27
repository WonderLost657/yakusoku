package eu.kanade.tachiyomi.data.tasterank

import android.content.Context
import tachiyomi.domain.tasterank.ml.ArtifactValidationResult
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import java.io.File

/**
 * Atomic, app-private local persistence for validated TasteRank learned model artifacts.
 *
 * Strictly validates checksum, schema version/hash, parameter finiteness, and production
 * holdout gates on every load and save. Corrupt, tampered, or mismatched artifacts are
 * deleted immediately and never activated.
 */
class TasteRankModelStore(
    private val baseDir: File,
) {
    constructor(context: Context) : this(context.filesDir)

    private val lock = Any()
    private val modelDir: File get() = File(baseDir, MODEL_DIR_NAME)
    private val modelFile: File get() = File(modelDir, MODEL_FILE_NAME)
    private val tempFile: File get() = File(modelDir, "$MODEL_FILE_NAME.tmp")

    fun load(): SerializedModelArtifact? = synchronized(lock) {
        val file = modelFile
        if (!file.exists()) return null
        val rawJson = runCatching { file.readText(Charsets.UTF_8) }.getOrElse {
            deleteQuietly(file)
            return null
        }
        return when (val res = ModelArtifactValidator.decodeAndValidate(rawJson, requireProductionGate = true)) {
            is ArtifactValidationResult.Valid -> res.artifact
            is ArtifactValidationResult.Invalid -> {
                deleteQuietly(file)
                null
            }
        }
    }

    fun save(artifact: SerializedModelArtifact): Boolean = synchronized(lock) {
        val validation = ModelArtifactValidator.validate(artifact, requireProductionGate = true)
        if (validation !is ArtifactValidationResult.Valid) return false
        val encoded = runCatching { ModelArtifactValidator.encode(artifact) }.getOrElse { return false }
        return runCatching {
            val dir = modelDir
            if (!dir.exists() && !dir.mkdirs()) return@runCatching false
            val tmp = tempFile
            tmp.outputStream().use { out ->
                out.write(encoded.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            val target = modelFile
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                deleteQuietly(tmp)
            }
            true
        }.getOrElse {
            deleteQuietly(tempFile)
            false
        }
    }

    fun clear() = synchronized(lock) {
        deleteQuietly(tempFile)
        deleteQuietly(modelFile)
    }

    private fun deleteQuietly(file: File) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    companion object {
        const val MODEL_DIR_NAME: String = "ytie"
        const val MODEL_FILE_NAME: String = "tasterank_model.json"
    }
}
