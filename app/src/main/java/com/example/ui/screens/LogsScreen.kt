package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.EnforcementAction
import com.example.data.local.EnforcementLogEntity
import com.example.ui.ChamberUiState
import com.example.ui.LogFilter
import com.example.ui.components.StatusPill
import com.example.ui.components.formatClockTime
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PurgeCrimson
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TextMuted

@Composable
fun LogsScreen(
  uiState: ChamberUiState,
  onLogFilterChange: (LogFilter) -> Unit,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showClearConfirm by remember { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Containment Logs", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "${uiState.filteredLogs.size} event(s) recorded locally",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = TextMuted,
          )
        }
        IconButton(
          onClick = { showClearConfirm = true },
          enabled = uiState.logs.isNotEmpty(),
          modifier = Modifier.testTag("clear_logs_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = "Clear containment logs",
            tint = if (uiState.logs.isNotEmpty()) PurgeCrimson else TextMuted,
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      ) {
        LogFilter.entries.forEach { filter ->
          FilterChip(
            selected = uiState.logFilter == filter,
            onClick = { onLogFilterChange(filter) },
            label = { Text(filter.label, maxLines = 1) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = CryoCyan,
              ),
            modifier = Modifier.height(48.dp).testTag("log_filter_${filter.name.lowercase()}"),
          )
        }
      }
    }

    if (uiState.filteredLogs.isEmpty()) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().padding(28.dp),
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier.size(54.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
          ) {
            Icon(
              imageVector = Icons.Filled.ReceiptLong,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(26.dp),
            )
          }
          Text("No Containment Events", style = MaterialTheme.typography.titleLarge)
          Text(
            text = "Arm the monitor, add apps to the Chamber, or execute a sweep to see live enforcement logs.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(items = uiState.filteredLogs, key = { it.id }) { log ->
          LogEventRow(log = log)
        }
      }
    }
  }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text("Clear all logs?") },
      text = { Text("This removes your local containment event history. App rules remain unchanged.") },
      confirmButton = {
        TextButton(
          onClick = {
            showClearConfirm = false
            onClearLogs()
          },
          colors = ButtonDefaults.textButtonColors(contentColor = PurgeCrimson),
          modifier = Modifier.testTag("confirm_clear_logs_button"),
        ) {
          Text("Clear")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun LogEventRow(log: EnforcementLogEntity) {
  val (accent, badgeLabel) =
    when (log.action) {
      EnforcementAction.BG_KILL_EXECUTED -> PurgeCrimson to "BG KILL"
      EnforcementAction.OS_FORCE_STOP_VERIFIED -> SafeEmerald to "FROZEN"
      EnforcementAction.OS_FORCE_STOP_SKIPPED -> TextMuted to "SKIPPED"
      EnforcementAction.RESTART_DETECTED -> HazardAmber to "RESTART"
      EnforcementAction.VPN_DATA_BLOCKED -> CryoCyan to "DATA LOCK"
      EnforcementAction.VPN_DATA_ALLOWED -> SafeEmerald to "IN VIEW"
      EnforcementAction.VPN_ERROR -> PurgeCrimson to "VPN ERR"
      EnforcementAction.SWEEP_COMPLETED -> PurgeCrimson to "SWEEP"
      EnforcementAction.FORCE_STOP_OPENED -> HazardAmber to "OS INFO"
      EnforcementAction.MONITOR_STARTED -> SafeEmerald to "ARMED"
      EnforcementAction.MONITOR_STOPPED -> TextMuted to "PAUSED"
      EnforcementAction.RULE_UPDATED -> CryoCyan to "RULE"
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .fillMaxHeight()
            .background(accent)
      )
      Column(
        modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            StatusPill(badgeLabel, accent)
            Text(
              text = log.appLabel,
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.width(6.dp))
          Text(
            text = formatClockTime(log.timestamp),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = TextMuted,
          )
        }
        Text(
          text = log.detail,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = log.packageName,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
