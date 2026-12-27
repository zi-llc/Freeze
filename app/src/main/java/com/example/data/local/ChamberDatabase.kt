package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [MonitoredAppEntity::class, EnforcementLogEntity::class, ChamberSettingsEntity::class],
  version = 2,
  exportSchema = false,
)
abstract class ChamberDatabase : RoomDatabase() {
  abstract fun chamberDao(): ChamberDao

  companion object {
    @Volatile private var INSTANCE: ChamberDatabase? = null

    fun getInstance(context: Context): ChamberDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                ChamberDatabase::class.java,
                "freeze_chamber.db",
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
