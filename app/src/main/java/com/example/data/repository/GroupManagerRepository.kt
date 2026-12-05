package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.OperationLogEntity
import com.example.data.local.OperationSessionEntity
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.data.local.SessionState
import com.example.data.local.TargetGroupEntity
import com.example.domain.ParsedImportRow
import com.example.domain.PhoneNumberUtils
import kotlinx.coroutines.flow.Flow

data class ImportBatchSummary(
  val addedValidCount: Int,
  val addedInvalidCount: Int,
  val skippedDuplicatesCount: Int,
)

class GroupManagerRepository(private val db: AppDatabase) {

  private val phoneDao = db.phoneEntryDao()
  private val groupDao = db.targetGroupDao()
  private val logDao = db.operationLogDao()
  private val sessionDao = db.operationSessionDao()

  val allPhoneEntries: Flow<List<PhoneEntryEntity>> = phoneDao.observeAll()
  val activeTargetGroup: Flow<TargetGroupEntity?> = groupDao.observeActiveGroup()
  val recentTargetGroups: Flow<List<TargetGroupEntity>> = groupDao.observeRecentGroups()
  val allOperationLogs: Flow<List<OperationLogEntity>> = logDao.observeAll()
  val operationSession: Flow<OperationSessionEntity?> = sessionDao.observeSession()

  suspend fun addManualNumber(
    rawInput: String,
    label: String,
    defaultCountryCode: String,
    skipIfDuplicate: Boolean = true,
  ): Result<PhoneEntryEntity> {
    val validation = PhoneNumberUtils.validateAndNormalize(rawInput, defaultCountryCode)
    if (skipIfDuplicate && validation.isValid) {
      val existing = phoneDao.getAllValidNormalizedNumbers()
      if (existing.contains(validation.normalizedNumber)) {
        return Result.failure(
          IllegalStateException("Number ${validation.normalizedNumber} is already in your list")
        )
      }
    }
    val now = System.currentTimeMillis()
    val entity =
      PhoneEntryEntity(
        rawInput = rawInput.trim(),
        normalizedNumber = validation.normalizedNumber,
        displayLabel = label.trim(),
        countryCode = validation.countryCode,
        isValid = validation.isValid,
        validationError = validation.errorReason,
        status = if (validation.isValid) OperationStatus.PENDING else OperationStatus.FAILED,
        lastFailureReason = validation.errorReason,
        createdAt = now,
        updatedAt = now,
      )
    val id = phoneDao.insert(entity)
    return Result.success(entity.copy(id = id))
  }

  suspend fun updateNumber(
    existing: PhoneEntryEntity,
    newRawInput: String,
    newLabel: String,
    defaultCountryCode: String,
  ) {
    val validation = PhoneNumberUtils.validateAndNormalize(newRawInput, defaultCountryCode)
    val now = System.currentTimeMillis()
    val updated =
      existing.copy(
        rawInput = newRawInput.trim(),
        normalizedNumber = validation.normalizedNumber,
        displayLabel = newLabel.trim(),
        countryCode = validation.countryCode,
        isValid = validation.isValid,
        validationError = validation.errorReason,
        status =
          if (!validation.isValid) OperationStatus.FAILED
          else if (existing.status == OperationStatus.FAILED && existing.validationError != null)
            OperationStatus.PENDING
          else existing.status,
        lastFailureReason = if (!validation.isValid) validation.errorReason else null,
        updatedAt = now,
      )
    phoneDao.update(updated)
  }

  suspend fun importNumbers(
    rows: List<ParsedImportRow>,
    deduplicate: Boolean = true,
  ): ImportBatchSummary {
    val existingValid =
      if (deduplicate) phoneDao.getAllValidNormalizedNumbers().toMutableSet() else mutableSetOf()
    val now = System.currentTimeMillis()
    val toInsert = mutableListOf<PhoneEntryEntity>()
    var addedValid = 0
    var addedInvalid = 0
    var skippedDuplicates = 0

    for (row in rows) {
      val v = row.validation
      if (v.isValid && deduplicate && existingValid.contains(v.normalizedNumber)) {
        skippedDuplicates++
        continue
      }
      if (v.isValid) {
        existingValid.add(v.normalizedNumber)
        addedValid++
      } else {
        addedInvalid++
      }
      toInsert.add(
        PhoneEntryEntity(
          rawInput = row.rawInput.trim(),
          normalizedNumber = v.normalizedNumber,
          displayLabel = row.label.trim(),
          countryCode = v.countryCode,
          isValid = v.isValid,
          validationError = v.errorReason,
          status = if (v.isValid) OperationStatus.PENDING else OperationStatus.FAILED,
          lastFailureReason = v.errorReason,
          createdAt = now,
          updatedAt = now,
        )
      )
    }

    if (toInsert.isNotEmpty()) {
      phoneDao.insertAll(toInsert)
    }
    return ImportBatchSummary(addedValid, addedInvalid, skippedDuplicates)
  }

