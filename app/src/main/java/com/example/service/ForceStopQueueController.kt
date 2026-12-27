package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.example.MainActivity
import java.util.ArrayDeque

data class ForceStopTarget(
  val packageName: String,
  val displayName: String,
  val reason: String,
)

enum class QueuePhase {
  IDLE,
  WAITING_FORCE_STOP_BUTTON,
  WAITING_CONFIRM_DIALOG,
  VERIFYING,
}

/**
 * Coordinates sequential real OS Force-Stop execution through ZifiedAccessibilityService.
 * Never targets Zified itself, android, or com.android.settings.
 */
object ForceStopQueueController {
  private val lock = Any()
  private val queue: ArrayDeque<ForceStopTarget> = ArrayDeque()
  private var currentTarget: ForceStopTarget? = null
  private var phase: QueuePhase = QueuePhase.IDLE
  private var phaseStartedAt: Long = 0L
  private var totalCount: Int = 0
  private var completedCount: Int = 0
  private var verifiedCount: Int = 0
  private var skippedCount: Int = 0
  private var returnToAppOnFinish: Boolean = false

  fun isActive(): Boolean = synchronized(lock) { currentTarget != null || queue.isNotEmpty() }

  fun currentPhase(): QueuePhase = synchronized(lock) { phase }

  fun currentTarget(): ForceStopTarget? = synchronized(lock) { currentTarget }

  fun phaseAgeMs(): Long = synchronized(lock) { System.currentTimeMillis() - phaseStartedAt }

  fun enqueue(
    context: Context,
    targets: List<ForceStopTarget>,
    returnToZifiedOnFinish: Boolean,
  ): Int {
    val safeTargets =
      targets.filter {
        it.packageName != context.packageName &&
          it.packageName != "android" &&
          it.packageName != "com.android.settings"
      }
    if (safeTargets.isEmpty()) return 0

    var shouldStartNext = false
    synchronized(lock) {
      val existing = queue.map { it.packageName }.toMutableSet()
      currentTarget?.packageName?.let { existing.add(it) }
      var added = 0
      for (t in safeTargets) {
        if (existing.add(t.packageName)) {
          queue.addLast(t)
          added++
        }
      }
      if (added == 0) return 0
      if (currentTarget == null) {
        totalCount = queue.size
        completedCount = 0
        verifiedCount = 0
        skippedCount = 0
        returnToAppOnFinish = returnToZifiedOnFinish
        shouldStartNext = true
      } else {
        totalCount += added
        if (returnToZifiedOnFinish) {
          returnToAppOnFinish = true
        }
      }
      publishSnapshotLocked()
    }

    if (shouldStartNext) {
      advanceNext(context)
    }
    return safeTargets.size
  }

  fun advanceNext(context: Context): ForceStopTarget? {
    val next: ForceStopTarget?
    val shouldReturnToZified: Boolean
    synchronized(lock) {
      next = queue.pollFirst()
      currentTarget = next
      if (next == null) {
        phase = QueuePhase.IDLE
        shouldReturnToZified = returnToAppOnFinish
        publishSnapshotLocked()
      } else {
        phase = QueuePhase.WAITING_FORCE_STOP_BUTTON
        phaseStartedAt = System.currentTimeMillis()
        shouldReturnToZified = false
        publishSnapshotLocked()
      }
    }

    if (next != null) {
      openAppInfo(context, next.packageName)
    } else if (shouldReturnToZified) {
      try {
        context.startActivity(
          Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
          }
        )
      } catch (_: Exception) {
        // Ignored
      }
    }
    return next
  }

  fun setPhase(newPhase: QueuePhase) {
    synchronized(lock) {
      phase = newPhase
      phaseStartedAt = System.currentTimeMillis()
    }
  }

  fun markTargetFinished(verifiedStopped: Boolean) {
    synchronized(lock) {
      completedCount++
      if (verifiedStopped) verifiedCount++ else skippedCount++
      publishSnapshotLocked()
    }
  }

  fun abort() {
    synchronized(lock) {
      queue.clear()
      currentTarget = null
      phase = QueuePhase.IDLE
      totalCount = 0
      completedCount = 0
      verifiedCount = 0
      skippedCount = 0
      returnToAppOnFinish = false
      publishSnapshotLocked()
    }
  }

  private fun openAppInfo(context: Context, pkg: String) {
    try {
      val intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", pkg, null)
          addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
              Intent.FLAG_ACTIVITY_CLEAR_TASK or
              Intent.FLAG_ACTIVITY_NO_ANIMATION or
              Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
          )
        }
      context.startActivity(intent)
    } catch (_: Exception) {
      markTargetFinished(verifiedStopped = false)
      advanceNext(context)
    }
  }

  private fun publishSnapshotLocked() {
    ChamberMonitorEngine.setQueueSnapshot(
      ForceStopQueueSnapshot(
        isActive = currentTarget != null || queue.isNotEmpty(),
        currentPackage = currentTarget?.packageName,
        currentLabel = currentTarget?.displayName,
        completedCount = completedCount,
        totalCount = totalCount,
        verifiedFrozenCount = verifiedCount,
        skippedCount = skippedCount,
        returnToAppOnFinish = returnToAppOnFinish,
      )
    )
  }
}
