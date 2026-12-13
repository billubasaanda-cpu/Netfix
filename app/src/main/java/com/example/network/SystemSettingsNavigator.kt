package com.example.network

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.model.SystemSettingsTarget

/**
 * Safely launches Android system settings panels with fallback chains compatible with
 * Android 16, Xiaomi MIUI/HyperOS (Redmi Note 11T 5G), and crDroid AOSP custom ROMs.
 */
object SystemSettingsNavigator {

    fun copyToClipboard(context: Context, label: String, value: String) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        } catch (_: Exception) {
        }
    }

    fun openSettings(
        context: Context,
        target: SystemSettingsTarget,
        targetPackageName: String? = null,
    ): Boolean {
        val candidates: List<Intent> = when (target) {
            SystemSettingsTarget.INTERNET_PANEL -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                }
                add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                add(Intent(Settings.ACTION_WIFI_SETTINGS))
                add(Intent(Settings.ACTION_SETTINGS))
            }

            SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK -> listOf(
                Intent(Settings.ACTION_WIRELESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.MOBILE_NETWORK_5G -> listOf(
                Intent(Settings.ACTION_DATA_ROAMING_SETTINGS),
                Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS),
                Intent(Settings.ACTION_WIRELESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.WIFI_SETTINGS -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(Intent(Settings.Panel.ACTION_WIFI))
                }
                add(Intent(Settings.ACTION_WIFI_SETTINGS))
                add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }

            SystemSettingsTarget.DATA_USAGE -> buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(Intent(Settings.ACTION_DATA_USAGE_SETTINGS))
                }
                add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                add(Intent(Settings.ACTION_SETTINGS))
            }

            SystemSettingsTarget.USAGE_ACCESS -> listOf(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.APP_DETAILS -> buildList {
                if (!targetPackageName.isNullOrBlank()) {
                    add(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", targetPackageName, null),
                        ),
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(Intent(Settings.ACTION_DATA_USAGE_SETTINGS))
                }
                add(Intent(Settings.ACTION_SETTINGS))
            }

            SystemSettingsTarget.DEVELOPER_OPTIONS -> listOf(
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.STORAGE_SETTINGS -> listOf(
                Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
                Intent(Settings.ACTION_MEMORY_CARD_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.BATTERY_SETTINGS -> listOf(
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.VPN_SETTINGS -> listOf(
                Intent(Settings.ACTION_VPN_SETTINGS),
                Intent(Settings.ACTION_WIRELESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.SECURITY_SETTINGS -> listOf(
                Intent(Settings.ACTION_SECURITY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.DEVICE_INFO -> listOf(
                Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )

            SystemSettingsTarget.APN_SETTINGS -> listOf(
                Intent(Settings.ACTION_APN_SETTINGS),
                Intent(Settings.ACTION_DATA_ROAMING_SETTINGS),
                Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS),
                Intent(Settings.ACTION_WIRELESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )
        }

        val pm = context.packageManager
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                if (intent.resolveActivity(pm) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
                // Try next fallback intent for OEM / crDroid compatibility
            }
        }
        return false
    }
}
