package com.example.utils

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import com.example.BuildConfig
import com.example.data.model.AppPublicConfig

object UpdateHelper {

    fun isUpdateAvailable(config: AppPublicConfig): Boolean {
        return config.latestVersionCode > BuildConfig.VERSION_CODE.toLong()
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchSecureUpdate(context: Context, config: AppPublicConfig) {
        val url = config.apkDownloadUrl.trim()
        if (url.isBlank() || !url.startsWith("https://")) {
            Toast.makeText(
                context,
                "Update link is not published by ARSHAD ADMIN PANEL yet.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // If direct APK link and user has enabled package install permission, queue DownloadManager;
        // otherwise open verified HTTPS distribution page in browser for user confirmation.
        if (url.endsWith(".apk", ignoreCase = true) && canInstallPackages(context)) {
            try {
                val request = DownloadManager.Request(Uri.parse(url))
                    .setTitle("SANAM AI v${config.latestVersionName}")
                    .setDescription("Downloading verified SANAM AI update package")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(
                        context,
                        Environment.DIRECTORY_DOWNLOADS,
                        "sanam-ai-${config.latestVersionName}.apk"
                    )
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                manager.enqueue(request)
                Toast.makeText(
                    context,
                    "Downloading SANAM AI v${config.latestVersionName}...",
                    Toast.LENGTH_LONG
                ).show()
                return
            } catch (_: Exception) {
                // Fall back to HTTPS browser distribution URL
            }
        }

        try {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Unable to open update URL on this device.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
