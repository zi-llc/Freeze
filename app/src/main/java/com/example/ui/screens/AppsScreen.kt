package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppIconCache
import com.example.data.local.ContainmentMode
import com.example.data.model.InstalledAppInfo
import com.example.ui.AppFilter
import com.example.ui.ChamberUiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PurgeCrimson
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TextMuted

@Composable
fun AppsScreen(
  uiState: ChamberUiState,
  iconCache: AppIconCache,
  onSearchChange: (String) -> Unit,
  onFilterChange: (AppFilter) -> Unit,
  onRefresh: () -> Unit,
  onToggleChamber: (InstalledAppInfo) -> Unit,
  onToggleWhitelist: (InstalledAppInfo) -> Unit,
  onSelectApp: (InstalledAppInfo) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize()) {
    // Search & Filters header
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
          Text("App Directory", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "${uiState.totalInstalledCount} total • ${uiState.userAppsCount} user • ${uiState.systemAppsCount} system",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = TextMuted,
          )
        }
        IconButton(
          onClick = onRefresh,
          modifier = Modifier.testTag("refresh_apps_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = "Rescan installed packages",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      OutlinedTextField(
        value = uiState.searchQuery,
        onValueChange = onSearchChange,
        placeholder = { Text("Search apps or package name…") },
        singleLine = true,
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        trailingIcon = {
          if (uiState.searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { onSearchChange("") },
              modifier = Modifier.testTag("clear_search_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Clear search",
              )
            }
          }
        },
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CryoCyan,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
          ),
        modifier = Modifier.fillMaxWidth().testTag("apps_search_input"),
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      ) {
        AppFilter.entries.forEach { filter ->
          val count =
            when (filter) {
              AppFilter.ALL -> uiState.totalInstalledCount
              AppFilter.USER -> uiState.userAppsCount
              AppFilter.SYSTEM -> uiState.systemAppsCount
              AppFilter.CHAMBER -> uiState.chamberApps.size
              AppFilter.SAFE -> uiState.whitelistedApps.size
            }
          val selected = uiState.appFilter == filter
          FilterChip(
            selected = selected,
            onClick = { onFilterChange(filter) },
            label = { Text("${filter.label} ($count)", maxLines = 1) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = CryoCyan,
              ),
            modifier = Modifier.height(48.dp).testTag("filter_chip_${filter.name.lowercase()}"),
          )
        }
      }
    }

    if (uiState.isLoadingApps) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize(),
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(color = CryoCyan)
          Text(
            text = "Scanning user & system packages…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else if (uiState.filteredApps.isEmpty()) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().padding(24.dp),
      ) {
        Text(
          text = "No installed packages match your current filter.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(items = uiState.filteredApps, key = { it.packageName }) { app ->
          AppExplorerRow(
            app = app,
            iconCache = iconCache,
            onClick = { onSelectApp(app) },
            onToggleChamber = { onToggleChamber(app) },
            onToggleWhitelist = { onToggleWhitelist(app) },
          )
        }
      }
    }
  }
}

@Composable
private fun AppExplorerRow(
  app: InstalledAppInfo,
  iconCache: AppIconCache,
  onClick: () -> Unit,
  onToggleChamber: () -> Unit,
  onToggleWhitelist: () -> Unit,
) {
  val isChambered = app.mode == ContainmentMode.CHAMBER
  val isSafe = app.mode == ContainmentMode.WHITELIST
  val borderColor =
    when (app.mode) {
      ContainmentMode.CHAMBER -> CryoCyan.copy(alpha = 0.55f)
      ContainmentMode.WHITELIST -> SafeEmerald.copy(alpha = 0.5f)
      ContainmentMode.UNMANAGED -> MaterialTheme.colorScheme.outlineVariant
    }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, borderColor),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("app_row_${app.packageName}"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    ) {
      AppIconBadge(
        packageName = app.packageName,
        displayName = app.displayName,
        iconCache = iconCache,
        size = 42.dp,
      )
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = app.displayName,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = app.packageName,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          if (app.isOsForceStopped) StatusPill("FROZEN", SafeEmerald)
          if (app.isSystemApp) StatusPill("SYS", HazardAmber)
          if (app.isCoreSystem) StatusPill("CORE", PurgeCrimson)
          if (!app.isLaunchable) StatusPill("DAEMON", TextMuted)
        }
      }

      // Quick Chamber toggle (48.dp touch target via unsized IconButton)
      IconButton(
        onClick = onToggleChamber,
        modifier = Modifier.testTag("toggle_chamber_${app.packageName}"),
      ) {
        Icon(
          imageVector = if (isChambered) Icons.Filled.AcUnit else Icons.Outlined.AcUnit,
          contentDescription =
            if (isChambered) "Remove ${app.displayName} from Chamber"
            else "Add ${app.displayName} to Chamber",
          tint = if (isChambered) CryoCyan else TextMuted,
          modifier = Modifier.size(22.dp),
        )
      }

      // Quick Safe Whitelist toggle (48.dp touch target via unsized IconButton)
      IconButton(
        onClick = onToggleWhitelist,
        modifier = Modifier.testTag("toggle_safe_${app.packageName}"),
      ) {
        Icon(
          imageVector = if (isSafe) Icons.Filled.VerifiedUser else Icons.Outlined.VerifiedUser,
          contentDescription =
            if (isSafe) "Remove ${app.displayName} from Safe whitelist"
            else "Protect ${app.displayName} on Safe whitelist",
          tint = if (isSafe) SafeEmerald else TextMuted,
          modifier = Modifier.size(22.dp),
        )
      }
    }
  }
}
