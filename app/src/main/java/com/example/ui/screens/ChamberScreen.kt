package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DataSaverOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppIconCache
import com.example.data.model.InstalledAppInfo
import com.example.ui.ChamberUiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.PowerEngineSetupCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PurgeCrimson
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TextMuted

@Composable
fun ChamberScreen(
  uiState: ChamberUiState,
  iconCache: AppIconCache,
  onToggleMonitor: () -> Unit,
  onToggleVpn: () -> Unit,
  onFreezeChamber: () -> Unit,
  onAbortQueue: () -> Unit,
  onEnableAccessibility: () -> Unit,
  onGrantUsageAccess: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenAppsTab: () -> Unit,
  onOpenEngineInfo: () -> Unit,
  onSelectApp: (InstalledAppInfo) -> Unit,
  onForceStopApp: (InstalledAppInfo) -> Unit,
  onOpenAppInfo: (InstalledAppInfo) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isArmed = uiState.liveState.isMonitorRunning || uiState.settings.monitorEnabled
  val isVpnActive = uiState.liveState.isVpnRunning

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Brand header row with Zified emblem + Zi LLC attribution
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.zified_icon_fg_1798384853320),
          contentDescription = "Zified logo",
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Zified",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "by Zi LLC • www.zi.gr",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = TextMuted,
          )
        }
      }
    }

    // Hero status card with generated industrial radar artwork
    item {
      ChamberHeroCard(
        isArmed = isArmed,
        isVpnActive = isVpnActive,
        isA11yActive = uiState.isAccessibilityConnected,
        chamberCount = uiState.chamberApps.size,
        frozenCount = uiState.frozenChamberCount,
        droppedPackets = uiState.liveState.droppedPackets,
        onToggleMonitor = onToggleMonitor,
        onToggleVpn = onToggleVpn,
        onOpenEngineInfo = onOpenEngineInfo,
      )
    }

    // Real VPN establish failure error banner (never fails silently!)
    val vpnError = uiState.liveState.vpnEstablishError
    if (vpnError != null) {
      item {
        Surface(
          color = PurgeCrimson.copy(alpha = 0.14f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, PurgeCrimson.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp),
          ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = PurgeCrimson, modifier = Modifier.size(18.dp))
            Text(vpnError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
          }
        }
      }
    }

    // Active automated Force-Stop Queue banner
    if (uiState.queueSnapshot.isActive) {
      item {
        val q = uiState.queueSnapshot
        val progress =
          if (q.totalCount > 0) q.completedCount.toFloat() / q.totalCount.toFloat() else 0f
        Surface(
          color = CryoCyan.copy(alpha = 0.12f),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, CryoCyan.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "FREEZING ${q.currentLabel ?: "APP"} (${q.completedCount}/${q.totalCount})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = CryoCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = onAbortQueue,
                modifier = Modifier.height(48.dp).testTag("abort_queue_button"),
              ) {
                Text("Stop", color = PurgeCrimson)
              }
            }
            LinearProgressIndicator(
              progress = { progress },
              color = CryoCyan,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    }

    // Power engine checklist (Accessibility + VPN + Usage + Alerts)
    item {
      PowerEngineSetupCard(
        isAccessibilityConnected = uiState.isAccessibilityConnected,
        isVpnRunning = isVpnActive,
        droppedPackets = uiState.liveState.droppedPackets,
        hasUsageAccess = uiState.hasUsageAccess,
        hasNotificationPermission = uiState.hasNotificationPermission,
        onEnableAccessibility = onEnableAccessibility,
        onToggleVpn = onToggleVpn,
        onGrantUsageAccess = onGrantUsageAccess,
        onRequestNotifications = onRequestNotifications,
      )
    }

    // Honest KPI readout strip using real OS FLAG_STOPPED + real dropped packets
    item {
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        MetricReadoutCard(
          value = "${uiState.frozenChamberCount}/${uiState.chamberApps.size}",
          label = "Frozen (OS)",
          accent = SafeEmerald,
          modifier = Modifier.weight(1f),
        )
        MetricReadoutCard(
          value = uiState.awakeChamberCount.toString(),
          label = "Awake",
          accent = if (uiState.awakeChamberCount > 0) HazardAmber else TextMuted,
          modifier = Modifier.weight(1f),
        )
        MetricReadoutCard(
          value = uiState.liveState.droppedPackets.toString(),
          label = "Pkts Blocked",
          accent = if (isVpnActive) CryoCyan else TextMuted,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Live foreground tracker readout
    if (uiState.liveState.currentForegroundLabel != null) {
      item {
        val activeChamber = uiState.liveState.activeChamberPackageInView != null
        val accent = if (activeChamber) SafeEmerald else MaterialTheme.colorScheme.onSurfaceVariant
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          border =
            BorderStroke(
              1.dp,
              if (activeChamber) SafeEmerald.copy(alpha = 0.5f)
              else MaterialTheme.colorScheme.outlineVariant,
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Visibility,
              contentDescription = null,
              tint = accent,
              modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  when {
                    activeChamber -> "CHAMBERED APP IN VIEW (ALLOWED)"
                    uiState.isAccessibilityConnected -> "LIVE FOREGROUND (ACCESSIBILITY)"
                    else -> "FOREGROUND (USAGESTATS)"
                  },
                style = MaterialTheme.typography.labelSmall,
                color = accent,
              )
              Text(
                text = uiState.liveState.currentForegroundLabel.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }

    // Chamber section header + Freeze All button
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "Chambered Apps", style = MaterialTheme.typography.titleLarge)
          Text(
            text =
              if (uiState.isAccessibilityConnected) {
                "Auto Force-Stop active • zero background wakeups"
              } else {
                "Enable Auto Force-Stop above to freeze apps to STOPPED"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = onFreezeChamber,
          enabled = uiState.chamberApps.isNotEmpty() && !uiState.isSweeping,
          colors = ButtonDefaults.buttonColors(containerColor = PurgeCrimson),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.height(48.dp).testTag("sweep_chamber_button"),
        ) {
          if (uiState.isSweeping) {
            CircularProgressIndicator(
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onError,
              modifier = Modifier.size(16.dp),
            )
          } else {
            Icon(
              imageVector = Icons.Filled.AcUnit,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          }
          Spacer(Modifier.width(6.dp))
          Text("Freeze All", maxLines = 1)
        }
      }
    }

    if (uiState.chamberApps.isEmpty()) {
      item { EmptyChamberCard(onBrowseApps = onOpenAppsTab) }
    } else {
      items(items = uiState.chamberApps, key = { it.packageName }) { app ->
        ChamberAppRow(
          app = app,
          iconCache = iconCache,
          isVpnRunning = isVpnActive,
          onClick = { onSelectApp(app) },
          onForceStop = { onForceStopApp(app) },
          onOpenInfo = { onOpenAppInfo(app) },
        )
      }
    }
  }
}

@Composable
private fun ChamberHeroCard(
  isArmed: Boolean,
  isVpnActive: Boolean,
  isA11yActive: Boolean,
  chamberCount: Int,
  frozenCount: Int,
  droppedPackets: Long,
  onToggleMonitor: () -> Unit,
  onToggleVpn: () -> Unit,
  onOpenEngineInfo: () -> Unit,
) {
  val fullPower = isA11yActive && isVpnActive && isArmed
  val statusColor by
    animateColorAsState(
      targetValue =
        when {
          fullPower -> SafeEmerald
          isArmed || isVpnActive || isA11yActive -> CryoCyan
          else -> TextMuted
        },
      label = "heroStatusColor",
    )
  val pulseTransition = rememberInfiniteTransition(label = "radarPulse")
  val pulseScale by
    pulseTransition.animateFloat(
      initialValue = 0.9f,
      targetValue = 1.25f,
      animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
      label = "pulseScale",
    )

  Surface(
    shape = RoundedCornerShape(20.dp),
    border =
      BorderStroke(
        1.dp,
        if (fullPower) SafeEmerald.copy(alpha = 0.55f)
        else if (isArmed) CryoCyan.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.outline,
      ),
    color = MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Image(
        painter = painterResource(id = R.drawable.chamber_hero_bg_1798384491872),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alpha = if (isArmed || isVpnActive) 0.72f else 0.35f,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xF00B0E14), Color(0xB80B0E14), Color(0x660B0E14))
              )
            )
      )

      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(16.dp)) {
              if (isArmed || isVpnActive) {
                Box(
                  modifier =
                    Modifier.size(14.dp)
                      .scale(pulseScale)
                      .clip(CircleShape)
                      .background(statusColor.copy(alpha = 0.3f))
                )
              }
              Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
            }
            Text(
              text =
                when {
                  fullPower -> "FULL FREEZE ACTIVE"
                  isArmed -> "MONITOR ARMED"
                  else -> "STANDBY MODE"
                },
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = statusColor,
            )
          }
          IconButton(
            onClick = onOpenEngineInfo,
            modifier = Modifier.testTag("engine_info_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = "Engine details and ADB power commands",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text =
              when {
                fullPower -> "$frozenCount of $chamberCount Frozen"
                isVpnActive -> "Firewall Blocking ($droppedPackets pkts)"
                isArmed -> "Watching $chamberCount App(s)"
                else -> "Chamber Ready"
              },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              when {
                fullPower -> "Auto Force-Stop + VPN Sinkhole + FLAG_STOPPED guard all live"
                !isA11yActive -> "Turn on Auto Force-Stop below so apps actually enter OS STOPPED state"
                else -> "Enable Data Firewall & Arm Monitor for complete background lockdown"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Button(
            onClick = onToggleMonitor,
            colors =
              ButtonDefaults.buttonColors(
                containerColor =
                  if (isArmed) MaterialTheme.colorScheme.surfaceContainerHighest else CryoCyan,
                contentColor =
                  if (isArmed) MaterialTheme.colorScheme.onSurface else Color(0xFF031F26),
              ),
            modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_monitor_button"),
          ) {
            Icon(
              imageVector = if (isArmed) Icons.Filled.Stop else Icons.Filled.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (isArmed) "Disarm" else "Arm Monitor", maxLines = 1)
          }

          OutlinedButton(
            onClick = onToggleVpn,
            border =
              BorderStroke(
                1.dp,
                if (isVpnActive) SafeEmerald else CryoCyan.copy(alpha = 0.6f),
              ),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor =
                  if (isVpnActive) SafeEmerald.copy(alpha = 0.16f) else Color.Transparent,
                contentColor = if (isVpnActive) SafeEmerald else CryoCyan,
              ),
            modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_vpn_button"),
          ) {
            Icon(imageVector = Icons.Filled.VpnLock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (isVpnActive) "Firewall On" else "Firewall Off", maxLines = 1)
          }
        }
      }
    }
  }
}

