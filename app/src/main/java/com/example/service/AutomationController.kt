package com.example.service

import android.content.Context
import com.example.data.local.AutomationStep
import com.example.data.local.OperationSessionEntity
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.GroupManagerRepository
import com.example.system.WhatsAppDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class LiveAutomationState(
  val isRunning: Boolean = false,
  val isPaused: Boolean = false,
  val step: AutomationStep = AutomationStep.IDLE,
  val resumeStep: AutomationStep = AutomationStep.CLICK_HOME_SEARCH,
  val targetGroupTitle: String = "",
  val targetPackageName: String = WhatsAppDetector.PACKAGE_WHATSAPP,
  val currentEntry: PhoneEntryEntity? = null,
  val currentOrderIndex: Int = 0,
  val processedCount: Int = 0,
  val totalPendingInBatch: Int = 0,
  val stepDelayMs: Long = 650L,
  val creditsRemaining: Int = UserPreferencesRepository.DEFAULT_STARTING_CREDITS,
  val isProMember: Boolean = false,
  val statusMessage: String = "Ready",
)

class AutomationController(
  private val context: Context,
  private val repository: GroupManagerRepository,
  private val preferencesRepository: UserPreferencesRepository? = null,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow(LiveAutomationState())
  val state: StateFlow<LiveAutomationState> = _state.asStateFlow()

  private val _stepDelayMs = MutableStateFlow(650L)
  val stepDelayMs: StateFlow<Long> = _stepDelayMs.asStateFlow()

  @Volatile var pendingQueue: List<PhoneEntryEntity> = emptyList()
    private set

  @Volatile var queueCursor: Int = 0
    private set

  @Volatile var selectedCountInRun: Int = 0
    private set

  @Volatile var activeBatchCap: Int = Int.MAX_VALUE
    private set

  @Volatile private var savedBatchLimit: Int? = null

  init {
    preferencesRepository?.let { prefs ->
      scope.launch {
        prefs.settingsFlow.collectLatest { settings ->
          val clamped =
            settings.stepDelayMs.coerceIn(
              UserPreferencesRepository.MIN_STEP_DELAY_MS,
              UserPreferencesRepository.MAX_STEP_DELAY_MS,
            )
          _stepDelayMs.value = clamped
          _state.value =
            _state.value.copy(
              stepDelayMs = clamped,
              creditsRemaining = settings.creditsBalance,
              isProMember = settings.isProMember,
            )
        }
      }
    }
  }

  fun setStepDelayMs(delayMs: Long) {
    val clamped =
      delayMs.coerceIn(
        UserPreferencesRepository.MIN_STEP_DELAY_MS,
        UserPreferencesRepository.MAX_STEP_DELAY_MS,
      )
    _stepDelayMs.value = clamped
    _state.value = _state.value.copy(stepDelayMs = clamped)
    preferencesRepository?.let { prefs -> scope.launch { prefs.setStepDelayMs(clamped) } }
  }

  fun hydrateFromDatabase() {
    scope.launch {
      val s = repository.getSession() ?: return@launch
      val step = runCatching { AutomationStep.valueOf(s.stepName) }.getOrDefault(AutomationStep.IDLE)
      val nextPending = repository.getPendingValidEntries().firstOrNull()
      val activeStep = if (s.isRunning) AutomationStep.STOPPED else step
      _state.value =
        _state.value.copy(
          isRunning = false,
          isPaused = s.isPaused,
          step = activeStep,
          resumeStep =
            if (activeStep in resumableSteps) activeStep else AutomationStep.TYPE_MEMBER_NUMBER,
          targetGroupTitle = s.targetGroupTitle,
          targetPackageName = s.targetPackageName,
          currentEntry = nextPending,
          currentOrderIndex = nextPending?.orderIndex ?: s.currentOrderIndex,
          processedCount = s.processedCount,
          totalPendingInBatch = s.totalInBatch,
          statusMessage = s.statusMessage,
        )
    }
  }

  suspend fun startFromBeginning(
    groupTitle: String,
    packageName: String,
    batchLimit: Int? = null,
  ): Result<Unit> {
    if (groupTitle.isBlank()) {
      return Result.failure(IllegalStateException("Please enter the WhatsApp group name first."))
    }
    val credits = preferencesRepository?.getCreditsBalance() ?: _state.value.creditsRemaining
    if (credits <= 0) {
      return Result.failure(
        IllegalStateException("0 credits left. Purchase a Credit / PRO key via WhatsApp Support.")
      )
    }
    repository.resetAllToPending()
    val pending = repository.getPendingValidEntries()
    if (pending.isEmpty()) {
      return Result.failure(IllegalStateException("No valid numbers in your list."))
    }

    pendingQueue = pending
    queueCursor = 0
    selectedCountInRun = 0
    val cleanUserLimit = batchLimit?.takeIf { it > 0 }
    savedBatchLimit = cleanUserLimit
    val userCap = cleanUserLimit ?: Int.MAX_VALUE
    val effectiveBatchCap = minOf(pending.size, credits, userCap)
    activeBatchCap = effectiveBatchCap

    val first = pending.first()
    val cleanTitle = groupTitle.trim()

    val newState =
      LiveAutomationState(
        isRunning = true,
        isPaused = false,
        step = AutomationStep.CLICK_HOME_SEARCH,
        resumeStep = AutomationStep.CLICK_HOME_SEARCH,
        targetGroupTitle = cleanTitle,
        targetPackageName = packageName,
        currentEntry = first,
        currentOrderIndex = first.orderIndex,
        processedCount = 0,
        totalPendingInBatch = effectiveBatchCap,
        stepDelayMs = _stepDelayMs.value,
        creditsRemaining = credits,
        isProMember = _state.value.isProMember,
        statusMessage = "Starting from #1 (Max $effectiveBatchCap · $credits credits)...",
      )
    _state.value = newState
    persistSession(newState)

    FloatingControlService.start(context)
    val launched = WhatsAppDetector.launchOfficialWhatsApp(context, packageName)
    if (!launched) {
      stopWithError("Could not launch WhatsApp ($packageName)")
      return Result.failure(IllegalStateException("WhatsApp launch failed"))
    }
    WhatsAppAccessibilityService.instance?.nudge()
    return Result.success(Unit)
  }

  suspend fun resumeFromPaused(
    groupTitleOverride: String? = null,
    packageNameOverride: String? = null,
    batchLimit: Int? = null,
  ): Result<Unit> {
    val cur = _state.value
    val savedGroup = repository.getTargetGroup()
    val groupTitle =
      groupTitleOverride?.trim()?.takeIf { it.isNotBlank() }
        ?: cur.targetGroupTitle.takeIf { it.isNotBlank() }
        ?: savedGroup?.groupTitle.orEmpty()
    val packageName =
      packageNameOverride?.takeIf { it.isNotBlank() }
        ?: cur.targetPackageName.takeIf { it.isNotBlank() }
        ?: savedGroup?.packageName
        ?: WhatsAppDetector.PACKAGE_WHATSAPP

    if (groupTitle.isBlank()) {
      return Result.failure(IllegalStateException("Please enter the WhatsApp group name first."))
    }

    val pending = repository.getPendingValidEntries()
    val selectedSoFar = repository.getSelectedEntries().size
    val credits = preferencesRepository?.getCreditsBalance() ?: cur.creditsRemaining

    if (pending.isEmpty() && selectedSoFar == 0) {
      return Result.failure(
        IllegalStateException("All numbers finished. Tap Restart #1 to run again.")
      )
    }
    if (credits <= 0 && selectedSoFar == 0) {
      return Result.failure(
        IllegalStateException("0 credits left. Purchase a Credit / PRO key via WhatsApp Support.")
      )
    }

    val effectiveUserLimit =
      if (batchLimit != null) {
        val clean = batchLimit.takeIf { it > 0 }
        savedBatchLimit = clean
        clean
      } else {
        savedBatchLimit
      }
    val remainingUserCap =
      if (effectiveUserLimit != null) (effectiveUserLimit - selectedSoFar).coerceAtLeast(0)
      else Int.MAX_VALUE
    val remainingCap = minOf(pending.size, credits.coerceAtLeast(0), remainingUserCap)
    val totalInBatch = selectedSoFar + remainingCap

    pendingQueue = pending
    queueCursor = 0
    selectedCountInRun = selectedSoFar
    activeBatchCap = totalInBatch

    val reachedLimit = pending.isEmpty() || credits <= 0 || selectedSoFar >= activeBatchCap
    val resumeTargetStep =
      when {
        reachedLimit && selectedSoFar > 0 -> AutomationStep.CLICK_CONFIRM_ADD
        cur.resumeStep in resumableSteps -> cur.resumeStep
        else -> AutomationStep.CLICK_HOME_SEARCH
      }

    val nextEntry = if (!reachedLimit) pending.firstOrNull() else null
    val processedSoFar =
      if (cur.totalPendingInBatch > 0 && cur.processedCount > 0) cur.processedCount
      else selectedSoFar

    val newState =
      LiveAutomationState(
        isRunning = true,
        isPaused = false,
        step = resumeTargetStep,
        resumeStep = resumeTargetStep,
        targetGroupTitle = groupTitle,
        targetPackageName = packageName,
        currentEntry = nextEntry,
        currentOrderIndex = nextEntry?.orderIndex ?: cur.currentOrderIndex,
        processedCount = processedSoFar,
        totalPendingInBatch = totalInBatch,
        stepDelayMs = _stepDelayMs.value,
        creditsRemaining = credits,
        isProMember = cur.isProMember,
        statusMessage =
          if (nextEntry != null) "Resuming from #${nextEntry.orderIndex}: ${nextEntry.normalizedNumber}"
          else "Limit reached ($selectedSoFar selected) · Confirming Add Members...",
      )
    _state.value = newState
    persistSession(newState)

    FloatingControlService.start(context)
    val service = WhatsAppAccessibilityService.instance
    val alreadyInWhatsApp = service?.isWhatsAppCurrentlyVisible() == true
    if (!alreadyInWhatsApp) {
      val brought = WhatsAppDetector.bringWhatsAppToFront(context, packageName)
      if (!brought) {
        stopWithError("Could not open WhatsApp ($packageName)")
        return Result.failure(IllegalStateException("WhatsApp launch failed"))
      }
    }
    service?.nudge()
    return Result.success(Unit)
  }

  fun resumeFromOverlay() {
    scope.launch { resumeFromPaused(batchLimit = savedBatchLimit) }
  }

  fun restartFromOverlay() {
    scope.launch {
      val s = _state.value
      val savedGroup = repository.getTargetGroup()
      val group = s.targetGroupTitle.ifBlank { savedGroup?.groupTitle.orEmpty() }
      val pkg =
        s.targetPackageName.ifBlank {
          savedGroup?.packageName ?: WhatsAppDetector.PACKAGE_WHATSAPP
        }
      startFromBeginning(group, pkg, batchLimit = savedBatchLimit)
    }
  }

  fun updateStep(step: AutomationStep, message: String) {
    val cur = _state.value
    if (
      !cur.isRunning &&
        step != AutomationStep.COMPLETED &&
        step != AutomationStep.STOPPED &&
        step != AutomationStep.ERROR
    ) {
      return
    }
    val nextResume = if (step in resumableSteps) step else cur.resumeStep
    val updated = cur.copy(step = step, resumeStep = nextResume, statusMessage = message)
    _state.value = updated
    scope.launch { persistSession(updated) }
  }

  fun stopAutomation(byUser: Boolean = true) {
    val cur = _state.value
    val nextEntry = pendingQueue.getOrNull(queueCursor) ?: cur.currentEntry
    val orderIdx = nextEntry?.orderIndex ?: cur.currentOrderIndex
    val savedResumeStep = if (cur.step in resumableSteps) cur.step else cur.resumeStep
    val updated =
      cur.copy(
        isRunning = false,
        isPaused = true,
        step = AutomationStep.STOPPED,
        resumeStep = savedResumeStep,
        currentEntry = nextEntry,
        currentOrderIndex = orderIdx,
        statusMessage =
          if (byUser) "Paused at #$orderIdx · Resume #$orderIdx or Restart #1"
          else cur.statusMessage,
      )
    _state.value = updated
    scope.launch { persistSession(updated) }
  }

  fun stopWithError(errorMessage: String) {
    val cur = _state.value
    val savedResumeStep = if (cur.step in resumableSteps) cur.step else cur.resumeStep
    val updated =
      cur.copy(
        isRunning = false,
        isPaused = true,
        step = AutomationStep.ERROR,
        resumeStep = savedResumeStep,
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

    var creditsAfter = cur.creditsRemaining
    if (status == OperationStatus.SELECTED) {
      selectedCountInRun++
      creditsAfter =
        preferencesRepository?.deductOneCredit() ?: (cur.creditsRemaining - 1).coerceAtLeast(0)
    }

    queueCursor++
    val nextProcessed = cur.processedCount + 1
    val nextEntry = pendingQueue.getOrNull(queueCursor)
    val canContinue = nextEntry != null && creditsAfter > 0 && selectedCountInRun < activeBatchCap

    return if (canContinue) {
      val updated =
        cur.copy(
          step = AutomationStep.TYPE_MEMBER_NUMBER,
          resumeStep = AutomationStep.TYPE_MEMBER_NUMBER,
          currentEntry = nextEntry,
          currentOrderIndex = nextEntry!!.orderIndex,
          processedCount = nextProcessed,
          creditsRemaining = creditsAfter,
          statusMessage = "Next #${nextEntry.orderIndex}: ${nextEntry.normalizedNumber} ($creditsAfter cr left)",
        )
      _state.value = updated
      persistSession(updated)
      true
    } else {
      val reasonMsg =
        when {
          nextEntry != null && creditsAfter <= 0 ->
            "Credit limit reached ($selectedCountInRun selected). Tapping Add Members..."
          nextEntry != null && selectedCountInRun >= activeBatchCap ->
            "Batch limit ($activeBatchCap) reached! Tapping Add Members..."
          else ->
            "All selected! Tapping green Add button..."
        }
      val updated =
        cur.copy(
          step = AutomationStep.CLICK_CONFIRM_ADD,
          resumeStep = AutomationStep.CLICK_CONFIRM_ADD,
          currentEntry = null,
          processedCount = nextProcessed,
          creditsRemaining = creditsAfter,
          statusMessage = reasonMsg,
        )
      _state.value = updated
      persistSession(updated)
      false
    }
  }

  internal fun seedBatchQueueForTest(
    pending: List<PhoneEntryEntity>,
    credits: Int,
    batchLimit: Int?,
    groupTitle: String = "Test Group",
  ) {
    pendingQueue = pending
    queueCursor = 0
    selectedCountInRun = 0
    val userCap = batchLimit?.takeIf { it > 0 } ?: Int.MAX_VALUE
    activeBatchCap = minOf(pending.size, credits, userCap)
    _state.value =
      LiveAutomationState(
        isRunning = true,
        step = AutomationStep.TYPE_MEMBER_NUMBER,
        targetGroupTitle = groupTitle,
        currentEntry = pending.firstOrNull(),
        currentOrderIndex = pending.firstOrNull()?.orderIndex ?: 0,
        totalPendingInBatch = activeBatchCap,
        creditsRemaining = credits,
      )
  }

  suspend fun finishBatchConfirmed() {
    val cur = _state.value
    val committedCount = repository.commitAllSelectedAsAdded(cur.targetGroupTitle)
    val totalAdded = maxOf(committedCount, selectedCountInRun)
    val creditsAfter = preferencesRepository?.getCreditsBalance() ?: cur.creditsRemaining
    val doneState =
      cur.copy(
        isRunning = false,
        isPaused = false,
        step = AutomationStep.COMPLETED,
        resumeStep = AutomationStep.CLICK_HOME_SEARCH,
        currentEntry = null,
        creditsRemaining = creditsAfter,
        statusMessage =
          "Added $totalAdded member(s) to \"${cur.targetGroupTitle}\" · $creditsAfter credits left.",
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

  companion object {
    private val resumableSteps =
      setOf(
        AutomationStep.CLICK_HOME_SEARCH,
        AutomationStep.TYPE_GROUP_NAME,
        AutomationStep.OPEN_GROUP_CHAT,
        AutomationStep.CLICK_THREE_DOT_MENU,
        AutomationStep.CLICK_ADD_MEMBERS,
        AutomationStep.OPEN_MEMBER_SEARCH,
        AutomationStep.TYPE_MEMBER_NUMBER,
        AutomationStep.SELECT_MEMBER_CIRCLE,
        AutomationStep.CLICK_CONFIRM_ADD,
      )
  }
}
