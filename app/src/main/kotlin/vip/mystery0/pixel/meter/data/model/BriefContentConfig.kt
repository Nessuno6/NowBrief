package com.kakao.taxi.data.model

enum class BriefCategory(val key: String, val label: String) {
    HEALTH_WELLNESS("health_wellness", "Health and wellness"),
    DIGITAL_WELLBEING("digital_wellbeing", "Digital Wellbeing"),
    SMART_HOME("smart_home", "Smart home"),
    WEATHER("weather", "Weather"),
    TRAVEL("travel", "Travel"),
    EVENTS_TASKS("events_tasks", "Events and tasks"),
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
        val defaultEnabledKeys: Set<String> = entries.map { it.key }.toSet()
    }
}

data class CustomBriefCard(
    val id: String,
    val title: String,
    val leadText: String,
    val body: String,
)

data class AppScreenUsage(
    val appName: String,
    val minutes: Long,
)

data class DigitalWellbeingSnapshot(
    val hasUsagePermission: Boolean = false,
    val totalMinutesToday: Long = 0L,
    val topApps: List<AppScreenUsage> = emptyList(),
)

data class WearableBatteryItem(
    val deviceName: String,
    val batteryPercent: Int,
    val isCar: Boolean = false,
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

data class BriefExtendedTelemetry(
    val wellbeing: DigitalWellbeingSnapshot = DigitalWellbeingSnapshot(),
    val wearables: List<WearableBatteryItem> = emptyList(),
    val besSnapshot: BesDevicesSnapshot = BesDevicesSnapshot(),
    val carDevices: List<WearableBatteryItem> = emptyList(),
    val hasBluetoothPermission: Boolean = false,
    val deviceManagement: DeviceManagementSnapshot = DeviceManagementSnapshot(),
    val travelItems: List<SiContextItem> = emptyList(),
    val communicationItems: List<SiContextItem> = emptyList(),
    val textMessageItems: List<SiContextItem> = emptyList(),
    val smartHomeItems: List<SiContextItem> = emptyList(),
    val galleryStories: List<SiContextItem> = emptyList(),
    val trafficNote: String = "",
    val trafficDestination: String = "",
    val youtubePicks: List<YouTubePick> = emptyList(),
    val nanoBananaPrompt: String = "",
)
