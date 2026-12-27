package com.example.data

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.local.ChamberDao
import com.example.data.local.ChamberSettingsEntity
import com.example.data.local.ContainmentMode
import com.example.data.local.EnforcementAction
import com.example.data.local.EnforcementLogEntity
import com.example.data.local.MonitoredAppEntity
import com.example.data.model.InstalledAppInfo
import com.example.data.model.SweepSummary
import com.example.service.ZifiedAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class DeviceAppDescriptor(
  val packageName: String,
  val displayName: String,
  val versionName: String,
  val uid: Int,
  val isSystemApp: Boolean,
  val isLaunchable: Boolean,
  val isCoreSystem: Boolean,
  val isOsForceStopped: Boolean,
)

class AppIconCache(private val context: Context) {
  private val cache = LruCache<String, ImageBitmap>(120)

  fun getIcon(packageName: String): ImageBitmap? {
    cache.get(packageName)?.let { return it }
    return try {
      val drawable = context.packageManager.getApplicationIcon(packageName)
      val bitmap = drawableToBitmap(drawable, 96)
      val imageBitmap = bitmap.asImageBitmap()
      cache.put(packageName, imageBitmap)
      imageBitmap
    } catch (_: Exception) {
      null
    }
  }

  private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
      return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
    }
    val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: sizePx
    val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: sizePx
    val targetW = width.coerceAtMost(sizePx)
    val targetH = height.coerceAtMost(sizePx)
    val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
  }
}

