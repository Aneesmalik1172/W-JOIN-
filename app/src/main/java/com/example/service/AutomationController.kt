package com.example.service

import android.content.Context
import com.example.data.local.AutomationStep
import com.example.data.local.OperationSessionEntity
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.data.repository.GroupManagerRepository
import com.example.system.WhatsAppDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LiveAutomationState(
  val isRunning: Boolean = false,
  val isPaused: Boolean = false,
  val step: AutomationStep = AutomationStep.IDLE,
  val targetGroupTitle: String = "",
  val targetPackageName: String = WhatsAppDetector.PACKAGE_WHATSAPP,
  val currentEntry: PhoneEntryEntity? = null,
  val currentOrderIndex: Int = 0,
  val processedCount: Int = 0,
  val totalPendingInBatch: Int = 0,
  val statusMessage: String = "Ready",
)

class AutomationController(
  private val context: Context,
  private val repository: GroupManagerRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow(LiveAutomationState())
  val state: StateFlow<LiveAutomationState> = _state.asStateFlow()

  @Volatile var pendingQueue: List<PhoneEntryEntity> = emptyList()
    private set

  @Volatile var queueCursor: Int = 0
    private set

  @Volatile var selectedCountInRun: Int = 0
    private set

  fun hydrateFromDatabase() {
    scope.launch {
      val s = repository.getSession() ?: return@launch
      val step = runCatching { AutomationStep.valueOf(s.stepName) }.getOrDefault(AutomationStep.IDLE)
      _state.value =
        LiveAutomationState(
          isRunning = false,
          isPaused = s.isPaused,
          step = if (s.isRunning) AutomationStep.STOPPED else step,
          targetGroupTitle = s.targetGroupTitle,
          targetPackageName = s.targetPackageName,
          currentOrderIndex = s.currentOrderIndex,
          processedCount = s.processedCount,
          totalPendingInBatch = s.totalInBatch,
          statusMessage = s.statusMessage,
        )
    }
  }

  suspend fun startOrResume(
    groupTitle: String,
    packageName: String,
    resumeFromSaved: Boolean,
  ): Result<Unit> {
    val pending = repository.getPendingValidEntries()
    if (pending.isEmpty()) {
      return Result.failure(IllegalStateException("No pending valid numbers in your list."))
    }
    if (groupTitle.isBlank()) {
      return Result.failure(IllegalStateException("Please enter the WhatsApp group name first."))
    }

    pendingQueue = pending
    queueCursor = 0
    selectedCountInRun = 0
    val first = pending.first()

    val startMessage =
      if (resumeFromSaved) "Resuming from #${first.orderIndex}: ${first.normalizedNumber}"
      else "Opening WhatsApp for \"$groupTitle\"..."

    val nextStep = AutomationStep.CLICK_HOME_SEARCH
    val newState =
      LiveAutomationState(
        isRunning = true,
        isPaused = false,
        step = nextStep,
        targetGroupTitle = groupTitle.trim(),
        targetPackageName = packageName,
        currentEntry = first,
        currentOrderIndex = first.orderIndex,
        processedCount = 0,
        totalPendingInBatch = pending.size,
        statusMessage = startMessage,
      )
    _state.value = newState
    persistSession(newState)

    FloatingControlService.start(context)
    val launched = WhatsAppDetector.launchOfficialWhatsApp(context, packageName)
    if (!launched) {
      stopWithError("Could not launch WhatsApp ($packageName)")
      return Result.failure(IllegalStateException("WhatsApp launch failed"))
    }
    return Result.success(Unit)
  }

  fun resumeFromOverlay() {
    scope.launch {
      val s = _state.value
      val group = s.targetGroupTitle.ifBlank { repository.getTargetGroup()?.groupTitle.orEmpty() }
      val pkg = s.targetPackageName.ifBlank {
        repository.getTargetGroup()?.packageName ?: WhatsAppDetector.PACKAGE_WHATSAPP
      }
      startOrResume(group, pkg, resumeFromSaved = true)
    }
  }

  fun updateStep(step: AutomationStep, message: String) {
    val cur = _state.value
    if (!cur.isRunning && step != AutomationStep.COMPLETED && step != AutomationStep.STOPPED && step != AutomationStep.ERROR) {
      return
    }
    val updated = cur.copy(step = step, statusMessage = message)
    _state.value = updated
    scope.launch { persistSession(updated) }
  }

  fun stopAutomation(byUser: Boolean = true) {
    val cur = _state.value
    val nextEntry = pendingQueue.getOrNull(queueCursor) ?: cur.currentEntry
    val orderIdx = nextEntry?.orderIndex ?: cur.currentOrderIndex
    val updated =
      cur.copy(
        isRunning = false,
        isPaused = true,
        step = AutomationStep.STOPPED,
        currentEntry = nextEntry,
        currentOrderIndex = orderIdx,
        statusMessage =
          if (byUser) "Stopped at #$orderIdx · Tap Start to resume"
          else cur.statusMessage,
      )
    _state.value = updated
    scope.launch { persistSession(updated) }
  }

  fun stopWithError(errorMessage: String) {
    val cur = _state.value
    val updated =
      cur.copy(
        isRunning = false,
        isPaused = true,
        step = AutomationStep.ERROR,
        statusMessage = errorMessage,
      )
    _state.value = updated
    scope.launch { persistSession(updated) }
  }

  suspend fun recordCurrentNumberResult(
    status: OperationStatus,
    reason: String? = null,
  ): Boolean {
    val cur = _state.value
    val entry = pendingQueue.getOrNull(queueCursor) ?: return false

    repository.markEntryOutcome(
      entry = entry,
      groupTitle = cur.targetGroupTitle,
      status = status,
      reason = reason,
    )
    if (status == OperationStatus.SELECTED) {
      selectedCountInRun++
    }

    queueCursor++
    val nextProcessed = cur.processedCount + 1
    val nextEntry = pendingQueue.getOrNull(queueCursor)

    return if (nextEntry != null) {
      val updated =
        cur.copy(
          step = AutomationStep.TYPE_MEMBER_NUMBER,
          currentEntry = nextEntry,
          currentOrderIndex = nextEntry.orderIndex,
          processedCount = nextProcessed,
          statusMessage = "Next #${nextEntry.orderIndex}: ${nextEntry.normalizedNumber}",
        )
      _state.value = updated
      persistSession(updated)
      true
    } else {
      val updated =
        cur.copy(
          step = AutomationStep.CLICK_CONFIRM_ADD,
          currentEntry = null,
          processedCount = nextProcessed,
          statusMessage = "Confirming Add Members in WhatsApp...",
        )
      _state.value = updated
      persistSession(updated)
      false
    }
  }

  suspend fun finishBatchConfirmed() {
    val cur = _state.value
    repository.commitAllSelectedAsAdded(cur.targetGroupTitle)
    val doneState =
      cur.copy(
        isRunning = false,
        isPaused = false,
        step = AutomationStep.COMPLETED,
        currentEntry = null,
        statusMessage = "Completed! Added $selectedCountInRun member(s) to \"${cur.targetGroupTitle}\".",
      )
    _state.value = doneState
    persistSession(doneState)
  }

  private suspend fun persistSession(s: LiveAutomationState) {
    repository.upsertSession(
      OperationSessionEntity(
        id = 1,
        isRunning = s.isRunning,
        isPaused = s.isPaused,
        stepName = s.step.name,
        targetGroupTitle = s.targetGroupTitle,
        targetPackageName = s.targetPackageName,
        currentEntryId = s.currentEntry?.id,
        currentPhoneNumber = s.currentEntry?.normalizedNumber,
        currentOrderIndex = s.currentOrderIndex,
        processedCount = s.processedCount,
        totalInBatch = s.totalPendingInBatch,
        statusMessage = s.statusMessage,
        updatedAt = System.currentTimeMillis(),
      )
    )
  }
}
