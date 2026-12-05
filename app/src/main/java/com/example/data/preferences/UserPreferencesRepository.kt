package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.CreditKeyEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "groupflow_prefs")

data class UserSettings(
  val defaultCountryCode: String = "+1",
  val preferredWhatsAppPackage: String = "com.whatsapp",
  val stepDelayMs: Long = 650L,
  val darkThemeEnabled: Boolean = true,
  val requireAdminConfirmPerRun: Boolean = true,
  val copyNumberAutomatically: Boolean = true,
  val userUid: String = "",
  val creditsBalance: Int = UserPreferencesRepository.DEFAULT_STARTING_CREDITS,
  val isProMember: Boolean = false,
  val supportWhatsAppNumber: String = "",
  val showFloatingBubble: Boolean = true,
)

class UserPreferencesRepository(private val context: Context) {

  companion object {
    const val MIN_STEP_DELAY_MS = 150L
    const val MAX_STEP_DELAY_MS = 5000L
    const val DEFAULT_STARTING_CREDITS = 25
  }

  private object Keys {
    val DEFAULT_COUNTRY_CODE = stringPreferencesKey("default_country_code")
    val PREFERRED_WHATSAPP_PACKAGE = stringPreferencesKey("preferred_whatsapp_package")
    val STEP_DELAY_MS = longPreferencesKey("step_delay_ms")
    val STEP_PACING_SECONDS = intPreferencesKey("step_pacing_seconds")
    val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
    val REQUIRE_ADMIN_CONFIRM = booleanPreferencesKey("require_admin_confirm")
    val COPY_NUMBER_AUTO = booleanPreferencesKey("copy_number_auto")
    val USER_UID = stringPreferencesKey("user_uid")
    val CREDITS_BALANCE = intPreferencesKey("credits_balance")
    val IS_PRO_MEMBER = booleanPreferencesKey("is_pro_member")
    val SUPPORT_WA_NUMBER = stringPreferencesKey("support_wa_number")
    val SHOW_FLOATING_BUBBLE = booleanPreferencesKey("show_floating_bubble")
  }

  val settingsFlow: Flow<UserSettings> =
    context.dataStore.data.map { prefs ->
      val savedDelay =
        prefs[Keys.STEP_DELAY_MS]
          ?: prefs[Keys.STEP_PACING_SECONDS]?.let { (it * 350L) }
          ?: 650L
      UserSettings(
        defaultCountryCode = prefs[Keys.DEFAULT_COUNTRY_CODE] ?: "+1",
        preferredWhatsAppPackage = prefs[Keys.PREFERRED_WHATSAPP_PACKAGE] ?: "com.whatsapp",
        stepDelayMs = savedDelay.coerceIn(MIN_STEP_DELAY_MS, MAX_STEP_DELAY_MS),
        darkThemeEnabled = prefs[Keys.DARK_THEME_ENABLED] ?: true,
        requireAdminConfirmPerRun = prefs[Keys.REQUIRE_ADMIN_CONFIRM] ?: true,
        copyNumberAutomatically = prefs[Keys.COPY_NUMBER_AUTO] ?: true,
        userUid = prefs[Keys.USER_UID].orEmpty(),
        creditsBalance = prefs[Keys.CREDITS_BALANCE] ?: DEFAULT_STARTING_CREDITS,
        isProMember = prefs[Keys.IS_PRO_MEMBER] ?: false,
        supportWhatsAppNumber = prefs[Keys.SUPPORT_WA_NUMBER].orEmpty(),
        showFloatingBubble = prefs[Keys.SHOW_FLOATING_BUBBLE] ?: true,
      )
    }

  suspend fun ensureUserIdentityInitialized(): String {
    var assignedUid = ""
    context.dataStore.edit { prefs ->
      val existing = prefs[Keys.USER_UID]
      if (existing.isNullOrBlank()) {
        assignedUid = CreditKeyEngine.generateUniqueUid()
        prefs[Keys.USER_UID] = assignedUid
      } else {
        assignedUid = existing
      }
      if (prefs[Keys.CREDITS_BALANCE] == null) {
        prefs[Keys.CREDITS_BALANCE] = DEFAULT_STARTING_CREDITS
      }
    }
    return assignedUid
  }

