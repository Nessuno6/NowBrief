package com.kakao.taxi.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.R
import com.kakao.taxi.ai.AiCoreBriefEngine
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import com.kakao.taxi.data.repository.NetworkRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.service.NetworkMonitorService
import com.kakao.taxi.si.SystemIntelligenceClient
import com.kakao.taxi.updater.GitHubUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainViewModel(
    private val application: Application,
) : AndroidViewModel(application), KoinComponent {
    companion object {
        private const val TAG = "MainViewModel"
    }

    private val repository: NetworkRepository by inject()
    private val briefRepository: NowBriefRepository by inject()
    private val aiCoreEngine: AiCoreBriefEngine by inject()
    private val siClient: SystemIntelligenceClient by inject()

    val currentSpeed = repository.netSpeed

    val isOverlayEnabled = repository.isOverlayEnabled
    val isNotificationEnabled = repository.isNotificationEnabled
    val isHideFromRecents = repository.isHideFromRecents

    val speedUnit = repository.speedUnit
    val isOledThemeEnabled = repository.isOledThemeEnabled
    val isDarkThemeEnabled = repository.isDarkThemeEnabled

    val aiCoreStatus = aiCoreEngine.status

    private val _siSnapshot = MutableStateFlow(SystemIntelligenceSnapshot())
    val siSnapshot = _siSnapshot.asStateFlow()

    fun refreshIntelligenceStatus() {
        viewModelScope.launch {
            briefRepository.refreshAiCoreStatus()
            _siSnapshot.value = briefRepository.refreshSystemIntelligenceOnly()
        }
    }

    fun downloadAiCoreModel() {
        viewModelScope.launch {
            briefRepository.downloadAiCoreModel()
        }
    }

    fun openSystemIntelligenceApp(): Boolean = siClient.openSystemIntelligenceApp()

    fun toggleDarkTheme() {
        repository.setDarkThemeEnabled(!isDarkThemeEnabled.value)
    }

    val isCompactSpeedTextEnabled = repository.isCompactSpeedTextEnabled
    val isBlankNotificationEnabled = repository.isBlankNotificationEnabled

    val isServiceRunning = repository.isMonitoring

    private val _serviceStartError = MutableStateFlow<Pair<String, String>?>(null)
    val serviceStartError = _serviceStartError.asStateFlow()

    data class UpdateInfo(
        val versionName: String,
        val url: String,
        val releaseNotes: String = "",
        val htmlUrl: String = GitHubUpdater.repoReleasesUrl,
        val isBeta: Boolean = false,
    )

    private val _updateAvailable = MutableStateFlow<UpdateInfo?>(null)
    val updateAvailable = _updateAvailable.asStateFlow()

    val skippedUpdateVersion = repository.skippedUpdateVersion
    val isBetaModeEnabled = repository.isBetaModeEnabled

    fun setBetaModeEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setBetaModeEnabled(enabled) }
    }

    // ── Update state ─────────────────────────────────────────────────
    enum class DownloadState { IDLE, DOWNLOADING, READY_TO_INSTALL, ERROR }

    private val _downloadState = MutableStateFlow(DownloadState.IDLE)
    val downloadState = _downloadState.asStateFlow()
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress = _downloadProgress.asStateFlow()
    private var pendingApkFile: File? = null
    private var latestApkUrl: String = ""

    fun checkForUpdates(currentVersion: String, skippedVersion: String, betaMode: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            GitHubUpdater.checkForUpdate(currentVersion, betaMode)
                .onSuccess { info ->
                    latestApkUrl = info.apkDownloadUrl
                    if (info.hasUpdate && info.versionName != skippedVersion && info.displayVersion != skippedVersion) {
                        _updateAvailable.value = UpdateInfo(
                            versionName = info.displayVersion,
                            url = info.apkDownloadUrl,
                            releaseNotes = info.releaseNotes,
                            htmlUrl = info.htmlUrl,
                            isBeta = info.isBeta,
                        )
                    }
                }
                .onFailure { e ->
                    Log.e(TAG, "checkForUpdates: failed", e)
                }
        }
    }

    /** Downloads the APK and triggers system install prompt — no browser needed */
    fun downloadAndInstallUpdate() {
        if (_downloadState.value == DownloadState.DOWNLOADING) return
        val apkUrl = latestApkUrl.ifBlank {
            _updateAvailable.value?.url ?: return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _downloadState.value = DownloadState.DOWNLOADING
            _downloadProgress.value = 0f
            try {
                val cacheDir = File(application.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(cacheDir, "NowBrief-update.apk")
                if (apkFile.exists()) apkFile.delete()

                val conn = URL(apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 60000
                conn.setRequestProperty("User-Agent", "NowBrief/${BuildConfig.VERSION_NAME}")
                conn.connect()
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: 1L
                var downloaded = 0L
                conn.inputStream.use { input ->
                    apkFile.outputStream().use { output ->
                        val buf = ByteArray(8192)
                        var n: Int
                        while (input.read(buf).also { n = it } != -1) {
                            output.write(buf, 0, n)
                            downloaded += n
                            _downloadProgress.value = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        }
                    }
                }
                pendingApkFile = apkFile
                _downloadState.value = DownloadState.READY_TO_INSTALL
            } catch (e: Exception) {
                Log.e(TAG, "downloadAndInstallUpdate: failed", e)
                _downloadState.value = DownloadState.ERROR
            }
        }
    }

    /** Opens system package installer with the downloaded APK */
    fun installDownloadedApk() {
        val file = pendingApkFile ?: return
        try {
            val uri = FileProvider.getUriForFile(
                application,
                "${application.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            application.startActivity(intent)
            _downloadState.value = DownloadState.IDLE
            _updateAvailable.value = null
        } catch (e: Exception) {
            Log.e(TAG, "installDownloadedApk: failed", e)
            _downloadState.value = DownloadState.ERROR
        }
    }

    fun resetDownloadState() {
        _downloadState.value = DownloadState.IDLE
    }

    fun skipUpdate(version: String) {
        viewModelScope.launch {
            repository.setSkippedUpdateVersion(version)
            _updateAvailable.value = null
        }
    }

    fun clearUpdateDialog() {
        _updateAvailable.value = null
    }

    fun startService() {
        _serviceStartError.value = null

        if (ContextCompat.checkSelfPermission(
                application,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            _serviceStartError.value =
                application.getString(R.string.error_notification_permission) to Settings.ACTION_APP_NOTIFICATION_SETTINGS
            return
        }

        if (isOverlayEnabled.value) {
            if (!Settings.canDrawOverlays(application)) {
                _serviceStartError.value =
                    application.getString(R.string.error_overlay_permission) to Settings.ACTION_MANAGE_OVERLAY_PERMISSION
                return
            }
        }

        val intent = Intent(application, NetworkMonitorService::class.java)
        try {
            repository.setSpeedMeterEnabled(true)
            application.startForegroundService(intent)
        } catch (e: Exception) {
            repository.setSpeedMeterEnabled(false)
            Log.e(TAG, "startService: start foreground service error", e)
            _serviceStartError.value =
                application.getString(
                    R.string.error_service_start_failed,
                    e.message,
                ) to Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        }
    }

    fun stopService(clearError: Boolean = true) {
        repository.setSpeedMeterEnabled(false)
        val intent = Intent(application, NetworkMonitorService::class.java)
        application.stopService(intent)

        if (clearError) {
            clearError()
        }
    }

    fun clearError() {
        _serviceStartError.value = null
    }

    fun setOverlayEnabled(enable: Boolean) {
        if (enable && isServiceRunning.value) {
            if (!Settings.canDrawOverlays(application)) {
                _serviceStartError.value =
                    application.getString(R.string.error_overlay_permission) to Settings.ACTION_MANAGE_OVERLAY_PERMISSION
                stopService(false)
            }
        }
        repository.setOverlayEnabled(enable)
    }

    fun setNotificationEnabled(enable: Boolean) {
        if (enable && isServiceRunning.value) {
            if (ContextCompat.checkSelfPermission(
                    application,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                _serviceStartError.value =
                    application.getString(R.string.error_notification_permission) to Settings.ACTION_APP_NOTIFICATION_SETTINGS
                stopService(false)
            }
        }
        repository.setNotificationEnabled(enable)
    }
}
