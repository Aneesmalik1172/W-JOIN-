package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OperationStatus
import com.example.data.local.SessionState
import com.example.ui.MainUiState
import com.example.ui.components.ConnectivityPill
import com.example.ui.components.OfflineWarningBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors

@Composable
fun OperationProgressScreen(
  uiState: MainUiState,
  onStartOperation: () -> Unit,
  onConfirmGroupOpened: () -> Unit,
  onPauseOperation: () -> Unit,
  onResumeOperation: () -> Unit,
  onStopOperation: () -> Unit,
  onCopyAndLaunchWhatsApp: (String) -> Unit,
  onSaveContact: (phoneNumber: String, label: String) -> Unit,
  onRecordOutcome: (entryId: Long, status: OperationStatus, reason: String?) -> Unit,
  onOpenWhatsApp: (String?) -> Unit,
  onNavigateToTargetGroup: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  val session = uiState.session
  val state = uiState.sessionState
  val currentEntry = uiState.currentSessionEntry
  var showFailureReasonDialog by remember { mutableStateOf(false) }

  val totalInBatch = session?.totalInBatch ?: 0
  val processed = session?.processedCount ?: 0
  val progress =
    if (totalInBatch > 0) (processed.toFloat() / totalInBatch.toFloat()).coerceIn(0f, 1f) else 0f

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("operation_progress_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionHeader(
            title = "Guided Group Session",
            subtitle = "Transparent step-by-step official WhatsApp workflow",
            modifier = Modifier.weight(1f),
          )
          ConnectivityPill(networkStatus = uiState.networkStatus)
        }
      }

      item { OfflineWarningBanner(visible = !uiState.networkStatus.isOnline) }

      // Error / Interruption Recovery Banner
      if (!session?.lastError.isNullOrBlank()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("session_error_banner"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.errorContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Session alert",
                tint = MaterialTheme.colorScheme.error,
              )
              Text(
                text = session?.lastError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }
      }

      // Session Progress & Controls Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, extended.borderSubtle),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = state.displayName,
                  style = MaterialTheme.typography.titleLarge,
                  color =
                    if (uiState.isOperationActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    "Target: ${uiState.activeTargetGroup?.groupTitle ?: "Not confirmed"}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = "$processed / $totalInBatch",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
              )
            }

            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )

            // Pre-flight checks when IDLE / STOPPED / COMPLETED
            if (
              state == SessionState.IDLE ||
                state == SessionState.STOPPED ||
                state == SessionState.COMPLETED
            ) {
              PreFlightChecklist(
                whatsAppInstalled = uiState.whatsAppStatus.isInstalled,
                isOnline = uiState.networkStatus.isOnline,
                groupConfirmed = uiState.activeTargetGroup?.isAdminConfirmed == true,
                pendingCount = uiState.metrics.pendingNumbers,
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = onStartOperation,
                  enabled =
                    uiState.whatsAppStatus.isInstalled &&
                      uiState.networkStatus.isOnline &&
                      uiState.activeTargetGroup?.isAdminConfirmed == true &&
                      uiState.metrics.pendingNumbers > 0,
                  modifier = Modifier.weight(1f).height(50.dp).testTag("session_start_btn"),
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text("Start Guided Session")
                }
                if (uiState.activeTargetGroup == null) {
                  OutlinedButton(
                    onClick = onNavigateToTargetGroup,
                    modifier = Modifier.height(50.dp),
                  ) {
                    Text("Set Group")
                  }
                }
              }
            } else {
              // Active / Paused / Interrupted Session Controls
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (state == SessionState.PAUSED || state == SessionState.INTERRUPTED) {
                  Button(
                    onClick = onResumeOperation,
                    enabled = uiState.networkStatus.isOnline,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("session_resume_btn"),
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Resume")
                  }
                } else {
                  OutlinedButton(
                    onClick = onPauseOperation,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("session_pause_btn"),
                  ) {
                    Icon(Icons.Rounded.Pause, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Pause")
                  }
                }

                OutlinedButton(
                  onClick = onStopOperation,
                  colors =
                    ButtonDefaults.outlinedButtonColors(
                      contentColor = MaterialTheme.colorScheme.error
                    ),
                  modifier = Modifier.height(48.dp).testTag("session_stop_btn"),
                ) {
                  Icon(Icons.Rounded.Stop, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text("Stop")
                }
              }
            }
          }
        }
      }

      // Step 1: Group Confirmation Card
      if (state == SessionState.AWAITING_GROUP_CONFIRM) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("awaiting_group_confirm_card"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.VerifiedUser,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "Verify Official WhatsApp Group Screen",
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              Text(
                text =
                  "1. Open official WhatsApp and select \"${session?.targetGroupTitle}\".\n2. Open Group Info and tap \"Add members\".\n3. Return here and confirm before processing numbers. Stop immediately if you are on the wrong group or Add Members is unavailable.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = { onOpenWhatsApp(uiState.activeTargetGroup?.packageName) },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("open_whatsapp_step1_btn"),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Open WhatsApp")
                }
                Button(
                  onClick = onConfirmGroupOpened,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("confirm_group_opened_btn"),
                ) {
                  Text("Group Verified")
                }
              }
            }
          }
        }
      }

      // Step 2: Single-Entry Guided Member Addition Card
      if (state == SessionState.AWAITING_MEMBER_CONFIRM && currentEntry != null) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("active_member_card"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Text(
                text = "Current Entry (1 at a time)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )

              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = currentEntry.normalizedNumber,
                    style =
                      MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                      ),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  if (currentEntry.displayLabel.isNotBlank()) {
                    Text(
                      text = currentEntry.displayLabel,
                      style = MaterialTheme.typography.bodyLarge,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }

              // Helper Handoff Actions
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = { onCopyAndLaunchWhatsApp(currentEntry.normalizedNumber) },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("copy_open_whatsapp_btn"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Copy & Open WA")
                }
                OutlinedButton(
                  onClick = {
                    onSaveContact(currentEntry.normalizedNumber, currentEntry.displayLabel)
                  },
                  modifier = Modifier.height(48.dp).testTag("save_contact_intent_btn"),
                ) {
                  Icon(Icons.Rounded.PersonAdd, contentDescription = "Save to Contacts", modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Save Contact")
                }
              }

              Text(
                text = "Record Official WhatsApp Confirmation Result",
                style = MaterialTheme.typography.titleMedium,
              )

              // Verified Result Buttons
              Button(
                onClick = {
                  onRecordOutcome(
                    currentEntry.id,
                    OperationStatus.SUCCESSFULLY_ADDED,
                    "Confirmed added by admin in official WhatsApp",
                  )
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = extended.success,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirm_added_btn"),
              ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirm Successfully Added")
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    onRecordOutcome(
                      currentEntry.id,
                      OperationStatus.CONTACT_NOT_FOUND,
                      "Contact not found in WhatsApp directory",
                    )
                  },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("mark_not_found_btn"),
                ) {
                  Icon(Icons.Rounded.PersonOff, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Not Found", maxLines = 1)
                }

                OutlinedButton(
                  onClick = {
                    onRecordOutcome(
                      currentEntry.id,
                      OperationStatus.INVITATION_REQUIRED,
                      "Privacy settings require an invite link instead of direct add",
                    )
                  },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("mark_invite_req_btn"),
                ) {
                  Icon(Icons.Rounded.MailOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Invite Req.", maxLines = 1)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { showFailureReasonDialog = true },
                  colors =
                    ButtonDefaults.outlinedButtonColors(
                      contentColor = MaterialTheme.colorScheme.error
                    ),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("mark_failed_btn"),
                ) {
                  Icon(Icons.Rounded.ErrorOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Report Failure", maxLines = 1)
                }

                OutlinedButton(
                  onClick = {
                    onRecordOutcome(
                      currentEntry.id,
                      OperationStatus.SKIPPED,
                      "Skipped by administrator",
                    )
                  },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("mark_skipped_btn"),
                ) {
                  Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Skip", maxLines = 1)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showFailureReasonDialog && currentEntry != null) {
    val presetReasons =
      listOf(
        "Number not registered on WhatsApp",
        "User is not a group administrator",
        "Add Members option unavailable",
        "Group membership limit reached",
        "Wrong group or unexpected screen",
      )
    var selectedReason by remember { mutableStateOf(presetReasons.first()) }
    var customReason by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showFailureReasonDialog = false },
      title = { Text("Select Failure Reason") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          presetReasons.forEach { reason ->
            FilterChip(
              selected = selectedReason == reason && customReason.isBlank(),
              onClick = {
                selectedReason = reason
                customReason = ""
              },
              label = { Text(reason) },
            )
          }
          OutlinedTextField(
            value = customReason,
            onValueChange = { customReason = it },
            label = { Text("Or enter custom reason") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val finalReason = customReason.ifBlank { selectedReason }
            onRecordOutcome(currentEntry.id, OperationStatus.FAILED, finalReason)
            showFailureReasonDialog = false
          }
        ) {
          Text("Log Failure")
        }
      },
      dismissButton = {
        TextButton(onClick = { showFailureReasonDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun PreFlightChecklist(
  whatsAppInstalled: Boolean,
  isOnline: Boolean,
  groupConfirmed: Boolean,
  pendingCount: Int,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    CheckRow("Official WhatsApp installed", whatsAppInstalled)
    CheckRow("Internet connection active", isOnline)
    CheckRow("Target group & admin rights confirmed", groupConfirmed)
    CheckRow("Pending valid numbers ($pendingCount ready)", pendingCount > 0)
  }
}

@Composable
private fun CheckRow(label: String, passed: Boolean) {
  val extended = LocalExtendedColors.current
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
      contentDescription = null,
      tint = if (passed) extended.success else MaterialTheme.colorScheme.error,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color =
        if (passed) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
