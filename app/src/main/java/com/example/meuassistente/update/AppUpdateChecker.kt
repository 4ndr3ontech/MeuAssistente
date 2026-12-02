package com.example.meuassistente.update

import com.example.meuassistente.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class RemoteReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String = "",
    val mandatory: Boolean = false
)

object AppUpdateChecker {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun checkForUpdate(
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): RemoteReleaseInfo? = withContext(Dispatchers.IO) {
        runCatching {
            if (manifestUrl.isBlank() || manifestUrl.contains("SEU_DOMINIO_HTTPS")) {
                return@runCatching null
            }
            val connection = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val remote = json.decodeFromString<RemoteReleaseInfo>(body)
                if (remote.versionCode > currentVersionCode && remote.apkUrl.isNotBlank()) {
                    remote
                } else {
                    null
                }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
