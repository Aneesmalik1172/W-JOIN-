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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Token
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.system.WhatsAppDetector
import com.example.ui.MainUiState
import com.example.ui.components.AdminPanelDialog
import com.example.ui.components.AdminPasswordDialog
import com.example.ui.components.CountryCodeSelector
import com.example.ui.components.DeveloperCreditBadge
import com.example.ui.components.OperationStatusBadge
import com.example.ui.components.ProCrownBadge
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
  onStartFromBeginning: (groupNameInput: String, batchLimit: Int?) -> Unit,
  onResumeFromPaused: (groupNameInput: String, batchLimit: Int?) -> Unit,
  onStop: () -> Unit,
  onStepDelayChange: (Long) -> Unit,
  onRedeemKey: (String) -> Unit,
  onOpenWhatsAppSupport: () -> Unit,
  onSaveSupportWhatsApp: (String) -> Unit,
  onToggleFloatingBubble: (Boolean) -> Unit,
  onDeleteNumber: (Long) -> Unit,
  onResetAllPending: () -> Unit,
  onClearAllNumbers: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenOverlaySettings: () -> Unit,
  onOpenAppInfoSettings: () -> Unit,
  onPreferredPackageChange: (String) -> Unit,
  onWipeAllLocalData: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  val clipboard = LocalClipboardManager.current

  var pasteBoxText by remember { mutableStateOf("") }
  var selectedCountryCode by remember(uiState.settings.defaultCountryCode) {
    mutableStateOf(uiState.settings.defaultCountryCode)
  }
  var groupNameText by remember(uiState.targetGroup?.groupTitle) {
    mutableStateOf(uiState.targetGroup?.groupTitle.orEmpty())
  }
  var batchLimitText by remember { mutableStateOf("") }
  val parsedBatchLimit = batchLimitText.toIntOrNull()?.takeIf { it > 0 }

  var showAccessibilityDialog by remember { mutableStateOf(false) }
  var showOutOfCreditsDialog by remember { mutableStateOf(false) }
  var showHistorySheet by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showWipeConfirm by remember { mutableStateOf(false) }
  var showCustomSpeedDialog by remember { mutableStateOf(false) }
  var lockTapCount by remember { mutableIntStateOf(0) }
  var showAdminPasswordDialog by remember { mutableStateOf(false) }
  var showAdminPanelDialog by remember { mutableStateOf(false) }
  var keyInputText by remember { mutableStateOf("") }
  var popupKeyInputText by remember { mutableStateOf("") }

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
      // Top Brand, PRO Badge, Credits Pill & Quick Icons
      item {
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
            Image(
              painter = painterResource(id = R.drawable.img_wjoin_icon_fg),
              contentDescription = "W JOIN logo",
              modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)),
              contentScale = ContentScale.Crop,
            )
            Column {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "W JOIN",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onBackground,
                )
                if (uiState.settings.isProMember) {
                  ProCrownBadge()
                }
              }
              Text(
                text = "100% Offline · ${uiState.settings.creditsBalance} credits",
                style = MaterialTheme.typography.bodyMedium,
                color =
                  if (uiState.settings.creditsBalance > 0) extended.success
                  else MaterialTheme.colorScheme.error,
              )
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
              onClick = { showSettingsSheet = true },
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border =
                BorderStroke(
                  1.dp,
                  if (uiState.settings.creditsBalance > 0) extended.success else MaterialTheme.colorScheme.error,
                ),
              modifier = Modifier.testTag("top_credits_chip"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Token,
                  contentDescription = "Credits",
                  tint =
                    if (uiState.settings.creditsBalance > 0) extended.success
                    else MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "${uiState.settings.creditsBalance}",
                  style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                )
              }
            }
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
            val accLabel =
              when (uiState.accessibilityState) {
                WhatsAppDetector.AccessibilityState.ACTIVE -> "Auto-Click: ON"
                WhatsAppDetector.AccessibilityState.NEEDS_RECONNECT -> "Reconnect Auto-Click"
                WhatsAppDetector.AccessibilityState.DISABLED -> "Enable Auto-Click"
              }
            StatusChip(
              label = accLabel,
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

      // CARD 1: Paste Multiple Numbers or Import TXT/CSV/PDF (Unlimited local arrange)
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
                text = "1. Paste or Import (TXT / PDF)",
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
                  onClick = {
                    filePicker.launch(
                      arrayOf("text/plain", "text/csv", "application/pdf", "*/*")
                    )
                  },
                  modifier = Modifier.testTag("import_file_icon_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.FileOpen,
                    contentDescription = "Import TXT, CSV, or PDF",
                    tint = MaterialTheme.colorScheme.secondary,
                  )
                }
              }
            }

            OutlinedTextField(
              value = pasteBoxText,
              onValueChange = { pasteBoxText = it },
              placeholder = {
                Text("Paste any number of contacts together, or tap file icon for TXT / PDF...")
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
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = "2. WhatsApp Group Name",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = groupNameText,
                onValueChange = { groupNameText = it },
                placeholder = { Text("Exact WhatsApp group name") },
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

      // CARD 3: Start / Resume / Restart + Credit Cap Status + Live Speed
      item {
        val auto = uiState.automation
        val nextPending = uiState.nextPendingEntry
        val credits = uiState.settings.creditsBalance
        val userBatchCap = parsedBatchLimit ?: uiState.pendingCount
        val runLimit = minOf(uiState.pendingCount, credits, userBatchCap)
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
                    else "List: ${uiState.pendingCount} pending · Will add: $runLimit ($credits cr)",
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

            SpeedSelectorRow(
              currentDelayMs = uiState.settings.stepDelayMs,
              onSelectDelayMs = onStepDelayChange,
              onOpenCustomDialog = { showCustomSpeedDialog = true },
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (auto.isRunning) {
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
              } else if (uiState.isPausedMidQueue && (uiState.pendingCount > 0 || uiState.selectedCount > 0)) {
                val resumeIdx = nextPending?.orderIndex ?: auto.currentOrderIndex.coerceAtLeast(1)
                Button(
                  onClick = {
                    if (credits <= 0 && uiState.selectedCount == 0) {
                      showOutOfCreditsDialog = true
                    } else if (!uiState.isAccessibilityEnabled) {
                      showAccessibilityDialog = true
                    } else {
                      onResumeFromPaused(groupNameText, parsedBatchLimit)
                    }
                  },
                  enabled = uiState.whatsAppStatus.isInstalled && groupNameText.isNotBlank(),
                  modifier = Modifier.weight(1f).height(52.dp).testTag("resume_automation_btn"),
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Resume #$resumeIdx", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = {
                    if (credits <= 0) {
                      showOutOfCreditsDialog = true
                    } else if (!uiState.isAccessibilityEnabled) {
                      showAccessibilityDialog = true
                    } else {
                      onStartFromBeginning(groupNameText, parsedBatchLimit)
                    }
                  },
                  enabled =
                    uiState.whatsAppStatus.isInstalled &&
                      uiState.validCount > 0 &&
                      groupNameText.isNotBlank(),
                  modifier = Modifier.weight(1f).height(52.dp).testTag("restart_from_beginning_btn"),
                ) {
                  Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Restart #1", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              } else {
                Button(
                  onClick = {
                    if (credits <= 0) {
                      showOutOfCreditsDialog = true
                    } else if (!uiState.isAccessibilityEnabled) {
                      showAccessibilityDialog = true
                    } else {
                      onStartFromBeginning(groupNameText, parsedBatchLimit)
                    }
                  },
                  enabled =
                    uiState.whatsAppStatus.isInstalled &&
                      uiState.validCount > 0 &&
                      groupNameText.isNotBlank(),
                  modifier = Modifier.weight(1f).height(52.dp).testTag("start_automation_btn"),
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Start from #1", style = MaterialTheme.typography.titleMedium)
                }
              }
            }
          }
        }
      }

      // Arranged Numbers Header + Optional Editable Batch Limit
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "Batch Limit (Optional)",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    if (parsedBatchLimit != null) {
                      "Will add up to $parsedBatchLimit of ${uiState.pendingCount} pending, rest stay Pending"
                    } else {
                      "Blank = All ${uiState.pendingCount} pending (capped by ${uiState.settings.creditsBalance} credits)"
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              OutlinedTextField(
                value = batchLimitText,
                onValueChange = { batchLimitText = it.filter { ch -> ch.isDigit() } },
                placeholder = { Text("All") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(104.dp).testTag("batch_limit_input"),
              )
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
                text = "Paste numbers or import a TXT / CSV / PDF file in box 1.",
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

  // Custom Speed Dialog
  if (showCustomSpeedDialog) {
    var speedText by remember(uiState.settings.stepDelayMs) {
      mutableStateOf(uiState.settings.stepDelayMs.toString())
    }
    AlertDialog(
      onDismissRequest = { showCustomSpeedDialog = false },
      title = { Text("Custom Automation Speed") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Enter delay between clicks in milliseconds (minimum 150ms, max 5000ms). Lower = faster.",
            style = MaterialTheme.typography.bodyMedium,
          )
          OutlinedTextField(
            value = speedText,
            onValueChange = { speedText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Step Delay (ms)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("custom_speed_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val parsed = speedText.toLongOrNull() ?: uiState.settings.stepDelayMs
            onStepDelayChange(
              parsed.coerceIn(
                UserPreferencesRepository.MIN_STEP_DELAY_MS,
                UserPreferencesRepository.MAX_STEP_DELAY_MS,
              )
            )
            showCustomSpeedDialog = false
          }
        ) {
          Text("Apply")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCustomSpeedDialog = false }) { Text("Cancel") }
      },
    )
  }

  // Accessibility Permission Disclosure Dialog
  if (showAccessibilityDialog) {
    val needsReconnect =
      uiState.accessibilityState == WhatsAppDetector.AccessibilityState.NEEDS_RECONNECT
    AlertDialog(
      onDismissRequest = { showAccessibilityDialog = false },
      title = {
        Text(
          if (needsReconnect) "Reconnect W JOIN Auto Adder"
          else "Enable Accessibility Service"
        )
      },
      text = {
        Text(
          if (needsReconnect) {
            "Android paused W JOIN Auto Adder (\"Not working. Tap for info.\").\n\nOpen Accessibility Settings → tap W JOIN Auto Adder → switch it OFF and back ON once."
          } else {
            "To open WhatsApp, search your target group, tap 3-dots → Add Members, enter each arranged number, select contacts, and tap Add hands-free, W JOIN needs Accessibility Service permission.\n\nIf Android shows \"App was denied access\", tap Open App Info → top-right ⋮ → Allow restricted settings."
          }
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showAccessibilityDialog = false
            onOpenAccessibilitySettings()
          }
        ) {
          Text("Accessibility Settings")
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = {
              showAccessibilityDialog = false
              onOpenAppInfoSettings()
            }
          ) {
            Text("Open App Info")
          }
          TextButton(onClick = { showAccessibilityDialog = false }) { Text("Cancel") }
        }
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

  // Settings, Credits, UID, Key Redeem, WhatsApp Support Icon & Secret 3-Tap Lock
  if (showSettingsSheet) {
    ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text("Settings & Credits", style = MaterialTheme.typography.titleLarge)
            if (uiState.settings.isProMember) {
              ProCrownBadge()
            }
          }
          // Subtle small lock icon: 3 single taps open Admin Password -> Admin Panel
          IconButton(
            onClick = {
              val next = lockTapCount + 1
              if (next >= 3) {
                lockTapCount = 0
                showAdminPasswordDialog = true
              } else {
                lockTapCount = next
              }
            },
            modifier = Modifier.size(36.dp).testTag("admin_secret_lock_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = "Lock",
              tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
              modifier = Modifier.size(16.dp),
            )
          }
        }

        // Credits + Highlighted Key Purchase Banner + Unique UID + Key Redeem Card
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.5.dp, Color(0xFF25D366).copy(alpha = 0.65f)),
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
              Column {
                Text(
                  text = "Credits Balance",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "${uiState.settings.creditsBalance} Credits",
                  style =
                    MaterialTheme.typography.headlineSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.Bold,
                    ),
                  color =
                    if (uiState.settings.creditsBalance > 0) extended.success
                    else MaterialTheme.colorScheme.error,
                )
              }
            }

            // Highlighted Purchase Key via WhatsApp Icon (NO phone number shown as text!)
            Surface(
              onClick = onOpenWhatsAppSupport,
              shape = MaterialTheme.shapes.medium,
              color = Color(0xFF0E3A2A),
              border = BorderStroke(1.5.dp, Color(0xFF25D366)),
              modifier = Modifier.fillMaxWidth().testTag("whatsapp_support_highlight_card"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Surface(
                  shape = CircleShape,
                  color = Color(0xFF25D366),
                  modifier = Modifier.size(44.dp).testTag("whatsapp_support_icon_btn"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.Chat,
                      contentDescription = "Purchase Key on WhatsApp",
                      tint = Color(0xFF052E16),
                      modifier = Modifier.size(22.dp),
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Purchase Credit / PRO Key Here",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF86EFAC),
                  )
                  Text(
                    text = "Tap the WhatsApp icon to message Admin with your UID",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD1FAE5),
                  )
                }
              }
            }

            // Unique UID Row with Copy
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Your Unique UID",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = uiState.settings.userUid.ifBlank { "Generating..." },
                    style =
                      MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                      ),
                    modifier = Modifier.testTag("user_uid_text"),
                  )
                }
                IconButton(
                  onClick = {
                    val uid = uiState.settings.userUid
                    if (uid.isNotBlank()) {
                      clipboard.setText(AnnotatedString(uid))
                    }
                  },
                  modifier = Modifier.testTag("copy_uid_btn"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy UID")
                }
              }
            }

            // Key Redemption Row
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = keyInputText,
                onValueChange = { keyInputText = it.uppercase() },
                placeholder = { Text("Paste Credit / PRO Key") },
                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("redeem_key_input"),
              )
              Button(
                onClick = {
                  onRedeemKey(keyInputText)
                  keyInputText = ""
                },
                enabled = keyInputText.isNotBlank(),
                modifier = Modifier.height(54.dp).testTag("redeem_key_btn"),
              ) {
                Text("Redeem")
              }
            }
          }
        }

        // Hide / Show Floating Logo Bubble Toggle
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = "Floating Logo Bubble",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Show W JOIN circular bubble over WhatsApp during automation",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.settings.showFloatingBubble,
              onCheckedChange = onToggleFloatingBubble,
              modifier = Modifier.testTag("toggle_floating_bubble_switch"),
            )
          }
        }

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
          onClick = onOpenAppInfoSettings,
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text("App Info (Allow Restricted Settings)")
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

  // Zero-Credits Popup Dialog with WhatsApp Purchase Icon & Quick Key Redeem
  if (showOutOfCreditsDialog) {
    AlertDialog(
      onDismissRequest = { showOutOfCreditsDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.Token,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
      },
      title = { Text("Credits Finished — Purchase Key") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Your credits are 0. Tap the WhatsApp button below to buy a Credit / PRO Key from Admin, then redeem it here.",
            style = MaterialTheme.typography.bodyMedium,
          )
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Your UID", style = MaterialTheme.typography.labelSmall)
                Text(
                  text = uiState.settings.userUid.ifBlank { "Generating..." },
                  style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                )
              }
              IconButton(
                onClick = {
                  val uid = uiState.settings.userUid
                  if (uid.isNotBlank()) clipboard.setText(AnnotatedString(uid))
                },
                modifier = Modifier.testTag("out_of_credits_copy_uid_btn"),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy UID")
              }
            }
          }

          Button(
            onClick = { onOpenWhatsAppSupport() },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = Color(0xFF25D366),
                contentColor = Color(0xFF052E16),
              ),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("out_of_credits_whatsapp_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "WhatsApp Support")
            Spacer(Modifier.width(8.dp))
            Text("Purchase Key on WhatsApp", fontWeight = FontWeight.Bold)
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = popupKeyInputText,
              onValueChange = { popupKeyInputText = it.uppercase() },
              placeholder = { Text("Paste Key") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("out_of_credits_key_input"),
            )
            Button(
              onClick = {
                onRedeemKey(popupKeyInputText)
                popupKeyInputText = ""
                showOutOfCreditsDialog = false
              },
              enabled = popupKeyInputText.isNotBlank(),
              modifier = Modifier.height(52.dp).testTag("out_of_credits_redeem_btn"),
            ) {
              Text("Redeem")
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showOutOfCreditsDialog = false }) { Text("Close") }
      },
    )
  }

  if (showAdminPasswordDialog) {
    AdminPasswordDialog(
      onDismiss = { showAdminPasswordDialog = false },
      onUnlocked = {
        showAdminPasswordDialog = false
        showAdminPanelDialog = true
      },
    )
  }

  if (showAdminPanelDialog) {
    AdminPanelDialog(
      defaultSupportNumber = uiState.settings.supportWhatsAppNumber,
      onSaveSupportNumber = onSaveSupportWhatsApp,
      onDismiss = { showAdminPanelDialog = false },
    )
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
private fun SpeedSelectorRow(
  currentDelayMs: Long,
  onSelectDelayMs: (Long) -> Unit,
  onOpenCustomDialog: () -> Unit,
) {
  val presets =
    listOf(
      "0.15s" to 150L,
      "0.35s" to 350L,
      "0.65s" to 650L,
      "1.2s" to 1200L,
    )
  val isCustom = presets.none { it.second == currentDelayMs }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Bolt,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = "Speed (${currentDelayMs}ms/step)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items(presets) { (label, ms) ->
        FilterChip(
          selected = currentDelayMs == ms,
          onClick = { onSelectDelayMs(ms) },
          label = { Text(label) },
        )
      }
      item {
        FilterChip(
          selected = isCustom,
          onClick = onOpenCustomDialog,
          label = {
            Text(if (isCustom) "${currentDelayMs}ms ✎" else "Custom ✎")
          },
        )
      }
    }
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
