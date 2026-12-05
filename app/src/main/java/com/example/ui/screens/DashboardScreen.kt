package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.local.SessionState
import com.example.ui.MainUiState
import com.example.ui.components.ConnectivityPill
import com.example.ui.components.DeveloperCreditBadge
import com.example.ui.components.MetricCard
import com.example.ui.components.OfflineWarningBanner
import com.example.ui.components.OperationStatusBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors

@Composable
fun DashboardScreen(
  uiState: MainUiState,
  onNavigateToNumbers: () -> Unit,
  onNavigateToImport: () -> Unit,
  onNavigateToTargetGroup: () -> Unit,
  onNavigateToPermissions: () -> Unit,
  onNavigateToOperation: () -> Unit,
  onNavigateToHistory: () -> Unit,
  onNavigateToSettings: () -> Unit,
  onStartOperation: () -> Unit,
  onStopOperation: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  val metrics = uiState.metrics
  val recentLogs = uiState.operationLogs.take(5)

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("dashboard_screen"),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Brand Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Image(
              painter = painterResource(id = R.drawable.img_app_icon_fg),
              contentDescription = "GroupFlow Admin logo",
              modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
              contentScale = ContentScale.Crop,
            )
            Column {
              Text(
                text = "GroupFlow Admin",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "Offline-First Group Console",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onNavigateToPermissions,
              modifier = Modifier.testTag("dashboard_permissions_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = "WhatsApp Connection and Permissions",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = onNavigateToSettings,
              modifier = Modifier.testTag("dashboard_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "Settings and Privacy",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Connectivity & Operational Status Row
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ConnectivityPill(networkStatus = uiState.networkStatus)
          Surface(
            shape = RoundedCornerShape(50),
            color =
              if (uiState.whatsAppStatus.isInstalled) MaterialTheme.colorScheme.secondaryContainer
              else MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text =
                uiState.whatsAppStatus.selectedPackage?.label ?: "WhatsApp Not Found",
              style = MaterialTheme.typography.labelMedium,
              color =
                if (uiState.whatsAppStatus.isInstalled)
                  MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }

      // Offline Banner
      item { OfflineWarningBanner(visible = !uiState.networkStatus.isOnline) }

      // Automation / Guided Session Control Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("automation_control_card"),
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surface,
          border =
            BorderStroke(
              1.dp,
              if (uiState.isOperationActive) MaterialTheme.colorScheme.primary
              else extended.borderSubtle,
            ),
          tonalElevation = 4.dp,
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = "Operation Status",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = uiState.sessionState.displayName,
                  style = MaterialTheme.typography.headlineMedium,
                  color =
                    if (uiState.isOperationActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                )
              }
              if (uiState.sessionState == SessionState.INTERRUPTED) {
                Icon(
                  imageVector = Icons.Rounded.WarningAmber,
                  contentDescription = "Session interrupted",
                  tint = extended.warning,
                  modifier = Modifier.size(28.dp),
                )
              }
            }

            // Selected Target Group Banner
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(MaterialTheme.shapes.medium)
                  .clickable(onClick = onNavigateToTargetGroup)
                  .testTag("dashboard_target_group_card"),
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Groups,
                  contentDescription = "Target Group",
                  tint =
                    if (uiState.activeTargetGroup != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Selected WhatsApp Group",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text =
                      uiState.activeTargetGroup?.groupTitle
                        ?: "No target group confirmed — Tap to select",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (uiState.activeTargetGroup?.isAdminConfirmed == true) {
                  Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = "Admin Confirmed",
                    tint = extended.success,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  if (uiState.isOperationActive || uiState.sessionState == SessionState.INTERRUPTED) {
                    onNavigateToOperation()
                  } else {
                    onStartOperation()
                  }
                },
                enabled =
                  uiState.networkStatus.isOnline &&
                    uiState.whatsAppStatus.isInstalled &&
                    (uiState.isOperationActive ||
                      uiState.sessionState == SessionState.INTERRUPTED ||
                      (uiState.activeTargetGroup != null && metrics.pendingNumbers > 0)),
                modifier = Modifier.weight(1f).height(50.dp).testTag("dashboard_start_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text =
                    when {
                      uiState.isOperationActive -> "Open Active Session"
                      uiState.sessionState == SessionState.INTERRUPTED -> "Recover Session"
                      !uiState.networkStatus.isOnline -> "Offline (Disabled)"
                      else -> "Start Guided Add"
                    },
                  maxLines = 1,
                )
              }

              OutlinedButton(
                onClick = onStopOperation,
                enabled =
                  uiState.isOperationActive ||
                    uiState.sessionState == SessionState.INTERRUPTED,
                colors =
                  ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                  ),
                modifier = Modifier.height(50.dp).testTag("dashboard_stop_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Stop,
                  contentDescription = "Stop operation",
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Stop")
              }
            }
          }
        }
      }

      // 2x2 Metrics Grid
      item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            MetricCard(
              title = "Total Numbers",
              value = metrics.totalNumbers.toString(),
              subtitle = "${metrics.validNumbers} valid · ${metrics.invalidNumbers} invalid",
              icon = Icons.Rounded.Numbers,
              accentColor = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.weight(1f).testTag("metric_total_numbers"),
              onClick = onNavigateToNumbers,
            )
            MetricCard(
              title = "Successfully Added",
              value = metrics.successfullyAdded.toString(),
              subtitle = "Verified confirmations",
              icon = Icons.Rounded.CheckCircle,
              accentColor = extended.success,
              modifier = Modifier.weight(1f).testTag("metric_added_numbers"),
              onClick = onNavigateToHistory,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            MetricCard(
              title = "Pending Numbers",
              value = metrics.pendingNumbers.toString(),
              subtitle = "Ready for group add",
              icon = Icons.Rounded.HourglassTop,
              accentColor = extended.warning,
              modifier = Modifier.weight(1f).testTag("metric_pending_numbers"),
              onClick = onNavigateToNumbers,
            )
            MetricCard(
              title = "Failed Operations",
              value = metrics.failedOperations.toString(),
              subtitle = "${metrics.skippedNumbers} skipped",
              icon = Icons.Rounded.ErrorOutline,
              accentColor = MaterialTheme.colorScheme.error,
              modifier = Modifier.weight(1f).testTag("metric_failed_numbers"),
              onClick = onNavigateToHistory,
            )
          }
        }
      }

      // Quick Actions
      item {
        SectionHeader(
          title = "Quick Actions",
          subtitle = "Prepare lists offline anytime",
        )
      }
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onNavigateToNumbers,
            modifier = Modifier.weight(1f).height(48.dp).testTag("quick_add_number_btn"),
          ) {
            Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Manage List", maxLines = 1)
          }
          OutlinedButton(
            onClick = onNavigateToImport,
            modifier = Modifier.weight(1f).height(48.dp).testTag("quick_import_btn"),
          ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Import CSV/TXT", maxLines = 1)
          }
        }
      }

      // Recent Operation History Preview
      item {
        SectionHeader(
          title = "Recent Operation History",
          subtitle =
            if (uiState.operationLogs.isEmpty()) "No operations recorded yet"
            else "Latest ${recentLogs.size} verified log events",
          trailing = {
            TextButton(
              onClick = onNavigateToHistory,
              modifier = Modifier.testTag("dashboard_view_all_history_btn"),
            ) {
              Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("View All")
            }
          },
        )
      }

      if (recentLogs.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Text(
              text =
                "Operation history is empty. Confirmed additions, skipped numbers, and failures will appear here with timestamps.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      } else {
        items(recentLogs, key = { it.id }) { log ->
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                  text = log.phoneNumber,
                  style =
                    MaterialTheme.typography.titleMedium.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.SemiBold,
                    ),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${log.groupTitle} · ${formatTimestamp(log.timestamp)}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (!log.reason.isNullOrBlank()) {
                  Text(
                    text = log.reason,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Spacer(Modifier.width(8.dp))
              OperationStatusBadge(status = log.status)
            }
          }
        }
      }

      item { DeveloperCreditBadge() }
    }
  }
}
