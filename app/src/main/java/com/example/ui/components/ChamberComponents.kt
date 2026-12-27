package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataSaverOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AppIconCache
import com.example.data.local.ContainmentMode
import com.example.data.model.InstalledAppInfo
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PurgeCrimson
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TextMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppIconBadge(
  packageName: String,
  displayName: String,
  iconCache: AppIconCache,
  size: Dp = 44.dp,
  modifier: Modifier = Modifier,
) {
  val iconBitmap =
    produceState<ImageBitmap?>(initialValue = null, key1 = packageName) {
      value = withContext(Dispatchers.IO) { iconCache.getIcon(packageName) }
    }

  val bitmap = iconBitmap.value
  if (bitmap != null) {
    Image(
      bitmap = bitmap,
      contentDescription = "$displayName icon",
      modifier = modifier.size(size).clip(RoundedCornerShape(12.dp)),
    )
  } else {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        modifier
          .size(size)
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
      Text(
        text = displayName.take(1).uppercase(),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
fun StatusPill(
  text: String,
  color: Color,
  icon: ImageVector? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = color.copy(alpha = 0.14f),
    shape = RoundedCornerShape(6.dp),
    border = BorderStroke(0.75.dp, color.copy(alpha = 0.42f)),
    modifier = modifier,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = color,
          modifier = Modifier.size(11.dp),
        )
      }
      Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun MetricReadoutCard(
  value: String,
  label: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = value,
        style =
          MaterialTheme.typography.headlineSmall.copy(
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
          ),
        color = accent,
        maxLines = 1,
      )
      Text(
        text = label.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun PowerEngineSetupCard(
  isAccessibilityConnected: Boolean,
  isVpnRunning: Boolean,
  droppedPackets: Long,
  hasUsageAccess: Boolean,
  hasNotificationPermission: Boolean,
  onEnableAccessibility: () -> Unit,
  onToggleVpn: () -> Unit,
  onGrantUsageAccess: () -> Unit,
  onRequestNotifications: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (isAccessibilityConnected && isVpnRunning && hasUsageAccess && hasNotificationPermission) {
    return
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, HazardAmber.copy(alpha = 0.45f)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Bolt,
          contentDescription = null,
          tint = HazardAmber,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "Enable Full Freeze Power",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
      }

      SetupChecklistRow(
        icon = Icons.Filled.AccessibilityNew,
        title = "Auto Force-Stop (Accessibility)",
        subtitle = if (isAccessibilityConnected) "Connected — clicks OS Force Stop automatically" else "Required to truly freeze apps & stop self-restarts",
        isReady = isAccessibilityConnected,
        actionLabel = "Enable",
        testTag = "setup_enable_accessibility_button",
        onAction = onEnableAccessibility,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SetupChecklistRow(
        icon = Icons.Filled.VpnLock,
        title = "Local Data Firewall (VPN)",
        subtitle = if (isVpnRunning) "Active • $droppedPackets pkt(s) dropped" else "Blocks Snapchat & chambered background data",
        isReady = isVpnRunning,
        actionLabel = "Turn On",
        testTag = "setup_enable_vpn_button",
        onAction = onToggleVpn,
      )

      if (!hasUsageAccess) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SetupChecklistRow(
          icon = Icons.Filled.Security,
          title = "Usage Access",
          subtitle = "Detects background wakeups & fallback foreground",
          isReady = false,
          actionLabel = "Grant",
          testTag = "grant_usage_access_button",
          onAction = onGrantUsageAccess,
        )
      }

      if (!hasNotificationPermission) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SetupChecklistRow(
          icon = Icons.Filled.NotificationsOff,
          title = "Status Alerts",
          subtitle = "Shows live freeze counter & quick Freeze All button",
          isReady = false,
          actionLabel = "Allow",
          testTag = "grant_notifications_button",
          onAction = onRequestNotifications,
        )
      }
    }
  }
}

