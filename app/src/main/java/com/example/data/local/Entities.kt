package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

class RoomConverters {
  @TypeConverter
  fun fromOperationStatus(status: OperationStatus): String = status.name

  @TypeConverter
  fun toOperationStatus(value: String): OperationStatus =
    runCatching { OperationStatus.valueOf(value) }.getOrDefault(OperationStatus.PENDING)
}

@Entity(tableName = "phone_entries")
data class PhoneEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val orderIndex: Int = 0,
  val rawInput: String,
  val normalizedNumber: String,
  val isValid: Boolean = true,
  val validationError: String? = null,
  val status: OperationStatus = OperationStatus.PENDING,
  val lastFailureReason: String? = null,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "target_groups")
data class TargetGroupEntity(
  @PrimaryKey val id: Int = 1,
  val groupTitle: String,
  val packageName: String = "com.whatsapp",
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "operation_logs")
data class OperationLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val phoneNumber: String,
  val groupTitle: String,
  val status: OperationStatus,
  val reason: String? = null,
  val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "operation_session")
data class OperationSessionEntity(
  @PrimaryKey val id: Int = 1,
  val isRunning: Boolean = false,
  val isPaused: Boolean = false,
  val stepName: String = AutomationStep.IDLE.name,
  val targetGroupTitle: String = "",
  val targetPackageName: String = "com.whatsapp",
  val currentEntryId: Long? = null,
  val currentPhoneNumber: String? = null,
  val currentOrderIndex: Int = 0,
  val processedCount: Int = 0,
  val totalInBatch: Int = 0,
  val statusMessage: String = "Ready to start",
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "redeemed_keys")
data class RedeemedKeyEntity(
  @PrimaryKey val keyToken: String,
  val grantedCredits: Int,
  val grantedPro: Boolean,
  val redeemedAt: Long = System.currentTimeMillis(),
)
