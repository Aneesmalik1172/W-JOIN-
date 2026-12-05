package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PhoneEntryDao {
  @Query("SELECT * FROM phone_entries ORDER BY orderIndex ASC, id ASC")
  fun observeAll(): Flow<List<PhoneEntryEntity>>

  @Query("SELECT * FROM phone_entries WHERE isValid = 1 AND status = 'PENDING' ORDER BY orderIndex ASC, id ASC")
  suspend fun getPendingValidEntries(): List<PhoneEntryEntity>

  @Query("SELECT * FROM phone_entries WHERE isValid = 1 AND status = 'SELECTED' ORDER BY orderIndex ASC, id ASC")
  suspend fun getSelectedEntries(): List<PhoneEntryEntity>

  @Query("SELECT * FROM phone_entries WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): PhoneEntryEntity?

  @Query("SELECT COALESCE(MAX(orderIndex), 0) FROM phone_entries")
  suspend fun getMaxOrderIndex(): Int

  @Query("SELECT normalizedNumber FROM phone_entries WHERE isValid = 1")
  suspend fun getAllValidNormalizedNumbers(): List<String>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(entries: List<PhoneEntryEntity>)

  @Update
  suspend fun update(entry: PhoneEntryEntity)

  @Query("UPDATE phone_entries SET status = 'ADDED', updatedAt = :timestamp WHERE status = 'SELECTED'")
  suspend fun markAllSelectedAsAdded(timestamp: Long = System.currentTimeMillis())

  @Query("UPDATE phone_entries SET status = 'PENDING', lastFailureReason = NULL, updatedAt = :timestamp WHERE isValid = 1 AND status != 'ADDED'")
  suspend fun resetUnaddedToPending(timestamp: Long = System.currentTimeMillis())

  @Query("UPDATE phone_entries SET status = 'PENDING', lastFailureReason = NULL, updatedAt = :timestamp WHERE isValid = 1")
  suspend fun resetAllToPending(timestamp: Long = System.currentTimeMillis())

  @Query("DELETE FROM phone_entries WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM phone_entries")
  suspend fun deleteAll()
}

@Dao
interface TargetGroupDao {
  @Query("SELECT * FROM target_groups WHERE id = 1 LIMIT 1")
  fun observeTargetGroup(): Flow<TargetGroupEntity?>

  @Query("SELECT * FROM target_groups WHERE id = 1 LIMIT 1")
  suspend fun getTargetGroup(): TargetGroupEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(group: TargetGroupEntity)

  @Query("DELETE FROM target_groups")
  suspend fun deleteAll()
}

@Dao
interface OperationLogDao {
  @Query("SELECT * FROM operation_logs ORDER BY timestamp DESC, id DESC")
  fun observeAll(): Flow<List<OperationLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(log: OperationLogEntity): Long

  @Query("DELETE FROM operation_logs")
  suspend fun deleteAll()
}

@Dao
interface OperationSessionDao {
  @Query("SELECT * FROM operation_session WHERE id = 1 LIMIT 1")
  fun observeSession(): Flow<OperationSessionEntity?>

  @Query("SELECT * FROM operation_session WHERE id = 1 LIMIT 1")
  suspend fun getSession(): OperationSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(session: OperationSessionEntity)

  @Query("DELETE FROM operation_session")
  suspend fun deleteAll()
}

@Dao
interface RedeemedKeyDao {
  @Query("SELECT EXISTS(SELECT 1 FROM redeemed_keys WHERE keyToken = :keyToken)")
  suspend fun isKeyRedeemed(keyToken: String): Boolean

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(entity: RedeemedKeyEntity)
}