@Composable
private fun ChamberAppRow(
  app: InstalledAppInfo,
  iconCache: AppIconCache,
  isVpnRunning: Boolean,
  onClick: () -> Unit,
  onForceStop: () -> Unit,
  onOpenInfo: () -> Unit,
) {
  val borderColor =
    when {
      app.isCurrentlyForeground -> CryoCyan.copy(alpha = 0.55f)
      app.isOsForceStopped -> SafeEmerald.copy(alpha = 0.45f)
      else -> HazardAmber.copy(alpha = 0.4f)
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, borderColor),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("chamber_item_${app.packageName}"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
    ) {
      AppIconBadge(app.packageName, app.displayName, iconCache, size = 44.dp)
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = app.displayName,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          when {
            app.isCurrentlyForeground -> StatusPill("In View", CryoCyan, Icons.Filled.Visibility)
            app.isOsForceStopped -> StatusPill("FROZEN", SafeEmerald, Icons.Filled.AcUnit)
            else -> StatusPill("AWAKE", HazardAmber, Icons.Filled.ErrorOutline)
          }
          if (isVpnRunning && app.blockBackgroundData && !app.isCurrentlyForeground) {
            StatusPill("NO DATA", CryoCyan, Icons.Filled.DataSaverOff)
          }
          if (app.isSystemApp) StatusPill("SYS", HazardAmber)
        }
        Text(
          text = "${app.killCount} freezes • ${formatRelativeTime(app.lastKilledAt)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = TextMuted,
          maxLines = 1,
        )
      }
      IconButton(
        onClick = onForceStop,
        modifier = Modifier.testTag("kill_chamber_${app.packageName}"),
      ) {
        Icon(
          imageVector = Icons.Filled.PowerSettingsNew,
          contentDescription = "Force stop ${app.displayName}",
          tint = if (app.isOsForceStopped) TextMuted else PurgeCrimson,
          modifier = Modifier.size(20.dp),
        )
      }
      IconButton(
        onClick = onOpenInfo,
        modifier = Modifier.testTag("info_chamber_${app.packageName}"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.OpenInNew,
          contentDescription = "Open App Info for ${app.displayName}",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun EmptyChamberCard(onBrowseApps: () -> Unit) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.size(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
      ) {
        Icon(Icons.Filled.AcUnit, contentDescription = null, tint = CryoCyan, modifier = Modifier.size(28.dp))
      }
      Text("Chamber is Empty", style = MaterialTheme.typography.titleLarge)
      Text(
        text = "Pick any user-installed or system app (like Snapchat) to freeze it to OS STOPPED state and drop background data until opened.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(4.dp))
      Button(
        onClick = onBrowseApps,
        colors = ButtonDefaults.buttonColors(containerColor = CryoCyan, contentColor = Color(0xFF031F26)),
        modifier = Modifier.height(48.dp).testTag("empty_browse_apps_button"),
      ) {
        Icon(Icons.Filled.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Browse Installed Apps")
      }
    }
  }
}
