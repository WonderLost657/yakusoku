/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.data.notification.smart

import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.auth.SupabaseConfig
import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class SmartNotificationClient(
    private val okHttpClient: OkHttpClient,
    private val authPreferences: AuthPreferences,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(): String {
        val host = authPreferences.authApiHost().get().trim().removeSuffix("/")
        return if (host.isNotBlank()) host else SupabaseConfig.getUrl(authPreferences).removeSuffix("/")
    }

    private fun buildRequest(url: String, method: String = "GET", body: String? = null, token: String): Request {
        val anonKey = SupabaseConfig.getAnonKey()
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
        if (anonKey.isNotBlank()) {
            builder.header("apikey", anonKey)
        }
        when (method) {
            "POST" -> builder.post((body ?: "").toRequestBody(jsonMediaType))
            "PATCH" -> builder.patch((body ?: "").toRequestBody(jsonMediaType))
            "DELETE" -> builder.delete((body ?: "").toRequestBody(jsonMediaType))
            else -> builder.get()
        }
        return builder.build()
    }

    suspend fun registerDevice(token: String, deviceToken: String): Result<Boolean> = runCatching {
        val payload = json.encodeToString(DeviceRegistrationPayload(device_token = deviceToken))
        val req = buildRequest("${baseUrl()}/api/v1/notifications/devices", "POST", payload, token)
        val resp = okHttpClient.newCall(req).await()
        resp.isSuccessful
    }

    suspend fun unregisterDevice(token: String, deviceToken: String): Result<Boolean> = runCatching {
        val payload = json.encodeToString(DeviceRegistrationPayload(device_token = deviceToken))
        val req = buildRequest("${baseUrl()}/api/v1/notifications/devices", "DELETE", payload, token)
        val resp = okHttpClient.newCall(req).await()
        resp.isSuccessful
    }

    suspend fun getHistory(token: String, limit: Int = 50, unreadOnly: Boolean = false): Result<SmartNotificationHistoryResponse> = runCatching {
        val url = "${baseUrl()}/api/v1/notifications/history?limit=$limit&unread_only=$unreadOnly"
        val req = buildRequest(url, "GET", token = token)
        val resp = okHttpClient.newCall(req).await()
        if (!resp.isSuccessful) {
            throw Exception("Failed to fetch notification history: HTTP ${resp.code}")
        }
        val bodyStr = resp.body?.string().orEmpty()
        json.decodeFromString<SmartNotificationHistoryResponse>(bodyStr)
    }

    suspend fun markAsRead(token: String, notificationIds: List<String>): Result<Boolean> = runCatching {
        val payload = json.encodeToString(MarkReadPayload(notification_ids = notificationIds))
        val req = buildRequest("${baseUrl()}/api/v1/notifications/read", "POST", payload, token)
        val resp = okHttpClient.newCall(req).await()
        resp.isSuccessful
    }

    suspend fun markAllAsRead(token: String): Result<Boolean> = runCatching {
        val req = buildRequest("${baseUrl()}/api/v1/notifications/read-all", "POST", "", token)
        val resp = okHttpClient.newCall(req).await()
        resp.isSuccessful
    }
}
