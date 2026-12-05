package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.system.WhatsAppDetector
import com.example.ui.MainUiState
import com.example.ui.components.CountryCodeSelector
import com.example.ui.components.DeveloperCreditBadge
import com.example.ui.components.OperationStatusBadge
import com.example.ui.components.StatusChip
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleHomeScreen(
  uiState: MainUiState,
  onArrangeNumbers: (rawText: String, countryCode: String) -> Unit,
  onImportUri: (android.net.Uri, String) -> Unit,
  onSaveGroupName: (groupName: String, packageName: String) -> Unit,
  onStartOrResume: (groupNameInput: String) -> Unit,
  onStop: () -> Unit,
  onDeleteNumber: (Long) -> Unit,
  onResetAllPending: () -> Unit,
  onClearAllNumbers: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenOverlaySettings: () -> Unit,
  onPreferredPackageChange: (String) -> Unit,
  onWipeAllLocalData: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current

  var pasteBoxText by remember { mutableStateOf("") }
  var selectedCountryCode by remember(uiState.settings.defaultCountryCode) {
    mutableStateOf(uiState.settings.defaultCountryCode)
  }
  var groupNameText by remember(uiState.targetGroup?.groupTitle) {
    mutableStateOf(uiState.targetGroup?.groupTitle.orEmpty())
  }

  var showAccessibilityDialog by remember { mutableStateOf(false) }
  var showHistorySheet by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showWipeConfirm by remember { mutableStateOf(false) }

  val filePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        onImportUri(uri, selectedCountryCode)
      }
    }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize().testTag("simple_home_screen"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Top Brand & Quick Icons
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Image(
              painter = painterResource(id = R.drawable.img_app_icon_fg),
              contentDescription = "GroupFlow Admin logo",
              modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
              contentScale = ContentScale.Crop,
            )
            Column {
              Text(
                text = "GroupFlow Admin",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text =
                  if (uiState.networkStatus.isOnline) "Online · Ready for WhatsApp"
                  else "Offline · Local List Ready",
                style = MaterialTheme.typography.bodyMedium,
                color =
                  if (uiState.networkStatus.isOnline) extended.success
                  else extended.warning,
              )
            }
          }

          Row {
            IconButton(
              onClick = { showHistorySheet = true },
              modifier = Modifier.testTag("open_history_btn"),
            ) {
              Icon(Icons.Rounded.History, contentDescription = "Operation History")
            }
            IconButton(
              onClick = { showSettingsSheet = true },
              modifier = Modifier.testTag("open_settings_btn"),
            ) {
              Icon(Icons.Rounded.Settings, contentDescription = "Settings")
            }
          }
        }
      }

      // Permission & WhatsApp Status Pills
      item {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          item {
            StatusChip(
              label =
                if (uiState.isAccessibilityEnabled) "Auto-Click: ON"
                else "Enable Auto-Click",
              isReady = uiState.isAccessibilityEnabled,
              onClick = {
                if (!uiState.isAccessibilityEnabled) showAccessibilityDialog = true
                else onOpenAccessibilitySettings()
              },
              modifier = Modifier.testTag("accessibility_status_chip"),
            )
          }
          item {
            StatusChip(
              label =
                if (uiState.isOverlayEnabled) "Floating Stop: ON"
                else "Enable Floating Stop",
              isReady = uiState.isOverlayEnabled,
              onClick = onOpenOverlaySettings,
              modifier = Modifier.testTag("overlay_status_chip"),
            )
          }
          item {
            StatusChip(
              label = uiState.whatsAppStatus.selectedPackage?.label ?: "WhatsApp Missing",
              isReady = uiState.whatsAppStatus.isInstalled,
              onClick = { showSettingsSheet = true },
              modifier = Modifier.testTag("whatsapp_status_chip"),
            )
          }
        }
      }

      // CARD 1: Paste Multiple Numbers & Arrange
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, extended.borderSubtle),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "1. Paste Numbers",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                CountryCodeSelector(
                  selectedCode = selectedCountryCode,
                  onSelectCode = { selectedCountryCode = it },
                )
                IconButton(
                  onClick = { filePicker.launch(arrayOf("text/plain", "text/csv", "*/*")) },
                  modifier = Modifier.testTag("import_file_icon_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.FileOpen,
                    contentDescription = "Import TXT or CSV",
                    tint = MaterialTheme.colorScheme.secondary,
                  )
                }
              }
            }

            OutlinedTextField(
              value = pasteBoxText,
              onValueChange = { pasteBoxText = it },
              placeholder = {
                Text("Paste multiple numbers together (new line, comma, or space)...")
              },
              minLines = 3,
              maxLines = 6,
              modifier = Modifier.fillMaxWidth().testTag("paste_numbers_input"),
            )

            Button(
              onClick = {
                onArrangeNumbers(pasteBoxText, selectedCountryCode)
                pasteBoxText = ""
              },
              enabled = pasteBoxText.isNotBlank(),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirm_arrange_btn"),
            ) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Confirm & Arrange Below")
            }
          }
        }
      }

      // CARD 2: Target WhatsApp Group Name
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, extended.borderSubtle),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "2. WhatsApp Group Name",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = groupNameText,
                onValueChange = { groupNameText = it },
                placeholder = { Text("Exact WhatsApp group name") },
                leadingIcon = { Icon(Icons.Rounded.Groups, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("group_name_input"),
              )
              OutlinedButton(
                onClick = {
                  val pkg =
                    uiState.whatsAppStatus.selectedPackage?.packageName
                      ?: uiState.settings.preferredWhatsAppPackage
                  onSaveGroupName(groupNameText, pkg)
                },
                enabled = groupNameText.isNotBlank(),
                modifier = Modifier.height(54.dp).testTag("save_group_btn"),
              ) {
                Text("Save")
              }
            }
            uiState.targetGroup?.let { saved ->
              Text(
                text = "Target saved locally: \"${saved.groupTitle}\"",
                style = MaterialTheme.typography.labelMedium,
                color = extended.success,
              )
            }
          }
        }
      }

      // CARD 3: Start / Resume / Stop Control Panel
      item {
        val auto = uiState.automation
        val nextPending = uiState.nextPendingEntry
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border =
            BorderStroke(
              1.5.dp,
              if (auto.isRunning) MaterialTheme.colorScheme.primary else extended.borderSubtle,
            ),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text =
                    if (auto.isRunning) auto.step.label
                    else if (uiState.isPausedMidQueue && nextPending != null)
                      "Stopped · Next #${nextPending.orderIndex} (${nextPending.normalizedNumber})"
                    else "Ready · ${uiState.pendingCount} pending · ${uiState.addedCount} added",
                  style = MaterialTheme.typography.titleMedium,
                  color =
                    if (auto.isRunning) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                if (auto.statusMessage.isNotBlank() && (auto.isRunning || uiState.isPausedMidQueue)) {
                  Text(
                    text = auto.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (!auto.isRunning) {
                Button(
                  onClick = {
                    if (!uiState.isAccessibilityEnabled) {
                      showAccessibilityDialog = true
                    } else {
                      onStartOrResume(groupNameText)
                    }
                  },
                  enabled =
                    uiState.whatsAppStatus.isInstalled &&
                      uiState.pendingCount > 0 &&
                      groupNameText.isNotBlank(),
                  modifier = Modifier.weight(1f).height(52.dp).testTag("start_automation_btn"),
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(
                    text =
                      if (uiState.isPausedMidQueue && nextPending != null)
                        "Resume from #${nextPending.orderIndex}"
                      else "Start Hands-Free",
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
              } else {
                Button(
                  onClick = onStop,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.error,
                      contentColor = MaterialTheme.colorScheme.onError,
                    ),
                  modifier = Modifier.weight(1f).height(52.dp).testTag("stop_automation_btn"),
                ) {
                  Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(22.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Stop Automation", style = MaterialTheme.typography.titleMedium)
                }
              }
            }
          }
        }
      }

      // Arranged Numbers Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Arranged Numbers (${uiState.totalCount})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Row {
            TextButton(
              onClick = onResetAllPending,
              enabled = uiState.phoneEntries.isNotEmpty(),
              modifier = Modifier.testTag("reset_all_pending_btn"),
            ) {
              Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Reset")
            }
            TextButton(
              onClick = onClearAllNumbers,
              enabled = uiState.phoneEntries.isNotEmpty(),
              modifier = Modifier.testTag("clear_all_numbers_btn"),
            ) {
              Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Clear")
            }
          }
        }
      }

      if (uiState.phoneEntries.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_empty_numbers),
                contentDescription = "Empty numbers list",
                modifier = Modifier.size(width = 180.dp, height = 120.dp).clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Crop,
              )
              Text(
                text = "No numbers arranged yet",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = "Paste multiple numbers in box 1 and tap Confirm & Arrange Below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(uiState.phoneEntries, key = { it.id }) { entry ->
          ArrangedNumberRow(
            entry = entry,
            onDelete = { onDeleteNumber(entry.id) },
          )
        }
      }

      item { DeveloperCreditBadge() }
    }
  }

  // Accessibility Permission Disclosure Dialog
  if (showAccessibilityDialog) {
    AlertDialog(
      onDismissRequest = { showAccessibilityDialog = false },
      title = { Text("Enable Accessibility Service") },
      text = {
        Text(
          "To open WhatsApp, search your target group, open Add Members, enter each arranged number, select contacts, and tap Add hands-free, GroupFlow Admin needs Android Accessibility Service permission.\n\nOnly official WhatsApp screens are inspected while a session is running, and you can tap the floating STOP button anytime."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showAccessibilityDialog = false
            onOpenAccessibilitySettings()
          }
        ) {
          Text("Open Accessibility Settings")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAccessibilityDialog = false }) { Text("Cancel") }
      },
    )
  }

  // History Bottom Sheet
  if (showHistorySheet) {
    ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text("Operation History (${uiState.operationLogs.size})", style = MaterialTheme.typography.titleLarge)
        if (uiState.operationLogs.isEmpty()) {
          Text(
            text = "No history recorded yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(340.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(uiState.operationLogs, key = { it.id }) { log ->
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = log.phoneNumber,
                      style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    )
                    Text(
                      text = "${log.groupTitle} · ${formatTimestamp(log.timestamp)}",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!log.reason.isNullOrBlank()) {
                      Text(
                        text = log.reason,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  OperationStatusBadge(status = log.status)
                }
              }
            }
          }
        }
        Spacer(Modifier.height(16.dp))
      }
    }
  }

  // Settings & Privacy Bottom Sheet
  if (showSettingsSheet) {
    ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text("Settings & Permissions", style = MaterialTheme.typography.titleLarge)
        Text(
          text = "Preferred Official WhatsApp App",
          style = MaterialTheme.typography.titleMedium,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val isBiz =
            uiState.settings.preferredWhatsAppPackage == WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS
          OutlinedButton(
            onClick = { onPreferredPackageChange(WhatsAppDetector.PACKAGE_WHATSAPP) },
            modifier = Modifier.weight(1f),
          ) {
            Text(if (!isBiz) "WhatsApp ✓" else "WhatsApp")
          }
          OutlinedButton(
            onClick = { onPreferredPackageChange(WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS) },
            modifier = Modifier.weight(1f),
          ) {
            Text(if (isBiz) "WA Business ✓" else "WA Business")
          }
        }
        OutlinedButton(
          onClick = onOpenAccessibilitySettings,
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text("Accessibility Service Settings")
        }
        OutlinedButton(
          onClick = onOpenOverlaySettings,
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text("Floating Button Overlay Permission")
        }
        Button(
          onClick = {
            showSettingsSheet = false
            showWipeConfirm = true
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wipe_all_data_btn"),
        ) {
          Text("Delete All Local Data")
        }
        DeveloperCreditBadge()
        Spacer(Modifier.height(16.dp))
      }
    }
  }

  if (showWipeConfirm) {
    AlertDialog(
      onDismissRequest = { showWipeConfirm = false },
      title = { Text("Delete All Local Data?") },
      text = { Text("Removes all saved numbers, group name, and history from this device.") },
      confirmButton = {
        Button(
          onClick = {
            onWipeAllLocalData()
            showWipeConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun ArrangedNumberRow(
  entry: PhoneEntryEntity,
  onDelete: () -> Unit,
) {
  val extended = LocalExtendedColors.current
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("arranged_number_${entry.id}"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        1.dp,
        if (entry.isValid) extended.borderSubtle
        else MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
      ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        Text(
          text = "#${entry.orderIndex}",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (entry.isValid) entry.normalizedNumber else entry.rawInput,
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.SemiBold,
            ),
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (!entry.isValid && !entry.validationError.isNullOrBlank()) {
          Text(
            text = entry.validationError,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
          )
        } else if (!entry.lastFailureReason.isNullOrBlank() && entry.status != OperationStatus.PENDING) {
          Text(
            text = entry.lastFailureReason,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(Modifier.width(6.dp))
      OperationStatusBadge(status = entry.status)
      IconButton(
        onClick = onDelete,
        modifier = Modifier.size(36.dp).testTag("delete_arranged_${entry.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Remove number",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
