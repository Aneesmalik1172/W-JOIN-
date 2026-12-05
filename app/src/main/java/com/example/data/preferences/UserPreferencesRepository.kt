package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "groupflow_prefs")

data class UserSettings(
  val defaultCountryCode: String = "+1",
  val preferredWhatsAppPackage: String = "com.whatsapp",
  val stepPacingSeconds: Int = 2,
  val darkThemeEnabled: Boolean = true,
  val requireAdminConfirmPerRun: Boolean = true,
  val copyNumberAutomatically: Boolean = true,
)

class UserPreferencesRepository(private val context: Context) {

  private object Keys {
    val DEFAULT_COUNTRY_CODE = stringPreferencesKey("default_country_code")
    val PREFERRED_WHATSAPP_PACKAGE = stringPreferencesKey("preferred_whatsapp_package")
    val STEP_PACING_SECONDS = intPreferencesKey("step_pacing_seconds")
    val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
    val REQUIRE_ADMIN_CONFIRM = booleanPreferencesKey("require_admin_confirm")
    val COPY_NUMBER_AUTO = booleanPreferencesKey("copy_number_auto")
  }

  val settingsFlow: Flow<UserSettings> =
    context.dataStore.data.map { prefs ->
      UserSettings(
        defaultCountryCode = prefs[Keys.DEFAULT_COUNTRY_CODE] ?: "+1",
        preferredWhatsAppPackage = prefs[Keys.PREFERRED_WHATSAPP_PACKAGE] ?: "com.whatsapp",
        stepPacingSeconds = prefs[Keys.STEP_PACING_SECONDS] ?: 2,
        darkThemeEnabled = prefs[Keys.DARK_THEME_ENABLED] ?: true,
        requireAdminConfirmPerRun = prefs[Keys.REQUIRE_ADMIN_CONFIRM] ?: true,
        copyNumberAutomatically = prefs[Keys.COPY_NUMBER_AUTO] ?: true,
      )
    }

  suspend fun setDefaultCountryCode(code: String) {
    context.dataStore.edit { it[Keys.DEFAULT_COUNTRY_CODE] = code }
  }

  suspend fun setPreferredWhatsAppPackage(pkg: String) {
    context.dataStore.edit { it[Keys.PREFERRED_WHATSAPP_PACKAGE] = pkg }
  }

  suspend fun setStepPacingSeconds(seconds: Int) {
    context.dataStore.edit { it[Keys.STEP_PACING_SECONDS] = seconds.coerceIn(1, 10) }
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
    context.dataStore.edit { it.clear() }
  }
}
