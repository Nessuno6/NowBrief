package com.kakao.taxi.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.R
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiAction
import com.kakao.taxi.oneui.OneUiBriefAtmosphere
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiDimens
import com.kakao.taxi.oneui.OneUiGoToTop
import com.kakao.taxi.oneui.OneUiHeroScaffold
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.OneUiTopActionPill
import com.kakao.taxi.oneui.OneUiTopEdgeVeil
import com.kakao.taxi.service.NowBriefService
import com.kakao.taxi.si.SystemIntelligenceClient
import com.kakao.taxi.ui.settings.SettingsActivity
import com.kakao.taxi.util.isServiceRunning
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

private const val PAGE_BRIEF = 0
private const val PAGE_WEATHER = 1
private const val PAGE_NEWS = 2
private const val PAGE_VITALS = 3
private const val PAGE_CONTENT_TO_INCLUDE = 4

@Composable
fun NowBriefRoot(
    viewModel: MainViewModel,
    briefRepo: NowBriefRepository,
    healthRepo: HealthConnectRepository,
    dataStoreRepo: DataStoreRepository,
    siClient: SystemIntelligenceClient,
    initialTab: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val briefState by briefRepo.briefState.collectAsState()
    val aiCoreLive by briefRepo.aiCoreStatus.collectAsState()
    val healthSnapshot by healthRepo.liveSnapshot.collectAsState()
    val enabledCategories by dataStoreRepo.enabledBriefCategories.collectAsState(initial = BriefCategory.defaultEnabledKeys)
    val customCards by dataStoreRepo.customBriefCards.collectAsState(initial = emptyList())
    val speed by viewModel.currentSpeed.collectAsState()
    val speedUnit by viewModel.speedUnit.collectAsState()
    val compactSpeed by viewModel.isCompactSpeedTextEnabled.collectAsState(initial = false)
    val isSpeedRunning by viewModel.isServiceRunning.collectAsState()
    val updateInfo by viewModel.updateAvailable.collectAsState()
    val downloadState by viewModel.downloadState.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val skippedVersion by viewModel.skippedUpdateVersion.collectAsState(initial = "")
    val isBetaMode by viewModel.isBetaModeEnabled.collectAsState(initial = false)

    var activePage by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var selectedNewsCategory by rememberSaveable { mutableStateOf("All") }
    var showCustomCardsDialog by rememberSaveable { mutableStateOf(false) }
    var waterCups by rememberSaveable { mutableIntStateOf(0) }
    var hcPermissionsGranted by remember { mutableStateOf(false) }
    var isNowBarRunning by remember { mutableStateOf(isServiceRunning(context, NowBriefService::class.java)) }

    val briefListState = rememberLazyListState()
    val weatherListState = rememberLazyListState()
    val newsListState = rememberLazyListState()
    val vitalsListState = rememberLazyListState()
    val contentListState = rememberLazyListState()
    val hazeState = remember { HazeState() }

    BackHandler(enabled = activePage != PAGE_BRIEF) {
        activePage = PAGE_BRIEF
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            briefRepo.clearLocationCache()
            scope.launch { briefRepo.refreshAll() }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            context.startForegroundService(Intent(context, NowBriefService::class.java))
            isNowBarRunning = true
        }
    }

    val siPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            if (granted) briefRepo.refreshAll()
            else briefRepo.refreshSystemIntelligenceOnly()
        }
    }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) scope.launch { briefRepo.refreshAll() }
    }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        scope.launch {
            hcPermissionsGranted = healthRepo.hasPermissions()
            healthRepo.snapshot()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isNowBarRunning = isServiceRunning(context, NowBriefService::class.java)
                scope.launch {
                    briefRepo.refreshAiCoreStatus()
                    briefRepo.refreshSystemIntelligenceOnly()
                    hcPermissionsGranted = healthRepo.hasPermissions()
                    healthRepo.snapshot()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        waterCups = dataStoreRepo.loadWaterCups()
        hcPermissionsGranted = healthRepo.hasPermissions()
        scope.launch { healthRepo.snapshot() }

        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        val staleMs = 15 * 60 * 1000L
        if (briefState.lastUpdated == 0L || (System.currentTimeMillis() - briefState.lastUpdated) > staleMs) {
            briefRepo.refreshAll()
        }
    }

    LaunchedEffect(skippedVersion, isBetaMode) {
        viewModel.checkForUpdates(BuildConfig.VERSION_NAME, skippedVersion, isBetaMode)
    }

    fun toggleNowBar(enable: Boolean) {
        if (!enable) {
            context.stopService(Intent(context, NowBriefService::class.java))
            isNowBarRunning = false
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
            )
            return
        }
        context.startForegroundService(Intent(context, NowBriefService::class.java))
        isNowBarRunning = true
    }

    val liveState = briefState.copy(aiCoreStatus = aiCoreLive)
    val openSettings = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
    val refreshAction = OneUiAction(
        icon = painterResource(R.drawable.nb_ic_refresh),
        label = "Refresh brief",
        onClick = {
            scope.launch {
                briefRepo.refreshAll()
                healthRepo.snapshot()
            }
        },
    )
    val contentConfigAction = OneUiAction(
        icon = painterResource(R.drawable.oui_ic_quick_settings),
        label = "Content to include",
        onClick = { activePage = PAGE_CONTENT_TO_INCLUDE },
    )
    val settingsAction = OneUiAction(
        icon = painterResource(R.drawable.oui_tw_ic_ab_setting_mtrl),
        label = "Settings",
        onClick = openSettings,
    )
    val backToBriefAction = OneUiAction(
        icon = painterResource(R.drawable.nb_ic_back),
        label = "Back to brief",
        onClick = { activePage = PAGE_BRIEF },
    )

    OneUiBriefAtmosphere {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 600.dp

            if (activePage == PAGE_BRIEF) {
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val showGoTop by remember { derivedStateOf { briefListState.firstVisibleItemIndex > 3 } }

                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = briefListState,
                        modifier = Modifier
                            .widthIn(max = if (isWide) 980.dp else 640.dp)
                            .fillMaxSize()
                            .hazeSource(hazeState),
                        contentPadding = PaddingValues(
                            start = if (isWide) 24.dp else 18.dp,
                            end = if (isWide) 24.dp else 18.dp,
                            bottom = navBottom + 44.dp,
                        ),
                    ) {
                        samsungNowBriefFeed(
                            state = liveState,
                            enabledCategories = enabledCategories,
                            customCards = customCards,
                            healthSnapshot = healthSnapshot,
                            waterCups = waterCups,
                            isWide = isWide,
                            isNowBarActive = isNowBarRunning,
                            onToggleNowBar = ::toggleNowBar,
                            onRefresh = { scope.launch { briefRepo.refreshAll() } },
                            onDownloadAiCore = { scope.launch { briefRepo.downloadAiCoreModel() } },
                            onRequestSiPermission = {
                                siPermissionLauncher.launch(SystemIntelligenceClient.PERMISSION_ACCESS_INDEXED_FILES)
                            },
                            onOpenSystemIntelligence = { siClient.openSystemIntelligenceApp() },
                            onRequestUsageAccess = {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            },
                            onRequestBluetoothPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                }
                            },
                            onOpenContentToInclude = { activePage = PAGE_CONTENT_TO_INCLUDE },
                            onOpenWeatherDetail = { activePage = PAGE_WEATHER },
                            onOpenNewsDetail = { activePage = PAGE_NEWS },
                            onOpenVitalsDetail = { activePage = PAGE_VITALS },
                            onOpenArticle = { article ->
                                if (article.url.isNotBlank()) {
                                    runCatching {
                                        CustomTabsIntent.Builder().build().launchUrl(context, article.url.toUri())
                                    }.onFailure {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, article.url.toUri()))
                                    }
                                }
                            },
                            onOpenMaps = { target ->
                                val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(target)}")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geoUri)) }
                            },
                            onOpenYouTubeSearch = { q ->
                                val ytUri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q)}")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, ytUri)) }
                            },
                            onCopyNanoBananaPrompt = { prompt ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Nano Banana prompt", prompt))
                                Toast.makeText(context, "Prompt copied — paste into Gemini or Nano Banana", Toast.LENGTH_SHORT).show()
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/app")))
                                }
                            },
                        )
                    }

                    OneUiTopEdgeVeil(hazeState, Modifier.align(Alignment.TopCenter))

                    OneUiTopActionPill(
                        actions = listOf(refreshAction, contentConfigAction, settingsAction),
                        hazeState = hazeState,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = OneUiDimens.TopPillTopOffset, end = OneUiDimens.TopPillEndMargin),
                    )

                    OneUiGoToTop(
                        visible = showGoTop,
                        icon = painterResource(R.drawable.nb_ic_chevron_up),
                        hazeState = hazeState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp),
                    ) {
                        scope.launch { briefListState.animateScrollToItem(0) }
                    }
                }
            } else {
                val (pageTitle, pageSub, pageListState) = when (activePage) {
                    PAGE_WEATHER -> Triple("Weather", liveState.weather.cityName, weatherListState)
                    PAGE_NEWS -> Triple("Headlines", "${liveState.news.size} keyless RSS stories", newsListState)
                    PAGE_CONTENT_TO_INCLUDE -> Triple("Content to include", "${enabledCategories.size} of ${BriefCategory.entries.size} enabled", contentListState)
                    else -> Triple("Vitals & health", "Health Connect & Now Bar", vitalsListState)
                }
                OneUiHeroScaffold(
                    title = pageTitle,
                    subtitle = pageSub,
                    actions = if (activePage == PAGE_CONTENT_TO_INCLUDE) emptyList() else listOf(refreshAction),
                    upIcon = painterResource(R.drawable.nb_ic_chevron_up),
                    hazeState = hazeState,
                    listState = pageListState,
                    backAction = backToBriefAction,
                    transparentBackground = activePage != PAGE_CONTENT_TO_INCLUDE,
                    maxContentWidth = if (isWide && activePage != PAGE_CONTENT_TO_INCLUDE) 980.dp else 680.dp,
                ) {
                    when (activePage) {
                        PAGE_CONTENT_TO_INCLUDE -> contentToIncludeList(
                            enabledKeys = enabledCategories,
                            customCards = customCards,
                            onToggleCategory = { cat, on ->
                                scope.launch { dataStoreRepo.setBriefCategoryEnabled(cat.key, on) }
                            },
                            onOpenCustomCards = { showCustomCardsDialog = true },
                        )
                        PAGE_WEATHER -> weatherTabContent(
                            weather = liveState.weather,
                            weatherSummary = liveState.summary.weatherSummary,
                            weatherAdvice = liveState.summary.weatherAdvice,
                            isWide = isWide,
                        )
                        PAGE_NEWS -> newsTabContent(
                            articles = liveState.news,
                            selectedCategory = selectedNewsCategory,
                            onSelectCategory = { selectedNewsCategory = it },
                            isWide = isWide,
                            onOpenArticle = { article ->
                                if (article.url.isNotBlank()) {
                                    runCatching {
                                        CustomTabsIntent.Builder().build().launchUrl(context, article.url.toUri())
                                    }.onFailure {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, article.url.toUri()))
                                    }
                                }
                            },
                            onRefresh = { scope.launch { briefRepo.refreshAll() } },
                        )
                        else -> vitalsTabContent(
                            healthSnapshot = healthSnapshot,
                            hcAvailable = healthRepo.isAvailable,
                            hcPermissionsGranted = hcPermissionsGranted,
                            waterCups = waterCups,
                            onAddWater = {
                                waterCups = (waterCups + 1).coerceAtMost(20)
                                scope.launch { dataStoreRepo.saveWaterCups(waterCups) }
                            },
                            onRemoveWater = {
                                waterCups = (waterCups - 1).coerceAtLeast(0)
                                scope.launch { dataStoreRepo.saveWaterCups(waterCups) }
                            },
                            onRequestHealthPermissions = {
                                hcPermissionLauncher.launch(healthRepo.requiredPermissions)
                            },
                            onRefreshHealth = {
                                scope.launch { healthRepo.snapshot() }
                            },
                            speed = speed,
                            speedUnit = speedUnit,
                            compactSpeed = compactSpeed,
                            isSpeedMeterRunning = isSpeedRunning,
                            onToggleSpeedMeter = { enabled ->
                                if (enabled) viewModel.startService() else viewModel.stopService()
                            },
                            isWide = isWide,
                        )
                    }
                }
            }
        }
    }

    if (showCustomCardsDialog) {
        CustomCardsManagerDialog(
            cards = customCards,
            onAddCard = { title, lead, body ->
                scope.launch { dataStoreRepo.addCustomBriefCard(title, lead, body) }
            },
            onDeleteCard = { id ->
                scope.launch { dataStoreRepo.deleteCustomBriefCard(id) }
            },
            onDismiss = { showCustomCardsDialog = false },
        )
    }

    // One UI 9 Update Dialog
    updateInfo?.let { info ->
        Dialog(
            onDismissRequest = {
                if (downloadState != MainViewModel.DownloadState.DOWNLOADING) viewModel.clearUpdateDialog()
            }
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(OneUiShapes.Panel)
                    .background(OneUi.colors.surface)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Update available", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                Text("NowBrief ${info.versionName} is ready to install.", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                if (info.releaseNotes.isNotBlank()) {
                    Text(info.releaseNotes.take(360), style = OneUi.type.listSecondary, color = OneUi.colors.onSurfaceVariant)
                }
                when (downloadState) {
                    MainViewModel.DownloadState.DOWNLOADING -> {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                            color = OneUi.colors.accent,
                            trackColor = OneUi.colors.surfaceContainer,
                        )
                        Text("Downloading ${(downloadProgress * 100).toInt()}%", style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant)
                    }
                    MainViewModel.DownloadState.READY_TO_INSTALL -> {
                        Text("Download complete. Tap Install to continue.", style = OneUi.type.listSecondary, color = OneUi.colors.positive)
                    }
                    MainViewModel.DownloadState.ERROR -> {
                        Text("Download failed. Open GitHub to install manually.", style = OneUi.type.listSecondary, color = OneUi.colors.negative)
                    }
                    MainViewModel.DownloadState.IDLE -> Unit
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (downloadState != MainViewModel.DownloadState.DOWNLOADING) {
                        OneUiTextButton("Skip") { viewModel.skipUpdate(info.versionName) }
                        Spacer(Modifier.width(8.dp))
                    }
                    when (downloadState) {
                        MainViewModel.DownloadState.IDLE -> {
                            OneUiCapsuleButton("Download", emphasized = true) { viewModel.downloadAndInstallUpdate() }
                        }
                        MainViewModel.DownloadState.READY_TO_INSTALL -> {
                            OneUiCapsuleButton("Install", emphasized = true) { viewModel.installDownloadedApk() }
                        }
                        MainViewModel.DownloadState.ERROR -> {
                            OneUiCapsuleButton("Open GitHub", emphasized = true) {
                                context.startActivity(Intent(Intent.ACTION_VIEW, info.htmlUrl.toUri()))
                            }
                        }
                        MainViewModel.DownloadState.DOWNLOADING -> {
                            OneUiCapsuleButton("Downloading…", enabled = false) {}
                        }
                    }
                }
            }
        }
    }
}
