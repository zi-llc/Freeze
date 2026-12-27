package com.example.service

import com.example.data.model.MonitorLiveState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ForceStopQueueSnapshot(
  val isActive: Boolean = false,
  val currentPackage: String? = null,
  val currentLabel: String? = null,
  val completedCount: Int = 0,
  val totalCount: Int = 0,
  val verifiedFrozenCount: Int = 0,
  val skippedCount: Int = 0,
  val returnToAppOnFinish: Boolean = false,
)

/**
 * Shared in-process state bus connecting ZifiedAccessibilityService,
 * ChamberMonitorService, ChamberVpnService, and UI ViewModel.
 */
object ChamberMonitorEngine {
  private val _liveState = MutableStateFlow(MonitorLiveState())
  val liveState: StateFlow<MonitorLiveState> = _liveState.asStateFlow()

  private val _isAccessibilityConnected = MutableStateFlow(false)
  val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

  private val _queueSnapshot = MutableStateFlow(ForceStopQueueSnapshot())
  val queueSnapshot: StateFlow<ForceStopQueueSnapshot> = _queueSnapshot.asStateFlow()

  fun update(transform: (MonitorLiveState) -> MonitorLiveState) {
    _liveState.update(transform)
  }

  fun setMonitorRunning(running: Boolean) {
    _liveState.update {
      if (running) it.copy(isMonitorRunning = true)
      else it.copy(isMonitorRunning = false, activeChamberPackageInView = null)
    }
  }

  fun setVpnRunning(running: Boolean, error: String? = null) {
    _liveState.update {
      if (running) it.copy(isVpnRunning = true, vpnEstablishError = null)
      else it.copy(isVpnRunning = false, vpnEstablishError = error, blockedPackagesNow = emptySet())
    }
  }

  fun setAccessibilityConnected(connected: Boolean) {
    _isAccessibilityConnected.value = connected
  }

  fun setQueueSnapshot(snapshot: ForceStopQueueSnapshot) {
    _queueSnapshot.value = snapshot
  }

  fun recordDroppedPacket(bytes: Int) {
    _liveState.update {
      it.copy(
        droppedPackets = it.droppedPackets + 1L,
        droppedBytes = it.droppedBytes + bytes.toLong(),
      )
    }
  }
}
