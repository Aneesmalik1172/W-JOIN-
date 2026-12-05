package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.OperationStatus
import com.example.domain.PhoneNumberUtils
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatusChip(
  label: String,
  isReady: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  val bg = if (isReady) extended.successContainer else extended.warningContainer
  val fg = if (isReady) extended.onSuccessContainer else extended.onWarningContainer

  Surface(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(50))
        .clickable(onClick = onClick),
    shape = RoundedCornerShape(50),
    color = bg,
    border = BorderStroke(1.dp, fg.copy(alpha = 0.28f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier.size(8.dp)
            .clip(CircleShape)
            .background(if (isReady) extended.success else extended.warning)
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun OperationStatusBadge(
  status: OperationStatus,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  val (bg, fg) =
    when (status) {
      OperationStatus.PENDING ->
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
      OperationStatus.SELECTED ->
        MaterialTheme.colorScheme.secondaryContainer to
          MaterialTheme.colorScheme.onSecondaryContainer
      OperationStatus.ADDED ->
        extended.successContainer to extended.onSuccessContainer
      OperationStatus.NOT_FOUND,
      OperationStatus.FAILED ->
        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
      OperationStatus.SKIPPED ->
        MaterialTheme.colorScheme.surfaceVariant to
          MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    }

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = bg,
  ) {
    Text(
      text = status.displayName,
      style = MaterialTheme.typography.labelMedium,
      color = fg,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun CountryCodeSelector(
  selectedCode: String,
  onSelectCode: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val extended = LocalExtendedColors.current

  Box(modifier = modifier) {
    Surface(
      modifier =
        Modifier.minimumInteractiveComponentSize()
          .clip(MaterialTheme.shapes.small)
          .border(1.dp, extended.borderSubtle, MaterialTheme.shapes.small)
          .clickable { expanded = true }
          .testTag("country_code_selector"),
      color = MaterialTheme.colorScheme.surfaceVariant,
      shape = MaterialTheme.shapes.small,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = selectedCode,
          style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Icon(
          imageVector = Icons.Rounded.ArrowDropDown,
          contentDescription = "Select country code",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      PhoneNumberUtils.COMMON_COUNTRY_CODES.forEach { (code, label) ->
        DropdownMenuItem(
          text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
          onClick = {
            onSelectCode(code)
            expanded = false
          },
        )
      }
    }
  }
}

@Composable
fun DeveloperCreditBadge(modifier: Modifier = Modifier) {
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "Developed by Mr AM ♥♥️".replace("♥♥️", "♥️"),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

fun formatTimestamp(millis: Long): String {
  if (millis <= 0L) return "—"
  val formatter = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
  return formatter.format(Date(millis))
}
