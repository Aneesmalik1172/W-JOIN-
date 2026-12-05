package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationStep
import com.example.data.local.OperationLogEntity
import com.example.data.local.OperationSessionEntity
import com.example.data.local.OperationStatus
import com.example.data.local.PhoneEntryEntity
import com.example.data.local.TargetGroupEntity
import com.example.domain.PhoneNumberUtils
import kotlinx.coroutines.flow.Flow

data class ArrangeResult(
  val addedValidCount: Int,
  val invalidCount: Int,
  val duplicateSkippedCount: Int,
)

class GroupManagerRepository(private val db: AppDatabase) {

  private val phoneDao = db.phoneEntryDao()
  private val groupDao = db.targetGroupDao()
  private val logDao = db.operationLogDao()
  private val sessionDao = db.operationSessionDao()
  private val redeemedKeyDao = db.redeemedKeyDao()

  val allPhoneEntries: Flow<List<PhoneEntryEntity>> = phoneDao.observeAll()
  val targetGroup: Flow<TargetGroupEntity?> = groupDao.observeTargetGroup()
  val allOperationLogs: Flow<List<OperationLogEntity>> = logDao.observeAll()
  val operationSession: Flow<OperationSessionEntity?> = sessionDao.observeSession()

  suspend fun pasteAndArrangeNumbers(
    rawBatchText: String,
    defaultCountryCode: String,
    replaceExisting: Boolean = false,
  ): ArrangeResult {
    val parsed = PhoneNumberUtils.parseNumbersFromText(rawBatchText, defaultCountryCode)
    val now = System.currentTimeMillis()

    return db.withTransaction {
      if (replaceExisting) {
        phoneDao.deleteAll()
      }
      val existingValid = phoneDao.getAllValidNormalizedNumbers().toMutableSet()
      var nextOrder = phoneDao.getMaxOrderIndex() + 1

      val toInsert = mutableListOf<PhoneEntryEntity>()
      var validAdded = 0
      var invalidAdded = 0
      var skippedDup = 0

      for (row in parsed) {
        val v = row.validation
        if (v.isValid && existingValid.contains(v.normalizedNumber)) {
          skippedDup++
          continue
        }
        if (v.isValid) {
          existingValid.add(v.normalizedNumber)
          validAdded++
        } else {
          invalidAdded++
        }
        toInsert.add(
          PhoneEntryEntity(
            orderIndex = nextOrder++,
            rawInput = row.rawInput,
            normalizedNumber = v.normalizedNumber,
            isValid = v.isValid,
            validationError = v.errorReason,
            status = if (v.isValid) OperationStatus.PENDING else OperationStatus.FAILED,
            lastFailureReason = v.errorReason,
            updatedAt = now,
          )
        )
      }

      if (toInsert.isNotEmpty()) {
        phoneDao.insertAll(toInsert)
      }
      ArrangeResult(validAdded, invalidAdded, skippedDup)
    }
  }

  suspend fun deleteNumber(id: Long) = phoneDao.deleteById(id)

  suspend fun clearAllNumbers() {
    phoneDao.deleteAll()
  }

  suspend fun resetUnaddedToPending() {
    phoneDao.resetUnaddedToPending()
  }

  suspend fun resetAllToPending() {
    phoneDao.resetAllToPending()
  }

  suspend fun saveTargetGroup(groupTitle: String, packageName: String) {
    groupDao.upsert(
      TargetGroupEntity(
        id = 1,
        groupTitle = groupTitle.trim(),
        packageName = packageName,
        updatedAt = System.currentTimeMillis(),
      )
    )
  }

  suspend fun getTargetGroup(): TargetGroupEntity? = groupDao.getTargetGroup()

  suspend fun getPendingValidEntries(): List<PhoneEntryEntity> = phoneDao.getPendingValidEntries()

  suspend fun getEntryById(id: Long): PhoneEntryEntity? = phoneDao.getById(id)

  suspend fun getSession(): OperationSessionEntity? = sessionDao.getSession()

  suspend fun upsertSession(session: OperationSessionEntity) = sessionDao.upsert(session)

  suspend fun markEntryOutcome(
    entry: PhoneEntryEntity,
    groupTitle: String,
    status: OperationStatus,
    reason: String? = null,
  ) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      phoneDao.update(
        entry.copy(
          status = status,
          lastFailureReason = reason,
          updatedAt = now,
        )
      )
      logDao.insert(
        OperationLogEntity(
          phoneNumber = entry.normalizedNumber.ifEmpty { entry.rawInput },
          groupTitle = groupTitle,
          status = status,
          reason = reason,
          timestamp = now,
        )
      )
    }
  }

  suspend fun getSelectedEntries(): List<PhoneEntryEntity> = phoneDao.getSelectedEntries()

  suspend fun commitAllSelectedAsAdded(groupTitle: String): Int {
    val now = System.currentTimeMillis()
    return db.withTransaction {
      val selected = phoneDao.getSelectedEntries()
      phoneDao.markAllSelectedAsAdded(now)
      for (entry in selected) {
        logDao.insert(
          OperationLogEntity(
            phoneNumber = entry.normalizedNumber.ifEmpty { entry.rawInput },
            groupTitle = groupTitle,
            status = OperationStatus.ADDED,
            reason = "Confirmed Add Members in WhatsApp",
            timestamp = now,
          )
        )
      }
      selected.size
    }
  }

  suspend fun markPausedOnStartupIfNeeded() {
    val s = sessionDao.getSession() ?: return
    if (s.isRunning) {
      sessionDao.upsert(
        s.copy(
          isRunning = false,
          isPaused = true,
          stepName = AutomationStep.STOPPED.name,
          statusMessage = "Paused at #${s.currentOrderIndex}. Tap Start to resume.",
          updatedAt = System.currentTimeMillis(),
        )
      )
    }
  }

  suspend fun isKeyRedeemed(keyToken: String): Boolean = redeemedKeyDao.isKeyRedeemed(keyToken)

  suspend fun markKeyRedeemed(keyToken: String, grantedCredits: Int, grantedPro: Boolean) {
    redeemedKeyDao.insert(
      com.example.data.local.RedeemedKeyEntity(
        keyToken = keyToken,
        grantedCredits = grantedCredits,
        grantedPro = grantedPro,
      )
    )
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
