package com.kakao.taxi.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.kakao.taxi.bes.BesBatteryClient
import com.kakao.taxi.data.model.AppScreenUsage
import com.kakao.taxi.data.model.BriefExtendedTelemetry
import com.kakao.taxi.data.model.DeviceManagementSnapshot
import com.kakao.taxi.data.model.DigitalWellbeingSnapshot
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.model.WearableBatteryItem
import com.kakao.taxi.data.model.YouTubePick
import com.kakao.taxi.si.SystemIntelligenceClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Collects 100% on-device telemetry for all 18 Samsung Now Brief categories
 * (Digital Wellbeing, Wearables, Device Management, Travel, Communication, Messages,
 * Smart Home, Traffic, Car info, Gallery stories, YouTube, Nano Banana creative prompt).
 */
class BriefTelemetryCollector(
    private val context: Context,
    private val siClient: SystemIntelligenceClient,
    private val besClient: BesBatteryClient,
    private val dataStore: DataStoreRepository,
) {
    suspend fun collect(
        siSnap: SystemIntelligenceSnapshot,
        weather: WeatherData,
        triggerBesRefresh: Boolean = false,
    ): BriefExtendedTelemetry = withContext(Dispatchers.IO) {
        val wellbeing = readDigitalWellbeing()
        val (btGranted, wearables, cars) = readBluetoothWearablesAndCars()
        val besConsent = dataStore.getBesBatteryConsentGranted()
        val besSnapshot = besClient.fetchPairedBatteries(besConsent, triggerRefresh = triggerBesRefresh)
        val deviceMgmt = readDeviceManagement()

        val notifs = siSnap.recentNotifications
        val calendar = siSnap.calendarEvents

        // Categorize System Intelligence items on-device
        val textMessages = notifs.filter { it.matchesAny(MESSAGE_KEYWORDS) }.take(4)
        val smartHome = notifs.filter { it.matchesAny(SMARTHOME_KEYWORDS) }.take(4)
        val communication = notifs
            .filter { it !in textMessages && it !in smartHome && it.matchesAny(COMM_KEYWORDS) }
            .ifEmpty { notifs.filter { it !in textMessages && it !in smartHome } }
            .take(4)

        val travelFromEvents = (calendar + notifs + siSnap.recentFiles)
            .filter { it.matchesAny(TRAVEL_KEYWORDS) }
        val travelFromSiSearch = if (siSnap.status == SiConnectionStatus.CONNECTED && travelFromEvents.isEmpty()) {
            siClient.search("flight train hotel ticket boarding", semantic = false, limit = 6)
                .getOrDefault(emptyList())
                .filter { it.timestampMs == 0L || it.timestampMs >= System.currentTimeMillis() - 7L * 86_400_000L }
        } else emptyList()
        val travelItems = (travelFromEvents + travelFromSiSearch).distinctBy { it.id }.take(4)

        val galleryStories = siSnap.recentPhotos
            .filter { it.uri.isNotBlank() }
            .take(6)

        val nextDestination = calendar.firstOrNull { it.subtitle.isNotBlank() }?.subtitle?.take(60).orEmpty()
        val trafficNote = buildString {
            if (nextDestination.isNotBlank()) {
                append("Heading to $nextDestination? ")
            }
            when {
                weather.rainChance >= 50 || weather.condition.contains("Rain", ignoreCase = true) ->
                    append("Wet roads likely (${weather.rainChance}% rain) — allow extra travel time.")
                weather.condition.contains("Fog", ignoreCase = true) ->
                    append("Reduced visibility (${"%.1f".format(weather.visibility)} km) — drive carefully.")
                else ->
                    append("Clear road weather in ${weather.cityName}. Tap to check live traffic in Maps.")
            }
        }

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val youtubePicks = buildYouTubePicks(hour, weather)
        val nanoBananaPrompt = buildNanoBananaPrompt(hour, weather)

        BriefExtendedTelemetry(
            wellbeing = wellbeing,
            wearables = wearables,
            besSnapshot = besSnapshot,
            carDevices = cars,
            hasBluetoothPermission = btGranted,
            deviceManagement = deviceMgmt,
            travelItems = travelItems,
            communicationItems = communication,
            textMessageItems = textMessages,
            smartHomeItems = smartHome,
            galleryStories = galleryStories,
            trafficNote = trafficNote,
            trafficDestination = nextDestination,
            youtubePicks = youtubePicks,
            nanoBananaPrompt = nanoBananaPrompt,
        )
    }

    private fun readDigitalWellbeing(): DigitalWellbeingSnapshot {
        val granted = hasUsageStatsPermission()
        if (!granted) return DigitalWellbeingSnapshot(hasUsagePermission = false)

        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            val end = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end).orEmpty()
            val pm = context.packageManager
            val grouped = stats
                .filter { it.totalTimeInForeground >= 60_000L && it.packageName != context.packageName }
                .groupBy { it.packageName }
                .mapValues { (_, list) -> list.sumOf { it.totalTimeInForeground } / 60_000L }
                .entries
                .sortedByDescending { it.value }

            val totalMin = grouped.sumOf { it.value }
            val top = grouped.take(3).map { (pkg, mins) ->
                val label = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                }.getOrDefault(pkg.substringAfterLast('.'))
                AppScreenUsage(label, mins)
            }
            DigitalWellbeingSnapshot(
                hasUsagePermission = true,
                totalMinutesToday = totalMin,
                topApps = top,
            )
        }.getOrDefault(DigitalWellbeingSnapshot(hasUsagePermission = true))
    }

    private fun hasUsageStatsPermission(): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    private fun readBluetoothWearablesAndCars(): Triple<Boolean, List<WearableBatteryItem>, List<WearableBatteryItem>> {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        if (!granted) return Triple(false, emptyList(), emptyList())

        val wearables = mutableListOf<WearableBatteryItem>()
        val cars = mutableListOf<WearableBatteryItem>()
        runCatching {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                ?: return@runCatching
            val getBatteryMethod = BluetoothDevice::class.java.getMethod("getBatteryLevel")
            adapter.bondedDevices.orEmpty().forEach { device ->
                val name = runCatching { device.name }.getOrNull().orEmpty()
                if (name.isBlank()) return@forEach
                val level = runCatching { getBatteryMethod.invoke(device) as? Int ?: -1 }.getOrDefault(-1)
                val deviceClass = runCatching { device.bluetoothClass?.deviceClass ?: 0 }.getOrDefault(0)
                val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass ?: 0 }.getOrDefault(0)
                val isCar = deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO ||
                    CAR_KEYWORDS.any { name.contains(it, ignoreCase = true) }
                val isWearable = majorClass == BluetoothClass.Device.Major.WEARABLE ||
                    majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                    WEARABLE_KEYWORDS.any { name.contains(it, ignoreCase = true) }

                if (isCar) {
                    cars.add(WearableBatteryItem(name, level, isCar = true))
                } else if (isWearable && level in 0..100) {
                    wearables.add(WearableBatteryItem(name, level, isCar = false))
                }
            }
        }
        return Triple(true, wearables.sortedBy { it.batteryPercent }.take(4), cars.take(2))
    }

    private fun readDeviceManagement(): DeviceManagementSnapshot {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val bat = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val charging = bm?.isCharging ?: false

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)

        return DeviceManagementSnapshot(
            batteryPercent = bat,
            isCharging = charging,
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            availableRamGb = availRamGb,
            totalRamGb = totalRamGb,
        )
    }

    private fun buildYouTubePicks(hour: Int, weather: WeatherData): List<YouTubePick> = when {
        hour < 12 -> listOf(
            YouTubePick("Morning coffee & focus ambience", "Lo-fi & chill", "morning coffee lofi focus music"),
            YouTubePick("Daily tech & world news recap", "News briefings", "today tech news briefing"),
        )
        hour < 17 -> listOf(
            YouTubePick("Deep work ambient soundscape", "Productivity", "deep work focus ambient music"),
            YouTubePick("10-minute afternoon stretch", "Wellness", "10 minute desk stretch routine"),
        )
        else -> listOf(
            YouTubePick("Evening unwind & calm visuals", "Relaxation", "evening relaxing ${weather.condition.lowercase()} ambience"),
            YouTubePick("Science & space mini-documentary", "Discovery", "space science mini documentary"),
        )
    }

    private fun buildNanoBananaPrompt(hour: Int, weather: WeatherData): String {
        val timeWord = when {
            hour < 12 -> "morning"
            hour < 17 -> "afternoon"
            hour < 21 -> "golden hour evening"
            else -> "starry night"
        }
        return "A serene $timeWord view of ${weather.cityName} with ${weather.condition.lowercase()} skies, soft pastel Samsung One UI glass lighting, ultra-crisp minimalist editorial photography."
    }

    private fun SiContextItem.matchesAny(keywords: List<String>): Boolean {
        val hay = "$title $subtitle $shortDescription $tags".lowercase()
        return keywords.any { hay.contains(it) }
    }

    companion object {
        private val MESSAGE_KEYWORDS = listOf("whatsapp", "telegram", "messages", "sms", "signal", "messenger", "discord", "slack", "chat", "dm")
        private val COMM_KEYWORDS = listOf("missed call", "call", "gmail", "email", "mail", "outlook", "phone", "voicemail", "contact")
        private val SMARTHOME_KEYWORDS = listOf("smartthings", "google home", "thermostat", "vacuum", "camera", "doorbell", "ring", "hue", "washer", "dryer", "air purifier", "smart home")
        private val TRAVEL_KEYWORDS = listOf("flight", "boarding", "airport", "train", "trenitalia", "italo", "hotel", "check-in", "booking", "airbnb", "gate", "reservation", "itinerary")
        private val CAR_KEYWORDS = listOf("car", "auto", "bmw", "audi", "mercedes", "tesla", "vw", "ford", "toyota", "honda", "hyundai", "kia", "fiat", "jeep", "mazda", "handsfree", "uconnect", "sync", "mbux", "carplay")
        private val WEARABLE_KEYWORDS = listOf("watch", "buds", "airpods", "ring", "band", "fit", "garmin", "pixel buds", "sony wf", "wh-1000", "headphone")
    }
}
