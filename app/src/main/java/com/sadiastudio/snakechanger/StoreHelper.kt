package com.sadiastudio.snakechanger

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

object StoreHelper {

    fun getInstallerKey(context: Context): String {
        val installer = try {
            if (Build.VERSION.SDK_INT >= 30) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        } catch (_: Exception) {
            null
        }

        return when (installer) {
            "com.google.android.vending" -> "play"
            "com.heytap.market", "com.oppo.market" -> "oppo"
            "com.apkpure.aegon" -> "apkpure"
            "com.itchio.itchapp" -> "itch"
            else -> "itch"
        }
    }

    fun getMyLink(context: Context): String {
        return GameData.storeUrlFor(getInstallerKey(context))
    }

    fun openRate(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(getMyLink(context)))
        context.startActivity(intent)
    }

    fun shareGame(context: Context) {
        val text = "Play ${GameData.GAME_NAME}! Download: " + getMyLink(context)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share Game"))
    }
}
