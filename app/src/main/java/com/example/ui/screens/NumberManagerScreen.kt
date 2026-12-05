package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.ui.MainUiState
import com.example.ui.components.CountryCodeSelector
import com.example.ui.components.OperationStatusBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors

@Composable
fun NumberManagerScreen(
  uiState: MainUiState,
  onSearchQueryChange: (String) -> Unit,
  onFilterStatusChange: (OperationStatus?) -> Unit,
  onAddNumber: (raw: String, label: String, countryCode: String) -> Unit,
  onUpdateNumber: (entry: PhoneEntryEntity, raw: String, label: String, countryCode: String) -> Unit,
  onDeleteNumber: (Long) -> Unit,
  onRemoveDuplicates: () -> Unit,
  onDeleteInvalid: () -> Unit,
  onResetUnfinished: () -> Unit,
  onNavigateToImport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  var selectedCountryCode by remember(uiState.settings.defaultCountryCode) {
    mutableStateOf(uiState.settings.defaultCountryCode)
  }
  var rawNumberInput by remember { mutableStateOf("") }
  var labelInput by remember { mutableStateOf("") }
  var editingEntry by remember { mutableStateOf<PhoneEntryEntity?>(null) }

  val filteredEntries =
    remember(uiState.phoneEntries, uiState.numberFilterStatus, uiState.numberSearchQuery) {
      uiState.phoneEntries.filter { entry ->
        val matchesStatus =
          uiState.numberFilterStatus == null || entry.status == uiState.numberFilterStatus
        val q = uiState.numberSearchQuery.trim().lowercase()
        val matchesQuery =
          q.isEmpty() ||
            entry.normalizedNumber.lowercase().contains(q) ||
            entry.rawInput.lowercase().contains(q) ||
            entry.displayLabel.lowercase().contains(q)
        matchesStatus && matchesQuery
      }
    }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("number_manager_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        SectionHeader(
          title = "Phone Number Manager",
          subtitle =
            "${uiState.metrics.validNumbers} valid · ${uiState.metrics.invalidNumbers} invalid · ${uiState.metrics.duplicateCount} duplicates",
          trailing = {
            OutlinedButton(
              onClick = onNavigateToImport,
              modifier = Modifier.testTag("number_manager_import_button"),
            ) {
              Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Import")
            }
          },
        )
      }

      // Manual Entry Card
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
            Text(
              text = "Add Phone Number",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CountryCodeSelector(
                selectedCode = selectedCountryCode,
                onSelectCode = { selectedCountryCode = it },
              )
              OutlinedTextField(
                value = rawNumberInput,
                onValueChange = { rawNumberInput = it },
                label = { Text("Phone Number") },
                placeholder = { Text("3001234567 or +923001234567") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.weight(1f).testTag("manual_phone_input"),
              )
            }
            OutlinedTextField(
              value = labelInput,
              onValueChange = { labelInput = it },
              label = { Text("Contact Name / Note (Optional)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("manual_label_input"),
            )
            Button(
              onClick = {
                if (rawNumberInput.isNotBlank()) {
                  onAddNumber(rawNumberInput, labelInput, selectedCountryCode)
                  rawNumberInput = ""
                  labelInput = ""
                }
              },
              enabled = rawNumberInput.isNotBlank(),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_manual_number_btn"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(6.dp))
              Text("Validate & Save Locally")
            }
          }
        }
      }

      // Utility Actions Row
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            OutlinedButton(
              onClick = onRemoveDuplicates,
              enabled = uiState.metrics.duplicateCount > 0,
              modifier = Modifier.testTag("remove_duplicates_btn"),
            ) {
              Icon(Icons.Rounded.FilterListOff, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Deduplicate (${uiState.metrics.duplicateCount})")
            }
          }
          item {
            OutlinedButton(
              onClick = onDeleteInvalid,
              enabled = uiState.metrics.invalidNumbers > 0,
              modifier = Modifier.testTag("remove_invalid_btn"),
            ) {
              Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Clean Invalid (${uiState.metrics.invalidNumbers})")
            }
          }
          item {
            OutlinedButton(
              onClick = onResetUnfinished,
              enabled = uiState.metrics.validNumbers > 0,
              modifier = Modifier.testTag("reset_pending_btn"),
            ) {
              Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Reset Failed/Skipped")
            }
          }
        }
      }

      // Search & Filter Chips
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = uiState.numberSearchQuery,
            onValueChange = onSearchQueryChange,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search numbers") },
            placeholder = { Text("Search number or name...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("number_search_input"),
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
              FilterChip(
                selected = uiState.numberFilterStatus == null,
                onClick = { onFilterStatusChange(null) },
                label = { Text("All (${uiState.phoneEntries.size})") },
              )
            }
            items(OperationStatus.entries) { status ->
              FilterChip(
                selected = uiState.numberFilterStatus == status,
                onClick = {
                  onFilterStatusChange(if (uiState.numberFilterStatus == status) null else status)
                },
                label = { Text(status.displayName) },
              )
            }
          }
        }
      }

      if (filteredEntries.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_empty_numbers),
                contentDescription = "No phone numbers saved",
                modifier = Modifier.size(width = 200.dp, height = 140.dp).clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Crop,
              )
              Text(
                text = "No matching numbers",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  "Add numbers manually above or import a TXT / CSV file using Android's zero-permission file picker.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(filteredEntries, key = { it.id }) { entry ->
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("phone_entry_card_${entry.id}"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border =
              BorderStroke(
                1.dp,
                if (entry.isValid) extended.borderSubtle else MaterialTheme.colorScheme.error.copy(alpha = 0.55f),
              ),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = if (entry.isValid) entry.normalizedNumber else entry.rawInput,
                    style =
                      MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  OperationStatusBadge(status = entry.status)
                }
                if (entry.displayLabel.isNotBlank()) {
                  Text(
                    text = entry.displayLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (!entry.isValid && !entry.validationError.isNullOrBlank()) {
                  Text(
                    text = "Invalid: ${entry.validationError}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                } else if (!entry.lastFailureReason.isNullOrBlank()) {
                  Text(
                    text = entry.lastFailureReason,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                  )
                }
              }

              IconButton(
                onClick = { editingEntry = entry },
                modifier = Modifier.testTag("edit_number_btn_${entry.id}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Edit,
                  contentDescription = "Edit number",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(
                onClick = { onDeleteNumber(entry.id) },
                modifier = Modifier.testTag("delete_number_btn_${entry.id}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Delete number",
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }
    }
  }

  // Edit Dialog
  editingEntry?.let { entry ->
    var editRaw by remember(entry) { mutableStateOf(entry.rawInput) }
    var editLabel by remember(entry) { mutableStateOf(entry.displayLabel) }

    AlertDialog(
      onDismissRequest = { editingEntry = null },
      title = { Text("Edit Phone Entry") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = editRaw,
            onValueChange = { editRaw = it },
            label = { Text("Phone Number") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          )
          OutlinedTextField(
            value = editLabel,
            onValueChange = { editLabel = it },
            label = { Text("Label / Name") },
            singleLine = true,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onUpdateNumber(entry, editRaw, editLabel, selectedCountryCode)
            editingEntry = null
          }
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { editingEntry = null }) { Text("Cancel") }
      },
    )
  }
}
