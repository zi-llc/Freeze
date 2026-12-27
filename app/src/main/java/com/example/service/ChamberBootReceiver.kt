package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.ContainmentRepository
import com.example.data.local.ChamberDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ChamberBootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val db = ChamberDatabase.getInstance(context.applicationContext)
        val repo = ContainmentRepository(context.applicationContext, db.chamberDao())
        val settings = repo.getSettingsOnce()
        if (settings.autoStartOnBoot && settings.monitorEnabled) {
          ChamberMonitorService.start(context.applicationContext)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
