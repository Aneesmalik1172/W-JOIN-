package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import com.example.system.WhatsAppDetector
import com.example.ui.MainUiState
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalExtendedColors

@Composable
fun TargetGroupScreen(
  uiState: MainUiState,
  onOpenWhatsApp: (packageName: String) -> Unit,
  onSaveTargetGroup: (title: String, packageName: String, adminConfirmed: Boolean) -> Unit,
  onClearTargetGroup: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  var groupTitleInput by remember(uiState.activeTargetGroup?.groupTitle) {
    mutableStateOf(uiState.activeTargetGroup?.groupTitle.orEmpty())
  }
  var selectedPackage by remember(uiState.activeTargetGroup?.packageName, uiState.settings.preferredWhatsAppPackage) {
    mutableStateOf(
      uiState.activeTargetGroup?.packageName ?: uiState.settings.preferredWhatsAppPackage
    )
  }
  var confirmCorrectGroup by remember(uiState.activeTargetGroup) {
    mutableStateOf(uiState.activeTargetGroup?.isConfirmedByUser == true)
  }
  var confirmAdminRights by remember(uiState.activeTargetGroup) {
    mutableStateOf(uiState.activeTargetGroup?.isAdminConfirmed == true)
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("target_group_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        SectionHeader(
          title = "Target WhatsApp Group",
          subtitle = "User-confirmed group identification · Never guesses or auto-switches groups",
        )
      }

      // Current Confirmed Group Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("confirmed_target_group_card"),
          shape = MaterialTheme.shapes.large,
          color =
            if (uiState.activeTargetGroup != null) extended.successContainer
            else MaterialTheme.colorScheme.surface,
          border =
            BorderStroke(
              1.dp,
              if (uiState.activeTargetGroup != null) extended.success.copy(alpha = 0.45f)
              else extended.borderSubtle,
            ),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector =
                if (uiState.activeTargetGroup != null) Icons.Rounded.VerifiedUser
                else Icons.Rounded.Groups,
              contentDescription = "Active group status",
              tint =
                if (uiState.activeTargetGroup != null) extended.success
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (uiState.activeTargetGroup != null) "Confirmed Target Group"
                  else "No Target Group Confirmed",
                style = MaterialTheme.typography.titleMedium,
                color =
                  if (uiState.activeTargetGroup != null) extended.onSuccessContainer
                  else MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  uiState.activeTargetGroup?.let {
                    "\"${it.groupTitle}\" · Saved ${formatTimestamp(it.confirmedAt)}"
                  } ?: "Open WhatsApp below, verify the exact group title, and confirm admin access.",
                style = MaterialTheme.typography.bodyMedium,
                color =
                  if (uiState.activeTargetGroup != null) extended.onSuccessContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (uiState.activeTargetGroup != null) {
              OutlinedButton(
                onClick = onClearTargetGroup,
                modifier = Modifier.testTag("clear_target_group_btn"),
              ) {
                Icon(Icons.Rounded.Clear, contentDescription = "Clear", modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }

      // Step 1: Select Official WhatsApp & Launch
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
              text = "Step 1 · Open Official WhatsApp",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text =
                "Because multiple groups can share the same name and invite links do not verify admin access, manually open your intended group in official WhatsApp first.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val packages =
              if (uiState.whatsAppStatus.installedPackages.isNotEmpty()) {
                uiState.whatsAppStatus.installedPackages.map { it.packageName to "${it.label} (v${it.versionName})" }
              } else {
                listOf(
                  WhatsAppDetector.PACKAGE_WHATSAPP to "WhatsApp Messenger (Not detected)",
                  WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS to "WhatsApp Business (Not detected)",
                )
              }

            packages.forEach { (pkg, label) ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { selectedPackage = pkg }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = selectedPackage == pkg,
                  onClick = { selectedPackage = pkg },
                )
                Text(
                  text = label,
                  style = MaterialTheme.typography.bodyLarge,
                )
              }
            }

            Button(
              onClick = { onOpenWhatsApp(selectedPackage) },
              enabled = uiState.whatsAppStatus.isInstalled,
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("select_whatsapp_group_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text("Select WhatsApp Group")
            }
          }
        }
      }

      // Step 2: Confirm Exact Visible Title & Admin Rights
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
              text = "Step 2 · Confirm Group Title & Admin Permission",
              style = MaterialTheme.typography.titleMedium,
            )

            OutlinedTextField(
              value = groupTitleInput,
              onValueChange = { groupTitleInput = it },
              label = { Text("Exact Visible WhatsApp Group Title") },
              placeholder = { Text("e.g., Community Updates 2026") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("target_group_title_input"),
            )

            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Info,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text =
                    "In Creator Program-compliant mode, GroupFlow Admin does not silently read external app screens. Confirm the exact title you opened in WhatsApp.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { confirmCorrectGroup = !confirmCorrectGroup }
                  .testTag("confirm_group_checkbox"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = confirmCorrectGroup,
                onCheckedChange = { confirmCorrectGroup = it },
              )
              Text(
                text = "I verified this is the exact WhatsApp group I want to manage.",
                style = MaterialTheme.typography.bodyMedium,
              )
            }

            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { confirmAdminRights = !confirmAdminRights }
                  .testTag("confirm_admin_checkbox"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = confirmAdminRights,
                onCheckedChange = { confirmAdminRights = it },
              )
              Text(
                text = "I am a group administrator and 'Add Members' is enabled.",
                style = MaterialTheme.typography.bodyMedium,
              )
            }

            Button(
              onClick = {
                onSaveTargetGroup(
                  groupTitleInput,
                  selectedPackage,
                  confirmAdminRights,
                )
              },
              enabled =
                groupTitleInput.isNotBlank() && confirmCorrectGroup && confirmAdminRights,
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_target_group_btn"),
            ) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text("Confirm & Save Target Group")
            }
          }
        }
      }

      if (uiState.recentTargetGroups.isNotEmpty()) {
        item {
          SectionHeader(
            title = "Previously Confirmed Groups",
            subtitle = "Tap to load title for re-confirmation",
          )
        }
        items(uiState.recentTargetGroups.take(5), key = { it.id }) { oldGroup ->
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .clickable {
                  groupTitleInput = oldGroup.groupTitle
                  selectedPackage = oldGroup.packageName
                  confirmCorrectGroup = false
                  confirmAdminRights = false
                },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.borderSubtle),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(oldGroup.groupTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "Last confirmed ${formatTimestamp(oldGroup.confirmedAt)}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = if (oldGroup.isActive) "Active" else "Select",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }
  }
}
