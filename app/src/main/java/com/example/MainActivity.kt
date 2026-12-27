package com.example

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.ContainmentMode
import com.example.ui.ChamberViewModel
import com.example.ui.components.AppRuleDetailSheet
import com.example.ui.components.EngineInfoSheet
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.ChamberScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.PurgeScreen
import com.example.ui.theme.CryoCyan
import com.example.ui.theme.FreezeChamberTheme
import com.example.ui.theme.PurgeCrimson

enum class ChamberDestination(
  val route: String,
  val labelRes: Int,
  val activeIcon: ImageVector,
  val inactiveIcon: ImageVector,
) {
  CHAMBER("chamber", R.string.nav_chamber, Icons.Filled.AcUnit, Icons.Outlined.AcUnit),
  APPS("apps", R.string.nav_apps, Icons.Filled.Apps, Icons.Outlined.Apps),
  PURGE("purge", R.string.nav_purge, Icons.Filled.DeleteSweep, Icons.Outlined.DeleteSweep),
  LOGS("logs", R.string.nav_logs, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FreezeChamberTheme {
        FreezeChamberApp()
      }
    }
  }
}

@Composable
fun FreezeChamberApp(viewModel: ChamberViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var currentTab by rememberSaveable { mutableStateOf(ChamberDestination.CHAMBER) }
  var showEngineInfoSheet by remember { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }

  // Return to Chamber tab on system back when on secondary tabs
  BackHandler(enabled = currentTab != ChamberDestination.CHAMBER) {
    currentTab = ChamberDestination.CHAMBER
  }

  // Refresh UsageStats, Accessibility, Notification permissions, and real FLAG_STOPPED flags on resume
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionsAndStoppedStates()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Runtime permission launcher for Android 13+ POST_NOTIFICATIONS
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshPermissionsAndStoppedStates()
    }

  // Local VPN consent flow launcher
  val vpnConsentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        viewModel.startVpnFirewall()
      }
    }

  val onToggleVpn: () -> Unit = {
    if (uiState.liveState.isVpnRunning || uiState.settings.vpnFirewallEnabled) {
      viewModel.stopVpnFirewall()
    } else {
      val prepareIntent = viewModel.prepareVpnIntent()
      if (prepareIntent != null) {
        vpnConsentLauncher.launch(prepareIntent)
      } else {
        viewModel.startVpnFirewall()
      }
    }
  }

  val onRequestNotifications: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearSnackbar()
    }
  }

  BoxWithConstraints(
    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
  ) {
    val useRail = maxWidth >= 600.dp

    if (useRail) {
      Row(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
      ) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surface,
        ) {
          ChamberDestination.entries.forEach { dest ->
            val selected = currentTab == dest
            NavigationRailItem(
              selected = selected,
              onClick = { currentTab = dest },
              icon = {
                NavIconWithBadge(
                  dest = dest,
                  selected = selected,
                  chamberCount = uiState.chamberApps.size,
                )
              },
              label = { Text(stringResource(dest.labelRes)) },
              colors =
                NavigationRailItemDefaults.colors(
                  selectedIconColor = CryoCyan,
                  selectedTextColor = CryoCyan,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
              modifier = Modifier.testTag("nav_${dest.route}"),
            )
          }
        }
        Scaffold(
          containerColor = MaterialTheme.colorScheme.background,
          snackbarHost = { SnackbarHost(snackbarHostState) },
          modifier = Modifier.weight(1f),
        ) { innerPadding ->
          Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
          ) {
            ChamberTabContent(
              currentTab = currentTab,
              uiState = uiState,
              viewModel = viewModel,
              onToggleVpn = onToggleVpn,
              onRequestNotifications = onRequestNotifications,
              onOpenAppsTab = { currentTab = ChamberDestination.APPS },
              onOpenEngineInfo = { showEngineInfoSheet = true },
              modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
            )
          }
        }
      }
    } else {
      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            windowInsets = WindowInsets.navigationBars,
          ) {
            ChamberDestination.entries.forEach { dest ->
              val selected = currentTab == dest
              NavigationBarItem(
                selected = selected,
                onClick = { currentTab = dest },
                icon = {
                  NavIconWithBadge(
                    dest = dest,
                    selected = selected,
                    chamberCount = uiState.chamberApps.size,
                  )
                },
                label = { Text(stringResource(dest.labelRes)) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = CryoCyan,
                    selectedTextColor = CryoCyan,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  ),
                modifier = Modifier.testTag("nav_${dest.route}"),
              )
            }
          }
        },
      ) { innerPadding ->
        ChamberTabContent(
          currentTab = currentTab,
          uiState = uiState,
          viewModel = viewModel,
          onToggleVpn = onToggleVpn,
          onRequestNotifications = onRequestNotifications,
          onOpenAppsTab = { currentTab = ChamberDestination.APPS },
          onOpenEngineInfo = { showEngineInfoSheet = true },
          modifier = Modifier.padding(innerPadding),
        )
      }
    }
  }

  // Per-app containment configuration sheet
  val selectedApp = uiState.selectedAppForSheet
  if (selectedApp != null) {
    AppRuleDetailSheet(
      app = selectedApp,
      iconCache = viewModel.repository.iconCache,
      onDismiss = { viewModel.selectAppForSheet(null) },
      onModeChange = { mode -> viewModel.setAppMode(selectedApp, mode) },
      onToggleDataBlock = { enabled -> viewModel.toggleDataBlock(selectedApp.packageName, enabled) },
      onToggleAutoKill = { enabled -> viewModel.toggleAutoKill(selectedApp.packageName, enabled) },
      onForceStopNow = { viewModel.forceStopSingleApp(selectedApp) },
      onOpenAppInfo = { viewModel.openAppInfoForForceStop(selectedApp) },
    )
  }

  if (showEngineInfoSheet) {
    EngineInfoSheet(
      onCopyAdbScript = { viewModel.copyAdbPowerCommands() },
      onDismiss = { showEngineInfoSheet = false },
    )
  }
}

