package com.example.system

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.example.service.WhatsAppAccessibilityService

data class WhatsAppPackageInfo(
  val packageName: String,
  val label: String,
  val versionName: String,
)

data class WhatsAppInstallStatus(
  val installedPackages: List<WhatsAppPackageInfo> = emptyList(),
  val selectedPackage: WhatsAppPackageInfo? = null,
) {
  val isInstalled: Boolean
    get() = installedPackages.isNotEmpty()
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
        PACKAGE_WHATSAPP to "WhatsApp",
        PACKAGE_WHATSAPP_BUSINESS to "WhatsApp Business",
      )

    val found =
      candidates.mapNotNull { (pkg, label) ->
        getPackageInfoCompat(pm, pkg)?.let { info ->
          WhatsAppPackageInfo(
            packageName = pkg,
            label = label,
            versionName = info.versionName ?: "Unknown",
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

  fun launchOfficialWhatsApp(context: Context, packageName: String): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return try {
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }

  fun bringWhatsAppToFront(context: Context, packageName: String): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    // Omit CLEAR_TOP so an already-open Add Members or Group Chat screen is preserved on Resume
    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
    return try {
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }

  enum class AccessibilityState {
    ACTIVE,
    NEEDS_RECONNECT,
    DISABLED,
  }

  fun inspectAccessibilityState(context: Context): AccessibilityState {
    if (WhatsAppAccessibilityService.instance != null) {
      return AccessibilityState.ACTIVE
    }
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val expected = ComponentName(context, WhatsAppAccessibilityService::class.java)
    val enabledServices =
      runCatching {
        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
      }.getOrDefault(emptyList())
    if (
      enabledServices.any {
        val si = it.resolveInfo?.serviceInfo
        si != null && si.packageName == expected.packageName && si.name == expected.className
      }
    ) {
      return AccessibilityState.ACTIVE
    }
    val settingValue =
      Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
      ) ?: return AccessibilityState.DISABLED
    val flatName = expected.flattenToString()
    val shortName = expected.flattenToShortString()
    val inSettings =
      settingValue.split(':').any {
        it.equals(flatName, ignoreCase = true) || it.equals(shortName, ignoreCase = true)
      }
    return if (inSettings) AccessibilityState.NEEDS_RECONNECT else AccessibilityState.DISABLED
  }

  fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return inspectAccessibilityState(context) == AccessibilityState.ACTIVE
  }

  fun openAccessibilitySettings(context: Context) {
    val intent =
      Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching { context.startActivity(intent) }
  }

  fun openAppInfoSettings(context: Context) {
    val intent =
      Intent(
          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
          Uri.fromParts("package", context.packageName, null),
        )
        .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
  }

  fun canDrawOverlays(context: Context): Boolean {
    return Settings.canDrawOverlays(context)
  }

  fun openOverlaySettings(context: Context) {
    val intent =
      Intent(
          Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:${context.packageName}"),
        )
        .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
  }

  fun openAppNotificationSettings(context: Context) {
    val intent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
        }
      }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
  }

  fun openWhatsAppSupportChat(
    context: Context,
    supportNumber: String,
    preferredPackage: String,
    userUid: String,
    creditsBalance: Int,
  ): Boolean {
    val message =
      "Assalam o Alaikum Admin, meri W JOIN UID: $userUid hai (Credits: $creditsBalance). Mujhe Credit / PRO Key purchase karni hai."
    val digits = supportNumber.filter { it.isDigit() }
    val installedPkg =
      inspectInstalledWhatsApp(context, preferredPackage).selectedPackage?.packageName

    if (digits.isNotEmpty()) {
      val uri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(message)}")
      val directIntent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          if (installedPkg != null) setPackage(installedPkg)
        }
      if (runCatching { context.startActivity(directIntent) }.isSuccess) return true
    }

    if (installedPkg != null) {
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          setPackage(installedPkg)
          putExtra(Intent.EXTRA_TEXT, message)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      if (runCatching { context.startActivity(shareIntent) }.isSuccess) return true
    }
    return false
  }
}
