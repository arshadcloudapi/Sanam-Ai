package com.example.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast

object WhatsAppHelper {

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Opens a live WhatsApp chat with the configured SANAM AI support/service number
     * using native WhatsApp or WhatsApp Business, with a clean HTTPS wa.me browser fallback.
     */
    fun openWhatsAppSupport(
        context: Context,
        phoneNumber: String,
        prefilledMessage: String
    ) {
        val digitsOnly = phoneNumber.filter { it.isDigit() }.ifBlank { "923000000000" }
        val encodedText = Uri.encode(prefilledMessage)
        val waUri = Uri.parse("https://wa.me/$digitsOnly?text=$encodedText")

        val viewIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            when {
                isPackageInstalled(context, "com.whatsapp") -> setPackage("com.whatsapp")
                isPackageInstalled(context, "com.whatsapp.w4b") -> setPackage("com.whatsapp.w4b")
            }
        }

        try {
            context.startActivity(viewIntent)
        } catch (_: Exception) {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "No WhatsApp client or browser available to open chat.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    /**
     * Shares an AI conversation message directly to WhatsApp (or system share sheet if absent).
     */
    fun shareTextToWhatsApp(context: Context, text: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            when {
                isPackageInstalled(context, "com.whatsapp") -> setPackage("com.whatsapp")
                isPackageInstalled(context, "com.whatsapp.w4b") -> setPackage("com.whatsapp.w4b")
            }
        }
        try {
            context.startActivity(shareIntent)
        } catch (_: Exception) {
            val fallback = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                },
                "Share SANAM AI Reply"
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(fallback)
        }
    }
}
