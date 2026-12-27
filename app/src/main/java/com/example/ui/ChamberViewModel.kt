package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ContainmentRepository
import com.example.data.DeviceAppDescriptor
import com.example.data.local.ChamberDatabase
import com.example.data.local.ChamberSettingsEntity
import com.example.data.local.ContainmentMode
import com.example.data.local.EnforcementAction
import com.example.data.local.EnforcementLogEntity
import com.example.data.model.InstalledAppInfo
import com.example.data.model.MonitorLiveState
import com.example.data.model.SweepSummary
import com.example.service.ChamberMonitorEngine
import com.example.service.ChamberMonitorService
import com.example.service.ChamberVpnService
import com.example.service.ForceStopQueueController
import com.example.service.ForceStopQueueSnapshot
import com.example.service.ForceStopTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppFilter(val label: String) {
  ALL("All"),
  USER("User"),
  SYSTEM("System"),
  CHAMBER("Chamber"),
  SAFE("Safe"),
}

enum class LogFilter(val label: String) {
  ALL("All"),
  KILLS("Kills"),
  RESTARTS("Restarts"),
  FIREWALL("Firewall"),
  RULES("Rules"),
}

data class ChamberUiState(
  val allApps: List<InstalledAppInfo> = emptyList(),
  val chamberApps: List<InstalledAppInfo> = emptyList(),
  val whitelistedApps: List<InstalledAppInfo> = emptyList(),
  val logs: List<EnforcementLogEntity> = emptyList(),
  val settings: ChamberSettingsEntity = ChamberSettingsEntity(),
  val liveState: MonitorLiveState = MonitorLiveState(),
  val queueSnapshot: ForceStopQueueSnapshot = ForceStopQueueSnapshot(),
  val isAccessibilityConnected: Boolean = false,
  val hasUsageAccess: Boolean = false,
  val hasNotificationPermission: Boolean = false,
  val isLoadingApps: Boolean = true,
  val isSweeping: Boolean = false,
  val searchQuery: String = "",
  val appFilter: AppFilter = AppFilter.ALL,
  val logFilter: LogFilter = LogFilter.ALL,
  val lastSweepSummary: SweepSummary? = null,
  val selectedAppForSheet: InstalledAppInfo? = null,
  val snackbarMessage: String? = null,
) {
  val totalInstalledCount: Int get() = allApps.size
  val userAppsCount: Int get() = allApps.count { !it.isSystemApp }
  val systemAppsCount: Int get() = allApps.count { it.isSystemApp }
  val frozenChamberCount: Int get() = chamberApps.count { it.isOsForceStopped }
  val awakeChamberCount: Int get() = chamberApps.count { !it.isOsForceStopped }

  val filteredApps: List<InstalledAppInfo>
    get() {
      val q = searchQuery.trim().lowercase()
      return allApps.filter { app ->
        val matchesFilter =
          when (appFilter) {
            AppFilter.ALL -> true
            AppFilter.USER -> !app.isSystemApp
            AppFilter.SYSTEM -> app.isSystemApp
            AppFilter.CHAMBER -> app.mode == ContainmentMode.CHAMBER
            AppFilter.SAFE -> app.mode == ContainmentMode.WHITELIST
          }
        val matchesQuery =
          q.isEmpty() ||
            app.displayName.lowercase().contains(q) ||
            app.packageName.lowercase().contains(q)
        matchesFilter && matchesQuery
      }
    }

  val filteredLogs: List<EnforcementLogEntity>
    get() =
      logs.filter { log ->
        when (logFilter) {
          LogFilter.ALL -> true
          LogFilter.KILLS ->
            log.action == EnforcementAction.BG_KILL_EXECUTED ||
              log.action == EnforcementAction.OS_FORCE_STOP_VERIFIED ||
              log.action == EnforcementAction.OS_FORCE_STOP_SKIPPED ||
              log.action == EnforcementAction.SWEEP_COMPLETED
          LogFilter.RESTARTS -> log.action == EnforcementAction.RESTART_DETECTED
          LogFilter.FIREWALL ->
            log.action == EnforcementAction.VPN_DATA_BLOCKED ||
              log.action == EnforcementAction.VPN_DATA_ALLOWED ||
              log.action == EnforcementAction.VPN_ERROR
          LogFilter.RULES ->
            log.action == EnforcementAction.RULE_UPDATED ||
              log.action == EnforcementAction.MONITOR_STARTED ||
              log.action == EnforcementAction.MONITOR_STOPPED
        }
      }
}

