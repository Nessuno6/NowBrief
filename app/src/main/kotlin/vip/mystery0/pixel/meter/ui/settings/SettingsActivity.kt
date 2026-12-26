package com.kakao.taxi.ui.settings

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.R
import com.kakao.taxi.ai.AiCoreAvailability
import com.kakao.taxi.bes.BesBatteryClient
import com.kakao.taxi.data.model.BesConnectionStatus
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.MediaAccountsState
import com.kakao.taxi.data.model.NewsInterestsConfig
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.ui.CustomCardsManagerDialog
import com.kakao.taxi.ui.contentToIncludeList
import com.kakao.taxi.ui.mediaAccountsContent
import com.kakao.taxi.ui.newsInterestsContent
import kotlinx.coroutines.launch
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiAction
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiHeroScaffold
import com.kakao.taxi.oneui.OneUiListRow
import com.kakao.taxi.oneui.OneUiSectionLabel
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.OneUiSwitch
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.OneUiTheme
import com.kakao.taxi.si.SystemIntelligenceClient
import com.kakao.taxi.updater.GitHubUpdater
import com.kakao.taxi.util.StealthHelper

class SettingsActivity : ComponentActivity() {
    private val viewModel by viewModels<SettingsViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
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

        setContent {
            val isDark = isSystemInDarkTheme()
            OneUiTheme(darkTheme = isDark) {
                OneUiSettingsScreen(viewModel = viewModel, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun OneUiSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val aiCoreStatus by viewModel.aiCoreStatus.collectAsState()
    val siSnapshot by viewModel.siSnapshot.collectAsState()
    val besSnapshot by viewModel.besSnapshot.collectAsState()
    val isBesConsentGranted by viewModel.isBesConsentGranted.collectAsState(initial = false)
    val updateStatus by viewModel.manualUpdateStatus.collectAsState()
    val isBetaMode by viewModel.isBetaModeEnabled.collectAsState(initial = false)
    val isLiveUpdate by viewModel.isLiveUpdateEnabled.collectAsState(initial = true)
    val isShowLockscreen by viewModel.isShowOnLockscreenEnabled.collectAsState(initial = false)
    val isAutoStart by viewModel.isAutoStartServiceEnabled.collectAsState(initial = false)
    val isHideRecents by viewModel.isHideFromRecents.collectAsState(initial = false)
    val isStealth by viewModel.isStealthModeEnabled.collectAsState(initial = false)
    val isIgnoringBattery by viewModel.isIgnoringBatteryOptimizations.collectAsState()
    val healthSourceMode by viewModel.healthSourceMode.collectAsState(initial = "auto")
    val enabledCategories by viewModel.enabledBriefCategories.collectAsState(initial = BriefCategory.defaultEnabledKeys)
    val customCards by viewModel.customBriefCards.collectAsState(initial = emptyList())
    val newsInterests by viewModel.newsInterests.collectAsState(initial = NewsInterestsConfig())
    val mediaAccounts by viewModel.mediaAccounts.collectAsState(initial = MediaAccountsState())
    val mediaAuthBanner by viewModel.mediaAccountsManager.lastAuthMessage.collectAsState()
    val appSha1 = remember(viewModel) { viewModel.mediaAccountsManager.getAppSigningSha1() }
    val scope = rememberCoroutineScope()

    var showHealthPicker by remember { mutableStateOf(false) }
    var showContentToInclude by remember { mutableStateOf(false) }
    var showNewsInterests by remember { mutableStateOf(false) }
    var showMediaAccounts by remember { mutableStateOf(false) }
    var isResolvingChannel by remember { mutableStateOf(false) }
    var showCustomCardsDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = showContentToInclude || showNewsInterests || showMediaAccounts) {
        when {
            showMediaAccounts -> {
                showMediaAccounts = false
                viewModel.refreshMediaOnly()
            }
            showNewsInterests -> {
                showNewsInterests = false
                viewModel.refreshNewsOnly()
            }
            else -> showContentToInclude = false
        }
    }

    val siPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshIntelligence() }

    val besPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.setBesBatteryConsent(true) }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOverlaySettings()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    if (showMediaAccounts) {
        OneUiHeroScaffold(
            title = "YouTube & Spotify",
            subtitle = mediaAccounts.settingsSummary(),
            actions = emptyList(),
            upIcon = painterResource(R.drawable.nb_ic_chevron_up),
            backAction = OneUiAction(painterResource(R.drawable.nb_ic_back), "Back") {
                showMediaAccounts = false
                viewModel.refreshMediaOnly()
            },
            maxContentWidth = 680.dp,
        ) {
            mediaAccountsContent(
                state = mediaAccounts,
                appSha1 = appSha1,
                isResolvingChannel = isResolvingChannel,
                statusBanner = mediaAuthBanner,
                onSaveSpotifyClientId = viewModel::setSpotifyClientId,
                onSignInSpotify = { id ->
                    viewModel.setSpotifyClientId(id)
                    viewModel.mediaAccountsManager.startSpotifyLogin(context, id).onFailure {
                        Toast.makeText(context, it.message ?: "Unable to start Spotify login", Toast.LENGTH_SHORT).show()
                    }
                },
                onSignOutSpotify = viewModel::disconnectSpotify,
                onAddSpotifyArtist = viewModel::addSpotifyFavoriteArtist,
                onRemoveSpotifyArtist = viewModel::removeSpotifyFavoriteArtist,
                onAddSpotifyPlaylist = viewModel::addSpotifyFavoritePlaylist,
                onRemoveSpotifyPlaylist = viewModel::removeSpotifyFavoritePlaylist,
                onSaveYouTubeClientId = viewModel::setYouTubeClientId,
                onSignInYouTube = { id ->
                    viewModel.setYouTubeClientId(id)
                    viewModel.mediaAccountsManager.startYouTubeLogin(context, id).onFailure {
                        Toast.makeText(context, it.message ?: "Unable to start YouTube login", Toast.LENGTH_SHORT).show()
                    }
                },
                onSyncYouTubeSubscriptions = {
                    scope.launch {
                        viewModel.mediaAccountsManager.syncYouTubeSubscriptions()
                            .onSuccess { count ->
                                Toast.makeText(context, "Synced $count YouTube subscriptions", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure {
                                Toast.makeText(context, it.message ?: "Sync failed", Toast.LENGTH_SHORT).show()
                            }
                    }
                },
                onSignOutYouTube = viewModel::disconnectYouTube,
                onAddYouTubeChannel = { raw ->
                    scope.launch {
                        isResolvingChannel = true
                        try {
                            viewModel.mediaAccountsManager.resolveAndAddYouTubeChannel(raw)
                                .onSuccess { ch -> Toast.makeText(context, "Following ${ch.title}", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "Could not find channel", Toast.LENGTH_SHORT).show() }
                        } finally {
                            isResolvingChannel = false
                        }
                    }
                },
                onRemoveYouTubeChannel = viewModel::removeYouTubeChannel,
                onApplyAndRefresh = {
                    showMediaAccounts = false
                    viewModel.refreshMediaOnly()
                },
            )
        }
        return
    }

    if (showNewsInterests) {
        OneUiHeroScaffold(
            title = "News interests",
            subtitle = newsInterests.summaryLabel(),
            actions = emptyList(),
            upIcon = painterResource(R.drawable.nb_ic_chevron_up),
            backAction = OneUiAction(painterResource(R.drawable.nb_ic_back), "Back") {
                showNewsInterests = false
                viewModel.refreshNewsOnly()
            },
            maxContentWidth = 680.dp,
        ) {
            newsInterestsContent(
                config = newsInterests,
                onToggleTopic = { viewModel.toggleNewsInterestTopic(it.key) },
                onAddCustomTopic = viewModel::addCustomNewsTopic,
                onRemoveCustomTopic = viewModel::removeCustomNewsTopic,
                onResetDefaults = viewModel::resetNewsInterestsToDefault,
                onApplyAndRefresh = {
                    showNewsInterests = false
                    viewModel.refreshNewsOnly()
                },
            )
        }
        return
    }

    if (showContentToInclude) {
        OneUiHeroScaffold(
            title = "Content to include",
            subtitle = "${enabledCategories.size} of ${BriefCategory.entries.size} enabled",
            actions = emptyList(),
            upIcon = painterResource(R.drawable.nb_ic_chevron_up),
            backAction = OneUiAction(painterResource(R.drawable.nb_ic_back), "Back") { showContentToInclude = false },
            maxContentWidth = 680.dp,
        ) {
            contentToIncludeList(
                enabledKeys = enabledCategories,
                customCards = customCards,
                onToggleCategory = { cat, on -> viewModel.setBriefCategoryEnabled(cat.key, on) },
                onOpenCustomCards = { showCustomCardsDialog = true },
            )
        }
        if (showCustomCardsDialog) {
            CustomCardsManagerDialog(
                cards = customCards,
                onAddCard = viewModel::addCustomBriefCard,
                onDeleteCard = viewModel::deleteCustomBriefCard,
                onDismiss = { showCustomCardsDialog = false },
            )
        }
        return
    }

    OneUiHeroScaffold(
        title = "Settings",
        subtitle = "NowBrief ${BuildConfig.VERSION_NAME}",
        actions = emptyList(),
        upIcon = painterResource(R.drawable.nb_ic_chevron_up),
        backAction = OneUiAction(painterResource(R.drawable.nb_ic_back), "Back", onBack),
        maxContentWidth = 680.dp,
    ) {
        item(key = "sec-content") {
            OneUiSectionLabel("Now brief content")
            OneUiCardGroup {
                OneUiListRow(
                    title = "Content to include",
                    value = "${enabledCategories.size} of ${BriefCategory.entries.size} categories enabled",
                    summary = "Choose Health, Weather, Travel, Events, Routines, Messages, Gallery stories, News, YouTube, Nano Banana & Custom cards",
                    leadingIcon = painterResource(R.drawable.oui_ic_quick_settings),
                    onClick = { showContentToInclude = true },
                )
                OneUiListRow(
                    title = "News interests",
                    value = newsInterests.summaryLabel(),
                    summary = "Follow built-in news topics and custom keywords in Headlines & Now brief",
                    leadingIcon = painterResource(R.drawable.oui_ic_news),
                    onClick = { showNewsInterests = true },
                )
                OneUiListRow(
                    title = "YouTube & Spotify",
                    value = mediaAccounts.settingsSummary(),
                    summary = "Sign in via OAuth PKCE or add favorite artists, playlists & YouTube @channels",
                    leadingIcon = painterResource(R.drawable.oui_ic_audio_media_note),
                    showDivider = false,
                    onClick = { showMediaAccounts = true },
                )
            }
        }
        item(key = "sec-ai") {
            OneUiSectionLabel("On-device AI & System Intelligence")
            OneUiCardGroup {
                val aiValue = when (aiCoreStatus.availability) {
                    AiCoreAvailability.READY -> "Gemini Nano · Ready"
                    AiCoreAvailability.DOWNLOADABLE -> "Tap to download Gemini Nano"
                    AiCoreAvailability.DOWNLOADING -> aiCoreStatus.label
                    else -> aiCoreStatus.label
                }
                OneUiListRow(
                    title = "Android AICore",
                    value = aiValue,
                    summary = "100% on-device NPU inference with zero cloud API keys",
                    leadingIcon = painterResource(R.drawable.oui_tw_ic_ai_assistant),
                    onClick = {
                        if (aiCoreStatus.availability == AiCoreAvailability.DOWNLOADABLE) {
                            viewModel.downloadAiCoreModel()
                        } else {
                            viewModel.refreshIntelligence()
                        }
                    },
                )
                val siValue = when (siSnapshot.status) {
                    SiConnectionStatus.CONNECTED -> "Connected · ${siSnapshot.stats?.totalItems ?: 0} indexed"
                    SiConnectionStatus.PERMISSION_REQUIRED -> "Tap to grant permission"
                    SiConnectionStatus.LOCKED_IN_SI -> "Approve in System Intelligence"
                    SiConnectionStatus.NOT_INSTALLED -> "Not installed"
                }
                OneUiListRow(
                    title = "System Intelligence",
                    value = siValue,
                    summary = "Supplies private calendar events, notifications, and local LLM fallback",
                    leadingIcon = painterResource(R.drawable.oui_ic_summarize_notification),
                    onClick = {
                        when (siSnapshot.status) {
                            SiConnectionStatus.PERMISSION_REQUIRED ->
                                siPermissionLauncher.launch(SystemIntelligenceClient.PERMISSION_ACCESS_INDEXED_FILES)
                            SiConnectionStatus.LOCKED_IN_SI, SiConnectionStatus.CONNECTED ->
                                viewModel.openSystemIntelligenceApp()
                            SiConnectionStatus.NOT_INSTALLED ->
                                viewModel.refreshIntelligence()
                        }
                    },
                )
                val besValue = when (besSnapshot.status) {
                    BesConnectionStatus.CONNECTED -> "Connected · ${besSnapshot.devices.size} paired device(s)"
                    BesConnectionStatus.PERMISSION_REQUIRED -> "Tap to grant BES battery access"
                    BesConnectionStatus.SETUP_REQUIRED_IN_BES -> "Pair devices in Better Ecosystem Services"
                    BesConnectionStatus.PAUSED -> "Paused in BES"
                    BesConnectionStatus.NOT_INSTALLED -> "Better Ecosystem Services not installed"
                }
                OneUiListRow(
                    title = "BES paired device batteries",
                    value = besValue,
                    summary = "Reads battery & charging state of your other paired devices via BES",
                    leadingIcon = painterResource(R.drawable.oui_list_ic_general_device),
                    showDivider = false,
                    trailing = {
                        OneUiSwitch(
                            checked = isBesConsentGranted,
                            onCheckedChange = { enable ->
                                if (enable && viewModel.requiresBesRuntimePermission()) {
                                    besPermissionLauncher.launch(BesBatteryClient.PERMISSION_BES_DEVICES)
                                } else {
                                    viewModel.setBesBatteryConsent(enable)
                                }
                            },
                        )
                    },
                    onClick = {
                        when (besSnapshot.status) {
                            BesConnectionStatus.PERMISSION_REQUIRED -> {
                                if (viewModel.requiresBesRuntimePermission()) {
                                    besPermissionLauncher.launch(BesBatteryClient.PERMISSION_BES_DEVICES)
                                } else {
                                    viewModel.setBesBatteryConsent(true)
                                }
                            }
                            BesConnectionStatus.SETUP_REQUIRED_IN_BES, BesConnectionStatus.PAUSED, BesConnectionStatus.CONNECTED ->
                                viewModel.openBesApp()
                            BesConnectionStatus.NOT_INSTALLED -> viewModel.refreshIntelligence()
                        }
                    },
                )
            }
        }

        item(key = "sec-nowbar") {
            OneUiSectionLabel("Now Bar & live notifications")
            OneUiCardGroup {
                OneUiListRow(
                    title = "Now Bar integration",
                    summary = "Show live brief pill in Samsung Now Bar and status bar chip",
                    leadingIcon = painterResource(R.drawable.oui_ic_notifications_sound),
                    trailing = { OneUiSwitch(checked = isLiveUpdate, onCheckedChange = viewModel::setLiveUpdateEnabled) },
                    onClick = { viewModel.setLiveUpdateEnabled(!isLiveUpdate) },
                )
                OneUiListRow(
                    title = "Show on lock screen",
                    summary = "Keep live NowBrief notification visible while locked",
                    leadingIcon = painterResource(R.drawable.oui_quick_panel_icon_eye_comfort_shield),
                    trailing = { OneUiSwitch(checked = isShowLockscreen, onCheckedChange = viewModel::setShowOnLockscreenEnabled) },
                    onClick = { viewModel.setShowOnLockscreenEnabled(!isShowLockscreen) },
                )
                OneUiListRow(
                    title = "Auto-start on boot",
                    summary = "Restore live Now Bar service automatically after reboot",
                    leadingIcon = painterResource(R.drawable.oui_tw_ic_ab_power_mtrl),
                    trailing = { OneUiSwitch(checked = isAutoStart, onCheckedChange = viewModel::setAutoStartServiceEnabled) },
                    onClick = { viewModel.setAutoStartServiceEnabled(!isAutoStart) },
                )
                OneUiListRow(
                    title = "Battery optimization",
                    value = if (isIgnoringBattery) "Unrestricted" else "Restricted · tap to fix",
                    summary = "Prevent Android from pausing background updates",
                    leadingIcon = painterResource(R.drawable.oui_keyguard_battery_protection),
                    showDivider = false,
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = "package:${context.packageName}".toUri()
                            }
                        )
                    },
                )
            }
        }

