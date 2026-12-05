package com.example.system

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings

data class WhatsAppPackageInfo(
  val packageName: String,
  val label: String,
  val versionName: String,
  val versionCode: Long,
  val isOutdated: Boolean,
)

data class WhatsAppInstallStatus(
  val installedPackages: List<WhatsAppPackageInfo> = emptyList(),
  val selectedPackage: WhatsAppPackageInfo? = null,
) {
  val isInstalled: Boolean
    get() = installedPackages.isNotEmpty()

  val isOutdated: Boolean
    get() = selectedPackage?.isOutdated == true
}

object WhatsAppDetector {

  const val PACKAGE_WHATSAPP = "com.whatsapp"
  const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

  fun inspectInstalledWhatsApp(
    context: Context,
    preferredPackage: String = PACKAGE_WHATSAPP,
  ): WhatsAppInstallStatus {
    val pm = context.packageManager
    val candidates =
      listOf(
        PACKAGE_WHATSAPP to "WhatsApp Messenger",
        PACKAGE_WHATSAPP_BUSINESS to "WhatsApp Business",
      )

    val found =
      candidates.mapNotNull { (pkg, label) ->
        getPackageInfoCompat(pm, pkg)?.let { info ->
          val versionName = info.versionName ?: "Unknown"
          val versionCode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
            else @Suppress("DEPRECATION") info.versionCode.toLong()
          val outdated = isVersionLikelyOutdated(versionName)
          WhatsAppPackageInfo(
            packageName = pkg,
            label = label,
            versionName = versionName,
            versionCode = versionCode,
            isOutdated = outdated,
          )
        }
      }

    val selected =
      found.firstOrNull { it.packageName == preferredPackage } ?: found.firstOrNull()
    return WhatsAppInstallStatus(installedPackages = found, selectedPackage = selected)
  }

  private fun getPackageInfoCompat(pm: PackageManager, pkg: String): PackageInfo? {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION") pm.getPackageInfo(pkg, 0)
      }
    } catch (_: PackageManager.NameNotFoundException) {
      null
    }
  }

  private fun isVersionLikelyOutdated(versionName: String): Boolean {
    val parts = versionName.split(".").mapNotNull { it.toIntOrNull() }
    if (parts.size < 2) return false
    val major = parts[0]
    val minor = parts[1]
    return major < 2 || (major == 2 && minor < 23)
  }

  fun launchOfficialWhatsApp(context: Context, packageName: String): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }

  fun launchSaveContactIntent(
    context: Context,
    phoneNumber: String,
    displayLabel: String,
  ): Boolean {
    val intent =
      Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
        if (displayLabel.isNotBlank()) {
          putExtra(ContactsContract.Intents.Insert.NAME, displayLabel)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return try {
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }

  fun openAppNotificationSettings(context: Context) {
    val intent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = android.net.Uri.fromParts("package", context.packageName, null)
        }
      }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
  }

  fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
  }
}