  suspend fun getCreditsBalance(): Int {
    val prefs = context.dataStore.data.first()
    return prefs[Keys.CREDITS_BALANCE] ?: DEFAULT_STARTING_CREDITS
  }

  suspend fun getUserUid(): String {
    val prefs = context.dataStore.data.first()
    val existing = prefs[Keys.USER_UID]
    return if (!existing.isNullOrBlank()) existing else ensureUserIdentityInitialized()
  }

  suspend fun deductOneCredit(): Int {
    var remaining = 0
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.CREDITS_BALANCE] ?: DEFAULT_STARTING_CREDITS
      remaining = (current - 1).coerceAtLeast(0)
      prefs[Keys.CREDITS_BALANCE] = remaining
    }
    return remaining
  }

  suspend fun addCreditsAndPro(addedCredits: Int, grantPro: Boolean): Pair<Int, Boolean> {
    var newBalance = 0
    var newPro = false
    context.dataStore.edit { prefs ->
      val current = prefs[Keys.CREDITS_BALANCE] ?: DEFAULT_STARTING_CREDITS
      newBalance = (current + addedCredits.coerceAtLeast(0)).coerceAtLeast(0)
      newPro = (prefs[Keys.IS_PRO_MEMBER] ?: false) || grantPro
      prefs[Keys.CREDITS_BALANCE] = newBalance
      prefs[Keys.IS_PRO_MEMBER] = newPro
    }
    return newBalance to newPro
  }

  suspend fun setSupportWhatsAppNumber(number: String) {
    val cleaned = number.filter { it.isDigit() || it == '+' }
    context.dataStore.edit { it[Keys.SUPPORT_WA_NUMBER] = cleaned }
  }

  suspend fun setShowFloatingBubble(show: Boolean) {
    context.dataStore.edit { it[Keys.SHOW_FLOATING_BUBBLE] = show }
  }

  suspend fun setDefaultCountryCode(code: String) {
    context.dataStore.edit { it[Keys.DEFAULT_COUNTRY_CODE] = code }
  }

  suspend fun setPreferredWhatsAppPackage(pkg: String) {
    context.dataStore.edit { it[Keys.PREFERRED_WHATSAPP_PACKAGE] = pkg }
  }

  suspend fun setStepDelayMs(delayMs: Long) {
    context.dataStore.edit {
      it[Keys.STEP_DELAY_MS] = delayMs.coerceIn(MIN_STEP_DELAY_MS, MAX_STEP_DELAY_MS)
    }
  }

  suspend fun setDarkThemeEnabled(enabled: Boolean) {
    context.dataStore.edit { it[Keys.DARK_THEME_ENABLED] = enabled }
  }

  suspend fun setRequireAdminConfirm(required: Boolean) {
    context.dataStore.edit { it[Keys.REQUIRE_ADMIN_CONFIRM] = required }
  }

  suspend fun setCopyNumberAutomatically(enabled: Boolean) {
    context.dataStore.edit { it[Keys.COPY_NUMBER_AUTO] = enabled }
  }

  suspend fun clearAllPreferences() {
    // Preserve UID, credits, Pro status, and support number across list resets
    context.dataStore.edit { prefs ->
      val uid = prefs[Keys.USER_UID]
      val credits = prefs[Keys.CREDITS_BALANCE]
      val isPro = prefs[Keys.IS_PRO_MEMBER]
      val supportWa = prefs[Keys.SUPPORT_WA_NUMBER]
      val showBubble = prefs[Keys.SHOW_FLOATING_BUBBLE]
      prefs.clear()
      if (!uid.isNullOrBlank()) prefs[Keys.USER_UID] = uid
      if (credits != null) prefs[Keys.CREDITS_BALANCE] = credits
      if (isPro != null) prefs[Keys.IS_PRO_MEMBER] = isPro
      if (!supportWa.isNullOrBlank()) prefs[Keys.SUPPORT_WA_NUMBER] = supportWa
      if (showBubble != null) prefs[Keys.SHOW_FLOATING_BUBBLE] = showBubble
    }
  }
}
