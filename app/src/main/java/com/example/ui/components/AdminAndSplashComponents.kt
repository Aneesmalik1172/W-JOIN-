package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CreditKeyEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WJoinStartupSplash(
  onFinished: () -> Unit,
) {
  val logoScale = remember { Animatable(0.55f) }
  val logoAlpha = remember { Animatable(0f) }
  val textAlpha = remember { Animatable(0f) }
  val glowScale = remember { Animatable(0.75f) }

  LaunchedEffect(Unit) {
    launch {
      logoAlpha.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
    }
    launch {
      logoScale.animateTo(
        1f,
        animationSpec =
          spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
      )
    }
    launch {
      glowScale.animateTo(1.22f, animationSpec = tween(900, easing = FastOutSlowInEasing))
    }
    delay(240)
    textAlpha.animateTo(1f, animationSpec = tween(450, easing = FastOutSlowInEasing))
    delay(750)
    onFinished()
  }

  val bgBrush =
    Brush.radialGradient(
      colors = listOf(Color(0xFF103F31), Color(0xFF0A1412), Color(0xFF070C0B)),
    )

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(bgBrush)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onFinished,
        )
        .testTag("wjoin_startup_splash"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Box(
          modifier =
            Modifier.size(144.dp)
              .scale(glowScale.value)
              .alpha(0.32f * logoAlpha.value)
              .clip(CircleShape)
              .background(Color(0xFF25D366))
        )
        Image(
          painter = painterResource(id = R.drawable.img_wjoin_icon_fg),
          contentDescription = "W JOIN logo",
          modifier =
            Modifier.size(112.dp)
              .scale(logoScale.value)
              .alpha(logoAlpha.value)
              .clip(RoundedCornerShape(28.dp)),
          contentScale = ContentScale.Crop,
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.alpha(textAlpha.value),
      ) {
        Text(
          text = "W JOIN",
          style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
          color = Color(0xFFF1F7F4),
        )
        Text(
          text = "Offline-First Group Automation",
          style = MaterialTheme.typography.bodyLarge,
          color = Color(0xFF5EEAD4),
        )
        Spacer(Modifier.height(12.dp))
        Text(
          text = "Developed by Mr AM ♥️",
          style = MaterialTheme.typography.labelLarge,
          color = Color(0xFF97ACA3),
        )
      }
    }
  }
}

@Composable
fun ProCrownBadge(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.testTag("pro_member_badge"),
    shape = RoundedCornerShape(999.dp),
    color = Color(0xFF3A2B07),
    border = BorderStroke(1.dp, Color(0xFFFBBF24)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.WorkspacePremium,
        contentDescription = "PRO Member",
        tint = Color(0xFFFBBF24),
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = "PRO",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = Color(0xFFFDE68A),
      )
    }
  }
}

