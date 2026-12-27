package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppIconCache
import com.example.data.model.InstalledAppInfo
import com.example.ui.ChamberUiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PurgeCrimson
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TextMuted

@Composable
fun PurgeScreen(
  uiState: ChamberUiState,
  iconCache: AppIconCache,
  onToggleIncludeSystem: (Boolean) -> Unit,
  onPurgeAll: (Boolean) -> Unit,
  onWhitelistCoreSystem: () -> Unit,
  onRemoveFromWhitelist: (InstalledAppInfo) -> Unit,
  onOpenAppInfo: (InstalledAppInfo) -> Unit,
  onToggleScreenOffSweep: (Boolean) -> Unit,
  onToggleAutoStartBoot: (Boolean) -> Unit,
  onToggleAutoForceStopLeave: (Boolean) -> Unit,
  onToggleAutoForceStopRestart: (Boolean) -> Unit,
  onCopyAdbScript: () -> Unit,
  onPollIntervalChange: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showConfirmPurgeDialog by remember { mutableStateOf(false) }

  val includeSystem = uiState.settings.includeSystemAppsInPurge
  val targetUserCount =
    uiState.allApps.count { !it.isSystemApp && it.mode != com.example.data.local.ContainmentMode.WHITELIST }
  val targetSystemCount =
    if (includeSystem) {
      uiState.allApps.count { it.isSystemApp && it.mode != com.example.data.local.ContainmentMode.WHITELIST }
    } else 0
  val totalTargets = targetUserCount + targetSystemCount
  val coreUnprotectedCount =
    uiState.allApps.count { it.isCoreSystem && it.mode != com.example.data.local.ContainmentMode.WHITELIST }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Purge All Card
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, PurgeCrimson.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteSweep,
              contentDescription = null,
              tint = PurgeCrimson,
              modifier = Modifier.size(26.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text("Force-Close All Apps", style = MaterialTheme.typography.headlineSmall)
              Text(
                text = "Targets all background processes except Safe whitelist",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Include System Apps", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Includes non-whitelisted Android & OEM system packages",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = includeSystem,
              onCheckedChange = onToggleIncludeSystem,
              colors = SwitchDefaults.colors(checkedTrackColor = PurgeCrimson),
              modifier = Modifier.testTag("switch_include_system_purge"),
            )
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            StatusPill("$targetUserCount user", CryoCyan)
            StatusPill("$targetSystemCount system", HazardAmber)
            StatusPill("${uiState.whitelistedApps.size} safe", SafeEmerald)
          }

          if (uiState.lastSweepSummary != null) {
            val summary = uiState.lastSweepSummary
            Text(
              text = "Last sweep (${formatRelativeTime(summary.timestamp)}): ${summary.attemptedCount} killed • ${summary.skippedWhitelistedCount} skipped",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = TextMuted,
            )
          }

          Button(
            onClick = { showConfirmPurgeDialog = true },
            enabled = !uiState.isSweeping && totalTargets > 0,
            colors = ButtonDefaults.buttonColors(containerColor = PurgeCrimson),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("purge_all_button"),
          ) {
            if (uiState.isSweeping) {
              CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text("Purging…")
            } else {
              Icon(
                imageVector = Icons.Filled.DeleteSweep,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text("Purge $totalTargets Apps Now", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // Core OS Safety CTA
    if (coreUnprotectedCount > 0) {
      item {
        Surface(
          color = SafeEmerald.copy(alpha = 0.09f),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, SafeEmerald.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Shield,
              contentDescription = null,
              tint = SafeEmerald,
              modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "$coreUnprotectedCount Core OS App(s) Unprotected",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = "Auto-whitelist Phone, SystemUI, Launcher, Keyboard & Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            OutlinedButton(
              onClick = onWhitelistCoreSystem,
              border = BorderStroke(1.dp, SafeEmerald),
              modifier = Modifier.height(48.dp).testTag("whitelist_core_os_button"),
            ) {
              Text("Protect", color = SafeEmerald, maxLines = 1)
            }
          }
        }
      }
    }

    // Monitor Engine Settings
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Monitor Engine", style = MaterialTheme.typography.titleLarge)

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Timer,
                contentDescription = null,
                tint = CryoCyan,
                modifier = Modifier.size(18.dp),
              )
              Text("Polling Interval", style = MaterialTheme.typography.titleSmall)
            }
            val intervals = listOf(1000L to "1s", 2000L to "2s", 5000L to "5s")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              intervals.forEachIndexed { index, (ms, label) ->
                SegmentedButton(
                  selected = uiState.settings.pollIntervalMs == ms,
                  onClick = { onPollIntervalChange(ms) },
                  shape = SegmentedButtonDefaults.itemShape(index, intervals.size),
                  label = { Text(label) },
                  modifier = Modifier.testTag("poll_interval_$label"),
                )
              }
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(
              imageVector = Icons.Filled.PhonelinkLock,
              contentDescription = null,
              tint = CryoCyan,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Auto Force-Stop on Exit", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Freeze chambered apps via Accessibility ~1.2s after leaving",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.settings.autoForceStopOnLeave,
              onCheckedChange = onToggleAutoForceStopLeave,
              modifier = Modifier.testTag("switch_auto_force_stop_leave"),
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(
              imageVector = Icons.Filled.RestartAlt,
              contentDescription = null,
              tint = HazardAmber,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Auto Re-Freeze Self-Restarts", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Immediately force-stop if FLAG_STOPPED flips awake",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.settings.autoForceStopOnRestart,
              onCheckedChange = onToggleAutoForceStopRestart,
              modifier = Modifier.testTag("switch_auto_force_stop_restart"),
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(
              imageVector = Icons.Filled.PhonelinkLock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Sweep on Screen Off", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Kill & reset VPN sockets whenever display locks",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.settings.aggressiveSweepOnScreenOff,
              onCheckedChange = onToggleScreenOffSweep,
              modifier = Modifier.testTag("switch_screen_off_sweep"),
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(
              imageVector = Icons.Filled.RestartAlt,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Resume Monitor on Boot", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Automatically restart monitoring after device reboot",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.settings.autoStartOnBoot,
              onCheckedChange = onToggleAutoStartBoot,
              modifier = Modifier.testTag("switch_boot_resume"),
            )
          }

          OutlinedButton(
            onClick = onCopyAdbScript,
            border = BorderStroke(1.dp, CryoCyan.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("purge_copy_adb_button"),
          ) {
            Text("Copy ADB Restriction Script", color = CryoCyan)
          }
        }
      }
    }

    // Manual OS Force-Stop Queue (transparent helper for hard force-stop)
    if (uiState.chamberApps.isNotEmpty()) {
      item {
        Text("OS Force-Stop Queue", style = MaterialTheme.typography.titleLarge)
        Text(
          text = "Jump straight to Android App Info for hard system-level Force Stop",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      items(items = uiState.chamberApps.take(6), key = { "q_${it.packageName}" }) { app ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
          ) {
            AppIconBadge(app.packageName, app.displayName, iconCache, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(app.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(app.packageName, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(
              onClick = { onOpenAppInfo(app) },
              modifier = Modifier.height(48.dp).testTag("queue_info_${app.packageName}"),
            ) {
              Text("App Info")
              Spacer(Modifier.width(4.dp))
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
    }

    // Whitelist section
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 6.dp),
      ) {
        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = SafeEmerald, modifier = Modifier.size(20.dp))
        Text("Safe Whitelist (${uiState.whitelistedApps.size})", style = MaterialTheme.typography.titleLarge)
      }
    }

    if (uiState.whitelistedApps.isEmpty()) {
      item {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "No whitelisted apps yet. Use the shield icon in Apps or Protect Core OS above so essential apps are skipped during Purge sweeps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(items = uiState.whitelistedApps, key = { "w_${it.packageName}" }) { app ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, SafeEmerald.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
          ) {
            AppIconBadge(app.packageName, app.displayName, iconCache, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(app.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(app.packageName, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(
              onClick = { onRemoveFromWhitelist(app) },
              modifier = Modifier.testTag("remove_whitelist_${app.packageName}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove ${app.displayName} from Safe whitelist",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }

  if (showConfirmPurgeDialog) {
    AlertDialog(
      onDismissRequest = { showConfirmPurgeDialog = false },
      icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = PurgeCrimson) },
      title = { Text("Execute Force-Close All?") },
      text = {
        Text(
          "This will invoke killBackgroundProcesses() on $totalTargets app(s) ($targetUserCount user, $targetSystemCount system) and skip ${uiState.whitelistedApps.size} whitelisted app(s)."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showConfirmPurgeDialog = false
            onPurgeAll(includeSystem)
          },
          colors = ButtonDefaults.buttonColors(containerColor = PurgeCrimson),
          modifier = Modifier.testTag("confirm_purge_dialog_button"),
        ) {
          Text("Purge Now")
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmPurgeDialog = false }) { Text("Cancel") }
      },
    )
  }
}