class ContainmentRepository(
  private val context: Context,
  private val dao: ChamberDao,
) {
  private val packageManager: PackageManager = context.packageManager
  private val activityManager: ActivityManager =
    context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
  private val usageStatsManager: UsageStatsManager? =
    context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

  val iconCache = AppIconCache(context)

  val allRules: Flow<List<MonitoredAppEntity>> = dao.observeAllRules()
  val chamberRules: Flow<List<MonitoredAppEntity>> = dao.observeChamberApps()
  val whitelistedRules: Flow<List<MonitoredAppEntity>> = dao.observeWhitelistedApps()
  val logs: Flow<List<EnforcementLogEntity>> = dao.observeLogs()
  val settings: Flow<ChamberSettingsEntity> =
    dao.observeSettings().map { it ?: ChamberSettingsEntity() }

  suspend fun getSettingsOnce(): ChamberSettingsEntity =
    dao.getSettingsOnce() ?: ChamberSettingsEntity()

  suspend fun updateSettings(transform: (ChamberSettingsEntity) -> ChamberSettingsEntity) {
    val updated = transform(getSettingsOnce())
    dao.upsertSettings(updated)
  }

  suspend fun getChamberAppsOnce(): List<MonitoredAppEntity> = dao.getChamberAppsOnce()

  suspend fun getAllRulesOnce(): List<MonitoredAppEntity> = dao.getAllRulesOnce()

  fun isAccessibilityEnabled(): Boolean = ZifiedAccessibilityService.isServiceEnabledInSettings(context)

  fun hasUsageStatsPermission(): Boolean {
    return try {
      val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
      val mode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
          )
        } else {
          @Suppress("DEPRECATION")
          appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
          )
        }
      mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
      false
    }
  }

  fun hasNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
  }

  fun isPackageOsStopped(packageName: String): Boolean {
    return try {
      val info =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          packageManager.getApplicationInfo(
            packageName,
            PackageManager.ApplicationInfoFlags.of(0L),
          )
        } else {
          @Suppress("DEPRECATION") packageManager.getApplicationInfo(packageName, 0)
        }
      (info.flags and ApplicationInfo.FLAG_STOPPED) != 0
    } catch (_: Exception) {
      false
    }
  }

  suspend fun loadInstalledApps(): List<DeviceAppDescriptor> = withContext(Dispatchers.IO) {
    val launcherIntent =
      Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
    val launchablePackages =
      packageManager
        .queryIntentActivities(launcherIntent, 0)
        .mapNotNull { it.activityInfo?.packageName }
        .toSet()

    val defaultHomePackages = getDefaultLauncherPackages()

    val rawApps =
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          packageManager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION") packageManager.getInstalledApplications(0)
        }
      } catch (_: Exception) {
        emptyList()
      }

    rawApps
      .filter { it.packageName != context.packageName }
      .map { appInfo ->
        val isSystem =
          (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        val isStopped = (appInfo.flags and ApplicationInfo.FLAG_STOPPED) != 0
        val label =
          try {
            packageManager.getApplicationLabel(appInfo).toString().ifBlank { appInfo.packageName }
          } catch (_: Exception) {
            appInfo.packageName
          }
        val version =
          try {
            val info =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                  appInfo.packageName,
                  PackageManager.PackageInfoFlags.of(0L),
                )
              } else {
                @Suppress("DEPRECATION") packageManager.getPackageInfo(appInfo.packageName, 0)
              }
            info.versionName ?: "—"
          } catch (_: Exception) {
            "—"
          }

        DeviceAppDescriptor(
          packageName = appInfo.packageName,
          displayName = label,
          versionName = version,
          uid = appInfo.uid,
          isSystemApp = isSystem,
          isLaunchable = appInfo.packageName in launchablePackages,
          isCoreSystem = isCoreSystemPackage(appInfo.packageName, defaultHomePackages),
          isOsForceStopped = isStopped,
        )
      }
      .sortedWith(compareBy<DeviceAppDescriptor> { it.isSystemApp }.thenBy { it.displayName.lowercase() })
  }

  private fun getDefaultLauncherPackages(): Set<String> {
    return try {
      val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
      packageManager
        .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        .mapNotNull { it.activityInfo?.packageName }
        .toSet()
    } catch (_: Exception) {
      emptySet()
    }
  }

  private fun isCoreSystemPackage(pkg: String, launchers: Set<String>): Boolean {
    if (pkg in launchers) return true
    if (pkg in CORE_SYSTEM_EXACT) return true
    return CORE_SYSTEM_PREFIXES.any { pkg.startsWith(it) }
  }

  fun queryCurrentForegroundPackage(fallback: String? = null): String? {
    if (!hasUsageStatsPermission() || usageStatsManager == null) return fallback
    val now = System.currentTimeMillis()
    return try {
      // Wide 10-minute event window so sitting inside an app never drops tracking
      val events = usageStatsManager.queryEvents(now - 600_000L, now)
      val event = UsageEvents.Event()
      var lastForegroundPkg: String? = null
      var lastTimestamp = 0L
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        val isResume =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
          } else {
            @Suppress("DEPRECATION")
            event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
          }
        if (isResume && event.timeStamp >= lastTimestamp) {
          lastTimestamp = event.timeStamp
          lastForegroundPkg = event.packageName
        }
      }
      lastForegroundPkg ?: fallback
    } catch (_: Exception) {
      fallback
    }
  }

  fun queryRecentUsageMap(windowMs: Long = 24 * 60 * 60 * 1000L): Map<String, Long> {
    if (!hasUsageStatsPermission() || usageStatsManager == null) return emptyMap()
    val now = System.currentTimeMillis()
    return try {
      val stats =
        usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - windowMs, now)
          ?: return emptyMap()
      buildMap {
        stats.forEach { stat ->
          val existing = get(stat.packageName) ?: 0L
          if (stat.lastTimeUsed > existing) {
            put(stat.packageName, stat.lastTimeUsed)
          }
        }
      }
    } catch (_: Exception) {
      emptyMap()
    }
  }

  fun queryBackgroundRestartEvents(
    chamberPackages: Set<String>,
    currentForeground: String?,
    sinceMs: Long,
  ): Set<String> {
    if (!hasUsageStatsPermission() || usageStatsManager == null || chamberPackages.isEmpty()) {
      return emptySet()
    }
    val now = System.currentTimeMillis()
    val detected = mutableSetOf<String>()
    try {
      val events = usageStatsManager.queryEvents(sinceMs, now)
      val event = UsageEvents.Event()
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        val pkg = event.packageName ?: continue
        if (pkg !in chamberPackages || pkg == currentForeground) continue
        val isServiceOrWake =
          event.eventType == UsageEvents.Event.FOREGROUND_SERVICE_START ||
            event.eventType == UsageEvents.Event.STANDBY_BUCKET_CHANGED ||
            event.eventType == UsageEvents.Event.USER_INTERACTION
        if (isServiceOrWake) {
          detected.add(pkg)
        }
      }
    } catch (_: Exception) {
      // Usage access may be revoked while running
    }
    return detected
  }

  fun executeKillBackgroundProcess(packageName: String): Boolean {
    if (packageName == context.packageName || packageName == "android") return false
    return try {
      activityManager.killBackgroundProcesses(packageName)
      true
    } catch (_: Exception) {
      false
    }
  }

  suspend fun recordVerifiedForceStop(pkg: String, displayName: String, reason: String) {
    val now = System.currentTimeMillis()
    dao.recordKill(pkg, now)
    updateSettings { it.copy(totalKills = it.totalKills + 1) }
    logEvent(
      pkg = pkg,
      label = displayName,
      action = EnforcementAction.OS_FORCE_STOP_VERIFIED,
      detail = "OS Force-Stopped & verified (FLAG_STOPPED=true) • $reason",
    )
  }

  suspend fun setAppMode(
    app: DeviceAppDescriptor,
    mode: ContainmentMode,
    blockBackgroundData: Boolean = true,
    autoKillOnBackground: Boolean = true,
  ) {
    val now = System.currentTimeMillis()
    when (mode) {
      ContainmentMode.UNMANAGED -> {
        dao.deleteRule(app.packageName)
        logEvent(
          pkg = app.packageName,
          label = app.displayName,
          action = EnforcementAction.RULE_UPDATED,
          detail = "Returned to default Android behavior",
        )
      }
      ContainmentMode.CHAMBER -> {
        val existing = dao.getRuleByPackage(app.packageName)
        dao.upsertRule(
          MonitoredAppEntity(
            packageName = app.packageName,
            displayName = app.displayName,
            isSystemApp = app.isSystemApp,
            mode = ContainmentMode.CHAMBER,
            blockBackgroundData = blockBackgroundData,
            autoKillOnBackground = autoKillOnBackground,
            killCount = existing?.killCount ?: 0,
            lastKilledAt = existing?.lastKilledAt,
            lastForegroundAt = existing?.lastForegroundAt,
            addedAt = existing?.addedAt ?: now,
          )
        )
        logEvent(
          pkg = app.packageName,
          label = app.displayName,
          action = EnforcementAction.RULE_UPDATED,
          detail = "Added to Chamber (strict freeze & background data block)",
        )
      }
      ContainmentMode.WHITELIST -> {
        val existing = dao.getRuleByPackage(app.packageName)
        dao.upsertRule(
          MonitoredAppEntity(
            packageName = app.packageName,
            displayName = app.displayName,
            isSystemApp = app.isSystemApp,
            mode = ContainmentMode.WHITELIST,
            blockBackgroundData = false,
            autoKillOnBackground = false,
            killCount = existing?.killCount ?: 0,
            lastKilledAt = existing?.lastKilledAt,
            lastForegroundAt = existing?.lastForegroundAt,
            addedAt = existing?.addedAt ?: now,
          )
        )
        logEvent(
          pkg = app.packageName,
          label = app.displayName,
          action = EnforcementAction.RULE_UPDATED,
          detail = "Whitelisted (protected from Freeze & Purge sweeps)",
        )
      }
    }
  }

  suspend fun toggleChamberDataBlock(pkg: String, blockData: Boolean) {
    val existing = dao.getRuleByPackage(pkg) ?: return
    dao.upsertRule(existing.copy(blockBackgroundData = blockData))
    logEvent(
      pkg = pkg,
      label = existing.displayName,
      action = EnforcementAction.RULE_UPDATED,
      detail = if (blockData) "Background data block enabled" else "Background data block paused",
    )
  }

  suspend fun toggleChamberAutoKill(pkg: String, autoKill: Boolean) {
    val existing = dao.getRuleByPackage(pkg) ?: return
    dao.upsertRule(existing.copy(autoKillOnBackground = autoKill))
    logEvent(
      pkg = pkg,
      label = existing.displayName,
      action = EnforcementAction.RULE_UPDATED,
      detail = if (autoKill) "Auto freeze on background enabled" else "Auto freeze paused",
    )
  }

  suspend fun killSingleAppNow(
    pkg: String,
    displayName: String,
    reason: String = "Manual kill",
  ): Boolean {
    val ok = executeKillBackgroundProcess(pkg)
    if (ok) {
      val now = System.currentTimeMillis()
      dao.recordKill(pkg, now)
      updateSettings { it.copy(totalKills = it.totalKills + 1) }
      val stopped = isPackageOsStopped(pkg)
      logEvent(
        pkg = pkg,
        label = displayName,
        action =
          if (stopped) EnforcementAction.OS_FORCE_STOP_VERIFIED
          else EnforcementAction.BG_KILL_EXECUTED,
        detail =
          if (stopped) "$reason • Already FLAG_STOPPED"
          else "$reason • Soft killBackgroundProcesses() issued (OS still awake)",
      )
    }
    return ok
  }

  suspend fun sweepChamberAppsNow(
    foregroundPackage: String? = queryCurrentForegroundPackage(),
    reason: String = "Chamber sweep",
  ): SweepSummary = withContext(Dispatchers.IO) {
    val chamber = dao.getChamberAppsOnce()
    val now = System.currentTimeMillis()
    var killed = 0
    var systemCount = 0
    var userCount = 0
    var stillAwake = 0

    for (rule in chamber) {
      if (rule.packageName == foregroundPackage) continue
      if (executeKillBackgroundProcess(rule.packageName)) {
        dao.recordKill(rule.packageName, now)
        killed++
        if (rule.isSystemApp) systemCount++ else userCount++
      }
      if (!isPackageOsStopped(rule.packageName)) {
        stillAwake++
      }
    }

    if (killed > 0) {
      updateSettings {
        it.copy(
          totalKills = it.totalKills + killed,
          lastSweepAt = now,
          lastSweepKilledCount = killed,
        )
      }
    }

    logEvent(
      pkg = context.packageName,
      label = "Zified",
      action = EnforcementAction.SWEEP_COMPLETED,
      detail = "$reason: $killed targeted ($userCount user, $systemCount sys) • $stillAwake still awake",
    )
    dao.pruneOldLogs()

    SweepSummary(
      timestamp = now,
      attemptedCount = killed,
      skippedWhitelistedCount = chamber.count { it.packageName == foregroundPackage },
      systemAppsTargeted = systemCount,
      userAppsTargeted = userCount,
      stillAwakeCount = stillAwake,
    )
  }

  suspend fun purgeAllExceptWhitelist(
    includeSystemApps: Boolean,
    excludeForeground: Boolean = true,
  ): SweepSummary = withContext(Dispatchers.IO) {
    val installed = loadInstalledApps()
    val rulesByPkg = dao.getAllRulesOnce().associateBy { it.packageName }
    val foregroundPkg = if (excludeForeground) queryCurrentForegroundPackage() else null
    val now = System.currentTimeMillis()

    var attempted = 0
    var skippedWhitelisted = 0
    var systemTargeted = 0
    var userTargeted = 0
    var stillAwake = 0

    for (app in installed) {
      val mode = rulesByPkg[app.packageName]?.mode ?: ContainmentMode.UNMANAGED
      if (mode == ContainmentMode.WHITELIST) {
        skippedWhitelisted++
        continue
      }
      if (!includeSystemApps && app.isSystemApp) {
        continue
      }
      if (app.packageName == foregroundPkg) {
        continue
      }
      if (executeKillBackgroundProcess(app.packageName)) {
        attempted++
        if (app.isSystemApp) systemTargeted++ else userTargeted++
        if (rulesByPkg.containsKey(app.packageName)) {
          dao.recordKill(app.packageName, now)
        }
      }
      if (!isPackageOsStopped(app.packageName)) {
        stillAwake++
      }
    }

    updateSettings {
      it.copy(
        totalKills = it.totalKills + attempted,
        lastSweepAt = now,
        lastSweepKilledCount = attempted,
      )
    }

    val scopeLabel = if (includeSystemApps) "User + System" else "User apps only"
    logEvent(
      pkg = context.packageName,
      label = "Purge All",
      action = EnforcementAction.SWEEP_COMPLETED,
      detail = "$scopeLabel • $attempted killed, $skippedWhitelisted safe skipped, $stillAwake still awake",
    )
    dao.pruneOldLogs()

    SweepSummary(
      timestamp = now,
      attemptedCount = attempted,
      skippedWhitelistedCount = skippedWhitelisted,
      systemAppsTargeted = systemTargeted,
      userAppsTargeted = userTargeted,
      stillAwakeCount = stillAwake,
    )
  }

  suspend fun whitelistCoreSystemApps(): Int = withContext(Dispatchers.IO) {
    val installed = loadInstalledApps().filter { it.isCoreSystem }
    val existing = dao.getAllRulesOnce().associateBy { it.packageName }
    val now = System.currentTimeMillis()
    var added = 0
    val toInsert = mutableListOf<MonitoredAppEntity>()
    for (app in installed) {
      if (existing[app.packageName]?.mode != ContainmentMode.WHITELIST) {
        added++
        toInsert.add(
          MonitoredAppEntity(
            packageName = app.packageName,
            displayName = app.displayName,
            isSystemApp = app.isSystemApp,
            mode = ContainmentMode.WHITELIST,
            blockBackgroundData = false,
            autoKillOnBackground = false,
            addedAt = now,
          )
        )
      }
    }
    if (toInsert.isNotEmpty()) {
      dao.upsertRules(toInsert)
      logEvent(
        pkg = context.packageName,
        label = "Core OS Safe List",
        action = EnforcementAction.RULE_UPDATED,
        detail = "Protected $added critical system app(s) on Whitelist",
      )
    }
    added
  }

  suspend fun recordForegroundVisit(pkg: String) {
    dao.recordForeground(pkg, System.currentTimeMillis())
  }

  suspend fun recordRestartDetected(pkg: String, displayName: String, detail: String) {
    logEvent(
      pkg = pkg,
      label = displayName,
      action = EnforcementAction.RESTART_DETECTED,
      detail = detail,
    )
  }

  suspend fun logEvent(
    pkg: String,
    label: String,
    action: EnforcementAction,
    detail: String,
  ) {
    dao.insertLog(
      EnforcementLogEntity(
        packageName = pkg,
        appLabel = label,
        action = action,
        detail = detail,
        timestamp = System.currentTimeMillis(),
      )
    )
  }

  suspend fun clearLogs() {
    dao.clearLogs()
  }

  fun openAppSettings(pkg: String) {
    val intent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", pkg, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    try {
      context.startActivity(intent)
    } catch (_: Exception) {
      // Fallback ignored on restricted profiles
    }
  }

  fun openUsageAccessSettings() {
    val intent =
      Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    try {
      context.startActivity(intent)
    } catch (_: Exception) {
      val fallback =
        Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(fallback)
    }
  }

  fun openAccessibilitySettings() {
    val intent =
      Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    try {
      context.startActivity(intent)
    } catch (_: Exception) {
      val fallback =
        Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(fallback)
    }
  }

  fun buildAdbPowerScript(chamberPackages: List<String>): String {
    if (chamberPackages.isEmpty()) {
      return "# Add apps to Chamber first to generate ADB restriction commands."
    }
    val sb = StringBuilder()
    sb.appendLine("# Run via ADB (no root) for OS-level background bans:")
    for (pkg in chamberPackages) {
      sb.appendLine("adb shell cmd appops set $pkg RUN_IN_BACKGROUND ignore")
      sb.appendLine("adb shell cmd appops set $pkg RUN_ANY_IN_BACKGROUND ignore")
      sb.appendLine("adb shell am set-standby-bucket $pkg restricted")
      sb.appendLine("adb shell am force-stop $pkg")
    }
    return sb.toString().trim()
  }

  fun getAppDisplayName(pkg: String): String {
    return try {
      val info = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(info).toString()
    } catch (_: Exception) {
      pkg.substringAfterLast('.')
    }
  }

  fun mergeApps(
    installed: List<DeviceAppDescriptor>,
    rules: List<MonitoredAppEntity>,
    usageMap: Map<String, Long>,
    stoppedOverrides: Map<String, Boolean>,
    foregroundPkg: String?,
    blockedNow: Set<String>,
  ): List<InstalledAppInfo> {
    val ruleByPkg = rules.associateBy { it.packageName }
    return installed.map { desc ->
      val rule = ruleByPkg[desc.packageName]
      val stopped = stoppedOverrides[desc.packageName] ?: desc.isOsForceStopped
      InstalledAppInfo(
        packageName = desc.packageName,
        displayName = desc.displayName,
        versionName = desc.versionName,
        uid = desc.uid,
        isSystemApp = desc.isSystemApp,
        isLaunchable = desc.isLaunchable,
        isCoreSystem = desc.isCoreSystem,
        isOsForceStopped = stopped,
        mode = rule?.mode ?: ContainmentMode.UNMANAGED,
        blockBackgroundData = rule?.blockBackgroundData ?: true,
        autoKillOnBackground = rule?.autoKillOnBackground ?: true,
        killCount = rule?.killCount ?: 0,
        lastKilledAt = rule?.lastKilledAt,
        lastForegroundAt = rule?.lastForegroundAt,
        lastUsageTimestamp = usageMap[desc.packageName],
        isCurrentlyForeground = desc.packageName == foregroundPkg,
        isDataBlockedNow = desc.packageName in blockedNow,
      )
    }
  }

  companion object {
    private val CORE_SYSTEM_EXACT =
      setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.providers.telephony",
        "com.android.providers.settings",
        "com.android.providers.contacts",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.android.keychain",
        "com.android.emergency",
        "com.android.networkstack",
      )

    private val CORE_SYSTEM_PREFIXES =
      listOf(
        "com.android.inputmethod",
        "com.google.android.inputmethod",
        "com.android.bluetooth",
      )
  }
}
