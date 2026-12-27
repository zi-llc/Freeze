package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class EnforcementAction {
  BG_KILL_EXECUTED,
  OS_FORCE_STOP_VERIFIED,
  OS_FORCE_STOP_SKIPPED,
  RESTART_DETECTED,
  VPN_DATA_BLOCKED,
  VPN_DATA_ALLOWED,
  VPN_ERROR,
  SWEEP_COMPLETED,
  FORCE_STOP_OPENED,
  MONITOR_STARTED,
  MONITOR_STOPPED,
  RULE_UPDATED,
}

@Entity(tableName = "enforcement_logs")
data class EnforcementLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val packageName: String,
  val appLabel: String,
  val action: EnforcementAction,
  val detail: String,
  val timestamp: Long = System.currentTimeMillis(),
)
