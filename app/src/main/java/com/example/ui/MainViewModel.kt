package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.GroupFlowApplication
import com.example.data.local.OperationLogEntity
import com.example.data.local.OperationSessionEntity
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.data.local.SessionState
import com.example.data.local.TargetGroupEntity
import com.example.data.preferences.UserSettings
import com.example.data.repository.ImportBatchSummary
import com.example.domain.ParsedImportRow
import com.example.domain.PhoneNumberUtils
import com.example.service.GroupOperationService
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

data class DashboardMetrics(
  val totalNumbers: Int = 0,
  val validNumbers: Int = 0,
  val invalidNumbers: Int = 0,
  val successfullyAdded: Int = 0,
  val pendingNumbers: Int = 0,
  val failedOperations: Int = 0,
  val skippedNumbers: Int = 0,
  val duplicateCount: Int = 0,
)

data class MainUiState(
  val phoneEntries: List<PhoneEntryEntity> = emptyList(),
  val metrics: DashboardMetrics = DashboardMetrics(),
  val activeTargetGroup: TargetGroupEntity? = null,
  val recentTargetGroups: List<TargetGroupEntity> = emptyList(),
  val operationLogs: List<OperationLogEntity> = emptyList(),
  val session: OperationSessionEntity? = null,
  val currentSessionEntry: PhoneEntryEntity? = null,
  val settings: UserSettings = UserSettings(),
  val networkStatus: NetworkStatus = NetworkStatus(),
  val whatsAppStatus: WhatsAppInstallStatus = WhatsAppInstallStatus(),
  val importPreviewRows: List<ParsedImportRow> = emptyList(),
  val importSourceLabel: String = "",
  val lastImportSummary: ImportBatchSummary? = null,
  val numberFilterStatus: OperationStatus? = null,
  val numberSearchQuery: String = "",
) {
  val sessionState: SessionState
    get() =
      session?.sessionState?.let { runCatching { SessionState.valueOf(it) }.getOrNull() }
        ?: SessionState.IDLE

  val isOperationActive: Boolean
    get() =
      sessionState == SessionState.RUNNING ||
        sessionState == SessionState.PAUSED ||
        sessionState == SessionState.AWAITING_GROUP_CONFIRM ||
        sessionState == SessionState.AWAITING_MEMBER_CONFIRM
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application as GroupFlowApplication
  private val repo = app.repository
  private val prefs = app.preferencesRepository
  private val connectivity = app.connectivityObserver

  private val _whatsAppStatus =
    MutableStateFlow(WhatsAppDetector.inspectInstalledWhatsApp(application))
  private val _importPreviewRows = MutableStateFlow<List<ParsedImportRow>>(emptyList())
  private val _importSourceLabel = MutableStateFlow("")
  private val _lastImportSummary = MutableStateFlow<ImportBatchSummary?>(null)
  private val _numberFilter = MutableStateFlow<OperationStatus?>(null)
  private val _numberQuery = MutableStateFlow("")

  private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val events: SharedFlow<String> = _events.asSharedFlow()

  private val baseDataFlow =
    combine(
      repo.allPhoneEntries,
      repo.activeTargetGroup,
      repo.recentTargetGroups,
      repo.allOperationLogs,
      repo.operationSession,
    ) { entries, activeGroup, recentGroups, logs, session ->
      BaseDataBundle(entries, activeGroup, recentGroups, logs, session)
    }

  private val systemDataFlow =
    combine(
      prefs.settingsFlow,
      connectivity.networkStatus,
      _whatsAppStatus,
    ) { settings, network, wa ->
      SystemBundle(settings, network, wa)
    }

  private val transientUiFlow =
    combine(
      _importPreviewRows,
      _importSourceLabel,
      _lastImportSummary,
      _numberFilter,
      _numberQuery,
    ) { preview, label, summary, filter, query ->
      TransientBundle(preview, label, summary, filter, query)
    }

  val uiState: StateFlow<MainUiState> =
    combine(baseDataFlow, systemDataFlow, transientUiFlow) { base, sys, trans ->
        val entries = base.entries
        val seenKeys = mutableSetOf<String>()
        var duplicateCount = 0
        for (e in entries) {
          val key = if (e.isValid) e.normalizedNumber else e.rawInput.trim()
          if (!seenKeys.add(key)) duplicateCount++
        }

        val metrics =
          DashboardMetrics(
            totalNumbers = entries.size,
            validNumbers = entries.count { it.isValid },
            invalidNumbers = entries.count { !it.isValid },
            successfullyAdded = entries.count { it.status == OperationStatus.SUCCESSFULLY_ADDED },
            pendingNumbers =
              entries.count { it.isValid && it.status == OperationStatus.PENDING },
            failedOperations = entries.count { it.status.isFailureBucket || !it.isValid },
            skippedNumbers = entries.count { it.status == OperationStatus.SKIPPED },
            duplicateCount = duplicateCount,
          )

        val currentEntry =
          base.session?.currentEntryId?.let { id -> entries.firstOrNull { it.id == id } }

        MainUiState(
          phoneEntries = entries,
          metrics = metrics,
          activeTargetGroup = base.activeGroup,
          recentTargetGroups = base.recentGroups,
          operationLogs = base.logs,
          session = base.session,
          currentSessionEntry = currentEntry,
          settings = sys.settings,
          networkStatus = sys.network,
          whatsAppStatus = sys.wa,
          importPreviewRows = trans.preview,
          importSourceLabel = trans.sourceLabel,
          lastImportSummary = trans.summary,
          numberFilterStatus = trans.filter,
          numberSearchQuery = trans.query,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
      )

  fun refreshSystemStatus() {
    connectivity.refresh()
    val preferred = uiState.value.settings.preferredWhatsAppPackage
    _whatsAppStatus.value = WhatsAppDetector.inspectInstalledWhatsApp(app, preferred)
  }

  fun setNumberSearchQuery(query: String) {
    _numberQuery.value = query
  }

  fun setNumberFilter(status: OperationStatus?) {
    _numberFilter.value = status
  }

  fun addManualNumber(rawInput: String, label: String, countryCode: String) {
    viewModelScope.launch {
      val result = repo.addManualNumber(rawInput, label, countryCode)
      result
        .onSuccess { entry ->
          if (entry.isValid) {
            _events.emit("Saved ${entry.normalizedNumber} locally")
          } else {
            _events.emit("Saved as invalid entry: ${entry.validationError}")
          }
        }
        .onFailure { err -> _events.emit(err.message ?: "Could not add number") }
    }
  }

  fun updateNumber(entry: PhoneEntryEntity, rawInput: String, label: String, countryCode: String) {
    viewModelScope.launch {
      repo.updateNumber(entry, rawInput, label, countryCode)
      _events.emit("Updated ${entry.rawInput}")
    }
  }

  fun deleteNumber(id: Long) {
    viewModelScope.launch {
      repo.deleteNumber(id)
      _events.emit("Number removed")
    }
  }

  fun removeDuplicates() {
    viewModelScope.launch {
      val removed = repo.removeDuplicateNumbers(uiState.value.phoneEntries)
      if (removed > 0) {
        _events.emit("Removed $removed duplicate entries")
      } else {
        _events.emit("No duplicates found")
      }
    }
  }

  fun deleteInvalidNumbers() {
    viewModelScope.launch {
      repo.deleteAllInvalidNumbers()
      _events.emit("Removed invalid entries")
    }
  }

  fun resetUnfinishedToPending() {
    viewModelScope.launch {
      repo.resetUnfinishedToPending()
      _events.emit("Unfinished numbers reset to Pending")
    }
  }

  fun parseImportUri(uri: Uri, displayName: String, countryCode: String) {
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
      _importSourceLabel.value = displayName
      _lastImportSummary.value = null
      _importPreviewRows.value = PhoneNumberUtils.parseNumbersFromText(text, countryCode)
    }
  }

  fun parsePastedText(text: String, countryCode: String) {
    _importSourceLabel.value = "Pasted Batch"
    _lastImportSummary.value = null
    _importPreviewRows.value = PhoneNumberUtils.parseNumbersFromText(text, countryCode)
  }

  fun clearImportPreview() {
    _importPreviewRows.value = emptyList()
    _importSourceLabel.value = ""
    _lastImportSummary.value = null
  }

  fun commitImport(deduplicate: Boolean) {
    val rows = _importPreviewRows.value
    if (rows.isEmpty()) return
    viewModelScope.launch {
      val summary = repo.importNumbers(rows, deduplicate = deduplicate)
      _lastImportSummary.value = summary
      _importPreviewRows.value = emptyList()
      _events.emit(
        "Imported ${summary.addedValidCount} valid, ${summary.addedInvalidCount} invalid (${summary.skippedDuplicatesCount} duplicates skipped)"
      )
    }
  }

  fun openOfficialWhatsApp(packageName: String? = null): Boolean {
    refreshSystemStatus()
    val pkg =
      packageName
        ?: uiState.value.whatsAppStatus.selectedPackage?.packageName
        ?: WhatsAppDetector.PACKAGE_WHATSAPP
    val launched = WhatsAppDetector.launchOfficialWhatsApp(app, pkg)
    if (!launched) {
      viewModelScope.launch {
        _events.emit("Official WhatsApp is not installed on this device")
      }
    }
    return launched
  }

  fun saveConfirmedTargetGroup(title: String, packageName: String, adminConfirmed: Boolean) {
    val cleaned = title.trim()
    if (cleaned.isEmpty()) {
      viewModelScope.launch { _events.emit("Please enter the visible WhatsApp group title") }
      return
    }
    if (!adminConfirmed) {
      viewModelScope.launch {
        _events.emit("Confirm that you are an authorized administrator of \"$cleaned\"")
      }
      return
    }
    viewModelScope.launch {
      repo.saveConfirmedTargetGroup(
        groupTitle = cleaned,
        packageName = packageName,
        adminConfirmed = true,
      )
      _events.emit("Target group \"$cleaned\" confirmed and saved locally")
    }
  }

  fun clearTargetGroup() {
    viewModelScope.launch {
      repo.clearTargetGroup()
      _events.emit("Target group cleared")
    }
  }

  fun startGuidedOperation(): Boolean {
    refreshSystemStatus()
    val state = uiState.value
    if (!state.whatsAppStatus.isInstalled) {
      viewModelScope.launch {
        _events.emit("Official WhatsApp is not installed. Install WhatsApp first.")
      }
      return false
    }
    if (!state.networkStatus.isOnline) {
      viewModelScope.launch {
        _events.emit("Offline Mode: Internet connection is required to add group members.")
      }
      return false
    }
    val group = state.activeTargetGroup
    if (group == null || !group.isConfirmedByUser || !group.isAdminConfirmed) {
      viewModelScope.launch {
        _events.emit("Select and confirm a target WhatsApp group with admin permission first.")
      }
      return false
    }
    if (state.metrics.pendingNumbers == 0) {
      viewModelScope.launch {
        _events.emit("No pending valid phone numbers to process.")
      }
      return false
    }
    GroupOperationService.sendAction(app, GroupOperationService.ACTION_START)
    return true
  }

  fun confirmGroupOpenedInWhatsApp() {
    GroupOperationService.sendAction(app, GroupOperationService.ACTION_CONFIRM_GROUP)
  }

  fun pauseOperation() {
    GroupOperationService.sendAction(app, GroupOperationService.ACTION_PAUSE)
  }

  fun resumeOperation() {
    refreshSystemStatus()
    if (!uiState.value.networkStatus.isOnline) {
      viewModelScope.launch {
        _events.emit("Cannot resume while offline. Connect to Wi-Fi or mobile data.")
      }
      return
    }
    GroupOperationService.sendAction(app, GroupOperationService.ACTION_RESUME)
  }

  fun stopOperation() {
    GroupOperationService.sendAction(app, GroupOperationService.ACTION_STOP)
  }

  fun recordStepOutcome(entryId: Long, status: OperationStatus, reason: String? = null) {
    GroupOperationService.recordOutcome(app, entryId, status, reason)
  }

  fun copyAndLaunchWhatsApp(phoneNumber: String) {
    WhatsAppDetector.copyToClipboard(app, "WhatsApp Member Number", phoneNumber)
    val pkg =
      uiState.value.activeTargetGroup?.packageName
        ?: uiState.value.whatsAppStatus.selectedPackage?.packageName
        ?: WhatsAppDetector.PACKAGE_WHATSAPP
    val launched = WhatsAppDetector.launchOfficialWhatsApp(app, pkg)
    viewModelScope.launch {
      if (launched) {
        _events.emit("Copied $phoneNumber and opened WhatsApp")
      } else {
        _events.emit("Copied $phoneNumber · WhatsApp package not found")
      }
    }
  }

  fun saveContactInDeviceAddressBook(phoneNumber: String, label: String) {
    val ok = WhatsAppDetector.launchSaveContactIntent(app, phoneNumber, label)
    if (!ok) {
      viewModelScope.launch { _events.emit("No Contacts app available to insert contact") }
    }
  }

  fun updateDefaultCountryCode(code: String) {
    viewModelScope.launch { prefs.setDefaultCountryCode(code) }
  }

  fun updatePreferredWhatsAppPackage(pkg: String) {
    viewModelScope.launch {
      prefs.setPreferredWhatsAppPackage(pkg)
      _whatsAppStatus.value = WhatsAppDetector.inspectInstalledWhatsApp(app, pkg)
    }
  }

  fun updateStepPacing(seconds: Int) {
    viewModelScope.launch { prefs.setStepPacingSeconds(seconds) }
  }

  fun updateDarkTheme(enabled: Boolean) {
    viewModelScope.launch { prefs.setDarkThemeEnabled(enabled) }
  }

  fun updateCopyNumberAuto(enabled: Boolean) {
    viewModelScope.launch { prefs.setCopyNumberAutomatically(enabled) }
  }

  fun wipeAllLocalData() {
    viewModelScope.launch {
      GroupOperationService.sendAction(app, GroupOperationService.ACTION_STOP)
      repo.wipeAllLocalData()
      prefs.clearAllPreferences()
      clearImportPreview()
      _events.emit("All local numbers, target groups, logs, and settings deleted")
    }
  }

  private data class BaseDataBundle(
    val entries: List<PhoneEntryEntity>,
    val activeGroup: TargetGroupEntity?,
    val recentGroups: List<TargetGroupEntity>,
    val logs: List<OperationLogEntity>,
    val session: OperationSessionEntity?,
  )

  private data class SystemBundle(
    val settings: UserSettings,
    val network: NetworkStatus,
    val wa: WhatsAppInstallStatus,
  )

  private data class TransientBundle(
    val preview: List<ParsedImportRow>,
    val sourceLabel: String,
    val summary: ImportBatchSummary?,
    val filter: OperationStatus?,
    val query: String,
  )
}
