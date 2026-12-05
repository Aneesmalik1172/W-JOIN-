package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.OperationStatus
import com.example.domain.PhoneNumberUtils
import com.example.system.NetworkStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConnectivityPill(
  networkStatus: NetworkStatus,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  val bgColor =
    if (networkStatus.isOnline) extended.successContainer else extended.warningContainer
  val fgColor =
    if (networkStatus.isOnline) extended.onSuccessContainer else extended.onWarningContainer
  val icon = if (networkStatus.isOnline) Icons.Rounded.Wifi else Icons.Rounded.CloudOff
  val label =
    if (networkStatus.isOnline) "Online · ${networkStatus.transportLabel}" else "Offline Mode"

  Surface(
    modifier = modifier.testTag("connectivity_pill"),
    shape = RoundedCornerShape(50),
    color = bgColor,
    border = BorderStroke(1.dp, fgColor.copy(alpha = 0.28f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier.size(8.dp)
            .clip(CircleShape)
            .background(if (networkStatus.isOnline) extended.success else extended.warning)
      )
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = fgColor,
        modifier = Modifier.size(15.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = fgColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun OfflineWarningBanner(
  visible: Boolean,
  modifier: Modifier = Modifier,
) {
  val extended = LocalExtendedColors.current
  AnimatedVisibility(visible = visible, modifier = modifier) {
    Surface(
      modifier = Modifier.fillMaxWidth().testTag("offline_warning_banner"),
      shape = MaterialTheme.shapes.medium,
      color = extended.warningContainer,
      border = BorderStroke(1.dp, extended.warning.copy(alpha = 0.45f)),
    ) {
      Row(
        modifier = Modifier.padding(14.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.CloudOff,
          contentDescription = "Offline Mode active",
          tint = extended.warning,
          modifier = Modifier.size(22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Offline Mode Active",
            style = MaterialTheme.typography.titleMedium,
            color = extended.onWarningContainer,
          )
          Text(
            text =
              "You can add, edit, validate, and import phone numbers or prepare a target group offline. Official WhatsApp member additions require an active internet connection.",
            style = MaterialTheme.typography.bodyMedium,
            color = extended.onWarningContainer.copy(alpha = 0.9f),
          )
        }
      }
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
      OperationStatus.AWAITING_CONFIRMATION ->
        MaterialTheme.colorScheme.secondaryContainer to
          MaterialTheme.colorScheme.onSecondaryContainer
      OperationStatus.SUCCESSFULLY_ADDED ->
        extended.successContainer to extended.onSuccessContainer
      OperationStatus.INVITATION_REQUIRED ->
        extended.warningContainer to extended.onWarningContainer
      OperationStatus.CONTACT_NOT_FOUND,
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
fun MetricCard(
  title: String,
  value: String,
  icon: ImageVector,
  accentColor: Color,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  onClick: (() -> Unit)? = null,
) {
  val extended = LocalExtendedColors.current
  Surface(
    modifier =
      modifier
        .then(
          if (onClick != null)
            Modifier.minimumInteractiveComponentSize().clickable(onClick = onClick)
          else Modifier
        ),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, extended.borderSubtle),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(38.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(accentColor.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(20.dp),
          )
        }
        Text(
          text = value,
          style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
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
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
fun SectionHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
  trailing: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (trailing != null) {
      Spacer(Modifier.width(8.dp))
      trailing()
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
      text = "Developed by Mr AM ♥️",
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