        item(key = "sec-health-privacy") {
            OneUiSectionLabel("Vitals & privacy")
            OneUiCardGroup {
                val healthLabel = when (healthSourceMode) {
                    "health_connect" -> "Health Connect only"
                    "device_sensors" -> "Device sensors only"
                    else -> "Automatic (Health Connect + sensors)"
                }
                OneUiListRow(
                    title = "Health data source",
                    value = healthLabel,
                    leadingIcon = painterResource(R.drawable.nb_ic_vitals),
                    onClick = { showHealthPicker = true },
                )
                OneUiListRow(
                    title = "Hide from Recents",
                    summary = "Exclude NowBrief from the recent apps switcher",
                    leadingIcon = painterResource(R.drawable.oui_list_ic_mobile),
                    trailing = { OneUiSwitch(checked = isHideRecents, onCheckedChange = viewModel::setHideFromRecents) },
                    onClick = { viewModel.setHideFromRecents(!isHideRecents) },
                )
                OneUiListRow(
                    title = "Stealth mode",
                    summary = "Hide launcher icon and open NowBrief via Quick Settings tile",
                    leadingIcon = painterResource(R.drawable.oui_ic_quick_settings),
                    showDivider = false,
                    trailing = {
                        OneUiSwitch(
                            checked = isStealth,
                            onCheckedChange = { enabled ->
                                viewModel.setStealthModeEnabled(enabled)
                                StealthHelper.setIconHidden(context, enabled)
                            },
                        )
                    },
                    onClick = {
                        val next = !isStealth
                        viewModel.setStealthModeEnabled(next)
                        StealthHelper.setIconHidden(context, next)
                    },
                )
            }
        }