@Composable
private fun NavIconWithBadge(
  dest: ChamberDestination,
  selected: Boolean,
  chamberCount: Int,
) {
  val iconVector = if (selected) dest.activeIcon else dest.inactiveIcon
  if (dest == ChamberDestination.CHAMBER && chamberCount > 0) {
    BadgedBox(
      badge = {
        Badge(containerColor = CryoCyan, contentColor = MaterialTheme.colorScheme.onPrimary) {
          Text(chamberCount.coerceAtMost(99).toString())
        }
      }
    ) {
      Icon(imageVector = iconVector, contentDescription = stringResource(dest.labelRes))
    }
  } else if (dest == ChamberDestination.PURGE) {
    Icon(
      imageVector = iconVector,
      contentDescription = stringResource(dest.labelRes),
      tint = if (selected) PurgeCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  } else {
    Icon(imageVector = iconVector, contentDescription = stringResource(dest.labelRes))
  }
}

@Composable
private fun ChamberTabContent(
  currentTab: ChamberDestination,
  uiState: com.example.ui.ChamberUiState,
  viewModel: ChamberViewModel,
  onToggleVpn: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenAppsTab: () -> Unit,
  onOpenEngineInfo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  when (currentTab) {
    ChamberDestination.CHAMBER ->
      ChamberScreen(
        uiState = uiState,
        iconCache = viewModel.repository.iconCache,
        onToggleMonitor = {
          if (uiState.liveState.isMonitorRunning || uiState.settings.monitorEnabled) {
            viewModel.disarmMonitor()
          } else {
            viewModel.armMonitor()
          }
        },
        onToggleVpn = onToggleVpn,
        onFreezeChamber = { viewModel.freezeChamberNow() },
        onAbortQueue = { viewModel.abortForceStopQueue() },
        onEnableAccessibility = { viewModel.openAccessibilitySettings() },
        onGrantUsageAccess = { viewModel.openUsageAccessSettings() },
        onRequestNotifications = onRequestNotifications,
        onOpenAppsTab = onOpenAppsTab,
        onOpenEngineInfo = onOpenEngineInfo,
        onSelectApp = { app -> viewModel.selectAppForSheet(app.packageName) },
        onForceStopApp = { app -> viewModel.forceStopSingleApp(app) },
        onOpenAppInfo = { app -> viewModel.openAppInfoForForceStop(app) },
        modifier = modifier,
      )

    ChamberDestination.APPS ->
      AppsScreen(
        uiState = uiState,
        iconCache = viewModel.repository.iconCache,
        onSearchChange = viewModel::setSearchQuery,
        onFilterChange = viewModel::setAppFilter,
        onRefresh = viewModel::refreshDeviceState,
        onToggleChamber = { app ->
          val next =
            if (app.mode == ContainmentMode.CHAMBER) ContainmentMode.UNMANAGED
            else ContainmentMode.CHAMBER
          viewModel.setAppMode(app, next)
        },
        onToggleWhitelist = { app ->
          val next =
            if (app.mode == ContainmentMode.WHITELIST) ContainmentMode.UNMANAGED
            else ContainmentMode.WHITELIST
          viewModel.setAppMode(app, next)
        },
        onSelectApp = { app -> viewModel.selectAppForSheet(app.packageName) },
        modifier = modifier,
      )

    ChamberDestination.PURGE ->
      PurgeScreen(
        uiState = uiState,
        iconCache = viewModel.repository.iconCache,
        onToggleIncludeSystem = viewModel::updateIncludeSystemInPurge,
        onPurgeAll = viewModel::purgeAllExceptWhitelist,
        onWhitelistCoreSystem = viewModel::whitelistCoreSystemApps,
        onRemoveFromWhitelist = { app -> viewModel.setAppMode(app, ContainmentMode.UNMANAGED) },
        onOpenAppInfo = viewModel::openAppInfoForForceStop,
        onToggleScreenOffSweep = viewModel::updateAggressiveScreenOff,
        onToggleAutoStartBoot = viewModel::updateAutoStartOnBoot,
        onToggleAutoForceStopLeave = viewModel::updateAutoForceStopOnLeave,
        onToggleAutoForceStopRestart = viewModel::updateAutoForceStopOnRestart,
        onCopyAdbScript = viewModel::copyAdbPowerCommands,
        onPollIntervalChange = viewModel::updatePollIntervalMs,
        modifier = modifier,
      )

    ChamberDestination.LOGS ->
      LogsScreen(
        uiState = uiState,
        onLogFilterChange = viewModel::setLogFilter,
        onClearLogs = viewModel::clearLogs,
        modifier = modifier,
      )
  }
}