private data class LocalTransientState(
  val installedDescriptors: List<DeviceAppDescriptor> = emptyList(),
  val usageMap: Map<String, Long> = emptyMap(),
  val stoppedOverrides: Map<String, Boolean> = emptyMap(),
  val hasUsageAccess: Boolean = false,
  val hasNotificationPermission: Boolean = false,
  val isLoadingApps: Boolean = true,
  val isSweeping: Boolean = false,
  val searchQuery: String = "",
  val appFilter: AppFilter = AppFilter.ALL,
  val logFilter: LogFilter = LogFilter.ALL,
  val selectedPackageForSheet: String? = null,
  val snackbarMessage: String? = null,
)

private data class EngineBusBundle(
  val live: MonitorLiveState,
  val a11yConnected: Boolean,
  val queue: ForceStopQueueSnapshot,
)

class ChamberViewModel(application: Application) : AndroidViewModel(application) {
  private val db = ChamberDatabase.getInstance(application)
  val repository = ContainmentRepository(application, db.chamberDao())

  private val transientState = MutableStateFlow(LocalTransientState())

  private val engineBus =
    combine(
      ChamberMonitorEngine.liveState,
      ChamberMonitorEngine.isAccessibilityConnected,
      ChamberMonitorEngine.queueSnapshot,
    ) { live, a11y, queue -> EngineBusBundle(live, a11y, queue) }

