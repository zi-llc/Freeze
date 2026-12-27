package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.ContainmentRepository
import com.example.data.local.ChamberDatabase
import com.example.data.local.EnforcementAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Zified Auto Force-Stop Engine.
 * Enabled explicitly by the user under Android Accessibility Settings.
 * - Tracks the active foreground app instantaneously (no 90s UsageStats blind spots).
 * - Immediately severs VPN sockets & triggers automated OS Force Stop (Settings -> Force stop -> OK)
 *   when a chambered app leaves the screen or wakes up in the background.
 * - Steps cleanly through batch Freeze Chamber & Purge All queues and verifies FLAG_STOPPED.
 */
class ZifiedAccessibilityService : AccessibilityService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())
  private lateinit var repository: ContainmentRepository
  private var lastTrackedForegroundPkg: String? = null
  private var leaveDebounceRunnable: Runnable? = null
  private var timeoutCheckRunnable: Runnable? = null

  override fun onServiceConnected() {
    super.onServiceConnected()
    val db = ChamberDatabase.getInstance(applicationContext)
    repository = ContainmentRepository(applicationContext, db.chamberDao())
    ChamberMonitorEngine.setAccessibilityConnected(true)
    startQueueWatchdog()
    serviceScope.launch {
      repository.logEvent(
        pkg = packageName,
        label = "Zified Auto Force-Stop",
        action = EnforcementAction.MONITOR_STARTED,
        detail = "Accessibility auto force-stop engine connected",
      )
    }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    val eventPkg = event.packageName?.toString() ?: return

    // 1. If a Force-Stop queue is actively running, drive Settings -> Force stop -> OK
    if (ForceStopQueueController.isActive()) {
      if (isSettingsPackage(eventPkg)) {
        handleForceStopAutomation()
      }
      return
    }

    // 2. Otherwise track real-time foreground app transitions cleanly
    if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
      if (eventPkg in IGNORED_TRANSIENT_PACKAGES) return
      handleForegroundTransition(eventPkg)
    }
  }

  private fun handleForegroundTransition(newPkg: String) {
    if (newPkg == lastTrackedForegroundPkg) return
    val previousPkg = lastTrackedForegroundPkg
    lastTrackedForegroundPkg = newPkg

    val label = repository.getAppDisplayName(newPkg)
    ChamberMonitorEngine.update {
      it.copy(
        currentForegroundPackage = newPkg,
        currentForegroundLabel = label,
        screenOffLocked = false,
      )
    }

    serviceScope.launch {
      val settings = repository.getSettingsOnce()
      val chamberRules = repository.getChamberAppsOnce()
      val chamberByPkg = chamberRules.associateBy { it.packageName }

      // Cancel pending leave-lock if user returned straight back to the same chambered app
      if (newPkg in chamberByPkg) {
        leaveDebounceRunnable?.let { mainHandler.removeCallbacks(it) }
        repository.recordForegroundVisit(newPkg)
        ChamberMonitorEngine.update { it.copy(activeChamberPackageInView = newPkg) }
        if (settings.vpnFirewallEnabled || ChamberMonitorEngine.liveState.value.isVpnRunning) {
          val blocked =
            chamberRules
              .filter { it.blockBackgroundData && it.packageName != newPkg }
              .map { it.packageName }
              .toSet()
          ChamberVpnService.sendUpdate(applicationContext, blocked, forceReset = true)
        }
        repository.logEvent(
          pkg = newPkg,
          label = label,
          action = EnforcementAction.VPN_DATA_ALLOWED,
          detail = "Opened in view — foreground access permitted",
        )
        return@launch
      }

      // If user just LEFT a chambered app, immediately sever network sockets & schedule OS Force Stop
      if (previousPkg != null && previousPkg in chamberByPkg) {
        val leftRule = chamberByPkg[previousPkg]!!
        ChamberMonitorEngine.update { it.copy(activeChamberPackageInView = null) }

        if (settings.vpnFirewallEnabled || ChamberMonitorEngine.liveState.value.isVpnRunning) {
          val blocked =
            chamberRules
              .filter { it.blockBackgroundData && it.packageName != newPkg }
              .map { it.packageName }
              .toSet()
          // forceReset = true immediately breaks persistent TLS keep-alive sockets (e.g. Snapchat!)
          ChamberVpnService.sendUpdate(applicationContext, blocked, forceReset = true)
        }

        if (leftRule.autoKillOnBackground) {
          repository.executeKillBackgroundProcess(previousPkg)
        }

        if (settings.autoForceStopOnLeave && leftRule.autoKillOnBackground && previousPkg != packageName) {
          leaveDebounceRunnable?.let { mainHandler.removeCallbacks(it) }
          val pending =
            Runnable {
              if (lastTrackedForegroundPkg == previousPkg) return@Runnable
              ForceStopQueueController.enqueue(
                context = applicationContext,
                targets =
                  listOf(
                    ForceStopTarget(
                      packageName = previousPkg,
                      displayName = leftRule.displayName,
                      reason = "Left foreground",
                    )
                  ),
                returnToZifiedOnFinish = false,
              )
            }
          leaveDebounceRunnable = pending
          mainHandler.postDelayed(pending, 1200L)
        }
      }
    }
  }

  private fun handleForceStopAutomation() {
    val target = ForceStopQueueController.currentTarget() ?: return
    val root = rootInActiveWindow ?: return

    when (ForceStopQueueController.currentPhase()) {
      QueuePhase.WAITING_FORCE_STOP_BUTTON -> {
        val forceStopNode = findForceStopButton(root)
        if (forceStopNode != null) {
          if (!forceStopNode.isEnabled) {
            // Button disabled means Android already holds this package in FLAG_STOPPED
            completeCurrentTarget(target, alreadyStopped = true)
          } else {
            val clicked = clickNodeOrParent(forceStopNode)
            if (clicked) {
              ForceStopQueueController.setPhase(QueuePhase.WAITING_CONFIRM_DIALOG)
            }
          }
        }
      }

      QueuePhase.WAITING_CONFIRM_DIALOG -> {
        val confirmNode = findConfirmDialogButton(root)
        if (confirmNode != null && confirmNode.isEnabled) {
          val clicked = clickNodeOrParent(confirmNode)
          if (clicked) {
            ForceStopQueueController.setPhase(QueuePhase.VERIFYING)
            verifyAndAdvance(target)
          }
        }
      }

      QueuePhase.VERIFYING,
      QueuePhase.IDLE -> Unit
    }
  }

  private fun verifyAndAdvance(target: ForceStopTarget) {
    serviceScope.launch {
      delay(320L)
      val stoppedNow = isPackageFlagStopped(target.packageName)
      repository.executeKillBackgroundProcess(target.packageName)
      if (stoppedNow) {
        repository.recordVerifiedForceStop(target.packageName, target.displayName, target.reason)
      } else {
        repository.logEvent(
          pkg = target.packageName,
          label = target.displayName,
          action = EnforcementAction.OS_FORCE_STOP_SKIPPED,
          detail = "Clicked Force Stop (${target.reason}); OS kept package active or protected",
        )
      }
      ForceStopQueueController.markTargetFinished(verifiedStopped = stoppedNow)
      mainHandler.post {
        val next = ForceStopQueueController.advanceNext(applicationContext)
        if (next == null) {
          // Return smoothly to whatever screen the user was on
          performGlobalAction(GLOBAL_ACTION_BACK)
        }
      }
    }
  }

  private fun completeCurrentTarget(target: ForceStopTarget, alreadyStopped: Boolean) {
    serviceScope.launch {
      if (alreadyStopped) {
        repository.logEvent(
          pkg = target.packageName,
          label = target.displayName,
          action = EnforcementAction.OS_FORCE_STOP_SKIPPED,
          detail = "Already OS Force-Stopped (FLAG_STOPPED)",
        )
      } else {
        repository.logEvent(
          pkg = target.packageName,
          label = target.displayName,
          action = EnforcementAction.OS_FORCE_STOP_SKIPPED,
          detail = "Force Stop button unavailable or timed out",
        )
      }
      ForceStopQueueController.markTargetFinished(verifiedStopped = alreadyStopped)
      mainHandler.post {
        val next = ForceStopQueueController.advanceNext(applicationContext)
        if (next == null) {
          performGlobalAction(GLOBAL_ACTION_BACK)
        }
      }
    }
  }

  private fun startQueueWatchdog() {
    timeoutCheckRunnable?.let { mainHandler.removeCallbacks(it) }
    val watchdog =
      object : Runnable {
        override fun run() {
          if (ForceStopQueueController.isActive()) {
            val target = ForceStopQueueController.currentTarget()
            if (target != null && ForceStopQueueController.phaseAgeMs() > 2600L) {
              // Avoid getting stuck if OEM skin lacks a Force Stop button or user switched apps
              val alreadyStopped = isPackageFlagStopped(target.packageName)
              completeCurrentTarget(target, alreadyStopped = alreadyStopped)
            } else if (target != null && ForceStopQueueController.currentPhase() != QueuePhase.VERIFYING) {
              // Re-attempt scanning active window in case content event was coalesced
              handleForceStopAutomation()
            }
          }
          mainHandler.postDelayed(this, 350L)
        }
      }
    timeoutCheckRunnable = watchdog
    mainHandler.postDelayed(watchdog, 350L)
  }

  private fun findForceStopButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    for (viewId in FORCE_STOP_VIEW_IDS) {
      val matches = root.findAccessibilityNodeInfosByViewId(viewId)
      if (!matches.isNullOrEmpty()) {
        val candidate = matches.firstOrNull { node ->
          val text = node.text?.toString()?.lowercase().orEmpty()
          val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
          text.isEmpty() || FORCE_STOP_KEYWORDS.any { text.contains(it) || desc.contains(it) }
        }
        if (candidate != null) return candidate
      }
    }
    return findNodeByTextKeywords(root, FORCE_STOP_KEYWORDS)
  }

  private fun findConfirmDialogButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    val positiveMatches = root.findAccessibilityNodeInfosByViewId("android:id/button1")
    if (!positiveMatches.isNullOrEmpty()) {
      return positiveMatches.first()
    }
    return findNodeByTextKeywords(root, CONFIRM_KEYWORDS)
  }

  private fun findNodeByTextKeywords(
    root: AccessibilityNodeInfo,
    keywords: List<String>,
  ): AccessibilityNodeInfo? {
    for (kw in keywords) {
      val matches = root.findAccessibilityNodeInfosByText(kw)
      if (!matches.isNullOrEmpty()) {
        val clickable = matches.firstOrNull { it.isClickable || it.parent?.isClickable == true }
        if (clickable != null) return clickable
      }
    }
    return null
  }

  private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
    if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
      return true
    }
    var parent = node.parent
    var depth = 0
    while (parent != null && depth < 3) {
      if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
        return true
      }
      parent = parent.parent
      depth++
    }
    return false
  }

  private fun isPackageFlagStopped(pkg: String): Boolean {
    return try {
      val info =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          packageManager.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION") packageManager.getApplicationInfo(pkg, 0)
        }
      (info.flags and ApplicationInfo.FLAG_STOPPED) != 0
    } catch (_: Exception) {
      false
    }
  }

  private fun isSettingsPackage(pkg: String): Boolean {
    return pkg == "com.android.settings" || pkg.contains("settings")
  }

  override fun onInterrupt() {
    // Gracefully yield to user
  }

  override fun onDestroy() {
    leaveDebounceRunnable?.let { mainHandler.removeCallbacks(it) }
    timeoutCheckRunnable?.let { mainHandler.removeCallbacks(it) }
    ChamberMonitorEngine.setAccessibilityConnected(false)
    ForceStopQueueController.abort()
    serviceScope.cancel()
    super.onDestroy()
  }

  companion object {
    private val IGNORED_TRANSIENT_PACKAGES =
      setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
      )

    private val FORCE_STOP_VIEW_IDS =
      listOf(
        "com.android.settings:id/force_stop_button",
        "com.android.settings:id/right_button",
        "com.android.settings:id/button2",
        "com.android.settings:id/button3",
      )

    private val FORCE_STOP_KEYWORDS =
      listOf(
        "force stop",
        "force-stop",
        "forzar detención",
        "forzar detencion",
        "arrêter",
        "forcer l'arrêt",
        "beenden erzwingen",
        "termina",
        "força paragem",
        "παύση",
        "αναγκαστική διακοπή",
      )

    private val CONFIRM_KEYWORDS =
      listOf(
        "ok",
        "force stop",
        "confirm",
        "aceptar",
        "valider",
        "beenden",
      )

    fun isServiceEnabledInSettings(context: Context): Boolean {
      return try {
        val expected = ComponentName(context, ZifiedAccessibilityService::class.java)
        val enabled =
          Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
          ) ?: return false
        enabled
          .split(':')
          .mapNotNull { ComponentName.unflattenFromString(it) }
          .any { it == expected }
      } catch (_: Exception) {
        false
      }
    }
  }
}
