package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import java.io.FileInputStream
import java.io.IOException

/**
 * Local device-only loopback VPN firewall.
 * Routes ONLY chambered apps that are NOT currently in the foreground into a local drop tunnel,
 * preventing background network polling without root and without slowing down non-chambered apps.
 */
class ChamberVpnService : VpnService() {
  private var vpnInterface: ParcelFileDescriptor? = null
  private var drainThread: Thread? = null
  private var currentAllowedSet: Set<String> = emptySet()
  private var currentModeActive: Boolean = false

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        shutdownTunnel()
        ChamberMonitorEngine.setVpnRunning(false, error = null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_START,
      ACTION_UPDATE_RULES -> {
        val blockedList =
          intent.getStringArrayListExtra(EXTRA_BLOCKED_PACKAGES)?.toSet() ?: emptySet()
        val forceReset = intent.getBooleanExtra(EXTRA_FORCE_RESET, false)
        startForegroundSafe(buildNotification(blockedList.size))
        applyTunnelPackages(blockedList, forceReset = forceReset)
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
      Log.w(TAG, "Unable to promote VPN service to foreground: ${e.message}")
    }
  }

  private fun applyTunnelPackages(blockedPackages: Set<String>, forceReset: Boolean) {
    val filtered = blockedPackages.filter { it != packageName }.toSet()

    // Skip unnecessary rebuilds unless requested or the isolated set actually changed
    if (!forceReset && currentModeActive && vpnInterface != null && filtered == currentAllowedSet) {
      return
    }

    val effectiveTargets = filtered.ifEmpty { setOf(packageName) }

    // Try seamless handoff first; if establish() returns null, release old fd and retry once
    var newInterface = tryEstablish(effectiveTargets)
    if (newInterface == null && vpnInterface != null) {
      shutdownTunnel()
      newInterface = tryEstablish(effectiveTargets)
    }

    if (newInterface == null) {
      val msg =
        "Android refused to start the local VPN tunnel. Grant VPN permission in Zified or disable any other active VPN."
      Log.e(TAG, msg)
      ChamberMonitorEngine.setVpnRunning(false, error = msg)
      updateNotification(0, errorText = "VPN permission needed")
      return
    }

    val previous = vpnInterface
    val previousDrain = drainThread

    vpnInterface = newInterface
    currentAllowedSet = filtered
    currentModeActive = true

    previousDrain?.interrupt()
    try {
      previous?.close()
    } catch (_: IOException) {
      // Already closed
    }

    startDrainLoop(newInterface)
    ChamberMonitorEngine.update {
      it.copy(
        isVpnRunning = true,
        vpnEstablishError = null,
        blockedPackagesNow = filtered,
      )
    }
    updateNotification(filtered.size, errorText = null)
  }

  private fun tryEstablish(targetPackages: Set<String>): ParcelFileDescriptor? {
    return try {
      val builder =
        Builder()
          .setSession("Zified Firewall")
          .setMtu(1500)
          .addAddress("10.120.0.1", 32)
          .addRoute("0.0.0.0", 0)
          .addDnsServer("10.120.0.2")
          .addAddress("fd00:120::1", 128)
          .addRoute("::", 0)
          .setBlocking(true)

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        builder.setMetered(false)
      }

      var addedAny = false
      for (pkg in targetPackages) {
        try {
          builder.addAllowedApplication(pkg)
          addedAny = true
        } catch (e: Exception) {
          Log.w(TAG, "Skipped invalid package in VPN builder ($pkg): ${e.message}")
        }
      }

      if (!addedAny) {
        builder.addAllowedApplication(packageName)
      }

      builder.establish()
    } catch (e: Exception) {
      Log.e(TAG, "Failed to establish local VPN sinkhole: ${e.message}")
      null
    }
  }

  private fun startDrainLoop(fd: ParcelFileDescriptor) {
    val thread =
      Thread(
        {
          val buffer = ByteArray(32767)
          var lastNotifUpdate = 0L
          try {
            FileInputStream(fd.fileDescriptor).use { input ->
              while (!Thread.currentThread().isInterrupted) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) {
                  ChamberMonitorEngine.recordDroppedPacket(read)
                  val now = System.currentTimeMillis()
                  if (now - lastNotifUpdate > 2000L) {
                    lastNotifUpdate = now
                    updateNotification(currentAllowedSet.size, errorText = null)
                  }
                }
              }
            }
          } catch (_: IOException) {
            // Normal on tunnel close/rebuild
          } catch (_: Exception) {
            // Ignore shutdown interruption
          }
        },
        "Zified-VpnDrain",
      )
    thread.isDaemon = true
    drainThread = thread
    thread.start()
  }

  private fun shutdownTunnel() {
    drainThread?.interrupt()
    drainThread = null
    try {
      vpnInterface?.close()
    } catch (_: IOException) {
      // Ignored
    }
    vpnInterface = null
    currentAllowedSet = emptySet()
    currentModeActive = false
  }

  override fun onRevoke() {
    shutdownTunnel()
    ChamberMonitorEngine.setVpnRunning(
      false,
      error = "VPN tunnel was revoked by Android or replaced by another VPN app.",
    )
    super.onRevoke()
  }

  override fun onDestroy() {
    shutdownTunnel()
    ChamberMonitorEngine.setVpnRunning(false, error = null)
    super.onDestroy()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_vpn_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = getString(R.string.channel_vpn_desc) }
      manager.createNotificationChannel(channel)
    }
  }

  private fun updateNotification(blockedCount: Int, errorText: String?) {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    manager.notify(NOTIFICATION_ID, buildNotification(blockedCount, errorText))
  }

  private fun buildNotification(blockedCount: Int, errorText: String? = null): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, ChamberVpnService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val dropped = ChamberMonitorEngine.liveState.value.droppedPackets
    val body =
      errorText
        ?: if (dropped > 0) {
          "Blocking $blockedCount app(s) • $dropped background pkt(s) dropped"
        } else {
          getString(R.string.notif_vpn_body, blockedCount)
        }

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_chamber)
      .setContentTitle(getString(R.string.notif_vpn_title))
      .setContentText(body)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .addAction(0, getString(R.string.notif_action_stop), stopIntent)
      .build()
  }

  companion object {
    private const val TAG = "ChamberVpnService"
    private const val CHANNEL_ID = "chamber_vpn_channel"
    private const val NOTIFICATION_ID = 2042

    const val ACTION_START = "com.example.action.VPN_START"
    const val ACTION_UPDATE_RULES = "com.example.action.VPN_UPDATE_RULES"
    const val ACTION_STOP = "com.example.action.VPN_STOP"
    const val EXTRA_BLOCKED_PACKAGES = "extra_blocked_packages"
    const val EXTRA_FORCE_RESET = "extra_force_reset"

    fun sendUpdate(context: Context, blockedPackages: Set<String>, forceReset: Boolean = false) {
      val intent =
        Intent(context, ChamberVpnService::class.java).apply {
          action = ACTION_UPDATE_RULES
          putStringArrayListExtra(EXTRA_BLOCKED_PACKAGES, ArrayList(blockedPackages))
          putExtra(EXTRA_FORCE_RESET, forceReset)
        }
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      } catch (e: Exception) {
        ChamberMonitorEngine.setVpnRunning(
          false,
          error = "Could not start firewall service: ${e.message}",
        )
      }
    }

    fun sendStop(context: Context) {
      val intent =
        Intent(context, ChamberVpnService::class.java).apply { action = ACTION_STOP }
      try {
        context.startService(intent)
      } catch (_: Exception) {
        // Not running
      }
    }
  }
}
