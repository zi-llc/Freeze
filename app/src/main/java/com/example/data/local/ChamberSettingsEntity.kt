package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chamber_settings")
data class ChamberSettingsEntity(
  @PrimaryKey val id: Int = 1,
  val monitorEnabled: Boolean = false,
  val vpnFirewallEnabled: Boolean = false,
  val autoForceStopOnLeave: Boolean = true,
  val autoForceStopOnRestart: Boolean = true,
  val autoStartOnBoot: Boolean = false,
  val aggressiveSweepOnScreenOff: Boolean = true,
  val pollIntervalMs: Long = 1000L,
  val includeSystemAppsInPurge: Boolean = true,
  val totalKills: Int = 0,
  val lastSweepAt: Long? = null,
  val lastSweepKilledCount: Int = 0,
)
