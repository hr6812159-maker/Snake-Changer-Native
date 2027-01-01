package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {

    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/hr6812159-maker/snake-changer-update/refs/heads/main/version.json"
    private const val FALLBACK_STORE_URL =
        "https://apkpure.com/p/com.sadiastudio.snakechanger"

    fun checkForUpdate(activity: Activity) {
        Thread {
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

                    val downloadUrl = getMyStoreLink(activity, json)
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
            } finally {
                connection?.disconnect()
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    private fun getMyStoreLink(activity: Activity, json: JSONObject): String {
        val stores = json.optJSONObject("stores")
        val myStore = getMyStore(activity)

        val myLink = stores?.optString(myStore, "")?.trim() ?: ""
        if (myLink.isNotEmpty() && myLink != "null") return myLink

        val fallback = json.optString("downloadUrl", FALLBACK_STORE_URL).trim()
        return if (fallback.isEmpty() || fallback == "null") FALLBACK_STORE_URL else fallback
    }

    private fun getMyStore(activity: Activity): String {
        val installer = try {
            if (Build.VERSION.SDK_INT >= 30) {
                activity.packageManager.getInstallSourceInfo(activity.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                activity.packageManager.getInstallerPackageName(activity.packageName)
            }
        } catch (_: Exception) { null }

        return when (installer) {
            "com.google.android.vending" -> "play"
            "com.heytap.market", "com.oppo.market" -> "oppo"
            "com.apkpure.aegon" -> "apkpure"
            "com.itchio.itchapp" -> "itch"
            else -> "itch"
        }
    }

    private fun getCurrentVersionCode(activity: Activity): Int {
        return try {
            val packageInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
        } catch (_: Exception) {
            1
        }
    }
}
