package com.example.ui.screens

import android.provider.OpenableColumns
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.MainUiState
import com.example.ui.components.CountryCodeSelector
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors

@Composable
fun ImportNumbersScreen(
  uiState: MainUiState,
  onParseUri: (uri: android.net.Uri, name: String, countryCode: String) -> Unit,
  onParsePastedText: (text: String, countryCode: String) -> Unit,
  onCommitImport: (deduplicate: Boolean) -> Unit,
  onClearPreview: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val extended = LocalExtendedColors.current
  var countryCode by remember(uiState.settings.defaultCountryCode) {
    mutableStateOf(uiState.settings.defaultCountryCode)
  }
  var pastedText by remember { mutableStateOf("") }
  var deduplicate by remember { mutableStateOf(true) }

  val filePickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
      if (uri != null) {
        val name =
          context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
          } ?: "selected_file"
        onParseUri(uri, name, countryCode)
      }
    }

  val previewRows = uiState.importPreviewRows
  val validPreviewCount = previewRows.count { it.validation.isValid }
  val invalidPreviewCount = previewRows.count { !it.validation.isValid }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("import_numbers_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("import_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
          SectionHeader(
            title = "Import Numbers",
            subtitle = "Zero-permission Storage Access Framework · TXT & CSV",
          )
        }
      }

      // Country code + File Picker Card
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
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Default Country Code",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = "Applied to rows missing an international + prefix",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              CountryCodeSelector(
                selectedCode = countryCode,
                onSelectCode = { countryCode = it },
              )
            }

            Button(
              onClick = {
                filePickerLauncher.launch(
                  arrayOf("text/plain", "text/csv", "text/comma-separated-values", "*/*")
                )
              },
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pick_import_file_btn"),
            ) {
              Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text("Choose TXT or CSV File")
            }
          }
        }
      }

      // Or Paste Batch
      item {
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
            Text(
              text = "Or Paste Number List / CSV Rows",
              style = MaterialTheme.typography.titleMedium,
            )
            OutlinedTextField(
              value = pastedText,
              onValueChange = { pastedText = it },
              placeholder = { Text("+14155550199\nAli Khan, +923001234567\n447700900077") },
              minLines = 4,
              maxLines = 8,
              modifier = Modifier.fillMaxWidth().testTag("paste_import_input"),
            )
            OutlinedButton(
              onClick = { onParsePastedText(pastedText, countryCode) },
              enabled = pastedText.isNotBlank(),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("parse_pasted_btn"),
            ) {
              Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Parse & Validate Batch")
            }
          }
        }
      }

      // Last Import Summary Banner
      uiState.lastImportSummary?.let { summary ->
        item {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("import_summary_banner"),
            shape = MaterialTheme.shapes.medium,
            color = extended.successContainer,
            border = BorderStroke(1.dp, extended.success.copy(alpha = 0.4f)),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "Import Saved Locally",
                style = MaterialTheme.typography.titleMedium,
                color = extended.onSuccessContainer,
              )
              Text(
                text =
                  "${summary.addedValidCount} valid added · ${summary.addedInvalidCount} invalid saved for review · ${summary.skippedDuplicatesCount} duplicates skipped",
                style = MaterialTheme.typography.bodyMedium,
                color = extended.onSuccessContainer,
              )
            }
          }
        }
      }

      // Preview Section
      if (previewRows.isNotEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Preview: ${uiState.importSourceLabel}",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text =
                  "${previewRows.size} rows parsed · $validPreviewCount valid · $invalidPreviewCount invalid",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = deduplicate, onCheckedChange = { deduplicate = it })
                Text(
                  text = "Automatically skip duplicate numbers",
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = { onCommitImport(deduplicate) },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("commit_import_btn"),
                ) {
                  Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Save to Local DB")
                }
                OutlinedButton(
                  onClick = onClearPreview,
                  modifier = Modifier.height(48.dp),
                ) {
                  Text("Clear")
                }
              }
            }
          }
        }

        items(previewRows.take(100)) { row ->
          val v = row.validation
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector =
                  if (v.isValid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = if (v.isValid) "Valid" else "Invalid",
                tint = if (v.isValid) extended.success else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (v.isValid) v.normalizedNumber else row.rawInput,
                  style = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                )
                if (row.label.isNotBlank()) {
                  Text(
                    text = row.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (!v.isValid && !v.errorReason.isNullOrBlank()) {
                  Text(
                    text = v.errorReason,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
