package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PhoneEntryDao {
  @Query("SELECT * FROM phone_entries ORDER BY createdAt DESC, id DESC")
  fun observeAll(): Flow<List<PhoneEntryEntity>>

  @Query("SELECT * FROM phone_entries WHERE isValid = 1 AND status = 'PENDING' ORDER BY id ASC")
  suspend fun getPendingValidEntries(): List<PhoneEntryEntity>

  @Query("SELECT * FROM phone_entries WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): PhoneEntryEntity?

  @Query("SELECT normalizedNumber FROM phone_entries WHERE isValid = 1")
  suspend fun getAllValidNormalizedNumbers(): List<String>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entry: PhoneEntryEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(entries: List<PhoneEntryEntity>)

  @Update
  suspend fun update(entry: PhoneEntryEntity)

  @Query("DELETE FROM phone_entries WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM phone_entries WHERE isValid = 0")
  suspend fun deleteAllInvalid()

  @Query("DELETE FROM phone_entries WHERE id IN (:ids)")
  suspend fun deleteByIds(ids: List<Long>)

  @Query(
    "UPDATE phone_entries SET status = 'PENDING', lastFailureReason = NULL, updatedAt = :timestamp WHERE isValid = 1 AND status != 'SUCCESSFULLY_ADDED'"
  )
  suspend fun resetUnfinishedToPending(timestamp: Long = System.currentTimeMillis())

  @Query("DELETE FROM phone_entries")
  suspend fun deleteAll()
}

@Dao
interface TargetGroupDao {
  @Query("SELECT * FROM target_groups WHERE isActive = 1 ORDER BY confirmedAt DESC LIMIT 1")
  fun observeActiveGroup(): Flow<TargetGroupEntity?>

  @Query("SELECT * FROM target_groups ORDER BY confirmedAt DESC")
  fun observeRecentGroups(): Flow<List<TargetGroupEntity>>

  @Query("SELECT * FROM target_groups WHERE isActive = 1 ORDER BY confirmedAt DESC LIMIT 1")
  suspend fun getActiveGroup(): TargetGroupEntity?

  @Query("UPDATE target_groups SET isActive = 0")
  suspend fun deactivateAll()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(group: TargetGroupEntity): Long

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
