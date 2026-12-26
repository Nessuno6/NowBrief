package com.kakao.taxi

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.kakao.taxi.bes.BesBatteryClient
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.HealthAggregator
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.data.repository.SamsungHealthDataRepository
import com.kakao.taxi.media.MediaAccountsManager
import com.kakao.taxi.oneui.OneUiTheme
import com.kakao.taxi.si.SystemIntelligenceClient
import com.kakao.taxi.ui.MainViewModel
import com.kakao.taxi.ui.NowBriefRoot
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<MainViewModel>()
    private val briefRepository: NowBriefRepository by inject()
    private val healthRepository: HealthConnectRepository by inject()
    private val samsungHealthRepository: SamsungHealthDataRepository by inject()
    private val healthAggregator: HealthAggregator by inject()
    private val dataStoreRepository: DataStoreRepository by inject()
    private val siClient: SystemIntelligenceClient by inject()
    private val besClient: BesBatteryClient by inject()
    private val mediaAccountsManager: MediaAccountsManager by inject()

    private var requestedTab by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        requestedTab = intent?.getIntExtra(EXTRA_INITIAL_TAB, 0) ?: 0
        enableHighRefreshRate()
        configureTabletWallpaperBlur()

        setContent {
            val darkOverride by viewModel.isDarkThemeEnabled.collectAsState(initial = false)
            val isDark = darkOverride || isSystemInDarkTheme()
            OneUiTheme(darkTheme = isDark) {
                NowBriefRoot(
                    viewModel = viewModel,
                    briefRepo = briefRepository,
                    healthRepo = healthRepository,
                    samsungHealthRepo = samsungHealthRepository,
                    healthAggregator = healthAggregator,
                    dataStoreRepo = dataStoreRepository,
                    siClient = siClient,
                    besClient = besClient,
                    mediaAccountsManager = mediaAccountsManager,
                    initialTab = requestedTab,
                    onDismissTabletSheet = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val tab = intent.getIntExtra(EXTRA_INITIAL_TAB, -1)
        if (tab >= 0) requestedTab = tab
    }

    private fun configureTabletWallpaperBlur() {
        val isTablet = resources.configuration.smallestScreenWidthDp >= 600
        if (!isTablet) return
        runCatching {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.setBackgroundBlurRadius(56)
            }
        }
    }

    private fun enableHighRefreshRate() {
        runCatching {
            val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else null
            val bestMode = disp?.supportedModes?.maxByOrNull { it.refreshRate }
            if (bestMode != null) {
                val lp = window.attributes
                lp.preferredDisplayModeId = bestMode.modeId
                lp.preferredRefreshRate = bestMode.refreshRate
                window.attributes = lp
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.frameRateBoostOnTouchEnabled = true
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
    }
}
