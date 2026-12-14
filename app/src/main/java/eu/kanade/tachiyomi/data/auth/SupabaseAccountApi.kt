package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

internal suspend fun <T> accountResult(block: suspend () -> T): Result<T> = try { Result.success(block()) }
catch (e: CancellationException) { throw e }
catch (e: Exception) { Result.failure(e) }

object ProfileValidation {
    fun names(username: String, displayName: String) {
        require(Regex("[A-Za-z0-9_]{3,30}").matches(username)) { "Username must be 3–30 letters, numbers or underscores." }
        displayName(displayName)
    }
    fun displayName(displayName: String) {
        require(displayName.length <= 60 && displayName.none { it.isISOControl() }) { "Display name must be at most 60 characters." }
    }
    fun password(value: String) {
        require(value.length in 12..128 && value.any(Char::isLetter) && value.any(Char::isDigit)) {
            "Use 12–128 characters, including a letter and a number."
        }
    }
    fun email(value: String) { require(Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(value) && value.length <= 254) { "Enter a valid email address." } }
}

/** Private Storage and PostgREST requests use only the public key and the active user's bearer token. */
internal class SupabaseAccountApi(
    private val client: OkHttpClient, private val base: () -> String, private val anon: () -> String,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mime = "application/json".toMediaType()
    private val bucket = "yakusoku-avatars"
    private fun userId(user: AuthUser): String {
        return try {
            UUID.fromString(user.id).toString()
        } catch (e: Throwable) {
            user.id
        }
    }
    private fun ownedPath(user: AuthUser, path: String): Boolean {
        val uid = userId(user)
        return try {
            Regex("${Regex.escape(uid)}/[a-f0-9-]{36}\\.jpg").matches(path)
        } catch (e: Throwable) {
            false
        }
    }

    private suspend fun request(token: String, path: String, method: String = "GET", body: RequestBody? = null): ByteArray {
        val builder = Request.Builder().url(base() + path).header("apikey", anon()).header("Authorization", "Bearer $token")
            .header("Cache-Control", "no-store").header("Prefer", "return=representation")
        val request = builder.method(method, body).build()
        client.newCall(request).await().use { response ->
            if (!response.isSuccessful) {
                val message = when (response.code) {
                    401 -> "Session expired. Sign in again."
                    409 -> "That username is already in use."
                    413 -> "Profile image is too large."
                    404 -> "Profile storage is not available. Check the deployed account configuration."
                    400, 422 -> "The account service rejected this change. Check your input and sign in again if required."
                    403 -> "This change is not authorized. Check account ownership and storage policies."
                    else -> "Account service unavailable. Try again."
                }
                throw AuthException(if (response.code == 401) AuthErrorType.SESSION_EXPIRED else AuthErrorType.VALIDATION_ERROR, message)
            }
            val bytes = response.body.byteStream().use { it.readAccountBytes(1_048_576) }
            require(bytes.size <= 1_048_576) { "Account response exceeds the size limit." }
            return bytes
        }
    }
    private fun body(value: JsonObject) = value.toString().toRequestBody(mime)
    private fun profile(rows: ByteArray, user: AuthUser): AuthUser {
        val row = json.parseToJsonElement(rows.decodeToString()).jsonArray.singleOrNull()?.jsonObject
            ?: error("Profile record is unavailable. Please retry after account setup is complete.")
        require(row["id"]?.jsonPrimitive?.content == user.id) { "Profile identity mismatch." }
        return user.copy(username = row.getValue("username").jsonPrimitive.content,
            displayName = row["display_name"]?.jsonPrimitive?.contentOrNull,
            avatarUrl = row["avatar_url"]?.jsonPrimitive?.contentOrNull)
    }
    suspend fun load(token: String, user: AuthUser): AuthUser =
        profile(request(token, "/rest/v1/profiles?id=eq.${userId(user)}&select=id,username,display_name,avatar_url"), user)

    private suspend fun patch(token: String, user: AuthUser, fields: JsonObject): AuthUser =
        profile(request(token, "/rest/v1/profiles?id=eq.${userId(user)}&select=id,username,display_name,avatar_url", "PATCH", body(fields)), user)

    suspend fun names(token: String, user: AuthUser, username: String, displayName: String): AuthUser {
        ProfileValidation.names(username, displayName)
        return patch(token, user, buildJsonObject { put("username", username); put("display_name", displayName) })
    }
    suspend fun avatar(token: String, user: AuthUser, jpeg: ByteArray?): AuthUser {
        val old = user.avatarUrl?.takeIf { ownedPath(user, it) }
        val path = jpeg?.let {
            require(it.size in 4..1_048_576 && it[0] == 0xff.toByte() && it[1] == 0xd8.toByte()) { "Select a JPEG profile image under 1 MB." }
            "${userId(user)}/${UUID.randomUUID()}.jpg"
        }
        if (path != null) request(token, "/storage/v1/object/$bucket/$path", "POST", jpeg!!.toRequestBody("image/jpeg".toMediaType()))
        val saved = try {
            patch(token, user, buildJsonObject { put("avatar_url", path?.let(::JsonPrimitive) ?: JsonNull) }).also {
                require(it.avatarUrl == path) { "Profile image was not confirmed by the server." }
            }
        } catch (e: Exception) {
            if (path != null) runCatching { delete(token, user, path) }
            throw e
        }
        if (old != null) runCatching { delete(token, user, old) }
        return saved
    }
    private suspend fun delete(token: String, user: AuthUser, path: String) {
        require(ownedPath(user, path))
        request(token, "/storage/v1/object/$bucket", "DELETE", body(buildJsonObject {
            put("prefixes", buildJsonArray { add(path) })
        }))
    }
    suspend fun download(token: String, user: AuthUser): ByteArray {
        val path = requireNotNull(user.avatarUrl) { "No profile image." }
        require(ownedPath(user, path)) { "Select a profile image to replace the legacy avatar." }
        return request(token, "/storage/v1/object/authenticated/$bucket/$path")
    }
}
