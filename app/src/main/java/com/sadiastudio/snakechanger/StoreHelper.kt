package com.sadiastudio.snakechanger

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

object StoreHelper {

    fun getMyLink(context: Context): String {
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

        return if (installer == "com.apkpure.aegon") {
            "https://apkpure.com/p/com.sadiastudio.snakechanger"
        } else {
            "https://sadia-studio.itch.io/snake-changer"
        }
    }

    fun openRate(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(getMyLink(context)))
        context.startActivity(intent)
    }

    fun shareGame(context: Context) {
        val text = "Play Snake Changer - SGS! Download: " + getMyLink(context)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share Game"))
    }
}