@Composable
private fun SetupChecklistRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  isReady: Boolean,
  actionLabel: String,
  testTag: String,
  onAction: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
  ) {
    Icon(
      imageVector = if (isReady) Icons.Filled.CheckCircle else icon,
      contentDescription = null,
      tint = if (isReady) SafeEmerald else HazardAmber,
      modifier = Modifier.size(20.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
      )
    }
    if (!isReady) {
      TextButton(
        onClick = onAction,
        colors = ButtonDefaults.textButtonColors(contentColor = CryoCyan),
        modifier = Modifier.height(48.dp).testTag(testTag),
      ) {
        Text(actionLabel, fontWeight = FontWeight.Bold)
      }
    } else {
      StatusPill("LIVE", SafeEmerald)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRuleDetailSheet(
  app: InstalledAppInfo,
  iconCache: AppIconCache,
  onDismiss: () -> Unit,
  onModeChange: (ContainmentMode) -> Unit,
  onToggleDataBlock: (Boolean) -> Unit,
  onToggleAutoKill: (Boolean) -> Unit,
  onForceStopNow: () -> Unit,
  onOpenAppInfo: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        AppIconBadge(
          packageName = app.packageName,
          displayName = app.displayName,
          iconCache = iconCache,
          size = 52.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = app.displayName,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = app.packageName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (app.isOsForceStopped) {
              StatusPill("FROZEN", SafeEmerald, Icons.Filled.AcUnit)
            } else {
              StatusPill("AWAKE", HazardAmber, Icons.Filled.ErrorOutline)
            }
            if (app.isSystemApp) StatusPill("System", HazardAmber) else StatusPill("User", CryoCyan)
            if (app.isCoreSystem) StatusPill("Core OS", PurgeCrimson)
          }
        }
      }

      if (app.isCoreSystem && app.mode != ContainmentMode.WHITELIST) {
        Surface(
          color = PurgeCrimson.copy(alpha = 0.12f),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, PurgeCrimson.copy(alpha = 0.4f)),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = null,
              tint = PurgeCrimson,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Core OS component. Restricting this package may affect calls, keyboard, or device stability. Consider Safe whitelist.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "CONTAINMENT MODE",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val modes = listOf(ContainmentMode.CHAMBER, ContainmentMode.WHITELIST, ContainmentMode.UNMANAGED)
        val labels = listOf("Chamber", "Safe", "Default")
        val icons = listOf(Icons.Filled.AcUnit, Icons.Filled.VerifiedUser, Icons.Filled.Shield)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          modes.forEachIndexed { index, mode ->
            val selected = app.mode == mode
            val activeTint =
              when (mode) {
                ContainmentMode.CHAMBER -> MaterialTheme.colorScheme.primaryContainer
                ContainmentMode.WHITELIST -> SafeEmerald.copy(alpha = 0.25f)
                ContainmentMode.UNMANAGED -> MaterialTheme.colorScheme.surfaceContainerHighest
              }
            SegmentedButton(
              selected = selected,
              onClick = { onModeChange(mode) },
              shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
              colors = SegmentedButtonDefaults.colors(activeContainerColor = activeTint),
              icon = {
                Icon(imageVector = icons[index], contentDescription = null, modifier = Modifier.size(16.dp))
              },
              label = { Text(labels[index], maxLines = 1) },
              modifier = Modifier.testTag("sheet_mode_${mode.name.lowercase()}"),
            )
          }
        }
      }

      if (app.mode == ContainmentMode.CHAMBER) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.DataSaverOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text("Block Background Data", style = MaterialTheme.typography.titleSmall)
                Text(
                  "Route into local VPN drop tunnel unless actively in view",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = app.blockBackgroundData,
                onCheckedChange = onToggleDataBlock,
                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("sheet_toggle_data_block"),
              )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Block,
                contentDescription = null,
                tint = PurgeCrimson,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text("Auto Force-Stop", style = MaterialTheme.typography.titleSmall)
                Text(
                  "Freeze when leaving app or if it wakes in background",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = app.autoKillOnBackground,
                onCheckedChange = onToggleAutoKill,
                colors = SwitchDefaults.colors(checkedTrackColor = PurgeCrimson),
                modifier = Modifier.testTag("sheet_toggle_auto_kill"),
              )
            }
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          TelemetryMetaCell("OS STATE", if (app.isOsForceStopped) "STOPPED" else "AWAKE")
          TelemetryMetaCell("UID", app.uid.toString())
          TelemetryMetaCell("FREEZES", app.killCount.toString())
          TelemetryMetaCell("LAST", formatRelativeTime(app.lastKilledAt))
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Button(
          onClick = onForceStopNow,
          colors = ButtonDefaults.buttonColors(containerColor = PurgeCrimson),
          modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_kill_now_button"),
        ) {
          Icon(imageVector = Icons.Filled.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Force Stop", maxLines = 1)
        }
        OutlinedButton(
          onClick = onOpenAppInfo,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_app_info_button"),
        ) {
          Icon(imageVector = Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("App Info", maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun TelemetryMetaCell(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    Text(text = value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineInfoSheet(
  onCopyAdbScript: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.size(36.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
          Icon(
            imageVector = Icons.Filled.Memory,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
        Text("Zified Triple-Engine", style = MaterialTheme.typography.titleLarge)
      }

      EngineScopeRow(
        icon = Icons.Filled.CheckCircle,
        tint = SafeEmerald,
        title = "1. Accessibility Auto Force-Stop",
        body = "Clicks Android's native Force Stop → OK automatically, setting FLAG_STOPPED=true so apps cannot run or self-restart until opened.",
      )
      EngineScopeRow(
        icon = Icons.Filled.CheckCircle,
        tint = SafeEmerald,
        title = "2. Local Loopback VPN Firewall",
        body = "Drops IPv4/IPv6 background packets for chambered apps and resets live TLS sockets the instant you leave an app.",
      )
      EngineScopeRow(
        icon = Icons.Filled.CheckCircle,
        tint = SafeEmerald,
        title = "3. FLAG_STOPPED Restart Guard",
        body = "Monitors real OS stopped flags. If a frozen app wakes back up in the background, Zified cuts its data and re-freezes it.",
      )
      EngineScopeRow(
        icon = Icons.Filled.Warning,
        tint = HazardAmber,
        title = "About Snapchat & FCM Push Pings",
        body = "Once an app is OS Force-Stopped (FROZEN), Android blocks Google Play Services from delivering background push wakeups to it until you tap its icon again.",
      )

      OutlinedButton(
        onClick = onCopyAdbScript,
        border = BorderStroke(1.dp, CryoCyan.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("copy_adb_script_button"),
      ) {
        Icon(imageVector = Icons.Filled.ContentCopy, contentDescription = null, tint = CryoCyan, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("Copy ADB Background-Ban Script", color = CryoCyan)
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      val context = LocalContext.current
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          Text("Zified", style = MaterialTheme.typography.titleMedium)
          Text(
            "by Zi LLC • www.zi.gr",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = TextMuted,
          )
        }
        OutlinedButton(
          onClick = {
            try {
              context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.zi.gr")).apply {
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
              )
            } catch (_: Exception) {
              // Ignore if no browser available
            }
          },
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.height(48.dp).testTag("visit_zi_website_button"),
        ) {
          Text("www.zi.gr", maxLines = 1)
          Spacer(Modifier.width(6.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "Open www.zi.gr",
            modifier = Modifier.size(15.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun EngineScopeRow(icon: ImageVector, tint: Color, title: String, body: String) {
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.padding(top = 2.dp).size(18.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall)
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

fun formatRelativeTime(timestamp: Long?): String {
  if (timestamp == null || timestamp <= 0L) return "Never"
  val diff = System.currentTimeMillis() - timestamp
  return when {
    diff < 5_000L -> "Just now"
    diff < 60_000L -> "${diff / 1000}s ago"
    diff < 3_600_000L -> "${diff / 60_000}m ago"
    diff < 86_400_000L -> "${diff / 3_600_000}h ago"
    else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
  }
}

fun formatClockTime(timestamp: Long): String {
  return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}
