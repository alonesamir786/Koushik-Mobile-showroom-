package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [UserEntity::class, AttendanceEntity::class],
  version = 2,
  exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun userDao(): UserDao
  abstract fun attendanceDao(): AttendanceDao

  companion object {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE attendance ADD COLUMN checkInSynced INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE attendance ADD COLUMN checkOutSynced INTEGER NOT NULL DEFAULT 1")
      }
    }

    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase =
      INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          AppDatabase::class.java,
          "koushik_mobile_attendance.db"
        ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
      }
  }
}
