package com.kakao.taxi.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.service.NetworkMonitorService
import com.kakao.taxi.service.NotificationHelper
import com.kakao.taxi.service.NowBriefService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class BootReceiver : BroadcastReceiver(), KoinComponent {
    companion object {
        private const val TAG = "BootReceiver"
    }

    private val dataStore: DataStoreRepository by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        // Refresh all One UI Now Brief home screen widgets on boot
        runCatching { com.kakao.taxi.widget.NowBriefWidgetUpdater.updateAll(context) }

        // Read persisted preferences synchronously before onReceive returns so we never act on defaults.
        val prefs = runCatching { runBlocking { dataStore.allPreferences.first() } }.getOrNull()
        val isAutoStart = prefs?.get(DataStoreRepository.KEY_AUTO_START_SERVICE) ?: false
        val isNowBriefPillEnabled = prefs?.get(DataStoreRepository.KEY_NOW_BRIEF_NOWBAR_ENABLED) ?: false
        val isSpeedMeterEnabled = prefs?.get(DataStoreRepository.KEY_SPEED_METER_ENABLED) ?: false

        // Ensure no stale speed-meter notification lingers when the speed meter is disabled.
        if (!isSpeedMeterEnabled) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NotificationHelper.NOTIFICATION_ID)
            }
        }

        if (!isAutoStart) {
            Log.i(TAG, "boot completed, auto-start is disabled")
            return
        }

        // Restore the NowBrief Now Bar live pill if enabled (or as default target of auto-start when speed meter is off)
        if (isNowBriefPillEnabled || !isSpeedMeterEnabled) {
            Log.i(TAG, "boot completed, starting NowBriefService")
            runCatching {
                context.startForegroundService(Intent(context, NowBriefService::class.java))
            }.onFailure { e ->
                Log.e(TAG, "failed to start NowBriefService on boot", e)
            }
        }

        // ONLY start the Network Speed Meter if the user explicitly enabled it.
        if (isSpeedMeterEnabled) {
            Log.i(TAG, "boot completed, starting NetworkMonitorService (explicitly enabled)")
            runCatching {
                context.startForegroundService(Intent(context, NetworkMonitorService::class.java))
            }.onFailure { e ->
                Log.e(TAG, "failed to start NetworkMonitorService on boot", e)
            }
        } else {
            Log.i(TAG, "boot completed, skipping NetworkMonitorService (speed meter is disabled)")
        }
    }
}
