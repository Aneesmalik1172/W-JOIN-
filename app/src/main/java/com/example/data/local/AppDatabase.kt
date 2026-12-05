package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities =
    [
      PhoneEntryEntity::class,
      TargetGroupEntity::class,
      OperationLogEntity::class,
      OperationSessionEntity::class,
      RedeemedKeyEntity::class,
    ],
  version = 3,
  exportSchema = false,
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun phoneEntryDao(): PhoneEntryDao

  abstract fun targetGroupDao(): TargetGroupDao

  abstract fun operationLogDao(): OperationLogDao

  abstract fun operationSessionDao(): OperationSessionDao

  abstract fun redeemedKeyDao(): RedeemedKeyDao

  companion object {
    @Volatile private var INSTANCE: AppDatabase? = null

    private val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `redeemed_keys` (
              `keyToken` TEXT NOT NULL,
              `grantedCredits` INTEGER NOT NULL,
              `grantedPro` INTEGER NOT NULL,
              `redeemedAt` INTEGER NOT NULL,
              PRIMARY KEY(`keyToken`)
            )
            """.trimIndent()
          )
        }
      }

    fun getInstance(context: Context): AppDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "groupflow_admin.db",
              )
              .addMigrations(MIGRATION_2_3)
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
