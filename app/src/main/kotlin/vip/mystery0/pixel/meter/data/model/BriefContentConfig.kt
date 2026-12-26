package com.kakao.taxi.data.model

enum class BriefCategory(val key: String, val label: String) {
    HEALTH_WELLNESS("health_wellness", "Health and wellness"),
    DIGITAL_WELLBEING("digital_wellbeing", "Digital Wellbeing"),
    SMART_HOME("smart_home", "Smart home"),
    WEATHER("weather", "Weather"),
    TRAVEL("travel", "Travel"),
    EVENTS_TASKS("events_tasks", "Events and tasks"),
    ROUTINES_ALARMS("routines_alarms", "Routines and alarms"),
    COMMUNICATION("communication", "Communication"),
    TEXT_MESSAGES("text_messages", "Text messages"),
    WEARABLE_BATTERY("wearable_battery", "Wearable battery alerts"),
    DEVICE_MANAGEMENT("device_management", "Device management"),
    TRAFFIC_UPDATES("traffic_updates", "Traffic updates"),
    CAR_INFORMATION("car_information", "Car information"),
    GALLERY_STORIES("gallery_stories", "Gallery stories"),
    NEWS("news", "News"),
    MUSIC_PODCASTS("music_podcasts", "Music and podcasts"),
    YOUTUBE("youtube", "YouTube"),
    NANO_BANANA("nano_banana", "Nano Banana image creation"),
    ;

    companion object {
        /**
         * Opt-in categories disabled by default so the brief stays focused:
         * - TEXT_MESSAGES & COMMUNICATION duplicate normal Android notifications.
         * - SMART_HOME is noisy unless the user actually connects smart appliances.
         * All 17 categories remain toggleable anytime in "Content to include".
         */
        val optInOnlyKeys: Set<String> = setOf(
            TEXT_MESSAGES.key,
            COMMUNICATION.key,
            SMART_HOME.key,
        )
        val defaultEnabledKeys: Set<String> = entries.map { it.key }.toSet() - optInOnlyKeys
    }
}

enum class CustomCardSchedule(val key: String, val label: String) {
    ALWAYS("always", "Always"),
    MORNING("morning", "Morning"),
    AFTERNOON("afternoon", "Afternoon"),
    EVENING("evening", "Evening"),
    NIGHT("night", "Night"),
    WEEKDAYS("weekdays", "Weekdays"),
    WEEKENDS("weekends", "Weekends"),
    ;

    companion object {
        fun fromKey(key: String?): CustomCardSchedule =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ALWAYS
    }
}

data class CustomBriefCard(
    val id: String,
    val title: String,
    val leadText: String,
    val body: String,
    val schedule: CustomCardSchedule = CustomCardSchedule.ALWAYS,
    val actionUrl: String = "",
)

data class AppScreenUsage(
    val packageName: String = "",
    val appName: String,
    val minutes: Long,
)

data class DailyScreenMinutes(
    val dayLetter: String,
    val minutes: Long,
)

data class DigitalWellbeingSnapshot(
    val hasUsagePermission: Boolean = false,
    val totalMinutesToday: Long = 0L,
    val topApps: List<AppScreenUsage> = emptyList(),
    val weeklyDailyAverageMinutes: Long = 0L,
    val weeklyBars: List<DailyScreenMinutes> = emptyList(),
    val youtubeMinutesToday: Long = 0L,
)

data class WearableBatteryItem(
    val deviceName: String,
    val batteryPercent: Int,
    val isCar: Boolean = false,
    val isConnected: Boolean = false,
    val isAudioDevice: Boolean = false,
)

data class DeviceManagementSnapshot(
    val batteryPercent: Int = -1,
    val isCharging: Boolean = false,
    val freeStorageGb: Double = 0.0,
    val totalStorageGb: Double = 0.0,
    val availableRamGb: Double = 0.0,
    val totalRamGb: Double = 0.0,
)

data class YouTubePick(
    val title: String,
    val channel: String,
    val query: String,
    val videoId: String = "",
    val videoUrl: String = "",
    val thumbnailUrl: String? = null,
    val publishedAt: String = "",
    val isPersonalized: Boolean = false,
)

enum class BesConnectionStatus {
    NOT_INSTALLED,
    PERMISSION_REQUIRED,
    SETUP_REQUIRED_IN_BES,
    PAUSED,
    CONNECTED,
}

data class BesDeviceBattery(
    val peerId: String,
    val peerName: String,
    val deviceName: String,
    val kind: String,
    val percent: Int,
    val charging: Boolean,
    val isSelf: Boolean = false,
    val via: String = "",
    val casePercent: Int = -1,
    val updatedAtMs: Long = 0L,
)

data class BesDevicesSnapshot(
    val status: BesConnectionStatus = BesConnectionStatus.NOT_INSTALLED,
    val devices: List<BesDeviceBattery> = emptyList(),
    val onlinePeerCount: Int = 0,
    val sharingEnabled: Boolean = false,
)

data class HourlyWeatherSlot(
    val hourLabel: String,
    val tempC: Int,
    val condition: String,
)

data class NextAlarmSnapshot(
    val triggerTimeMs: Long = 0L,
    val isSet: Boolean = false,
    val label: String = "",
)

data class BriefTaskItem(
    val id: String,
    val title: String,
    val done: Boolean = false,
    val createdDate: String = "",
)

data class BriefExtendedTelemetry(
    val wellbeing: DigitalWellbeingSnapshot = DigitalWellbeingSnapshot(),
    val wearables: List<WearableBatteryItem> = emptyList(),
    val besSnapshot: BesDevicesSnapshot = BesDevicesSnapshot(),
    val carDevices: List<WearableBatteryItem> = emptyList(),
    val carNotifications: List<SiContextItem> = emptyList(),
    val isCarActivelyConnected: Boolean = false,
    val hasActiveAudioAccessory: Boolean = false,
    val hasBluetoothPermission: Boolean = false,
    val deviceManagement: DeviceManagementSnapshot = DeviceManagementSnapshot(),
    val nextAlarm: NextAlarmSnapshot = NextAlarmSnapshot(),
    val isDoNotDisturbActive: Boolean = false,
    val travelItems: List<SiContextItem> = emptyList(),
    val communicationItems: List<SiContextItem> = emptyList(),
    val textMessageItems: List<SiContextItem> = emptyList(),
    val smartHomeItems: List<SiContextItem> = emptyList(),
    val galleryStories: List<SiContextItem> = emptyList(),
    val trafficNote: String = "",
    val trafficDestination: String = "",
    val trafficEventTimestampMs: Long = 0L,
    val youtubePicks: List<YouTubePick> = emptyList(),
    val nanoBananaPrompt: String = "",
)
