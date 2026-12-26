package com.kakao.taxi.ui.settings

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.ai.AiCoreBriefEngine
import com.kakao.taxi.bes.BesBatteryClient
import com.kakao.taxi.data.model.BesDevicesSnapshot
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.NetworkRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.media.MediaAccountsManager
import com.kakao.taxi.si.SystemIntelligenceClient
import com.kakao.taxi.updater.GitHubUpdater
import android.os.PowerManager as AndroidPowerManager

class SettingsViewModel(
    private val application: Application,
) : AndroidViewModel(application), KoinComponent {
    private val repository: NetworkRepository by inject()
    private val dataStoreRepo: DataStoreRepository by inject()
    private val powerManager: AndroidPowerManager by inject()
    private val aiCoreEngine: AiCoreBriefEngine by inject()
    private val siClient: SystemIntelligenceClient by inject()
    private val besClient: BesBatteryClient by inject()
    private val briefRepository: NowBriefRepository by inject()
    val mediaAccountsManager: MediaAccountsManager by inject()

    val aiCoreStatus = aiCoreEngine.status
    val siSnapshot = MutableStateFlow(SystemIntelligenceSnapshot())
    val besSnapshot = MutableStateFlow(BesDevicesSnapshot())
    val isBesConsentGranted = dataStoreRepo.isBesBatteryConsentGranted
    val manualUpdateStatus = MutableStateFlow<String?>(null)

    fun refreshIntelligence() {
        viewModelScope.launch {
            briefRepository.refreshAiCoreStatus()
            siSnapshot.value = briefRepository.refreshSystemIntelligenceOnly()
            val besConsent = dataStoreRepo.getBesBatteryConsentGranted()
            besSnapshot.value = besClient.fetchPairedBatteries(besConsent)
        }
    }

    fun setBesBatteryConsent(granted: Boolean) {
        viewModelScope.launch {
            dataStoreRepo.setBesBatteryConsentGranted(granted)
            besSnapshot.value = besClient.fetchPairedBatteries(granted, triggerRefresh = granted)
            briefRepository.refreshAll()
        }
    }

    fun openBesApp(): Boolean = besClient.openBesApp()
    fun requiresBesRuntimePermission(): Boolean = besClient.requiresSystemRuntimePermission()

    fun downloadAiCoreModel() {
        viewModelScope.launch {
            briefRepository.downloadAiCoreModel()
        }
    }

    fun openSystemIntelligenceApp(): Boolean = siClient.openSystemIntelligenceApp()

    fun checkForUpdatesNow() {
        viewModelScope.launch {
            manualUpdateStatus.value = "Checking GitHub Releases…"
            val betaMode = isBetaModeEnabled.first()
            GitHubUpdater.checkForUpdate(BuildConfig.VERSION_NAME, betaMode)
                .onSuccess { info ->
                    manualUpdateStatus.value = if (info.hasUpdate) {
                        "Update ${info.displayVersion} available — return to Home to install"
                    } else {
                        "Up to date (v${BuildConfig.VERSION_NAME})"
                    }
                }
                .onFailure { err ->
                    manualUpdateStatus.value = "Check failed: ${err.message ?: "Network error"}"
                }
        }
    }

    val healthSourceMode = dataStoreRepo.healthSourceMode
    val enabledBriefCategories = dataStoreRepo.enabledBriefCategories
    val customBriefCards = dataStoreRepo.customBriefCards
    val newsInterests = dataStoreRepo.newsInterests

    fun toggleNewsInterestTopic(key: String) {
        viewModelScope.launch { dataStoreRepo.toggleNewsInterestTopic(key) }
    }

    fun addCustomNewsTopic(topic: String) {
        viewModelScope.launch { dataStoreRepo.addCustomNewsTopic(topic) }
    }

    fun removeCustomNewsTopic(topic: String) {
        viewModelScope.launch { dataStoreRepo.removeCustomNewsTopic(topic) }
    }

    fun resetNewsInterestsToDefault() {
        viewModelScope.launch { dataStoreRepo.resetNewsInterestsToDefault() }
    }

    fun refreshNewsOnly() {
        viewModelScope.launch { briefRepository.refreshNewsOnly() }
    }

    val mediaAccounts = dataStoreRepo.mediaAccounts

    fun setSpotifyClientId(id: String) {
        viewModelScope.launch { dataStoreRepo.setSpotifyClientId(id) }
    }

    fun disconnectSpotify() {
        viewModelScope.launch { dataStoreRepo.disconnectSpotify() }
    }

    fun addSpotifyFavoriteArtist(artist: String) {
        viewModelScope.launch { dataStoreRepo.addSpotifyFavoriteArtist(artist) }
    }

    fun removeSpotifyFavoriteArtist(artist: String) {
        viewModelScope.launch { dataStoreRepo.removeSpotifyFavoriteArtist(artist) }
    }

    fun addSpotifyFavoritePlaylist(url: String) {
        viewModelScope.launch { dataStoreRepo.addSpotifyFavoritePlaylist(url) }
    }

    fun removeSpotifyFavoritePlaylist(url: String) {
        viewModelScope.launch { dataStoreRepo.removeSpotifyFavoritePlaylist(url) }
    }

    fun setYouTubeClientId(id: String) {
        viewModelScope.launch { dataStoreRepo.setYouTubeClientId(id) }
    }

    fun disconnectYouTube() {
        viewModelScope.launch { dataStoreRepo.disconnectYouTube() }
    }

    fun removeYouTubeChannel(channelId: String) {
        viewModelScope.launch { dataStoreRepo.removeYouTubeChannel(channelId) }
    }

    fun refreshMediaOnly() {
        viewModelScope.launch { briefRepository.refreshMediaOnly() }
    }

    fun setBriefCategoryEnabled(key: String, enabled: Boolean) {
        viewModelScope.launch { dataStoreRepo.setBriefCategoryEnabled(key, enabled) }
    }

    fun addCustomBriefCard(
        title: String,
        leadText: String,
        body: String,
        schedule: com.kakao.taxi.data.model.CustomCardSchedule = com.kakao.taxi.data.model.CustomCardSchedule.ALWAYS,
        actionUrl: String = "",
    ) {
        viewModelScope.launch { dataStoreRepo.addCustomBriefCard(title, leadText, body, schedule, actionUrl) }
    }

    fun deleteCustomBriefCard(id: String) {
        viewModelScope.launch { dataStoreRepo.deleteCustomBriefCard(id) }
    }

    fun setHealthSourceMode(mode: String) {
        viewModelScope.launch { dataStoreRepo.setHealthSourceMode(mode) }
    }

    val isStealthModeEnabled = dataStoreRepo.isStealthModeEnabled

    fun setStealthModeEnabled(enabled: Boolean) {
        viewModelScope.launch { dataStoreRepo.setStealthModeEnabled(enabled) }
    }

    val canOverlay = MutableStateFlow(true)
    val hasNotificationPermission = MutableStateFlow(true)
    val isIgnoringBatteryOptimizations = MutableStateFlow(true)
    val canEnableAutoStart = MutableStateFlow(false)

    val isServiceRunning = repository.isMonitoring

    // Overlay Settings
    val isOverlayEnabled = repository.isOverlayEnabled
    val overlayBgColor = repository.overlayBgColor
    val overlayTextColor = repository.overlayTextColor
    val overlayCornerRadius = repository.overlayCornerRadius
    val overlayTextSize = repository.overlayTextSize
    val overlayTextUp = repository.overlayTextUp
    val overlayTextDown = repository.overlayTextDown
    val overlayOrderUpFirst = repository.overlayOrderUpFirst
    val isOverlayLocked = repository.isOverlayLocked

    // Notification Settings
    val isNotificationEnabled = repository.isNotificationEnabled
    val isLiveUpdateEnabled = repository.isLiveUpdateEnabled
    val isShowOnLockscreenEnabled = repository.isShowOnLockscreenEnabled
    val notificationTextUp = repository.notificationTextUp
    val notificationTextDown = repository.notificationTextDown
    val notificationOrderUpFirst = repository.notificationOrderUpFirst
    val notificationDisplayMode = repository.notificationDisplayMode
    val notificationTextSize = repository.notificationTextSize
    val notificationUnitSize = repository.notificationUnitSize
    val notificationThreshold = repository.notificationThreshold
    val notificationLowTrafficMode = repository.notificationLowTrafficMode
    val notificationUseCustomColor = repository.notificationUseCustomColor
    val notificationColor = repository.notificationColor
    val isCompactSpeedTextEnabled = repository.isCompactSpeedTextEnabled
    val isBlankNotificationEnabled = repository.isBlankNotificationEnabled
    val isNotificationTransparentIconEnabled = repository.isNotificationTransparentIconEnabled

    // General Settings
    val samplingInterval = repository.samplingInterval
    val speedUnit = repository.speedUnit
    val isHideFromRecents = repository.isHideFromRecents
    val isOverlayUseDefaultColors = repository.isOverlayUseDefaultColors
    val isAutoStartServiceEnabled = repository.isAutoStartServiceEnabled
    val isOledThemeEnabled = repository.isOledThemeEnabled
    val isBetaModeEnabled = repository.isBetaModeEnabled

    init {
        refreshOverlaySettings()
    }

    fun refreshOverlaySettings() {
        viewModelScope.launch {
            canOverlay.value = Settings.canDrawOverlays(application)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasNotificationPermission.value = ContextCompat.checkSelfPermission(
                    application,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                hasNotificationPermission.value = true
            }
            isIgnoringBatteryOptimizations.value =
                powerManager.isIgnoringBatteryOptimizations(application.packageName)
            checkAutoStartPermissions()
            refreshIntelligence()
        }
    }

    private fun checkAutoStartPermissions() {
        val hasOverlayPermission = canOverlay.value
        val hasNotificationPermission = hasNotificationPermission.value

        val canEnable = hasOverlayPermission || hasNotificationPermission
        canEnableAutoStart.value = canEnable

        if (!canEnable && repository.isAutoStartServiceEnabled.value) {
            setAutoStartServiceEnabled(false)
        }
    }

    fun setOverlayEnabled(enabled: Boolean) = repository.setOverlayEnabled(enabled)
    fun setOverlayLocked(locked: Boolean) = repository.setOverlayLocked(locked)

    fun setSamplingInterval(interval: Long) = repository.setSamplingInterval(interval)
    fun setHideFromRecents(hide: Boolean) = repository.setHideFromRecents(hide)
    fun setOverlayBgColor(color: Int) = repository.setOverlayBgColor(color)
    fun setOverlayTextColor(color: Int) = repository.setOverlayTextColor(color)
    fun setOverlayCornerRadius(radius: Int) = repository.setOverlayCornerRadius(radius)
    fun setOverlayTextSize(size: Float) = repository.setOverlayTextSize(size)
    fun setOverlayTextUp(text: String) = repository.setOverlayTextUp(text)
    fun setOverlayTextDown(text: String) = repository.setOverlayTextDown(text)
    fun setOverlayOrderUpFirst(upFirst: Boolean) = repository.setOverlayOrderUpFirst(upFirst)

    fun setNotificationEnabled(enabled: Boolean) = repository.setNotificationEnabled(enabled)
    fun setLiveUpdateEnabled(enabled: Boolean) = repository.setLiveUpdateEnabled(enabled)
    fun setShowOnLockscreenEnabled(enabled: Boolean) = repository.setShowOnLockscreenEnabled(enabled)
    fun setNotificationTextUp(text: String) = repository.setNotificationTextUp(text)
    fun setNotificationTextDown(text: String) = repository.setNotificationTextDown(text)
    fun setNotificationOrderUpFirst(upFirst: Boolean) =
        repository.setNotificationOrderUpFirst(upFirst)

    fun setNotificationDisplayMode(mode: Int) = repository.setNotificationDisplayMode(mode)
    fun setNotificationTextSize(size: Float) = repository.setNotificationTextSize(size)
    fun setNotificationUnitSize(size: Float) = repository.setNotificationUnitSize(size)
    fun setOverlayUseDefaultColors(useDefault: Boolean) =
        repository.setOverlayUseDefaultColors(useDefault)
    fun setNotificationThreshold(threshold: Long) = repository.setNotificationThreshold(threshold)
    fun setNotificationLowTrafficMode(mode: Int) = repository.setNotificationLowTrafficMode(mode)
    fun setNotificationUseCustomColor(useCustom: Boolean) =
        repository.setNotificationUseCustomColor(useCustom)

    fun setNotificationColor(color: Int) = repository.setNotificationColor(color)

    fun setAutoStartServiceEnabled(enabled: Boolean) =
        repository.setAutoStartServiceEnabled(enabled)

    fun setSpeedUnit(unit: String) = repository.setSpeedUnit(unit)

    fun setOledThemeEnabled(enabled: Boolean) = repository.setOledThemeEnabled(enabled)

    fun setCompactSpeedTextEnabled(enabled: Boolean) = repository.setCompactSpeedTextEnabled(enabled)
    fun setBlankNotificationEnabled(enabled: Boolean) = repository.setBlankNotificationEnabled(enabled)
    fun setNotificationTransparentIconEnabled(enabled: Boolean) = repository.setNotificationTransparentIconEnabled(enabled)
    fun setBetaModeEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setBetaModeEnabled(enabled) }
    }
}
