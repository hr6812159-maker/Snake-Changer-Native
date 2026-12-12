package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object UpdateChecker {

    private const val VERSION_JSON_URL = "https://raw.githubusercontent.com/hr6812159-maker/snake-changer-update/refs/heads/main/version.json"
    private const val FALLBACK_STORE_URL = "https://sadia-studio.itch.io/snake-changer"

    fun checkForUpdate(activity: Activity) {
        thread {
            try {
                val connection = (URL(VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {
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
                    val message = json.optString(
                        "message",
                        "${GameData.GAME_NAME} can be updated."
                    )
                    val downloadUrl = json.optString("downloadUrl", FALLBACK_STORE_URL)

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
                connection.disconnect()
            } catch (_: Exception) {
                // Keep game running smoothly if offline or request fails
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
