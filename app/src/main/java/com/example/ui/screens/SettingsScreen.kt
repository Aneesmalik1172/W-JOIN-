package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.system.WhatsAppDetector
import com.example.ui.MainUiState
import com.example.ui.components.CountryCodeSelector
import com.example.ui.components.DeveloperCreditBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalExtendedColors

@Composable
fun SettingsScreen(
  uiState: MainUiState,
  onDefaultCountryCodeChange: (String) -> Unit,
  onPreferredPackageChange: (String) -> Unit,
  onDarkThemeChange: (Boolean) -> Unit,
  onAutoCopyChange: (Boolean) -> Unit,
  onNavigateToPermissions: () -> Unit,
  onWipeAllData: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val extended = LocalExtendedColors.current
  var showWipeDialog by remember { mutableStateOf(false) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("settings_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
          SectionHeader(
            title = "Settings & Privacy",
            subtitle = "100% local preferences, security guarantees, and data controls",
          )
        }
      }

      // General Preferences
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, extended.borderSubtle),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Default Country Code", style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "Used when local numbers omit +",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              CountryCodeSelector(
                selectedCode = uiState.settings.defaultCountryCode,
                onSelectCode = onDefaultCountryCodeChange,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Premium Dark Theme", style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "Obsidian & Emerald high-contrast UI",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.settings.darkThemeEnabled,
                onCheckedChange = onDarkThemeChange,
                modifier = Modifier.testTag("dark_theme_switch"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Auto-Copy Active Number", style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "Copies phone number when opening WhatsApp",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.settings.copyNumberAutomatically,
                onCheckedChange = onAutoCopyChange,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val isBusiness =
                uiState.settings.preferredWhatsAppPackage ==
                  WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS
              OutlinedButton(
                onClick = { onPreferredPackageChange(WhatsAppDetector.PACKAGE_WHATSAPP) },
                modifier = Modifier.weight(1f),
              ) {
                Text(if (!isBusiness) "WhatsApp ✓" else "WhatsApp")
              }
              OutlinedButton(
                onClick = {
                  onPreferredPackageChange(WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS)
                },
                modifier = Modifier.weight(1f),
              ) {
                Text(if (isBusiness) "WA Business ✓" else "WA Business")
              }
            }
          }
        }
      }

      // Permissions Shortcut
      item {
        OutlinedButton(
          onClick = onNavigateToPermissions,
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_permissions_btn"),
        ) {
          Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Review WhatsApp Connection & Permissions")
        }
      }

      // Privacy & Local-Only Architecture Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, extended.borderSubtle),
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
                Icons.Rounded.Lock,
                contentDescription = "Local-first privacy",
                tint = extended.success,
              )
              Text("Offline Privacy Guarantees", style = MaterialTheme.typography.titleMedium)
            }
            Text(
              text =
                "• All phone lists, confirmed target groups, and operation logs are stored exclusively in local Room & DataStore storage.\n• Zero cloud databases, zero Firebase SDKs, and zero external uploads.\n• GroupFlow Admin never collects WhatsApp chats, messages, or unrelated contacts.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Delete All Local Data
      item {
        Button(
          onClick = { showWipeDialog = true },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("delete_all_data_btn"),
        ) {
          Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Delete All Local Data")
        }
      }

      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, extended.borderSubtle),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text("GroupFlow Admin v1.0", style = MaterialTheme.typography.titleMedium)
            DeveloperCreditBadge()
          }
        }
      }
    }
  }

  if (showWipeDialog) {
    AlertDialog(
      onDismissRequest = { showWipeDialog = false },
      title = { Text("Delete All Local Data?") },
      text = {
        Text(
          "This permanently removes all saved phone numbers, confirmed target groups, operation history logs, and local preferences from this device."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onWipeAllData()
            showWipeDialog = false
          },
          colors =
            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_wipe_data_btn"),
        ) {
          Text("Delete Everything")
        }
      },
      dismissButton = {
        TextButton(onClick = { showWipeDialog = false }) { Text("Cancel") }
      },
    )
  }
}