        item(key = "sec-updates-about") {
            OneUiSectionLabel("Updates & about")
            OneUiCardGroup {
                OneUiListRow(
                    title = "Check for updates",
                    value = updateStatus ?: "v${BuildConfig.VERSION_NAME} · Auto-checks every 24h",
                    summary = "GitHub Releases (${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO})",
                    leadingIcon = painterResource(R.drawable.nb_ic_download),
                    onClick = { viewModel.checkForUpdatesNow() },
                )
                OneUiListRow(
                    title = "Beta releases",
                    summary = if (isBetaMode) "Including pre-release builds" else "Stable releases only",
                    leadingIcon = painterResource(R.drawable.oui_list_ic_general_device),
                    trailing = { OneUiSwitch(checked = isBetaMode, onCheckedChange = viewModel::setBetaModeEnabled) },
                    onClick = { viewModel.setBetaModeEnabled(!isBetaMode) },
                )
                OneUiListRow(
                    title = "Open source repository",
                    value = "github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}",
                    summary = "Apache License 2.0 · Forked from MukulBolt9/xz",
                    leadingIcon = painterResource(R.drawable.oui_ic_info),
                    showDivider = false,
                    onClick = { uriHandler.openUri(GitHubUpdater.repoReleasesUrl) },
                )
            }
        }
    }

    if (showHealthPicker) {
        val options = listOf(
            "auto" to "Automatic (Health Connect + sensors)",
            "health_connect" to "Health Connect only",
            "device_sensors" to "Device sensors only",
        )
        Dialog(onDismissRequest = { showHealthPicker = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(OneUiShapes.Panel)
                    .background(OneUi.colors.surface)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Health data source", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                options.forEachIndexed { idx, (key, label) ->
                    OneUiListRow(
                        title = label,
                        value = if (healthSourceMode == key) "Selected" else null,
                        showDivider = idx < options.lastIndex,
                        onClick = {
                            viewModel.setHealthSourceMode(key)
                            showHealthPicker = false
                        },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OneUiTextButton("Close") { showHealthPicker = false }
                }
            }
        }
    }
}
