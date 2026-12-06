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
  val accessibilityState: WhatsAppDetector.AccessibilityState =
    WhatsAppDetector.AccessibilityState.DISABLED,
  val isAccessibilityEnabled: Boolean = false,
  val isOverlayEnabled: Boolean = false,
) {
  val totalCount: Int get() = phoneEntries.size
  val validCount: Int get() = phoneEntries.count { it.isValid }
  val pendingCount: Int get() = phoneEntries.count { it.isValid && it.status == OperationStatus.PENDING }
  val selectedCount: Int get() = phoneEntries.count { it.status == OperationStatus.SELECTED }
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
          (phoneEntries.any { it.status != OperationStatus.PENDING } &&
            (pendingCount > 0 || selectedCount > 0)))
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application as GroupFlowApplication
  private val repo = app.repository
  private val prefs = app.preferencesRepository
  private val connectivity = app.connectivityObserver
  private val controller = app.automationController

  private val _whatsAppStatus =
    MutableStateFlow(WhatsAppDetector.inspectInstalledWhatsApp(application))
  private val _accessibilityState =
    MutableStateFlow(WhatsAppDetector.inspectAccessibilityState(application))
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
      _accessibilityState,
      _overlayEnabled,
    ) { settings, net, wa, accState, ov ->
      SysBundle(settings, net, wa, accState, ov)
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
          accessibilityState = sys.accState,
          isAccessibilityEnabled = sys.accState == WhatsAppDetector.AccessibilityState.ACTIVE,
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
    _accessibilityState.value = WhatsAppDetector.inspectAccessibilityState(app)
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
              com.example.domain.FileNumberImporter.extractTextFromUri(app, uri)
            }
            .getOrNull()
        }
      if (text.isNullOrBlank()) {
        _events.emit("Selected file (TXT/CSV/PDF) is empty or unreadable")
        return@launch
      }
      val res = repo.pasteAndArrangeNumbers(text, countryCode, replaceExisting = false)
      _events.emit(
        "Imported & arranged ${res.addedValidCount} valid number(s)" +
          (if (res.duplicateSkippedCount > 0) " · ${res.duplicateSkippedCount} duplicates skipped" else "")
      )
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

  private fun validatePreconditions(groupNameInput: String): Pair<String, String>? {
    refreshPermissionsAndSystem()
    val state = uiState.value

    if (!state.whatsAppStatus.isInstalled) {
      viewModelScope.launch { _events.emit("Official WhatsApp is not installed on this device.") }
      return null
    }
    if (state.accessibilityState != WhatsAppDetector.AccessibilityState.ACTIVE) {
      val msg =
        if (state.accessibilityState == WhatsAppDetector.AccessibilityState.NEEDS_RECONNECT) {
          "Android paused W JOIN Auto Adder. Toggle it OFF & ON in Accessibility Settings."
        } else {
          "Enable Accessibility Service first so W JOIN can auto-click in WhatsApp."
        }
      viewModelScope.launch { _events.emit(msg) }
      return null
    }

    val groupName = groupNameInput.trim().ifBlank { state.targetGroup?.groupTitle.orEmpty() }
    if (groupName.isBlank()) {
      viewModelScope.launch { _events.emit("Enter the WhatsApp group name first.") }
      return null
    }
    val pkg =
      state.whatsAppStatus.selectedPackage?.packageName ?: state.settings.preferredWhatsAppPackage
    return groupName to pkg
  }

  fun startFromBeginning(groupNameInput: String, batchLimit: Int? = null) {
    val validated = validatePreconditions(groupNameInput) ?: return
    val state = uiState.value
    if (state.validCount == 0) {
      viewModelScope.launch { _events.emit("Paste or import valid numbers first.") }
      return
    }
    if (state.settings.creditsBalance <= 0) {
      viewModelScope.launch {
        _events.emit("0 credits left. Purchase a Credit / PRO key via WhatsApp Support.")
      }
      return
    }
    val (groupName, pkg) = validated
    viewModelScope.launch {
      repo.saveTargetGroup(groupName, pkg)
      val result =
        controller.startFromBeginning(
          groupTitle = groupName,
          packageName = pkg,
          batchLimit = batchLimit,
        )
      result.onFailure { err -> _events.emit(err.message ?: "Unable to start automation") }
    }
  }

  fun resumeFromPaused(groupNameInput: String, batchLimit: Int? = null) {
    val validated = validatePreconditions(groupNameInput) ?: return
    val state = uiState.value
    if (state.pendingCount == 0 && state.selectedCount == 0) {
      viewModelScope.launch {
        _events.emit("No pending numbers left to resume. Tap Restart #1 to run again.")
      }
      return
    }
    if (state.settings.creditsBalance <= 0 && state.selectedCount == 0) {
      viewModelScope.launch {
        _events.emit("0 credits left. Purchase a Credit / PRO key via WhatsApp Support.")
      }
      return
    }
    val (groupName, pkg) = validated
    viewModelScope.launch {
      repo.saveTargetGroup(groupName, pkg)
      val result =
        controller.resumeFromPaused(
          groupTitleOverride = groupName,
          packageNameOverride = pkg,
          batchLimit = batchLimit,
        )
      result.onFailure { err -> _events.emit(err.message ?: "Unable to resume automation") }
    }
  }

  fun redeemCreditKey(rawKey: String) {
    if (rawKey.isBlank()) {
      viewModelScope.launch { _events.emit("Paste a valid W JOIN key first.") }
      return
    }
    viewModelScope.launch {
      val uid = prefs.getUserUid()
      when (val decoded = com.example.domain.CreditKeyEngine.verifyAndDecodeKey(rawKey, uid)) {
        is com.example.domain.KeyDecodeResult.Invalid -> {
          _events.emit(decoded.reason)
        }
        is com.example.domain.KeyDecodeResult.Valid -> {
          if (repo.isKeyRedeemed(decoded.normalizedKey)) {
            _events.emit("This key has already been used on this device.")
            return@launch
          }
          repo.markKeyRedeemed(decoded.normalizedKey, decoded.credits, decoded.isPro)
          val (newCredits, nowPro) = prefs.addCreditsAndPro(decoded.credits, decoded.isPro)
          val proTag = if (decoded.isPro && nowPro) " · PRO Member Unlocked!" else ""
          _events.emit("+${decoded.credits} credits added! Balance: $newCredits$proTag")
        }
      }
    }
  }

  fun openWhatsAppSupport() {
    val state = uiState.value
    val supportNum =
      state.settings.supportWhatsAppNumber.ifBlank {
        app.getString(com.example.R.string.support_whatsapp_number)
      }
    val uid = state.settings.userUid.ifBlank { "Pending" }
    val opened =
      WhatsAppDetector.openWhatsAppSupportChat(
        context = app,
        supportNumber = supportNum,
        preferredPackage = state.settings.preferredWhatsAppPackage,
        userUid = uid,
        creditsBalance = state.settings.creditsBalance,
      )
    if (!opened) {
      viewModelScope.launch { _events.emit("Install official WhatsApp to message Support.") }
    }
  }

  fun updateSupportWhatsAppNumber(number: String) {
    viewModelScope.launch { prefs.setSupportWhatsAppNumber(number) }
  }

  fun stopAutomation() {
    controller.stopAutomation(byUser = true)
    FloatingControlService.dismiss(app)
  }

  fun updateStepDelayMs(delayMs: Long) {
    controller.setStepDelayMs(delayMs)
  }

  fun updateShowFloatingBubble(show: Boolean) {
    viewModelScope.launch {
      prefs.setShowFloatingBubble(show)
      if (!show) {
        FloatingControlService.dismiss(app)
      } else if (uiState.value.automation.isRunning && WhatsAppDetector.canDrawOverlays(app)) {
        FloatingControlService.start(app)
      }
    }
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

  fun openAppInfoSettings() {
    WhatsAppDetector.openAppInfoSettings(app)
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
    val accState: WhatsAppDetector.AccessibilityState,
    val ov: Boolean,
  )
}
