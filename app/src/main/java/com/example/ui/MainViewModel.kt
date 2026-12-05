package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.GroupFlowApplication
import com.example.data.local.AutomationStep
import com.example.data.local.OperationLogEntity
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.data.local.TargetGroupEntity
import com.example.data.preferences.UserSettings
import com.example.service.FloatingControlService
import com.example.service.LiveAutomationState
import com.example.system.NetworkStatus
import com.example.system.WhatsAppDetector
import com.example.system.WhatsAppInstallStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
  val phoneEntries: List<PhoneEntryEntity> = emptyList(),
  val targetGroup: TargetGroupEntity? = null,
  val operationLogs: List<OperationLogEntity> = emptyList(),
  val automation: LiveAutomationState = LiveAutomationState(),
  val settings: UserSettings = UserSettings(),
  val networkStatus: NetworkStatus = NetworkStatus(),
  val whatsAppStatus: WhatsAppInstallStatus = WhatsAppInstallStatus(),
  val isAccessibilityEnabled: Boolean = false,
  val isOverlayEnabled: Boolean = false,
) {
  val totalCount: Int get() = phoneEntries.size
  val pendingCount: Int get() = phoneEntries.count { it.isValid && it.status == OperationStatus.PENDING }
  val addedCount: Int get() = phoneEntries.count { it.status == OperationStatus.ADDED }
  val failedCount: Int
    get() =
      phoneEntries.count {
        !it.isValid ||
          it.status == OperationStatus.FAILED ||
          it.status == OperationStatus.NOT_FOUND
      }
  val nextPendingEntry: PhoneEntryEntity?
    get() = phoneEntries.firstOrNull { it.isValid && it.status == OperationStatus.PENDING }
  val isPausedMidQueue: Boolean
    get() =
      !automation.isRunning &&
        (automation.step == AutomationStep.STOPPED ||
          automation.step == AutomationStep.ERROR ||
          (phoneEntries.any { it.status != OperationStatus.PENDING } && pendingCount > 0))
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application as GroupFlowApplication
  private val repo = app.repository
  private val prefs = app.preferencesRepository
  private val connectivity = app.connectivityObserver
  private val controller = app.automationController

  private val _whatsAppStatus =
    MutableStateFlow(WhatsAppDetector.inspectInstalledWhatsApp(application))
  private val _accessibilityEnabled =
    MutableStateFlow(WhatsAppDetector.isAccessibilityServiceEnabled(application))
  private val _overlayEnabled = MutableStateFlow(WhatsAppDetector.canDrawOverlays(application))

  private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val events: SharedFlow<String> = _events.asSharedFlow()

  private val dbFlow =
    combine(
      repo.allPhoneEntries,
      repo.targetGroup,
      repo.allOperationLogs,
      controller.state,
    ) { entries, group, logs, autoState ->
      DbBundle(entries, group, logs, autoState)
    }

  private val sysFlow =
    combine(
      prefs.settingsFlow,
      connectivity.networkStatus,
      _whatsAppStatus,
      _accessibilityEnabled,
      _overlayEnabled,
    ) { settings, net, wa, acc, ov ->
      SysBundle(settings, net, wa, acc, ov)
    }

  val uiState: StateFlow<MainUiState> =
    combine(dbFlow, sysFlow) { db, sys ->
        MainUiState(
          phoneEntries = db.entries,
          targetGroup = db.group,
          operationLogs = db.logs,
          automation = db.auto,
          settings = sys.settings,
          networkStatus = sys.net,
          whatsAppStatus = sys.wa,
          isAccessibilityEnabled = sys.acc,
          isOverlayEnabled = sys.ov,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
      )

  fun refreshPermissionsAndSystem() {
    connectivity.refresh()
    val preferred = uiState.value.settings.preferredWhatsAppPackage
    _whatsAppStatus.value = WhatsAppDetector.inspectInstalledWhatsApp(app, preferred)
    _accessibilityEnabled.value = WhatsAppDetector.isAccessibilityServiceEnabled(app)
    _overlayEnabled.value = WhatsAppDetector.canDrawOverlays(app)
  }

  fun arrangePastedNumbers(rawText: String, countryCode: String, replaceExisting: Boolean = false) {
    if (rawText.isBlank()) {
      viewModelScope.launch { _events.emit("Paste one or more phone numbers first") }
      return
    }
    viewModelScope.launch {
      prefs.setDefaultCountryCode(countryCode)
      val res = repo.pasteAndArrangeNumbers(rawText, countryCode, replaceExisting)
      _events.emit(
        "Arranged ${res.addedValidCount} valid number(s)" +
          (if (res.duplicateSkippedCount > 0) " · ${res.duplicateSkippedCount} duplicates skipped" else "") +
          (if (res.invalidCount > 0) " · ${res.invalidCount} invalid" else "")
      )
    }
  }

  fun importFromFile(uri: Uri, countryCode: String) {
    viewModelScope.launch {
      val text =
        withContext(Dispatchers.IO) {
          runCatching {
              app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }
            .getOrNull()
        }
      if (text.isNullOrBlank()) {
        _events.emit("Selected file is empty or unreadable")
        return@launch
      }
      val res = repo.pasteAndArrangeNumbers(text, countryCode, replaceExisting = false)
      _events.emit("Imported & arranged ${res.addedValidCount} valid number(s)")
    }
  }

  fun saveTargetGroup(groupName: String, packageName: String) {
    val cleaned = groupName.trim()
    if (cleaned.isEmpty()) {
      viewModelScope.launch { _events.emit("Enter the WhatsApp group name first") }
      return
    }
    viewModelScope.launch {
      repo.saveTargetGroup(cleaned, packageName)
      _events.emit("Group \"$cleaned\" saved locally")
    }
  }

  fun startOrResumeAutomation(groupNameInput: String) {
    refreshPermissionsAndSystem()
    val state = uiState.value

    if (!state.whatsAppStatus.isInstalled) {
      viewModelScope.launch { _events.emit("Official WhatsApp is not installed on this device.") }
      return
    }
    if (!state.isAccessibilityEnabled) {
      viewModelScope.launch {
        _events.emit("Enable Accessibility Service first so the app can auto-click in WhatsApp.")
      }
      return
    }
    if (!state.networkStatus.isOnline) {
      viewModelScope.launch {
        _events.emit("Device is offline. WhatsApp needs internet to search & add members.")
      }
      return
    }

    val groupName = groupNameInput.trim().ifBlank { state.targetGroup?.groupTitle.orEmpty() }
    if (groupName.isBlank()) {
      viewModelScope.launch { _events.emit("Enter the WhatsApp group name first.") }
      return
    }
    if (state.pendingCount == 0) {
      viewModelScope.launch {
        _events.emit("No pending valid numbers. Paste numbers or tap Reset Pending.")
      }
      return
    }

    val pkg =
      state.whatsAppStatus.selectedPackage?.packageName ?: state.settings.preferredWhatsAppPackage

    viewModelScope.launch {
      repo.saveTargetGroup(groupName, pkg)
      val result =
        controller.startOrResume(
          groupTitle = groupName,
          packageName = pkg,
          resumeFromSaved = state.isPausedMidQueue,
        )
      result.onFailure { err ->
        _events.emit(err.message ?: "Unable to start automation")
      }
    }
  }

  fun stopAutomation() {
    controller.stopAutomation(byUser = true)
    FloatingControlService.dismiss(app)
  }

  fun deleteNumber(id: Long) {
    viewModelScope.launch { repo.deleteNumber(id) }
  }

  fun resetAllPending() {
    viewModelScope.launch {
      repo.resetAllToPending()
      _events.emit("All valid numbers reset to Pending (#1)")
    }
  }

  fun clearAllNumbers() {
    viewModelScope.launch {
      repo.clearAllNumbers()
      _events.emit("Number list cleared")
    }
  }

  fun updateDefaultCountryCode(code: String) {
    viewModelScope.launch { prefs.setDefaultCountryCode(code) }
  }

  fun updatePreferredPackage(pkg: String) {
    viewModelScope.launch {
      prefs.setPreferredWhatsAppPackage(pkg)
      _whatsAppStatus.value = WhatsAppDetector.inspectInstalledWhatsApp(app, pkg)
    }
  }

  fun openAccessibilitySettings() {
    WhatsAppDetector.openAccessibilitySettings(app)
  }

  fun openOverlaySettings() {
    WhatsAppDetector.openOverlaySettings(app)
  }

  fun wipeAllLocalData() {
    viewModelScope.launch {
      controller.stopAutomation(byUser = true)
      FloatingControlService.dismiss(app)
      repo.wipeAllLocalData()
      prefs.clearAllPreferences()
      _events.emit("All local numbers, group name, and logs deleted")
    }
  }

  private data class DbBundle(
    val entries: List<PhoneEntryEntity>,
    val group: TargetGroupEntity?,
    val logs: List<OperationLogEntity>,
    val auto: LiveAutomationState,
  )

  private data class SysBundle(
    val settings: UserSettings,
    val net: NetworkStatus,
    val wa: WhatsAppInstallStatus,
    val acc: Boolean,
    val ov: Boolean,
  )
}
