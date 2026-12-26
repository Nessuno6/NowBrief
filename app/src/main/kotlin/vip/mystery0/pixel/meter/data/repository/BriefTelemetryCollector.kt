package com.kakao.taxi.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.kakao.taxi.bes.BesBatteryClient
import com.kakao.taxi.data.model.AppScreenUsage
import com.kakao.taxi.data.model.BriefExtendedTelemetry
import com.kakao.taxi.data.model.DailyScreenMinutes
import com.kakao.taxi.data.model.DeviceManagementSnapshot
import com.kakao.taxi.data.model.DigitalWellbeingSnapshot
import com.kakao.taxi.data.model.NewsInterestsConfig
import com.kakao.taxi.data.model.NextAlarmSnapshot
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.model.WearableBatteryItem
import com.kakao.taxi.data.model.YouTubePick
import com.kakao.taxi.media.MediaAccountsManager
import com.kakao.taxi.si.SystemIntelligenceClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Collects 100% on-device telemetry for all 18 Samsung Now Brief categories:
 * - Digital Wellbeing (today + 7-day Mon–Sun bars + YouTube daily minutes)
 * - BES cross-device batteries + Bluetooth wearables (with active connection & audio state)
 * - Device Management (battery, storage, RAM)
 * - Smart categorization of System Intelligence notifications (OTP-filtered Messages,
 *   Communication, Smart Home, Car Companion, Travel, real-photo Gallery Stories)
 * - Physical destination extraction for Traffic (ignoring online meeting URLs & calendar names)
 * - Context-aware YouTube & Nano Banana prompts
 */
