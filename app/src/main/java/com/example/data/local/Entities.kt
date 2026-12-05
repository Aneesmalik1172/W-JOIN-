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
  val rawInput: String,
  val normalizedNumber: String,
  val displayLabel: String = "",
  val countryCode: String = "",
  val isValid: Boolean = true,
  val validationError: String? = null,
  val status: OperationStatus = OperationStatus.PENDING,
  val lastFailureReason: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "target_groups")
data class TargetGroupEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val groupTitle: String,
  val packageName: String = "com.whatsapp",
  val confirmationMethod: String = "MANUAL_USER_CONFIRMED",
  val isConfirmedByUser: Boolean = false,
  val isAdminConfirmed: Boolean = false,
  val confirmedAt: Long = System.currentTimeMillis(),
  val isActive: Boolean = true,
)

@Entity(tableName = "operation_logs")
data class OperationLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val phoneEntryId: Long,
  val phoneNumber: String,
  val groupTitle: String,
  val status: OperationStatus,
  val reason: String? = null,
  val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "operation_session")
data class OperationSessionEntity(
  @PrimaryKey val id: Int = 1,
  val sessionState: String = SessionState.IDLE.name,
  val targetGroupTitle: String = "",
  val currentEntryId: Long? = null,
  val currentPhoneNumber: String? = null,
  val processedCount: Int = 0,
  val totalInBatch: Int = 0,
  val lastError: String? = null,
  val updatedAt: Long = System.currentTimeMillis(),
)
