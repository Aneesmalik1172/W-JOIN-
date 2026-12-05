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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OperationStatus
import com.example.ui.MainUiState
import com.example.ui.components.OperationStatusBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors

@Composable
fun OperationHistoryScreen(
  uiState: MainUiState,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  var selectedStatus by remember { mutableStateOf<OperationStatus?>(null) }

  val filteredLogs =
    remember(uiState.operationLogs, selectedStatus) {
      if (selectedStatus == null) uiState.operationLogs
      else uiState.operationLogs.filter { it.status == selectedStatus }
    }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("operation_history_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SectionHeader(
          title = "Operation History",
          subtitle = "${uiState.operationLogs.size} total verified log entries stored locally",
        )
      }

      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            FilterChip(
              selected = selectedStatus == null,
              onClick = { selectedStatus = null },
              label = { Text("All (${uiState.operationLogs.size})") },
            )
          }
          items(OperationStatus.entries) { status ->
            val count = uiState.operationLogs.count { it.status == status }
            FilterChip(
              selected = selectedStatus == status,
              onClick = {
                selectedStatus = if (selectedStatus == status) null else status
              },
              label = { Text("${status.displayName} ($count)") },
            )
          }
        }
      }

      if (filteredLogs.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "No operation logs found",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text =
                  "Confirmed additions, contact-not-found outcomes, invitation requirements, skipped entries, and failures will appear here with timestamps.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(filteredLogs, key = { it.id }) { log ->
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("history_log_card_${log.id}"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = log.phoneNumber,
                  style =
                    MaterialTheme.typography.titleMedium.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.SemiBold,
                    ),
                )
                Text(
                  text = "Group: ${log.groupTitle}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = formatTimestamp(log.timestamp),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!log.reason.isNullOrBlank()) {
                  Text(
                    text = log.reason,
                    style = MaterialTheme.typography.labelMedium,
                    color =
                      if (log.status.isSuccessful) extended.success
                      else MaterialTheme.colorScheme.error,
                  )
                }
              }
              Spacer(Modifier.width(8.dp))
              OperationStatusBadge(status = log.status)
            }
          }
        }
      }
    }
  }
}