class BriefTelemetryCollector(
    private val context: Context,
    private val siClient: SystemIntelligenceClient,
    private val besClient: BesBatteryClient,
    private val dataStore: DataStoreRepository,
    private val mediaAccounts: MediaAccountsManager,
) {
    suspend fun collect(
        siSnap: SystemIntelligenceSnapshot,
        weather: WeatherData,
        triggerBesRefresh: Boolean = false,
    ): BriefExtendedTelemetry = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val wellbeing = readDigitalWellbeing()
        val btState = readBluetoothState()
        val besConsent = dataStore.getBesBatteryConsentGranted()
        val besSnapshot = besClient.fetchPairedBatteries(besConsent, triggerRefresh = triggerBesRefresh)
        val deviceMgmt = readDeviceManagement()
        val nextAlarm = readNextAlarm()
        val isDndActive = readDoNotDisturbActive()

        val notifs = siSnap.recentNotifications
        val calendar = siSnap.calendarEvents

        // 1. Categorize System Intelligence notifications cleanly (filtering OTP/2FA noise out of Messages)
        val textMessages = notifs
            .filter { it.matchesAny(MESSAGE_KEYWORDS) && !isOtpOrSpamMessage(it) }
            .sortedByDescending { scoreMessageUrgency(it) }
            .take(5)

        val smartHome = notifs
            .filter { it.matchesAny(SMARTHOME_KEYWORDS) }
            .take(4)

        val carNotifications = notifs
            .filter { it !in textMessages && it !in smartHome && it.matchesAny(CAR_COMPANION_KEYWORDS) }
            .take(4)

        val communication = notifs
            .filter { it !in textMessages && it !in smartHome && it !in carNotifications && it.matchesAny(COMM_KEYWORDS) }
            .take(5)

        // 2. Travel items (upcoming flights/trains/hotels within 7 days)
        val travelFromEvents = (calendar + notifs + siSnap.recentFiles)
            .filter { it.matchesAny(TRAVEL_KEYWORDS) }
        val travelFromSiSearch = if (siSnap.status == SiConnectionStatus.CONNECTED && travelFromEvents.isEmpty()) {
            siClient.search("flight train hotel ticket boarding", semantic = false, limit = 6)
                .getOrDefault(emptyList())
                .filter { it.timestampMs == 0L || it.timestampMs >= nowMs - 24L * 3_600_000L }
        } else emptyList()
        val travelItems = (travelFromEvents + travelFromSiSearch).distinctBy { it.id }.take(4)

        // 3. Gallery stories — genuine camera photos only (no screenshots, receipts, invoices, QR codes)
        val galleryStories = siSnap.recentPhotos
            .filter { it.uri.isNotBlank() && !isUtilityImage(it) }
            .take(12)

        // 4. Physical Traffic destination from next upcoming non-online calendar event
        val (trafficDest, trafficEventTs) = extractRealPhysicalDestination(calendar, nowMs)
        val trafficNote = buildString {
            if (trafficDest.isNotBlank()) {
                append("Heading to $trafficDest? ")
            }
            when {
                weather.condition.contains("Storm", true) ->
                    append("Thunderstorms in the area — allow extra time and drive carefully.")
                weather.rainChance >= 55 || weather.condition.contains("Rain", true) ->
                    append("Wet roads likely (${weather.rainChance}% rain) — allow extra travel time.")
                weather.condition.contains("Fog", true) ->
                    append("Reduced visibility (${"%.1f".format(weather.visibility)} km) — drive carefully.")
                weather.condition.contains("Snow", true) || weather.temperature <= 2.0 ->
                    append("Cold or icy road conditions (${weather.temperature.toInt()}°C) — allow extra margin.")
                else ->
                    append("Clear road weather in ${weather.cityName}. Tap to check live traffic in Maps.")
            }
        }

        // 5. Context-aware YouTube & Nano Banana prompts
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val todayPhotos = galleryStories.filter { isSameCalendarDay(it.timestampMs, nowMs) }
        val youtubePicks = buildYouTubePicks(hour, weather, siSnap)
        val nanoBananaPrompt = buildNanoBananaPrompt(hour, weather, todayPhotos.firstOrNull())

        BriefExtendedTelemetry(
            wellbeing = wellbeing,
            wearables = btState.wearables,
            besSnapshot = besSnapshot,
            carDevices = btState.cars,
            carNotifications = carNotifications,
            isCarActivelyConnected = btState.isCarConnected,
            hasActiveAudioAccessory = btState.hasActiveAudioAccessory,
            hasBluetoothPermission = btState.permissionGranted,
            deviceManagement = deviceMgmt,
            nextAlarm = nextAlarm,
            isDoNotDisturbActive = isDndActive,
            travelItems = travelItems,
            communicationItems = communication,
            textMessageItems = textMessages,
            smartHomeItems = smartHome,
            galleryStories = galleryStories,
            trafficNote = trafficNote,
            trafficDestination = trafficDest,
            trafficEventTimestampMs = trafficEventTs,
            youtubePicks = youtubePicks,
            nanoBananaPrompt = nanoBananaPrompt,
        )
    }

    private fun readDigitalWellbeing(): DigitalWellbeingSnapshot {
        val granted = hasUsageStatsPermission()
        if (!granted) return DigitalWellbeingSnapshot(hasUsagePermission = false)

        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val pm = context.packageManager
            val now = System.currentTimeMillis()
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val homePackage = runCatching {
                val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            }.getOrNull()

            // Cache whether a package is a real user-launchable app (excludes One UI Home, SystemUI, android, IMEs)
            val userAppCache = mutableMapOf<String, Boolean>()
            fun isCountableUserApp(pkg: String): Boolean {
                if (pkg.isBlank() || pkg == context.packageName || pkg == homePackage) return false
                if (pkg in EXCLUDED_USAGE_PACKAGES) return false
                return userAppCache.getOrPut(pkg) {
                    pm.getLaunchIntentForPackage(pkg) != null
                }
            }

            // Compute exact foreground milliseconds per package & per calendar day using UsageEvents
            // (matches Samsung Digital Wellbeing; avoids INTERVAL_DAILY 24h cross-midnight inflation!)
            val weekStart = Calendar.getInstance().apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -6)
            }.timeInMillis

            val todayDurationsMs = mutableMapOf<String, Long>()
            val dayTotalsMs = mutableMapOf<Int, Long>() // dayOfWeek -> total ms

            val events = usm.queryEvents(weekStart, now)
            val event = UsageEvents.Event()
            var activePkg: String? = null
            var activeStartMs = 0L

            fun creditInterval(pkg: String, startMs: Long, endMs: Long) {
                if (!isCountableUserApp(pkg)) return
                val clampedStart = startMs.coerceAtLeast(weekStart)
                val clampedEnd = endMs.coerceAtMost(now)
                val dur = clampedEnd - clampedStart
                // Ignore invalid or runaway stale intervals (> 4h without any pause/screen-off event)
                if (dur <= 0L || dur > 4L * 3_600_000L) return

                if (clampedEnd > todayStart) {
                    val todayOverlap = clampedEnd - clampedStart.coerceAtLeast(todayStart)
                    if (todayOverlap > 0L) {
                        todayDurationsMs[pkg] = (todayDurationsMs[pkg] ?: 0L) + todayOverlap
                    }
                }
                val dow = Calendar.getInstance().apply { timeInMillis = clampedStart }.get(Calendar.DAY_OF_WEEK)
                dayTotalsMs[dow] = (dayTotalsMs[dow] ?: 0L) + dur
            }

            while (events != null && events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName.orEmpty()
                val ts = event.timeStamp
                @Suppress("DEPRECATION")
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED,
                    UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                        val prev = activePkg
                        if (prev != null && prev != pkg && activeStartMs > 0L) {
                            creditInterval(prev, activeStartMs, ts)
                        }
                        activePkg = pkg
                        activeStartMs = ts
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                        if (activePkg == pkg && activeStartMs > 0L) {
                            creditInterval(pkg, activeStartMs, ts)
                            activePkg = null
                            activeStartMs = 0L
                        }
                    }
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.KEYGUARD_SHOWN,
                    UsageEvents.Event.DEVICE_SHUTDOWN -> {
                        val prev = activePkg
                        if (prev != null && activeStartMs > 0L) {
                            creditInterval(prev, activeStartMs, ts)
                            activePkg = null
                            activeStartMs = 0L
                        }
                    }
                }
            }
            val tailPkg = activePkg
            if (tailPkg != null && activeStartMs > 0L && now - activeStartMs < 30L * 60_000L) {
                creditInterval(tailPkg, activeStartMs, now)
            }

            val groupedToday = todayDurationsMs.entries
                .map { (pkg, ms) -> pkg to (ms / 60_000L) }
                .filter { it.second >= 1L }
                .sortedByDescending { it.second }

            val totalMin = (todayDurationsMs.values.sum() / 60_000L)
            val youtubeMin = groupedToday
                .filter { it.first.contains("youtube", ignoreCase = true) }
                .sumOf { it.second }

            val top = groupedToday.take(3).map { (pkg, mins) ->
                val label = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                }.getOrDefault(pkg.substringAfterLast('.'))
                AppScreenUsage(packageName = pkg, appName = label, minutes = mins)
            }

            val monToSunOrder = listOf(
                Calendar.MONDAY to "M",
                Calendar.TUESDAY to "T",
                Calendar.WEDNESDAY to "W",
                Calendar.THURSDAY to "T",
                Calendar.FRIDAY to "F",
                Calendar.SATURDAY to "S",
                Calendar.SUNDAY to "S",
            )
            val weeklyBars = monToSunOrder.map { (dow, letter) ->
                DailyScreenMinutes(letter, ((dayTotalsMs[dow] ?: 0L) / 60_000L).coerceAtMost(960L))
            }
            val activeDays = weeklyBars.count { it.minutes > 0L }.coerceAtLeast(1)
            val weeklyAvg = weeklyBars.sumOf { it.minutes } / activeDays

            DigitalWellbeingSnapshot(
                hasUsagePermission = true,
                totalMinutesToday = totalMin,
                topApps = top,
                weeklyDailyAverageMinutes = weeklyAvg,
                weeklyBars = weeklyBars,
                youtubeMinutesToday = youtubeMin,
            )
        }.getOrDefault(DigitalWellbeingSnapshot(hasUsagePermission = true))
    }

    private fun hasUsageStatsPermission(): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    private data class BluetoothSnapshot(
        val permissionGranted: Boolean,
        val wearables: List<WearableBatteryItem>,
        val cars: List<WearableBatteryItem>,
        val isCarConnected: Boolean,
        val hasActiveAudioAccessory: Boolean,
    )

    @SuppressLint("MissingPermission")
    private fun readBluetoothState(): BluetoothSnapshot {
        // Active Bluetooth audio output check doesn't even require BLUETOOTH_CONNECT on Android
        val activeAudioViaAudioManager = runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { dev ->
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_USB_HEADSET
            } == true
        }.getOrDefault(false)

        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        if (!granted) {
            return BluetoothSnapshot(
                permissionGranted = false,
                wearables = emptyList(),
                cars = emptyList(),
                isCarConnected = false,
                hasActiveAudioAccessory = activeAudioViaAudioManager,
            )
        }

        val wearables = mutableListOf<WearableBatteryItem>()
        val cars = mutableListOf<WearableBatteryItem>()
        var isCarConnected = false
        var activeBtAudio = activeAudioViaAudioManager

        runCatching {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                ?: return@runCatching
            val getBatteryMethod = runCatching { BluetoothDevice::class.java.getMethod("getBatteryLevel") }.getOrNull()
            val isConnectedMethod = runCatching { BluetoothDevice::class.java.getMethod("isConnected") }.getOrNull()

            adapter.bondedDevices.orEmpty().forEach { device ->
                val name = runCatching { device.name }.getOrNull().orEmpty()
                if (name.isBlank()) return@forEach
                val level = runCatching { getBatteryMethod?.invoke(device) as? Int ?: -1 }.getOrDefault(-1)
                val connected = runCatching { isConnectedMethod?.invoke(device) as? Boolean ?: false }.getOrDefault(false)
                val deviceClass = runCatching { device.bluetoothClass?.deviceClass ?: 0 }.getOrDefault(0)
                val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass ?: 0 }.getOrDefault(0)

                val isCar = deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO ||
                    CAR_KEYWORDS.any { name.contains(it, ignoreCase = true) }
                val isAudio = !isCar && (
                    majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                        AUDIO_KEYWORDS.any { name.contains(it, ignoreCase = true) }
                    )
                val isWearable = majorClass == BluetoothClass.Device.Major.WEARABLE ||
                    isAudio ||
                    WEARABLE_KEYWORDS.any { name.contains(it, ignoreCase = true) }

                if (isCar) {
                    if (connected) isCarConnected = true
                    cars.add(WearableBatteryItem(name, level, isCar = true, isConnected = connected))
                } else {
                    if (isAudio && connected) activeBtAudio = true
                    if (isWearable && level in 0..100) {
                        wearables.add(
                            WearableBatteryItem(
                                deviceName = name,
                                batteryPercent = level,
                                isCar = false,
                                isConnected = connected,
                                isAudioDevice = isAudio,
                            )
                        )
                    }
                }
            }
        }
        return BluetoothSnapshot(
            permissionGranted = true,
            wearables = wearables.sortedBy { it.batteryPercent }.take(4),
            cars = cars.sortedByDescending { it.isConnected }.take(2),
            isCarConnected = isCarConnected,
            hasActiveAudioAccessory = activeBtAudio,
        )
    }

    private fun readNextAlarm(): NextAlarmSnapshot = runCatching {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val info = am?.nextAlarmClock
        if (info != null && info.triggerTime > System.currentTimeMillis()) {
            NextAlarmSnapshot(
                triggerTimeMs = info.triggerTime,
                isSet = true,
            )
        } else {
            NextAlarmSnapshot(isSet = false)
        }
    }.getOrDefault(NextAlarmSnapshot(isSet = false))

    private fun readDoNotDisturbActive(): Boolean = runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }.getOrDefault(false)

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

    private suspend fun buildYouTubePicks(hour: Int, weather: WeatherData, siSnap: SystemIntelligenceSnapshot): List<YouTubePick> {
        // 1. Primary: real latest uploads from user's connected YouTube subscriptions / followed channels
        val personalized = runCatching { mediaAccounts.fetchPersonalizedYouTubePicks(maxResults = 3) }
            .getOrDefault(emptyList())
        if (personalized.isNotEmpty()) {
            return personalized
        }

        // 2. Fallback: align with user's custom News interests or System Intelligence context
        val picks = mutableListOf<YouTubePick>()
        val customInterests = runCatching { dataStore.newsInterests.first() }
            .getOrDefault(NewsInterestsConfig())
            .customTopics
        customInterests.take(2).forEach { topic ->
            picks.add(YouTubePick("Latest on $topic", "From your interests", "$topic latest"))
        }

        val dynamicTopic = siSnap.recentFiles
            .plus(siSnap.calendarEvents)
            .mapNotNull { it.tags.split(",").firstOrNull()?.trim() }
            .firstOrNull { it.length in 4..24 && !it.equals("calendar", true) && !it.equals("file", true) }
        if (!dynamicTopic.isNullOrBlank()) {
            picks.add(YouTubePick("Explore $dynamicTopic", "Based on your context", "$dynamicTopic overview"))
        }
        when {
            hour < 12 -> {
                picks.add(YouTubePick("Weekend coffee & focus ambience", "Lo-fi & chill", "morning coffee lofi focus music"))
                picks.add(YouTubePick("Tech & science weekly recap", "Briefings", "tech science weekly recap"))
            }
            hour < 17 -> {
                picks.add(YouTubePick("Deep work ambient soundscape", "Focus", "deep work ambient music"))
                picks.add(YouTubePick("10-minute stretch & mobility", "Wellness", "10 minute mobility stretch"))
            }
            else -> {
                picks.add(YouTubePick("Evening unwind & calm visuals", "Relaxation", "evening relaxing ${weather.condition.lowercase()} ambience"))
                picks.add(YouTubePick("Space & science mini-documentary", "Discovery", "space science mini documentary"))
            }
        }
        return picks.distinctBy { it.title }.take(2)
    }

    private fun buildNanoBananaPrompt(hour: Int, weather: WeatherData, todayPhoto: SiContextItem?): String {
        if (todayPhoto != null) {
            val subject = todayPhoto.shortDescription.ifBlank { todayPhoto.title }.take(60)
            return "Reimagine today's photo ($subject) as a warm Samsung One UI pastel editorial postcard with soft diffused glass lighting."
        }
        val timeWord = when {
            hour < 12 -> "morning"
            hour < 17 -> "afternoon"
            hour < 21 -> "golden hour evening"
            else -> "starry night"
        }
        return "A serene $timeWord view of ${weather.cityName} with ${weather.condition.lowercase()} skies, soft pastel One UI glass lighting, minimalist editorial photography."
    }

    private fun SiContextItem.matchesAny(keywords: List<String>): Boolean {
        val hay = "$title $subtitle $shortDescription $tags".lowercase()
        return keywords.any { hay.contains(it) }
    }

    companion object {
        private val EXCLUDED_USAGE_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.sec.android.app.launcher",
            "com.google.android.apps.nexuslauncher",
            "com.samsung.android.app.aodservice",
            "com.samsung.android.honeyboard",
            "com.google.android.inputmethod.latin",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.samsung.android.incallui",
            "com.android.settings.intelligence",
        )
        private val MESSAGE_KEYWORDS = listOf("whatsapp", "telegram", "messages", "sms", "signal", "messenger", "discord", "slack", "chat", "dm")
        private val COMM_KEYWORDS = listOf("missed call", "call", "gmail", "email", "mail", "outlook", "phone", "voicemail", "contact")
        private val SMARTHOME_KEYWORDS = listOf(
            "smartthings", "google home", "home assistant", "thermostat", "robot vacuum",
            "doorbell", "philips hue", "washer finished", "dryer finished", "air purifier", "smart home", "smart plug",
        )
        private val CAR_COMPANION_KEYWORDS = listOf("android auto", "tesla", "mybmw", "bluelink", "kia connect", "fordpass", "uconnect", "mercedes me", "myaudi", "volkswagen", "parking", "ev charging", "fuel level")
        private val TRAVEL_KEYWORDS = listOf("flight", "boarding", "airport", "train", "trenitalia", "italo", "hotel", "check-in", "booking", "airbnb", "gate", "reservation", "itinerary")
        private val CAR_KEYWORDS = listOf("car", "auto", "bmw", "audi", "mercedes", "tesla", "vw", "ford", "toyota", "honda", "hyundai", "kia", "fiat", "jeep", "mazda", "handsfree", "uconnect", "sync", "mbux", "carplay")
        private val AUDIO_KEYWORDS = listOf("buds", "airpods", "headphone", "wf-1000", "wh-1000", "bose", "jabra", "sennheiser", "beats", "speaker", "jbl", "marshall")
        private val WEARABLE_KEYWORDS = listOf("watch", "buds", "airpods", "ring", "band", "fit", "garmin", "pixel buds", "sony wf", "wh-1000", "headphone")

        private val OTP_KEYWORDS = listOf(
            "otp", "verification code", "security code", "one-time", "2fa", "auth code",
            "codice di verifica", "codice usa e getta", "codice sicurezza", "do not share this code",
        )
        private val OTP_DIGITS_REGEX = Regex("""\b\d{4,8}\b""")
        private val ONLINE_MEETING_KEYWORDS = listOf("meet.google", "zoom.us", "teams.microsoft", "webex", "http://", "https://", "online", "video call")
        private val NON_PLACE_SUBTITLE_KEYWORDS = listOf("holidays", "festività", "birthdays", "compleanni", "contacts", "@gmail.com", "@outlook.", "calendar", "personal")
        private val UTILITY_IMAGE_KEYWORDS = listOf("screenshot", "screen_shot", "receipt", "invoice", "fattura", "document", "qr code", "barcode", "whatsapp images", "meme")

        fun isOtpOrSpamMessage(item: SiContextItem): Boolean {
            val hay = "${item.title} ${item.subtitle} ${item.shortDescription} ${item.bodyText}".lowercase()
            if (OTP_KEYWORDS.any { hay.contains(it) }) return true
            if (OTP_DIGITS_REGEX.containsMatchIn(hay) && (hay.contains("code") || hay.contains("codice") || hay.contains("pin") || hay.contains("verify"))) {
                return true
            }
            return false
        }

        private fun scoreMessageUrgency(item: SiContextItem): Int {
            val text = "${item.title} ${item.shortDescription} ${item.bodyText}"
            var score = 0
            if (text.contains("?")) score += 20
            if (text.contains("urgent", true) || text.contains("asap", true) || text.contains("call me", true)) score += 30
            if (item.timestampMs > 0L) score += 5
            return score
        }

        fun isUtilityImage(item: SiContextItem): Boolean {
            val hay = "${item.title} ${item.subtitle} ${item.shortDescription} ${item.tags} ${item.uri}".lowercase()
            return UTILITY_IMAGE_KEYWORDS.any { hay.contains(it) }
        }

        fun extractRealPhysicalDestination(calendar: List<SiContextItem>, nowMs: Long): Pair<String, Long> {
            val soonWindowEnd = nowMs + 6L * 3_600_000L
            for (ev in calendar.sortedBy { it.timestampMs }) {
                if (ev.timestampMs !in (nowMs - 30L * 60_000L)..soonWindowEnd) continue
                val candidates = listOf(ev.shortDescription, ev.subtitle)
                for (raw in candidates) {
                    val cleaned = raw.trim()
                    if (cleaned.length < 4) continue
                    val lower = cleaned.lowercase()
                    if (ONLINE_MEETING_KEYWORDS.any { lower.contains(it) }) continue
                    if (NON_PLACE_SUBTITLE_KEYWORDS.any { lower.contains(it) }) continue
                    // Strip leading "2026-12-23 14:30 • " prefixes if SI formatted subtitle with date
                    val place = cleaned.substringAfter("•", cleaned).trim()
                    if (place.length >= 4 && !NON_PLACE_SUBTITLE_KEYWORDS.any { place.lowercase().contains(it) }) {
                        return place.take(56) to ev.timestampMs
                    }
                }
            }
            return "" to 0L
        }

        private fun isSameCalendarDay(tsMs: Long, refMs: Long): Boolean {
            if (tsMs <= 0L) return false
            val c1 = Calendar.getInstance().apply { timeInMillis = tsMs }
            val c2 = Calendar.getInstance().apply { timeInMillis = refMs }
            return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
                c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
        }
    }
}
