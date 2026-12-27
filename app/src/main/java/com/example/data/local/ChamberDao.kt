package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChamberDao {
  @Query("SELECT * FROM monitored_apps ORDER BY addedAt DESC")
  fun observeAllRules(): Flow<List<MonitoredAppEntity>>

  @Query("SELECT * FROM monitored_apps")
  suspend fun getAllRulesOnce(): List<MonitoredAppEntity>

  @Query("SELECT * FROM monitored_apps WHERE mode = 'CHAMBER' ORDER BY displayName ASC")
  fun observeChamberApps(): Flow<List<MonitoredAppEntity>>

  @Query("SELECT * FROM monitored_apps WHERE mode = 'CHAMBER'")
  suspend fun getChamberAppsOnce(): List<MonitoredAppEntity>

  @Query("SELECT * FROM monitored_apps WHERE mode = 'WHITELIST' ORDER BY displayName ASC")
  fun observeWhitelistedApps(): Flow<List<MonitoredAppEntity>>

  @Query("SELECT * FROM monitored_apps WHERE packageName = :pkg LIMIT 1")
  suspend fun getRuleByPackage(pkg: String): MonitoredAppEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRule(rule: MonitoredAppEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRules(rules: List<MonitoredAppEntity>)

  @Query("DELETE FROM monitored_apps WHERE packageName = :pkg")
  suspend fun deleteRule(pkg: String)

  @Query(
    "UPDATE monitored_apps SET killCount = killCount + 1, lastKilledAt = :timestamp WHERE packageName = :pkg"
  )
  suspend fun recordKill(pkg: String, timestamp: Long)

  @Query("UPDATE monitored_apps SET lastForegroundAt = :timestamp WHERE packageName = :pkg")
  suspend fun recordForeground(pkg: String, timestamp: Long)

  @Query("SELECT * FROM enforcement_logs ORDER BY timestamp DESC LIMIT 300")
  fun observeLogs(): Flow<List<EnforcementLogEntity>>

  @Insert
  suspend fun insertLog(log: EnforcementLogEntity)

  @Query("DELETE FROM enforcement_logs")
  suspend fun clearLogs()

  @Query("DELETE FROM enforcement_logs WHERE id NOT IN (SELECT id FROM enforcement_logs ORDER BY timestamp DESC LIMIT 500)")
  suspend fun pruneOldLogs()

  @Query("SELECT * FROM chamber_settings WHERE id = 1 LIMIT 1")
  fun observeSettings(): Flow<ChamberSettingsEntity?>

  @Query("SELECT * FROM chamber_settings WHERE id = 1 LIMIT 1")
  suspend fun getSettingsOnce(): ChamberSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSettings(settings: ChamberSettingsEntity)
}
