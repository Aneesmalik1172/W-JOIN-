package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.system.WhatsAppDetector
import com.example.ui.MainUiState
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalExtendedColors

@Composable
fun PermissionsScreen(
  uiState: MainUiState,
  onRefreshSystem: () -> Unit,
  onOpenWhatsApp: (String?) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val extended = LocalExtendedColors.current

  var hasNotificationPermission by remember {
    mutableStateOf(
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    )
  }

  val notificationLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
      hasNotificationPermission = granted
    }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("permissions_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("permissions_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
          SectionHeader(
            title = "WhatsApp & Permissions",
            subtitle = "Transparent least-privilege access & official WhatsApp verification",
            trailing = {
              IconButton(
                onClick = onRefreshSystem,
                modifier = Modifier.testTag("refresh_whatsapp_status_btn"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
              }
            },
          )
        }
      }

      // Official WhatsApp Installation Check
      item {
        val wa = uiState.whatsAppStatus
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("whatsapp_install_card"),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border =
            BorderStroke(
              1.dp,
              if (wa.isInstalled) extended.success.copy(alpha = 0.4f)
              else MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
            ),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector =
                  if (wa.isInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = "WhatsApp installation state",
                tint = if (wa.isInstalled) extended.success else MaterialTheme.colorScheme.error,
              )
              Text(
                text =
                  if (wa.isInstalled) "Official WhatsApp Detected"
                  else "Official WhatsApp Not Installed",
                style = MaterialTheme.typography.titleMedium,
              )
            }

            if (wa.installedPackages.isEmpty()) {
              Text(
                text =
                  "Neither WhatsApp Messenger (com.whatsapp) nor WhatsApp Business (com.whatsapp.w4b) was detected on this device. Install official WhatsApp to perform online group additions.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              wa.installedPackages.forEach { pkg ->
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column {
                      Text(pkg.label, style = MaterialTheme.typography.labelLarge)
                      Text(
                        text = "${pkg.packageName} · v${pkg.versionName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    OutlinedButton(onClick = { onOpenWhatsApp(pkg.packageName) }) {
                      Text("Open")
                    }
                  }
                }
              }
              if (wa.isOutdated) {
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = extended.warningContainer,
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      Icons.Rounded.WarningAmber,
                      contentDescription = "Outdated version",
                      tint = extended.warning,
                    )
                    Text(
                      text =
                        "Your installed WhatsApp version may be outdated. Update WhatsApp if group member options differ.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = extended.onWarningContainer,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Notification Permission
      item {
        PermissionItemCard(
          icon = Icons.Rounded.NotificationsActive,
          title = "Foreground Session Notifications",
          statusLabel = if (hasNotificationPermission) "Granted" else "Action Needed",
          isGranted = hasNotificationPermission,
          description =
            "Displays live member progress with Pause, Resume, and Stop controls while switching between GroupFlow Admin and WhatsApp.",
          actionLabel =
            if (hasNotificationPermission) "Notification Settings" else "Grant Notification Permission",
          onAction = {
            if (
              !hasNotificationPermission &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
              notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              WhatsAppDetector.openAppNotificationSettings(context)
            }
          },
          testTag = "notification_permission_btn",
        )
      }

      // SAF File Access
      item {
        PermissionItemCard(
          icon = Icons.Rounded.FolderOpen,
          title = "TXT & CSV File Import (SAF)",
          statusLabel = "Zero-Permission Active",
          isGranted = true,
          description =
            "Uses Android Storage Access Framework (OpenDocument). GroupFlow Admin never requests broad storage permissions and only reads the file you explicitly pick.",
          actionLabel = null,
          onAction = null,
          testTag = "saf_permission_card",
        )
      }

      // Contacts Intent
      item {
        PermissionItemCard(
          icon = Icons.Rounded.Contacts,
          title = "Address Book Saving (Optional)",
          statusLabel = "Zero-Permission Intent",
          isGranted = true,
          description =
            "No background contact scraping. If WhatsApp requires a number to be saved first, GroupFlow opens your system Contacts editor pre-filled so you confirm saving it.",
          actionLabel = null,
          onAction = null,
          testTag = "contacts_intent_card",
        )
      }

      // Guided Handoff vs Accessibility Policy Notice
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("creator_compliance_card"),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Policy,
                contentDescription = "Guided Mode",
                tint = MaterialTheme.colorScheme.secondary,
              )
              Text(
                text = "Guided Official WhatsApp Mode",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Text(
              text =
                "To comply with Google Play Creator Program rules, this build does not declare BIND_ACCESSIBILITY_SERVICE or read external app UI trees. All screen confirmations, number selection handoffs, and final WhatsApp member additions are explicitly initiated and confirmed by you.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PermissionItemCard(
  icon: ImageVector,
  title: String,
  statusLabel: String,
  isGranted: Boolean,
  description: String,
  actionLabel: String?,
  onAction: (() -> Unit)?,
  testTag: String,
) {
  val extended = LocalExtendedColors.current
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, extended.borderSubtle),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (isGranted) extended.success else extended.warning,
          )
          Text(text = title, style = MaterialTheme.typography.titleMedium)
        }
        Surface(
          shape = MaterialTheme.shapes.small,
          color = if (isGranted) extended.successContainer else extended.warningContainer,
        ) {
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (isGranted) extended.onSuccessContainer else extended.onWarningContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (actionLabel != null && onAction != null) {
        Button(
          onClick = onAction,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag(testTag),
        ) {
          Text(actionLabel)
        }
      }
    }
  }
}
