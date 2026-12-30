package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object UpdateChecker {

    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/hr6812159-maker/snake-changer-update/refs/heads/main/version.json"
    private const val FALLBACK_STORE_URL =
        "https://apkpure.com/p/com.sadiastudio.snakechanger"

    fun checkForUpdate(activity: Activity) {
        thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("Cache-Control", "no-cache")
                }

                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(responseText)

                    val latestVersionCode = json.optInt("latestVersionCode", 0)
                    val title = json.optString("title", "New version available")
                        .takeIf { it.isNotBlank() && it != "null" }
                        ?: "New version available"
                    val message = json.optString(
                        "message",
                        "${GameData.GAME_NAME} can be updated."
                    ).takeIf { it.isNotBlank() && it != "null" }
                        ?: "${GameData.GAME_NAME} can be updated."

                    val rawDownloadUrl = json.optString("downloadUrl", FALLBACK_STORE_URL).trim()
                    val downloadUrl = if (rawDownloadUrl.isEmpty() || rawDownloadUrl == "null") {
                        FALLBACK_STORE_URL
                    } else {
                        rawDownloadUrl
                    }

                    val currentVersionCode = getCurrentVersionCode(activity)

                    if (latestVersionCode > currentVersionCode) {
                        activity.runOnUiThread {
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                NotificationHelper(activity).showUpdateNotification(
                                    title = title,
                                    message = message,
                                    downloadUrl = downloadUrl
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Keep game running smoothly if offline or request fails
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun getCurrentVersionCode(activity: Activity): Int {
        return try {
            val packageInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
        } catch (_: Exception) {
            1
        }
    }
}
