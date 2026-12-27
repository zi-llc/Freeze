package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ContainmentMode {
  CHAMBER,
  WHITELIST,
  UNMANAGED,
}

@Entity(tableName = "monitored_apps")
data class MonitoredAppEntity(
  @PrimaryKey val packageName: String,
  val displayName: String,
  val isSystemApp: Boolean,
  val mode: ContainmentMode,
  val blockBackgroundData: Boolean = true,
  val autoKillOnBackground: Boolean = true,
  val killCount: Int = 0,
  val lastKilledAt: Long? = null,
  val lastForegroundAt: Long? = null,
  val addedAt: Long = System.currentTimeMillis(),
)