  suspend fun removeDuplicateNumbers(currentEntries: List<PhoneEntryEntity>): Int {
    val seen = mutableSetOf<String>()
    val duplicateIds = mutableListOf<Long>()
    // Keep oldest valid entry; delete newer duplicates
    for (entry in currentEntries.sortedBy { it.id }) {
      val key = if (entry.isValid) entry.normalizedNumber else entry.rawInput.trim()
      if (!seen.add(key)) {
        duplicateIds.add(entry.id)
      }
    }
    if (duplicateIds.isNotEmpty()) {
      phoneDao.deleteByIds(duplicateIds)
    }
    return duplicateIds.size
  }

  suspend fun deleteNumber(id: Long) = phoneDao.deleteById(id)

  suspend fun deleteAllInvalidNumbers() = phoneDao.deleteAllInvalid()

  suspend fun resetUnfinishedToPending() = phoneDao.resetUnfinishedToPending()

  suspend fun saveConfirmedTargetGroup(
    groupTitle: String,
    packageName: String,
    adminConfirmed: Boolean,
    confirmationMethod: String = "MANUAL_USER_CONFIRMED",
  ) {
    db.withTransaction {
      groupDao.deactivateAll()
      groupDao.insert(
        TargetGroupEntity(
          groupTitle = groupTitle.trim(),
          packageName = packageName,
          confirmationMethod = confirmationMethod,
          isConfirmedByUser = true,
          isAdminConfirmed = adminConfirmed,
          confirmedAt = System.currentTimeMillis(),
          isActive = true,
        )
      )
    }
  }

  suspend fun clearTargetGroup() {
    groupDao.deactivateAll()
  }

  suspend fun getPendingValidEntries(): List<PhoneEntryEntity> = phoneDao.getPendingValidEntries()

  suspend fun getEntryById(id: Long): PhoneEntryEntity? = phoneDao.getById(id)

  suspend fun getActiveTargetGroup(): TargetGroupEntity? = groupDao.getActiveGroup()

  suspend fun getSessionSnapshot(): OperationSessionEntity? = sessionDao.getSession()

  suspend fun upsertSession(session: OperationSessionEntity) = sessionDao.upsert(session)

  suspend fun markInterruptedIfWasRunning() {
    val current = sessionDao.getSession() ?: return
    if (
      current.sessionState == SessionState.RUNNING.name ||
        current.sessionState == SessionState.AWAITING_MEMBER_CONFIRM.name
    ) {
      sessionDao.upsert(
        current.copy(
          sessionState = SessionState.INTERRUPTED.name,
          lastError = "Session interrupted (process stopped or restarted). Resume to continue.",
          updatedAt = System.currentTimeMillis(),
        )
      )
    }
  }

  suspend fun recordMemberOutcome(
    entry: PhoneEntryEntity,
    groupTitle: String,
    newStatus: OperationStatus,
    reason: String? = null,
  ) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      phoneDao.update(
        entry.copy(
          status = newStatus,
          lastFailureReason = reason,
          updatedAt = now,
        )
      )
      logDao.insert(
        OperationLogEntity(
          phoneEntryId = entry.id,
          phoneNumber = entry.normalizedNumber.ifEmpty { entry.rawInput },
          groupTitle = groupTitle,
          status = newStatus,
          reason = reason,
          timestamp = now,
        )
      )
    }
  }

  suspend fun wipeAllLocalData() {
    db.withTransaction {
      phoneDao.deleteAll()
      groupDao.deleteAll()
      logDao.deleteAll()
      sessionDao.deleteAll()
    }
  }
}
