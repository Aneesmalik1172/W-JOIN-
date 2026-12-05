package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
  entities =
    [
      PhoneEntryEntity::class,
      TargetGroupEntity::class,
      OperationLogEntity::class,
      OperationSessionEntity::class,
    ],
  version = 1,
  exportSchema = false,
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun phoneEntryDao(): PhoneEntryDao

  abstract fun targetGroupDao(): TargetGroupDao

  abstract fun operationLogDao(): OperationLogDao

  abstract fun operationSessionDao(): OperationSessionDao

  companion object {
    @Volatile private var INSTANCE: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "groupflow_admin.db",
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