  val uiState: StateFlow<ChamberUiState> =
    combine(
        transientState,
        repository.allRules,
        repository.logs,
        repository.settings,
        engineBus,
      ) { local, rules, logs, settings, bus ->
        val mergedApps =
          repository.mergeApps(
            installed = local.installedDescriptors,
            rules = rules,
            usageMap = local.usageMap,
            stoppedOverrides = local.stoppedOverrides,
            foregroundPkg = bus.live.currentForegroundPackage,
            blockedNow = bus.live.blockedPackagesNow,
          )
        val chamber = mergedApps.filter { it.mode == ContainmentMode.CHAMBER }
        val whitelisted = mergedApps.filter { it.mode == ContainmentMode.WHITELIST }
        val selected =
          local.selectedPackageForSheet?.let { pkg -> mergedApps.find { it.packageName == pkg } }

        ChamberUiState(
          allApps = mergedApps,
          chamberApps = chamber,
          whitelistedApps = whitelisted,
          logs = logs,
          settings = settings,
          liveState = bus.live,
          queueSnapshot = bus.queue,
          isAccessibilityConnected = bus.a11yConnected || repository.isAccessibilityEnabled(),
          hasUsageAccess = local.hasUsageAccess,
          hasNotificationPermission = local.hasNotificationPermission,
          isLoadingApps = local.isLoadingApps,
          isSweeping = local.isSweeping,
          searchQuery = local.searchQuery,
          appFilter = local.appFilter,
          logFilter = local.logFilter,
          lastSweepSummary = bus.live.lastSweepSummary,
          selectedAppForSheet = selected,
          snackbarMessage = local.snackbarMessage,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChamberUiState(),
      )

  init {
    refreshDeviceState()
  }

  fun refreshDeviceState() {
    viewModelScope.launch(Dispatchers.IO) {
      val hasUsage = repository.hasUsageStatsPermission()
      val hasNotif = repository.hasNotificationPermission()
      transientState.update {
        it.copy(
          hasUsageAccess = hasUsage,
          hasNotificationPermission = hasNotif,
          isLoadingApps = it.installedDescriptors.isEmpty(),
        )
      }
      val descriptors = repository.loadInstalledApps()
      val stoppedMap = descriptors.associate { it.packageName to it.isOsForceStopped }
      val usageMap = if (hasUsage) repository.queryRecentUsageMap() else emptyMap()
      val fgPkg = if (hasUsage) repository.queryCurrentForegroundPackage() else null
      val fgLabel = fgPkg?.let { repository.getAppDisplayName(it) }

      if (fgPkg != null && !ChamberMonitorEngine.isAccessibilityConnected.value) {
        ChamberMonitorEngine.update {
          it.copy(currentForegroundPackage = fgPkg, currentForegroundLabel = fgLabel)
        }
      }

      transientState.update {
        it.copy(
          installedDescriptors = descriptors,
          stoppedOverrides = stoppedMap,
          usageMap = usageMap,
          isLoadingApps = false,
        )
      }
    }
  }

  fun refreshPermissionsAndStoppedStates() {
    val hasUsage = repository.hasUsageStatsPermission()
    val hasNotif = repository.hasNotificationPermission()
    val a11yEnabled = repository.isAccessibilityEnabled()
    if (a11yEnabled && !ChamberMonitorEngine.isAccessibilityConnected.value) {
      // Accessibility may be finishing binding on resume
    }
    transientState.update {
      it.copy(hasUsageAccess = hasUsage, hasNotificationPermission = hasNotif)
    }
    viewModelScope.launch(Dispatchers.IO) {
      val rules = repository.getAllRulesOnce()
      val updatedStopped = transientState.value.stoppedOverrides.toMutableMap()
      for (r in rules) {
        updatedStopped[r.packageName] = repository.isPackageOsStopped(r.packageName)
      }
      val usageMap = if (hasUsage) repository.queryRecentUsageMap() else transientState.value.usageMap
      transientState.update {
        it.copy(stoppedOverrides = updatedStopped, usageMap = usageMap)
      }
    }
  }

  fun setSearchQuery(query: String) {
    transientState.update { it.copy(searchQuery = query) }
  }

  fun setAppFilter(filter: AppFilter) {
    transientState.update { it.copy(appFilter = filter) }
  }

  fun setLogFilter(filter: LogFilter) {
    transientState.update { it.copy(logFilter = filter) }
  }

  fun selectAppForSheet(pkg: String?) {
    transientState.update { it.copy(selectedPackageForSheet = pkg) }
  }

  fun clearSnackbar() {
    transientState.update { it.copy(snackbarMessage = null) }
  }

  fun setAppMode(app: InstalledAppInfo, mode: ContainmentMode) {
    viewModelScope.launch(Dispatchers.IO) {
      val descriptor =
        transientState.value.installedDescriptors.find { it.packageName == app.packageName }
          ?: DeviceAppDescriptor(
            packageName = app.packageName,
            displayName = app.displayName,
            versionName = app.versionName,
            uid = app.uid,
            isSystemApp = app.isSystemApp,
            isLaunchable = app.isLaunchable,
            isCoreSystem = app.isCoreSystem,
            isOsForceStopped = app.isOsForceStopped,
          )
      repository.setAppMode(
        app = descriptor,
        mode = mode,
        blockBackgroundData = app.blockBackgroundData,
        autoKillOnBackground = app.autoKillOnBackground,
      )
      syncVpnRulesIfActive(forceReset = mode == ContainmentMode.CHAMBER)
      val msg =
        when (mode) {
          ContainmentMode.CHAMBER -> "${app.displayName} added to Chamber"
          ContainmentMode.WHITELIST -> "${app.displayName} protected on Safe list"
          ContainmentMode.UNMANAGED -> "${app.displayName} restored to default"
        }
      transientState.update { it.copy(snackbarMessage = msg) }
    }
  }

  fun toggleDataBlock(pkg: String, enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.toggleChamberDataBlock(pkg, enabled)
      syncVpnRulesIfActive(forceReset = enabled)
    }
  }

