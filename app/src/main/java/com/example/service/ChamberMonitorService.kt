package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ContainmentRepository
import com.example.data.local.ChamberDatabase
import com.example.data.local.EnforcementAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Zified continuous containment monitoring service.
 * Tracks real Android FLAG_STOPPED transitions to catch silent self-restarts immediately,
 * coordinates VPN socket cutoff, and enqueues ZifiedAccessibilityService auto force-stop.
 */
class ChamberMonitorService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var monitorJob: Job? = null
  private lateinit var repository: ContainmentRepository
  private var lastRestartCheckMs: Long = System.currentTimeMillis()
  private var lastKnownForegroundPkg: String? = null
  private var lastActiveChamberPkg: String? = null
  private var lastBlockedSet: Set<String> = emptySet()
  private val lastStoppedSnapshot = mutableMapOf<String, Boolean>()
  private var screenOffReceiverRegistered = false

  private val screenOffReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == Intent.ACTION_SCREEN_OFF) {
          serviceScope.launch {
            val settings = repository.getSettingsOnce()
            ChamberMonitorEngine.update {
              it.copy(screenOffLocked = true, activeChamberPackageInView = null)
            }
            if (settings.aggressiveSweepOnScreenOff) {
              val summary =
                repository.sweepChamberAppsNow(
                  foregroundPackage = null,
                  reason = "Screen-off lockdown",
                )
              ChamberMonitorEngine.update { it.copy(lastSweepSummary = summary) }
              if (settings.vpnFirewallEnabled || ChamberMonitorEngine.liveState.value.isVpnRunning) {
                val blocked =
                  repository
                    .getChamberAppsOnce()
                    .filter { it.blockBackgroundData }
                    .map { it.packageName }
                    .toSet()
                ChamberVpnService.sendUpdate(applicationContext, blocked, forceReset = true)
                lastBlockedSet = blocked
              }
            }
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    val db = ChamberDatabase.getInstance(applicationContext)
    repository = ContainmentRepository(applicationContext, db.chamberDao())
    createNotificationChannel()
    try {
      registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
      screenOffReceiverRegistered = true
    } catch (_: Exception) {
      // Ignored
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        ForceStopQueueController.abort()
        serviceScope.launch {
          repository.updateSettings { it.copy(monitorEnabled = false) }
          repository.logEvent(
            pkg = packageName,
            label = "Zified",
            action = EnforcementAction.MONITOR_STOPPED,
            detail = "Background containment monitor paused by user",
          )
        }
        stopMonitoring()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_SWEEP_NOW -> {
        serviceScope.launch {
          val chamber = repository.getChamberAppsOnce()
          if (ChamberMonitorEngine.isAccessibilityConnected.value && chamber.isNotEmpty()) {
            val awakeTargets =
              chamber
                .filter { !repository.isPackageOsStopped(it.packageName) }
                .map {
                  ForceStopTarget(
                    packageName = it.packageName,
                    displayName = it.displayName,
                    reason = "Notification freeze",
                  )
                }
            if (awakeTargets.isNotEmpty()) {
              ForceStopQueueController.enqueue(
                applicationContext,
                awakeTargets,
                returnToZifiedOnFinish = false,
              )
            }
          }
          val summary = repository.sweepChamberAppsNow(reason = "Notification sweep")
          ChamberMonitorEngine.update { it.copy(lastSweepSummary = summary) }
        }
        return START_STICKY
      }
      ACTION_START,
      null -> {
        startForegroundSafe(buildNotification(0, null))
        startMonitoringLoop()
      }
    }
    return START_STICKY
  }

  private fun startForegroundSafe(notification: Notification) {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
    } catch (e: Exception) {
      Log.w(TAG, "Unable to start foreground notification: ${e.message}")
    }
  }

  private fun startMonitoringLoop() {
    if (monitorJob?.isActive == true) return
    ChamberMonitorEngine.setMonitorRunning(true)

    monitorJob =
      serviceScope.launch {
        repository.updateSettings { it.copy(monitorEnabled = true) }
        repository.logEvent(
          pkg = packageName,
          label = "Zified",
          action = EnforcementAction.MONITOR_STARTED,
          detail =
            if (ChamberMonitorEngine.isAccessibilityConnected.value) {
              "Power monitor armed (Accessibility + FLAG_STOPPED + UsageStats)"
            } else {
              "Monitor armed (FLAG_STOPPED + UsageStats)"
            },
        )
        lastRestartCheckMs = System.currentTimeMillis() - 5_000L

        while (isActive) {
          val settings = repository.getSettingsOnce()
          val chamberRules = repository.getChamberAppsOnce()
          val chamberSet = chamberRules.map { it.packageName }.toSet()

          // Prefer instant foreground app from AccessibilityService when connected
          val a11yLiveFg = ChamberMonitorEngine.liveState.value.currentForegroundPackage
          val fgPkg =
            if (ChamberMonitorEngine.isAccessibilityConnected.value && a11yLiveFg != null) {
              a11yLiveFg
            } else {
              repository.queryCurrentForegroundPackage(fallback = lastKnownForegroundPkg)
            }
          if (fgPkg != null) {
            lastKnownForegroundPkg = fgPkg
          }
          val fgLabel = fgPkg?.let { repository.getAppDisplayName(it) }
          val now = System.currentTimeMillis()

          val activeChamberPkg = fgPkg?.takeIf { it in chamberSet }
          if (activeChamberPkg != lastActiveChamberPkg) {
            if (activeChamberPkg != null) {
              repository.recordForegroundVisit(activeChamberPkg)
            } else if (lastActiveChamberPkg != null && !ChamberMonitorEngine.isAccessibilityConnected.value) {
              // When AccessibilityService isn't active, force VPN socket reset & soft-kill immediately
              val leftPkg = lastActiveChamberPkg!!
              val leftRule = chamberRules.find { it.packageName == leftPkg }
              if (leftRule != null && leftRule.autoKillOnBackground) {
                repository.killSingleAppNow(leftPkg, leftRule.displayName, "Left foreground")
              }
            }
            lastActiveChamberPkg = activeChamberPkg
          }

          val usageRestarts =
            repository.queryBackgroundRestartEvents(
              chamberPackages = chamberSet,
              currentForeground = fgPkg,
              sinceMs = lastRestartCheckMs,
            )
          lastRestartCheckMs = now

          val restartTargetsToFreeze = mutableListOf<ForceStopTarget>()

          for (rule in chamberRules) {
            val stoppedNow = repository.isPackageOsStopped(rule.packageName)
            val wasStopped = lastStoppedSnapshot[rule.packageName]
            lastStoppedSnapshot[rule.packageName] = stoppedNow

            if (rule.packageName == fgPkg) continue

            val wokeFromStopped = wasStopped == true && !stoppedNow
            val hadUsageWake = rule.packageName in usageRestarts

            if (rule.autoKillOnBackground && (wokeFromStopped || hadUsageWake)) {
              val detail =
                if (wokeFromStopped) "App self-restarted (FLAG_STOPPED flipped to AWAKE)"
                else "Background wake/service event detected while out of view"
              repository.recordRestartDetected(rule.packageName, rule.displayName, detail)
              repository.executeKillBackgroundProcess(rule.packageName)
              if (
                settings.autoForceStopOnRestart &&
                  ChamberMonitorEngine.isAccessibilityConnected.value &&
                  !ForceStopQueueController.isActive()
              ) {
                restartTargetsToFreeze.add(
                  ForceStopTarget(
                    packageName = rule.packageName,
                    displayName = rule.displayName,
                    reason = "Self-restart intercepted",
                  )
                )
              }
            }
          }

          if (restartTargetsToFreeze.isNotEmpty() && !ChamberMonitorEngine.liveState.value.screenOffLocked) {
            ForceStopQueueController.enqueue(
              applicationContext,
              restartTargetsToFreeze,
              returnToZifiedOnFinish = false,
            )
          }

          val vpnActive = settings.vpnFirewallEnabled || ChamberMonitorEngine.liveState.value.isVpnRunning
          val blockedNow =
            if (vpnActive) {
              chamberRules
                .filter { it.blockBackgroundData && it.packageName != fgPkg }
                .map { it.packageName }
                .toSet()
            } else {
              emptySet()
            }

          if (settings.vpnFirewallEnabled && blockedNow != lastBlockedSet) {
            ChamberVpnService.sendUpdate(
              applicationContext,
              blockedNow,
              forceReset = blockedNow.size > lastBlockedSet.size,
            )
            lastBlockedSet = blockedNow
          }

          val frozenCount = chamberRules.count { lastStoppedSnapshot[it.packageName] == true }
          ChamberMonitorEngine.update {
            it.copy(
              isMonitorRunning = true,
              currentForegroundPackage = fgPkg,
              currentForegroundLabel = fgLabel,
              activeChamberPackageInView = activeChamberPkg,
              blockedPackagesNow = blockedNow,
              lastPollTimestamp = now,
            )
          }

          val notifManager = getSystemService(NotificationManager::class.java)
          notifManager?.notify(
            NOTIFICATION_ID,
            buildNotification(chamberRules.size, activeChamberPkg, frozenCount),
          )

          delay(settings.pollIntervalMs.coerceIn(750L, 10_000L))
        }
      }
  }

  private fun stopMonitoring() {
    monitorJob?.cancel()
    monitorJob = null
    ChamberMonitorEngine.setMonitorRunning(false)
  }

  override fun onDestroy() {
    stopMonitoring()
    if (screenOffReceiverRegistered) {
      try {
        unregisterReceiver(screenOffReceiver)
      } catch (_: Exception) {
        // Already unregistered
      }
      screenOffReceiverRegistered = false
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = getString(R.string.channel_monitor_desc) }
      manager.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(
    chamberCount: Int,
    activePkgInView: String?,
    frozenCount: Int = 0,
  ): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val sweepIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, ChamberMonitorService::class.java).apply { action = ACTION_SWEEP_NOW },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        2,
        Intent(this, ChamberMonitorService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val dropped = ChamberMonitorEngine.liveState.value.droppedPackets
    val contentText =
      when {
        activePkgInView != null ->
          "In view: ${repository.getAppDisplayName(activePkgInView)} • $frozenCount/$chamberCount frozen"
        chamberCount > 0 ->
          "$frozenCount/$chamberCount frozen • $dropped pkt(s) dropped"
        else -> getString(R.string.notif_monitor_idle, chamberCount)
      }

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_chamber)
      .setContentTitle(getString(R.string.notif_monitor_title))
      .setContentText(contentText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .addAction(0, getString(R.string.notif_action_sweep), sweepIntent)
      .addAction(0, getString(R.string.notif_action_stop), stopIntent)
      .build()
  }

  companion object {
    private const val TAG = "ChamberMonitorService"
    private const val CHANNEL_ID = "chamber_monitor_channel"
    private const val NOTIFICATION_ID = 2041

    const val ACTION_START = "com.example.action.MONITOR_START"
    const val ACTION_STOP = "com.example.action.MONITOR_STOP"
    const val ACTION_SWEEP_NOW = "com.example.action.MONITOR_SWEEP"

    fun start(context: Context) {
      val intent =
        Intent(context, ChamberMonitorService::class.java).apply { action = ACTION_START }
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      } catch (_: Exception) {
        // OS prevented background FGS start
      }
    }

    fun stop(context: Context) {
      val intent =
        Intent(context, ChamberMonitorService::class.java).apply { action = ACTION_STOP }
      try {
        context.startService(intent)
      } catch (_: Exception) {
        // Ignored
      }
    }
  }
}