@Composable
fun AdminPasswordDialog(
  onDismiss: () -> Unit,
  onUnlocked: () -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.AdminPanelSettings,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Admin Panel") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Enter admin password to generate credit & PRO keys.",
          style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
          value = password,
          onValueChange = {
            password = it
            errorMsg = null
          },
          label = { Text("Admin Password") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          isError = errorMsg != null,
          modifier = Modifier.fillMaxWidth().testTag("admin_password_input"),
        )
        if (errorMsg != null) {
          Text(
            text = errorMsg!!,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (CreditKeyEngine.verifyAdminPassword(password)) {
            onUnlocked()
          } else {
            errorMsg = "Incorrect password."
          }
        },
        modifier = Modifier.testTag("admin_password_unlock_btn"),
      ) {
        Text("Unlock")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun AdminPanelDialog(
  defaultSupportNumber: String,
  onSaveSupportNumber: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val clipboard = LocalClipboardManager.current
  val extended = LocalExtendedColors.current

  var targetUid by remember { mutableStateOf("") }
  var creditsText by remember { mutableStateOf("50") }
  var includePro by remember { mutableStateOf(false) }
  var generatedKey by remember { mutableStateOf("") }
  var keyScopeLabel by remember { mutableStateOf("") }
  var statusFeedback by remember { mutableStateOf<String?>(null) }
  var supportNumInput by remember(defaultSupportNumber) { mutableStateOf(defaultSupportNumber) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AdminPanelSettings,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text("W JOIN Admin Key Studio")
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // UID Input + Paste Button
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = targetUid,
            onValueChange = {
              targetUid = it.uppercase()
              statusFeedback = null
            },
            label = { Text("User UID (WJ-XXXX-XXXX)") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("admin_uid_input"),
          )
          IconButton(
            onClick = {
              val clip = clipboard.getText()?.text.orEmpty().trim()
              if (clip.isNotEmpty()) {
                targetUid = CreditKeyEngine.normalizeUid(clip)
                statusFeedback = null
              }
            },
            modifier = Modifier.testTag("admin_paste_uid_btn"),
          ) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste UID")
          }
        }

        // Editable Credits Amount
        OutlinedTextField(
          value = creditsText,
          onValueChange = {
            creditsText = it.filter { ch -> ch.isDigit() }
            statusFeedback = null
          },
          label = { Text("Credits to Add (Editable)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("admin_credits_input"),
        )

        // Premium PRO Toggle Button
        FilterChip(
          selected = includePro,
          onClick = { includePro = !includePro },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.WorkspacePremium,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          label = {
            Text(
              if (includePro) "Premium PRO Badge: ON 👑"
              else "Add Premium PRO Badge",
            )
          },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = Color(0xFF3A2B07),
              selectedLabelColor = Color(0xFFFDE68A),
              selectedLeadingIconColor = Color(0xFFFBBF24),
            ),
          modifier = Modifier.testTag("admin_pro_toggle_chip"),
        )

        // Generate Key for Specific UID
        Button(
          onClick = {
            val credits = creditsText.toIntOrNull() ?: 0
            val cleanUid = CreditKeyEngine.normalizeUid(targetUid)
            if (cleanUid.length < 6) {
              statusFeedback = "Enter or paste a valid User UID first."
              return@Button
            }
            if (credits <= 0 && !includePro) {
              statusFeedback = "Enter credits (> 0) or enable PRO."
              return@Button
            }
            generatedKey = CreditKeyEngine.generateKey(cleanUid, credits, includePro)
            keyScopeLabel = "UID-Locked ($cleanUid) · +$credits cr" + if (includePro) " + PRO" else ""
            statusFeedback = null
          },
          modifier = Modifier.fillMaxWidth().height(46.dp).testTag("admin_generate_uid_key_btn"),
        ) {
          Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Generate Key for UID")
        }

        // Generate Universal Key (Works on ALL UIDs, no UID needed)
        OutlinedButton(
          onClick = {
            val credits = creditsText.toIntOrNull() ?: 0
            if (credits <= 0 && !includePro) {
              statusFeedback = "Enter credits (> 0) or enable PRO."
              return@OutlinedButton
            }
            generatedKey = CreditKeyEngine.generateKey(null, credits, includePro)
            keyScopeLabel = "Universal Key (Any UID) · +$credits cr" + if (includePro) " + PRO" else ""
            statusFeedback = null
          },
          modifier = Modifier.fillMaxWidth().height(46.dp).testTag("admin_generate_global_key_btn"),
        ) {
          Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Universal Key (No UID)")
        }

        if (statusFeedback != null) {
          Text(
            text = statusFeedback!!,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }

        if (generatedKey.isNotBlank()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, extended.success),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = keyScopeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = extended.success,
              )
              Text(
                text = generatedKey,
                style =
                  MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                  ),
                modifier = Modifier.testTag("admin_generated_key_text"),
              )
              Button(
                onClick = {
                  clipboard.setText(AnnotatedString(generatedKey))
                  statusFeedback = "Key copied to clipboard!"
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                  ),
                modifier = Modifier.fillMaxWidth().height(40.dp),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy Key")
              }
            }
          }
        }

        // Optional local support WhatsApp configuration (hidden from user text UI)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = supportNumInput,
            onValueChange = { supportNumInput = it },
            label = { Text("Support WA (Optional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = {
              onSaveSupportNumber(supportNumInput)
              statusFeedback = "Support routing updated."
            }
          ) {
            Text("Save")
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}
