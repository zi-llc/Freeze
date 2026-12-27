package com.example.data.model

import com.example.data.local.ContainmentMode

data class InstalledAppInfo(
  val packageName: String,
  val displayName: String,
  val versionName: String,
  val uid: Int,
  val isSystemApp: Boolean,
  val isLaunchable: Boolean,
  val isCoreSystem: Boolean,
  val isOsForceStopped: Boolean,
  val mode: ContainmentMode,
  val blockBackgroundData: Boolean,
  val autoKillOnBackground: Boolean,
  val killCount: Int,
  val lastKilledAt: Long?,
  val lastForegroundAt: Long?,
  val lastUsageTimestamp: Long?,
  val isCurrentlyForeground: Boolean,
  val isDataBlockedNow: Boolean,
)

data class SweepSummary(
  val timestamp: Long,
  val attemptedCount: Int,
  val skippedWhitelistedCount: Int,
  val systemAppsTargeted: Int,
  val userAppsTargeted: Int,
  val stillAwakeCount: Int = 0,
)

data class MonitorLiveState(
  val isMonitorRunning: Boolean = false,
  val isVpnRunning: Boolean = false,
  val vpnEstablishError: String? = null,
  val droppedPackets: Long = 0L,
  val droppedBytes: Long = 0L,
  val currentForegroundPackage: String? = null,
  val currentForegroundLabel: String? = null,
  val blockedPackagesNow: Set<String> = emptySet(),
  val activeChamberPackageInView: String? = null,
  val lastPollTimestamp: Long? = null,
  val lastSweepSummary: SweepSummary? = null,
  val screenOffLocked: Boolean = false,
)