  fun toggleAutoKill(pkg: String, enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) { repository.toggleChamberAutoKill(pkg, enabled) }
  }

  fun forceStopSingleApp(app: InstalledAppInfo) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.executeKillBackgroundProcess(app.packageName)
      if (ChamberMonitorEngine.isAccessibilityConnected.value) {
        ForceStopQueueController.enqueue(
          context = getApplication(),
          targets =
            listOf(
              ForceStopTarget(
                packageName = app.packageName,
                displayName = app.displayName,
                reason = "Manual freeze",
              )
            ),
          returnToZifiedOnFinish = true,
        )
      } else {
        repository.logEvent(
          pkg = app.packageName,
          label = app.displayName,
          action = EnforcementAction.FORCE_STOP_OPENED,
          detail = "Opened Android App Info (enable Auto Force-Stop to automate)",
        )
        repository.openAppSettings(app.packageName)
      }
    }
  }

  fun freezeChamberNow() {
    if (transientState.value.isSweeping) return
    viewModelScope.launch(Dispatchers.IO) {
      transientState.update { it.copy(isSweeping = true) }
      val chamber = repository.getChamberAppsOnce()
      syncVpnRulesIfActive(forceReset = true)
      val summary = repository.sweepChamberAppsNow(reason = "Freeze Chamber")
      ChamberMonitorEngine.update { it.copy(lastSweepSummary = summary) }

      val awakeTargets =
        chamber
          .filter { !repository.isPackageOsStopped(it.packageName) }
          .map {
            ForceStopTarget(
              packageName = it.packageName,
              displayName = it.displayName,
              reason = "Freeze Chamber",
            )
          }

      transientState.update { it.copy(isSweeping = false) }

      if (ChamberMonitorEngine.isAccessibilityConnected.value) {
        if (awakeTargets.isNotEmpty()) {
          ForceStopQueueController.enqueue(
            context = getApplication(),
            targets = awakeTargets,
            returnToZifiedOnFinish = true,
          )
        } else {
          transientState.update {
            it.copy(snackbarMessage = "All ${chamber.size} chambered app(s) are already frozen!")
          }
        }
      } else {
        transientState.update {
          it.copy(
            snackbarMessage =
              "Soft-killed ${summary.attemptedCount} app(s) • Enable Auto Force-Stop for real OS freeze"
          )
        }
      }
    }
  }

  fun purgeAllExceptWhitelist(includeSystemApps: Boolean) {
    if (transientState.value.isSweeping) return
    viewModelScope.launch(Dispatchers.IO) {
      transientState.update { it.copy(isSweeping = true) }
      val installed = repository.loadInstalledApps()
      val rulesByPkg = repository.getAllRulesOnce().associateBy { it.packageName }
      val fgPkg = ChamberMonitorEngine.liveState.value.currentForegroundPackage

      val summary =
        repository.purgeAllExceptWhitelist(
          includeSystemApps = includeSystemApps,
          excludeForeground = true,
        )
      ChamberMonitorEngine.update { it.copy(lastSweepSummary = summary) }
      transientState.update { it.copy(isSweeping = false) }

      if (ChamberMonitorEngine.isAccessibilityConnected.value) {
        val awakeTargets =
          installed
            .filter { app ->
              val mode = rulesByPkg[app.packageName]?.mode ?: ContainmentMode.UNMANAGED
              mode != ContainmentMode.WHITELIST &&
                (includeSystemApps || !app.isSystemApp) &&
                app.packageName != fgPkg &&
                !app.isOsForceStopped
            }
            .map {
              ForceStopTarget(
                packageName = it.packageName,
                displayName = it.displayName,
                reason = "Purge All",
              )
            }
        if (awakeTargets.isNotEmpty()) {
          ForceStopQueueController.enqueue(
            context = getApplication(),
            targets = awakeTargets,
            returnToZifiedOnFinish = true,
          )
        } else {
          transientState.update {
            it.copy(snackbarMessage = "No awake target apps left to force-stop!")
          }
        }
      } else {
        transientState.update {
          it.copy(
            snackbarMessage =
              "Soft-killed ${summary.attemptedCount} • ${summary.stillAwakeCount} still awake (enable Auto Force-Stop)"
          )
        }
      }
    }
  }

  fun abortForceStopQueue() {
    ForceStopQueueController.abort()
    transientState.update { it.copy(snackbarMessage = "Force-stop queue cancelled") }
  }

  fun armMonitor() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(monitorEnabled = true) }
      ChamberMonitorService.start(getApplication())
      transientState.update { it.copy(snackbarMessage = "Zified monitor armed") }
    }
  }

  fun disarmMonitor() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(monitorEnabled = false) }
      ChamberMonitorService.stop(getApplication())
      transientState.update { it.copy(snackbarMessage = "Zified monitor paused") }
    }
  }

  fun prepareVpnIntent(): Intent? = VpnService.prepare(getApplication())

  fun startVpnFirewall() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(vpnFirewallEnabled = true) }
      val fgPkg =
        ChamberMonitorEngine.liveState.value.currentForegroundPackage
          ?: repository.queryCurrentForegroundPackage()
      val blocked =
        repository
          .getChamberAppsOnce()
          .filter { it.blockBackgroundData && it.packageName != fgPkg }
          .map { it.packageName }
          .toSet()
      ChamberVpnService.sendUpdate(getApplication(), blocked, forceReset = true)
      repository.logEvent(
        pkg = getApplication<Application>().packageName,
        label = "Data Firewall",
        action = EnforcementAction.VPN_DATA_BLOCKED,
        detail = "Local VPN sinkhole requested for ${blocked.size} chambered app(s)",
      )
    }
  }

  fun stopVpnFirewall() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(vpnFirewallEnabled = false) }
      ChamberVpnService.sendStop(getApplication())
      repository.logEvent(
        pkg = getApplication<Application>().packageName,
        label = "Data Firewall",
        action = EnforcementAction.VPN_DATA_ALLOWED,
        detail = "Local VPN sinkhole stopped by user",
      )
      transientState.update { it.copy(snackbarMessage = "Local Data Firewall stopped") }
    }
  }

  private suspend fun syncVpnRulesIfActive(forceReset: Boolean) {
    if (!ChamberMonitorEngine.liveState.value.isVpnRunning) return
    val fgPkg =
      ChamberMonitorEngine.liveState.value.currentForegroundPackage
        ?: repository.queryCurrentForegroundPackage()
    val blocked =
      repository
        .getChamberAppsOnce()
        .filter { it.blockBackgroundData && it.packageName != fgPkg }
        .map { it.packageName }
        .toSet()
    ChamberVpnService.sendUpdate(getApplication(), blocked, forceReset = forceReset)
  }

  fun whitelistCoreSystemApps() {
    viewModelScope.launch(Dispatchers.IO) {
      val added = repository.whitelistCoreSystemApps()
      transientState.update {
        it.copy(
          snackbarMessage =
            if (added > 0) "Whitelisted $added core system app(s)"
            else "All core system apps are already whitelisted"
        )
      }
    }
  }

  fun copyAdbPowerCommands() {
    val chamberPkgs = uiState.value.chamberApps.map { it.packageName }
    val script = repository.buildAdbPowerScript(chamberPkgs)
    val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Zified ADB Restrictions", script))
    transientState.update {
      it.copy(
        snackbarMessage =
          if (chamberPkgs.isNotEmpty()) "Copied ADB ban script for ${chamberPkgs.size} app(s)"
          else "Add apps to Chamber first to generate ADB commands"
      )
    }
  }

  fun updateIncludeSystemInPurge(include: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(includeSystemAppsInPurge = include) }
    }
  }

  fun updateAutoForceStopOnLeave(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(autoForceStopOnLeave = enabled) }
    }
  }

  fun updateAutoForceStopOnRestart(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(autoForceStopOnRestart = enabled) }
    }
  }

  fun updateAggressiveScreenOff(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(aggressiveSweepOnScreenOff = enabled) }
    }
  }

  fun updateAutoStartOnBoot(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(autoStartOnBoot = enabled) }
    }
  }

  fun updatePollIntervalMs(intervalMs: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateSettings { it.copy(pollIntervalMs = intervalMs) }
    }
  }

  fun openAppInfoForForceStop(app: InstalledAppInfo) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.logEvent(
        pkg = app.packageName,
        label = app.displayName,
        action = EnforcementAction.FORCE_STOP_OPENED,
        detail = "Opened Android App Info for manual OS Force Stop",
      )
    }
    repository.openAppSettings(app.packageName)
  }

  fun openUsageAccessSettings() {
    repository.openUsageAccessSettings()
  }

  fun openAccessibilitySettings() {
    repository.openAccessibilitySettings()
  }

  fun clearLogs() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.clearLogs()
      transientState.update { it.copy(snackbarMessage = "Containment logs cleared") }
    }
  }
}
