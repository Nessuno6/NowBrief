package com.kakao.taxi.ui

import android.Manifest
import android.app.Activity
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.R
import com.kakao.taxi.ai.BriefAudioPlayer
import com.kakao.taxi.bes.BesBatteryClient
import com.kakao.taxi.data.BriefRelevanceEngine
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.MediaAccountsState
import com.kakao.taxi.data.model.NewsInterestsConfig
import com.kakao.taxi.media.MediaAccountsManager
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.HealthAggregator
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.HealthDiagnostics
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.data.repository.SamsungHealthDataRepository
import com.kakao.taxi.oneui.NowBriefAudioWaveIcon
import com.kakao.taxi.oneui.NowBriefSparkleGlyph
import com.kakao.taxi.oneui.NowBriefStaggeredItem
import com.kakao.taxi.oneui.NowBriefSweepingGreeting
import com.kakao.taxi.oneui.rememberNowBriefSweepProgress
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiAction
import com.kakao.taxi.oneui.OneUiBriefAtmosphere
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiDotSpinner
import com.kakao.taxi.oneui.OneUiEasing
import com.kakao.taxi.oneui.OneUiGray
import com.kakao.taxi.oneui.OneUiHeroScaffold
import com.kakao.taxi.oneui.OneUiPullToRefreshIndicator
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.oneUiPopupEnter
import com.kakao.taxi.oneui.oneUiPopupExit
import com.kakao.taxi.oneui.recoilClickable
import com.kakao.taxi.service.NowBriefService
import com.kakao.taxi.si.SystemIntelligenceClient
import com.kakao.taxi.ui.settings.SettingsActivity
import com.kakao.taxi.util.isServiceRunning
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import java.util.Calendar

private const val PAGE_BRIEF = 0
private const val PAGE_WEATHER = 1
private const val PAGE_NEWS = 2
private const val PAGE_VITALS = 3
private const val PAGE_CONTENT_TO_INCLUDE = 4
private const val PAGE_NEWS_INTERESTS = 5
private const val PAGE_MEDIA_ACCOUNTS = 6

@Composable
fun NowBriefRoot(
    viewModel: MainViewModel,
    briefRepo: NowBriefRepository,
    healthRepo: HealthConnectRepository,
    samsungHealthRepo: SamsungHealthDataRepository,
    healthAggregator: HealthAggregator,
    dataStoreRepo: DataStoreRepository,
    siClient: SystemIntelligenceClient,
    besClient: BesBatteryClient,
    mediaAccountsManager: MediaAccountsManager,
    initialTab: Int = 0,
    onDismissTabletSheet: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val briefState by briefRepo.briefState.collectAsState()
    val aiCoreLive by briefRepo.aiCoreStatus.collectAsState()
    val healthSnapshot by healthRepo.liveSnapshot.collectAsState()
    val samsungHealthStatus by samsungHealthRepo.status.collectAsState()
    val enabledCategories by dataStoreRepo.enabledBriefCategories.collectAsState(initial = BriefCategory.defaultEnabledKeys)
    val customCards by dataStoreRepo.customBriefCards.collectAsState(initial = emptyList())
    val dismissedToday by dataStoreRepo.dismissedBriefCardsToday.collectAsState(initial = emptySet())
    val briefTasks by dataStoreRepo.briefTasks.collectAsState(initial = emptyList())
    val focusCompletedToday by dataStoreRepo.isFocusCompletedToday.collectAsState(initial = false)
    val dailyStepGoal by dataStoreRepo.dailyStepGoal.collectAsState(initial = 8000)
    val newsInterests by dataStoreRepo.newsInterests.collectAsState(initial = NewsInterestsConfig())
    val mediaAccounts by dataStoreRepo.mediaAccounts.collectAsState(initial = MediaAccountsState())
    val mediaAuthBanner by mediaAccountsManager.lastAuthMessage.collectAsState()
    val appSigningSha1 = remember(mediaAccountsManager) { mediaAccountsManager.getAppSigningSha1() }
    val speed by viewModel.currentSpeed.collectAsState()
    val speedUnit by viewModel.speedUnit.collectAsState()
    val compactSpeed by viewModel.isCompactSpeedTextEnabled.collectAsState(initial = false)
    val isSpeedRunning by viewModel.isServiceRunning.collectAsState()
    val updateInfo by viewModel.updateAvailable.collectAsState()
    val downloadState by viewModel.downloadState.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val skippedVersion by viewModel.skippedUpdateVersion.collectAsState(initial = "")
    val isBetaMode by viewModel.isBetaModeEnabled.collectAsState(initial = false)

    val audioPlayer = remember(context) { BriefAudioPlayer(context) }
    val isAudioPlaying by audioPlayer.isSpeaking.collectAsState()

    var activePage by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 6)) }
    LaunchedEffect(initialTab) {
        if (initialTab in 0..6) activePage = initialTab
    }
    var newsInterestsReturnPage by rememberSaveable { mutableIntStateOf(PAGE_NEWS) }
    var newsInterestsDirty by rememberSaveable { mutableStateOf(false) }
    var mediaAccountsDirty by rememberSaveable { mutableStateOf(false) }
    var isResolvingYouTubeChannel by remember { mutableStateOf(false) }
    var selectedNewsCategory by rememberSaveable { mutableStateOf("All") }
    var showCustomCardsDialog by rememberSaveable { mutableStateOf(false) }
    var showAddTaskDialog by rememberSaveable { mutableStateOf(false) }
    var showCornerMenu by remember { mutableStateOf(false) }
    var isUserPullRefreshing by remember { mutableStateOf(false) }
    var waterCups by rememberSaveable { mutableIntStateOf(0) }
    var hcPermissionsGranted by remember { mutableStateOf(false) }
    var healthDiagnostics by remember { mutableStateOf<HealthDiagnostics?>(null) }
    var activityRecognitionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var currentHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var isNowBarRunning by remember { mutableStateOf(isServiceRunning(context, NowBriefService::class.java)) }
    val samsungHealthInstalled = remember(healthAggregator) { healthAggregator.isSamsungHealthInstalled() }

    val briefListState = rememberLazyListState()
    val weatherListState = rememberLazyListState()
    val newsListState = rememberLazyListState()
    val vitalsListState = rememberLazyListState()
    val contentListState = rememberLazyListState()
    val newsInterestsListState = rememberLazyListState()
    val mediaAccountsListState = rememberLazyListState()
    val hazeState = remember { HazeState() }

    fun leaveNewsInterests(forceRefresh: Boolean = false) {
        val shouldRefresh = forceRefresh || newsInterestsDirty
        newsInterestsDirty = false
        selectedNewsCategory = "All"
        activePage = newsInterestsReturnPage
        if (shouldRefresh) {
            scope.launch { briefRepo.refreshNewsOnly() }
        }
    }

    fun leaveMediaAccounts(forceRefresh: Boolean = false) {
        val shouldRefresh = forceRefresh || mediaAccountsDirty
        mediaAccountsDirty = false
        mediaAccountsManager.clearAuthMessage()
        activePage = PAGE_BRIEF
        if (shouldRefresh) {
            scope.launch { briefRepo.refreshMediaOnly() }
        }
    }

    BackHandler(enabled = activePage != PAGE_BRIEF) {
        when (activePage) {
            PAGE_NEWS_INTERESTS -> leaveNewsInterests()
            PAGE_MEDIA_ACCOUNTS -> leaveMediaAccounts()
            else -> activePage = PAGE_BRIEF
        }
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
            scope.launch { dataStoreRepo.setNowBriefNowBarEnabled(true) }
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

    val besPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        scope.launch {
            dataStoreRepo.setBesBatteryConsentGranted(true)
            briefRepo.refreshAll()
        }
    }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        scope.launch {
            hcPermissionsGranted = healthRepo.hasPermissions()
            healthAggregator.getBestHealthSnapshot()
            healthDiagnostics = healthAggregator.diagnostics()
        }
    }

    val activityRecognitionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        activityRecognitionGranted = granted
        if (granted) {
            scope.launch {
                healthAggregator.getBestHealthSnapshot()
                healthDiagnostics = healthAggregator.diagnostics()
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    isNowBarRunning = isServiceRunning(context, NowBriefService::class.java)
                    activityRecognitionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
                    scope.launch {
                        waterCups = dataStoreRepo.loadWaterCups()
                        briefRepo.refreshAiCoreStatus()
                        briefRepo.refreshSystemIntelligenceOnly()
                        hcPermissionsGranted = healthRepo.hasPermissions()
                        healthAggregator.getBestHealthSnapshot()
                        healthDiagnostics = healthAggregator.diagnostics()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    // Immediately release AICore model & stop audio brief whenever NowBrief leaves foreground
                    audioPlayer.stop()
                    briefRepo.unloadAiModel("activity_stop")
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audioPlayer.shutdown()
            briefRepo.unloadAiModel("composable_dispose")
        }
    }

    LaunchedEffect(Unit) {
        waterCups = dataStoreRepo.loadWaterCups()
        hcPermissionsGranted = healthRepo.hasPermissions()
        scope.launch {
            healthAggregator.getBestHealthSnapshot()
            healthDiagnostics = healthAggregator.diagnostics()
        }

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
            scope.launch { dataStoreRepo.setNowBriefNowBarEnabled(false) }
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
        scope.launch { dataStoreRepo.setNowBriefNowBarEnabled(true) }
        context.startForegroundService(Intent(context, NowBriefService::class.java))
        isNowBarRunning = true
    }

    val liveState = briefState.copy(aiCoreStatus = aiCoreLive)
    val openSettings = { context.startActivity(Intent(context, SettingsActivity::class.java)) }

    val cardActions = BriefCardActions(
        onRefresh = {
            currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            scope.launch {
                briefRepo.refreshAll()
                healthAggregator.getBestHealthSnapshot()
                healthDiagnostics = healthAggregator.diagnostics()
            }
        },
        onDownloadAiCore = { scope.launch { briefRepo.downloadAiCoreModel() } },
        onRequestSiPermission = {
            siPermissionLauncher.launch(SystemIntelligenceClient.PERMISSION_ACCESS_INDEXED_FILES)
        },
        onOpenSystemIntelligence = { siClient.openSystemIntelligenceApp() },
        onGrantBesPermission = {
            if (besClient.requiresSystemRuntimePermission()) {
                besPermissionLauncher.launch(BesBatteryClient.PERMISSION_BES_DEVICES)
            } else {
                scope.launch {
                    dataStoreRepo.setBesBatteryConsentGranted(true)
                    briefRepo.refreshAll()
                }
            }
        },
        onOpenBesApp = { besClient.openBesApp() },
        onOpenContentToInclude = { activePage = PAGE_CONTENT_TO_INCLUDE },
        onOpenWeatherDetail = { activePage = PAGE_WEATHER },
        onOpenNewsDetail = { activePage = PAGE_NEWS },
        onOpenVitalsDetail = { activePage = PAGE_VITALS },
        onRequestHealthPermissions = { hcPermissionLauncher.launch(healthRepo.requiredPermissions) },
        onConnectSamsungHealth = {
            if (activity != null) {
                scope.launch {
                    val granted = samsungHealthRepo.requestPermissions(activity)
                    healthAggregator.getBestHealthSnapshot()
                    healthDiagnostics = healthAggregator.diagnostics()
                    if (!granted) {
                        val err = samsungHealthRepo.status.value.lastError
                        if (!err.isNullOrBlank()) {
                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        },
        onOpenSamsungHealth = {
            runCatching { context.startActivity(HealthAggregator.openSamsungHealthIntent()) }
                .onFailure { runCatching { context.startActivity(HealthAggregator.openHealthConnectIntent()) } }
        },
        onQuickAddWater = {
            waterCups = (waterCups + 1).coerceAtMost(20)
            scope.launch { dataStoreRepo.saveWaterCups(waterCups) }
        },
        onOpenClock = {
            val opened = runCatching {
                context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (!opened) {
                runCatching {
                    context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        },
        onOpenDndSettings = {
            runCatching { context.startActivity(Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)) }
                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) } }
        },
        onOpenCalendar = { timestampMs ->
            val targetMs = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()
            val calUri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(targetMs.toString()).build()
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, calUri)) }
        },
        onOpenDeviceCare = {
            runCatching { context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        },
        onOpenPhoto = { uriStr ->
            if (uriStr.isNotBlank()) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(uriStr), "image/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                }
            }
        },
        onToggleFocusCompleted = {
            scope.launch { dataStoreRepo.setFocusCompletedToday(!focusCompletedToday) }
        },
        onToggleTask = { id ->
            scope.launch { dataStoreRepo.toggleBriefTask(id) }
        },
        onAddTaskClick = { showAddTaskDialog = true },
        onOpenArticle = { article ->
            if (article.url.isNotBlank()) {
                runCatching { CustomTabsIntent.Builder().build().launchUrl(context, article.url.toUri()) }
                    .onFailure { context.startActivity(Intent(Intent.ACTION_VIEW, article.url.toUri())) }
            }
        },
        onOpenMaps = { target ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(target)}"))) }
        },
        onOpenYouTubePick = { pick ->
            val targetUrl = pick.videoUrl.ifBlank {
                "https://www.youtube.com/results?search_query=${Uri.encode(pick.query)}"
            }
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))) }
        },
        onCopyNanoBananaPrompt = { prompt ->
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Nano Banana prompt", prompt))
            Toast.makeText(context, "Prompt copied — paste into Gemini or Nano Banana", Toast.LENGTH_SHORT).show()
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/app"))) }
        },
        onOpenSpotify = { music ->
            launchSpotifyDirectly(context, music)
        },
        onOpenMediaAccounts = {
            activePage = PAGE_MEDIA_ACCOUNTS
        },
        onOpenCustomAction = { url ->
            launchCustomActionDirectly(context, url)
        },
        onDismissForToday = { key ->
            scope.launch { dataStoreRepo.dismissBriefCardForToday(key) }
        },
    )

    val heroTitle = briefHeadlineForHour(currentHour)
    val heroSubtitle = liveState.summary.greeting.ifBlank { "A calm look at what's ahead." }

    val cornerMenuButton: @Composable () -> Unit = {
        val density = LocalDensity.current
        val yOffsetPx = with(density) { 46.dp.roundToPx() }
        Box {
            val btnBg = if (OneUi.colors.isDark) Color(0x99262A36) else Color(0xD9FCFCFF)
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(btnBg)
                    .border(0.75.dp, OneUi.colors.glassRim, CircleShape)
                    .recoilClickable(RecoilKind.Button, CircleShape) { showCornerMenu = !showCornerMenu },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.oui_tw_ic_ab_setting_mtrl),
                    contentDescription = "Brief options",
                    tint = OneUi.colors.onSurface,
                    modifier = Modifier.size(19.dp),
                )
            }
            if (showCornerMenu) {
                Popup(
                    alignment = Alignment.TopEnd,
                    offset = IntOffset(0, yOffsetPx),
                    onDismissRequest = { showCornerMenu = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    val c = OneUi.colors
                    val menuFill = if (c.isDark) Color(0xEB222530) else Color(0xF5FCFCFF)
                    val menuRim = if (c.isDark) Color(0x26FFFFFF) else Color(0x14000000)
                    var visible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { visible = true }

                    AnimatedVisibility(
                        visible = visible,
                        enter = oneUiPopupEnter(TransformOrigin(0.95f, 0f)),
                        exit = oneUiPopupExit(TransformOrigin(0.95f, 0f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .width(220.dp)
                                .shadow(
                                    elevation = 8.dp,
                                    shape = OneUiShapes.Card,
                                    ambientColor = OneUiGray.G100.copy(alpha = 0.08f),
                                    spotColor = OneUiGray.G100.copy(alpha = 0.14f),
                                )
                                .clip(OneUiShapes.Card)
                                .background(menuFill)
                                .border(0.75.dp, menuRim, OneUiShapes.Card)
                                .padding(vertical = 8.dp),
                        ) {
                            OneUiPopupMenuRow(
                                title = "Content to include",
                                onClick = { showCornerMenu = false; activePage = PAGE_CONTENT_TO_INCLUDE },
                            )
                            OneUiPopupMenuRow(
                                title = "News interests",
                                onClick = {
                                    showCornerMenu = false
                                    newsInterestsReturnPage = PAGE_BRIEF
                                    activePage = PAGE_NEWS_INTERESTS
                                },
                            )
                            OneUiPopupMenuRow(
                                title = "YouTube & Spotify",
                                onClick = {
                                    showCornerMenu = false
                                    activePage = PAGE_MEDIA_ACCOUNTS
                                },
                            )
                            OneUiPopupMenuRow(
                                title = "Vitals & health",
                                onClick = { showCornerMenu = false; activePage = PAGE_VITALS },
                            )
                            OneUiPopupMenuRow(
                                title = "Add reminder",
                                onClick = { showCornerMenu = false; showAddTaskDialog = true },
                            )
                            OneUiPopupMenuRow(
                                title = "Refresh now",
                                onClick = { showCornerMenu = false; cardActions.onRefresh() },
                            )
                            OneUiPopupMenuRow(
                                title = if (isNowBarRunning) "Now Bar pill · On" else "Now Bar pill · Off",
                                accentText = isNowBarRunning,
                                onClick = { showCornerMenu = false; toggleNowBar(!isNowBarRunning) },
                            )
                            if (dismissedToday.isNotEmpty()) {
                                OneUiPopupMenuRow(
                                    title = "Restore hidden cards",
                                    onClick = { showCornerMenu = false; scope.launch { dataStoreRepo.clearDismissedBriefCardsToday() } },
                                )
                            }
                            OneUiPopupMenuRow(
                                title = "Settings",
                                showDivider = false,
                                onClick = { showCornerMenu = false; openSettings() },
                            )
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp
        val relevantCards = remember(
            liveState, healthSnapshot, enabledCategories, customCards, isTablet, dismissedToday,
            updateInfo, briefTasks, focusCompletedToday, dailyStepGoal, hcPermissionsGranted,
            samsungHealthStatus, currentHour,
        ) {
            BriefRelevanceEngine.selectRelevantCards(
                state = liveState,
                health = healthSnapshot,
                enabledCategories = enabledCategories,
                customCards = customCards,
                hourOfDay = currentHour,
                isTablet = isTablet,
                dismissedKeysToday = dismissedToday,
                hasAppUpdate = updateInfo != null,
                tasks = briefTasks,
                focusCompletedToday = focusCompletedToday,
                dailyStepGoal = dailyStepGoal,
                hcAvailable = healthRepo.isAvailable,
                hcPermissionsGranted = hcPermissionsGranted,
                samsungHealthInstalled = samsungHealthInstalled,
                samsungHealthSdkBundled = samsungHealthRepo.isSdkBundled,
                samsungHealthConnected = samsungHealthStatus.hasPermissions,
                samsungHealthNeedsDevMode = samsungHealthStatus.needsDeveloperMode,
            )
        }

        val openScale = remember { Animatable(0.93f) }
        val openAlpha = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            launch { openScale.animateTo(1f, tween(durationMillis = 400, easing = OneUiEasing.Default)) }
            launch { openAlpha.animateTo(1f, tween(durationMillis = 200, easing = LinearEasing)) }
        }

        val mainBriefContent: @Composable () -> Unit = {
            OneUiBriefAtmosphere(
                hourOfDay = currentHour,
                modifier = Modifier.graphicsLayer {
                    scaleX = openScale.value
                    scaleY = openScale.value
                    alpha = openAlpha.value
                    transformOrigin = TransformOrigin(0.85f, 0.45f)
                }
            ) {
                if (activePage == PAGE_BRIEF) {
                    val navBottom = if (isTablet) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val pullState = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = isUserPullRefreshing,
                        onRefresh = {
                            scope.launch {
                                isUserPullRefreshing = true
                                try {
                                    currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                                    briefRepo.refreshAll()
                                    healthAggregator.getBestHealthSnapshot()
                                    healthDiagnostics = healthAggregator.diagnostics()
                                } finally {
                                    isUserPullRefreshing = false
                                }
                            }
                        },
                        state = pullState,
                        indicator = {
                            OneUiPullToRefreshIndicator(
                                state = pullState,
                                isRefreshing = isUserPullRefreshing,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .then(if (!isTablet) Modifier.statusBarsPadding() else Modifier),
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            state = briefListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = if (isTablet) 28.dp else 18.dp,
                                end = if (isTablet) 28.dp else 18.dp,
                                top = if (isTablet) 24.dp else 0.dp,
                                bottom = navBottom + 36.dp,
                            ),
                        ) {
                            // Synchronized Samsung Now Brief entrance header:
                            // Twin Galaxy AI sparkles + sweeping greeting share one light wave & ink color,
                            // plus the One UI "Listen" audio briefing glass pill!
                            item(key = "nb-editorial-header") {
                                val sweepProgress = rememberNowBriefSweepProgress(
                                    text = heroTitle,
                                    isLoading = liveState.isLoading || isAudioPlaying,
                                )
                                var greetingWidthPx by remember { mutableFloatStateOf(0f) }
                                val btnBg = if (OneUi.colors.isDark) Color(0x99262A36) else Color(0xD9FCFCFF)

                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .then(if (!isTablet) Modifier.statusBarsPadding() else Modifier)
                                        .padding(top = if (isTablet) 4.dp else 30.dp, bottom = 6.dp),
                                ) {
                                    Column(
                                        Modifier.padding(start = 6.dp, end = 98.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        NowBriefSparkleGlyph(
                                            isAnimating = liveState.isLoading || isAudioPlaying,
                                            sweepProgress = sweepProgress,
                                            headerWidthPx = greetingWidthPx,
                                        )
                                        NowBriefSweepingGreeting(
                                            text = heroTitle,
                                            isLoading = liveState.isLoading || isAudioPlaying,
                                            fontSize = if (isTablet) 30.sp else 34.sp,
                                            sweepProgress = sweepProgress,
                                            onMeasuredWidthPx = { greetingWidthPx = it },
                                        )
                                        Text(
                                            text = heroSubtitle,
                                            style = OneUi.type.listPrimary.copy(fontSize = 16.5.sp, lineHeight = 22.sp),
                                            color = OneUi.colors.onSurface.copy(alpha = 0.84f),
                                        )
                                    }
                                    Row(
                                        Modifier.align(Alignment.TopEnd).padding(top = 24.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(if (isAudioPlaying) OneUi.colors.accent else btnBg)
                                                .border(0.75.dp, OneUi.colors.glassRim, CircleShape)
                                                .recoilClickable(RecoilKind.Button, CircleShape) {
                                                    audioPlayer.toggleSpeak(
                                                        heroTitle = heroTitle,
                                                        heroSubtitle = heroSubtitle,
                                                        cards = relevantCards,
                                                        state = liveState,
                                                        health = healthSnapshot,
                                                    )
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            NowBriefAudioWaveIcon(
                                                isPlaying = isAudioPlaying,
                                                color = if (isAudioPlaying) OneUiGray.G01 else OneUi.colors.onSurface,
                                            )
                                        }
                                        cornerMenuButton()
                                    }
                                }
                            }

                            if (liveState.isLoading && liveState.lastUpdated == 0L) {
                                // Match Samsung Now Brief frame 00:01: serene open pastel gradient while
                                // the greeting sweeps with Galaxy AI colours — zero duplicate spinners!
                                item(key = "nb-initial-space") {
                                    Spacer(Modifier.height(120.dp))
                                }
                            } else if (isTablet && relevantCards.size >= 2) {
                                // Height-balanced 2-column greedy masonry with One UI staggered reveal
                                val (leftCol, rightCol) = balanceTabletColumns(relevantCards)
                                item(key = "nb-tablet-masonry") {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            leftCol.forEachIndexed { idx, card ->
                                                NowBriefStaggeredItem(index = idx * 2) {
                                                    RelevantBriefBlock(card, liveState, waterCups, dailyStepGoal, isTablet = true, actions = cardActions)
                                                }
                                            }
                                        }
                                        Column(Modifier.weight(1f)) {
                                            rightCol.forEachIndexed { idx, card ->
                                                NowBriefStaggeredItem(index = idx * 2 + 1) {
                                                    RelevantBriefBlock(card, liveState, waterCups, dailyStepGoal, isTablet = true, actions = cardActions)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Phone single-column feed with One UI staggered upward reveal
                                items(relevantCards.size, key = { relevantCards[it].stableKey }) { idx ->
                                    NowBriefStaggeredItem(index = idx) {
                                        RelevantBriefBlock(relevantCards[idx], liveState, waterCups, dailyStepGoal, isTablet = isTablet, actions = cardActions)
                                    }
                                }
                            }

                            if (liveState.lastUpdated > 0L) {
                                item(key = "nb-quiet-footer") {
                                    Spacer(Modifier.height(26.dp))
                                    BriefQuietFooterCard(
                                        state = liveState,
                                        isNowBarActive = isNowBarRunning,
                                        onToggleNowBar = ::toggleNowBar,
                                        onDownloadAiCore = cardActions.onDownloadAiCore,
                                        onOpenContentToInclude = cardActions.onOpenContentToInclude,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val backToBriefAction = OneUiAction(painterResource(R.drawable.nb_ic_back), "Back") {
                        when (activePage) {
                            PAGE_NEWS_INTERESTS -> leaveNewsInterests()
                            PAGE_MEDIA_ACCOUNTS -> leaveMediaAccounts()
                            else -> activePage = PAGE_BRIEF
                        }
                    }
                    val refreshAction = OneUiAction(painterResource(R.drawable.nb_ic_refresh), "Refresh", cardActions.onRefresh)
                    val newsInterestsAction = OneUiAction(painterResource(R.drawable.oui_tw_ic_ab_edit_mtrl), "News interests") {
                        newsInterestsReturnPage = PAGE_NEWS
                        activePage = PAGE_NEWS_INTERESTS
                    }
                    val vitalsSubtitle = when {
                        samsungHealthStatus.hasPermissions && hcPermissionsGranted -> "Samsung Health · Health Connect"
                        samsungHealthStatus.hasPermissions -> "Samsung Health · Live"
                        hcPermissionsGranted -> "Health Connect · Live"
                        else -> "On-device vitals"
                    }
                    val (pageTitle, pageSub, pageListState) = when (activePage) {
                        PAGE_WEATHER -> Triple("Weather", liveState.weather.cityName, weatherListState)
                        PAGE_NEWS -> Triple("Headlines", "${liveState.news.size} stories · ${newsInterests.summaryLabel()}", newsListState)
                        PAGE_NEWS_INTERESTS -> Triple("News interests", newsInterests.summaryLabel(), newsInterestsListState)
                        PAGE_MEDIA_ACCOUNTS -> Triple("YouTube & Spotify", mediaAccounts.settingsSummary(), mediaAccountsListState)
                        PAGE_CONTENT_TO_INCLUDE -> Triple("Content to include", "${enabledCategories.size} of ${BriefCategory.entries.size} enabled", contentListState)
                        else -> Triple("Vitals & health", vitalsSubtitle, vitalsListState)
                    }
                    val pageActions = when (activePage) {
                        PAGE_CONTENT_TO_INCLUDE, PAGE_NEWS_INTERESTS, PAGE_MEDIA_ACCOUNTS -> emptyList()
                        PAGE_NEWS -> listOf(newsInterestsAction, refreshAction)
                        else -> listOf(refreshAction)
                    }
                    OneUiHeroScaffold(
                        title = pageTitle,
                        subtitle = pageSub,
                        actions = pageActions,
                        upIcon = painterResource(R.drawable.nb_ic_chevron_up),
                        hazeState = hazeState,
                        listState = pageListState,
                        backAction = backToBriefAction,
                        transparentBackground = activePage != PAGE_CONTENT_TO_INCLUDE,
                        compactHeader = activePage == PAGE_VITALS || activePage == PAGE_WEATHER || activePage == PAGE_NEWS || activePage == PAGE_NEWS_INTERESTS || activePage == PAGE_MEDIA_ACCOUNTS,
                        maxContentWidth = 680.dp,
                    ) {
                        when (activePage) {
                            PAGE_CONTENT_TO_INCLUDE -> contentToIncludeList(
                                enabledKeys = enabledCategories,
                                customCards = customCards,
                                onToggleCategory = { cat, on -> scope.launch { dataStoreRepo.setBriefCategoryEnabled(cat.key, on) } },
                                onOpenCustomCards = { showCustomCardsDialog = true },
                            )
                            PAGE_MEDIA_ACCOUNTS -> mediaAccountsContent(
                                state = mediaAccounts,
                                appSha1 = appSigningSha1,
                                isResolvingChannel = isResolvingYouTubeChannel,
                                statusBanner = mediaAuthBanner,
                                onSaveSpotifyClientId = { id -> scope.launch { dataStoreRepo.setSpotifyClientId(id) } },
                                onSignInSpotify = { id ->
                                    scope.launch { dataStoreRepo.setSpotifyClientId(id) }
                                    mediaAccountsManager.startSpotifyLogin(context, id).onFailure {
                                        Toast.makeText(context, it.message ?: "Unable to start Spotify login", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onSignOutSpotify = {
                                    mediaAccountsDirty = true
                                    scope.launch { dataStoreRepo.disconnectSpotify() }
                                },
                                onAddSpotifyArtist = { artist ->
                                    mediaAccountsDirty = true
                                    scope.launch { dataStoreRepo.addSpotifyFavoriteArtist(artist) }
                                },
                                onRemoveSpotifyArtist = { artist ->
                                    mediaAccountsDirty = true
                                    scope.launch { dataStoreRepo.removeSpotifyFavoriteArtist(artist) }
                                },
                                onAddSpotifyPlaylist = { url ->
                                    mediaAccountsDirty = true
                                    scope.launch { dataStoreRepo.addSpotifyFavoritePlaylist(url) }
                                },
                                onRemoveSpotifyPlaylist = { url ->
                                    mediaAccountsDirty = true
                                    scope.launch { dataStoreRepo.removeSpotifyFavoritePlaylist(url) }
                                },
                                onSaveYouTubeClientId = { id -> scope.launch { dataStoreRepo.setYouTubeClientId(id) } },
                                onSignInYouTube = { id ->
                                    scope.launch { dataStoreRepo.setYouTubeClientId(id) }
                                    mediaAccountsManager.startYouTubeLogin(context, id).onFailure {
                                        Toast.makeText(context, it.message ?: "Unable to start YouTube login", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onSyncYouTubeSubscriptions = {
                                    scope.launch {
                                        mediaAccountsManager.syncYouTubeSubscriptions()
                                            .onSuccess { count ->
                                                mediaAccountsDirty = true
                                                Toast.makeText(context, "Synced $count YouTube subscriptions", Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure {
                                                Toast.makeText(context, it.message ?: "Sync failed", Toast.LENGTH_SHORT).show()
                                            }
                                    }
                                },
                                onSignOutYouTube = {
                                    mediaAccountsDirty = true
                                    scope.launch { dataStoreRepo.disconnectYouTube() }
                                },
                                onAddYouTubeChannel = { raw ->
                                    scope.launch {
                                        isResolvingYouTubeChannel = true
                                        try {
                                            mediaAccountsManager.resolveAndAddYouTubeChannel(raw)
                                                .onSuccess { ch ->
                                                    mediaAccountsDirty = true
                                                    Toast.makeText(context, "Following ${ch.title}", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure {
                                                    Toast.makeText(context, it.message ?: "Could not find YouTube channel", Toast.LENGTH_SHORT).show()
                                                }
                                        } finally {
                                            isResolvingYouTubeChannel = false
                                        }
                                    }
                                },
                                onRemoveYouTubeChannel = { chId ->
                                    mediaAccountsDirty = true
                                    scope.launch { dataStoreRepo.removeYouTubeChannel(chId) }
                                },
                                onApplyAndRefresh = { leaveMediaAccounts(forceRefresh = true) },
                            )
                            PAGE_NEWS_INTERESTS -> newsInterestsContent(
                                config = newsInterests,
                                onToggleTopic = { topic ->
                                    newsInterestsDirty = true
                                    scope.launch { dataStoreRepo.toggleNewsInterestTopic(topic.key) }
                                },
                                onAddCustomTopic = { topic ->
                                    newsInterestsDirty = true
                                    scope.launch { dataStoreRepo.addCustomNewsTopic(topic) }
                                },
                                onRemoveCustomTopic = { topic ->
                                    newsInterestsDirty = true
                                    scope.launch { dataStoreRepo.removeCustomNewsTopic(topic) }
                                },
                                onResetDefaults = {
                                    newsInterestsDirty = true
                                    scope.launch { dataStoreRepo.resetNewsInterestsToDefault() }
                                },
                                onApplyAndRefresh = { leaveNewsInterests(forceRefresh = true) },
                            )
                            PAGE_WEATHER -> weatherTabContent(
                                weather = liveState.weather,
                                weatherSummary = liveState.summary.weatherSummary,
                                weatherAdvice = liveState.summary.weatherAdvice,
                                isWide = isTablet,
                            )
                            PAGE_NEWS -> newsTabContent(
                                articles = liveState.news,
                                interests = newsInterests,
                                selectedCategory = selectedNewsCategory,
                                onSelectCategory = { selectedNewsCategory = it },
                                onOpenInterests = {
                                    newsInterestsReturnPage = PAGE_NEWS
                                    activePage = PAGE_NEWS_INTERESTS
                                },
                                isWide = isTablet,
                                onOpenArticle = cardActions.onOpenArticle,
                                onRefresh = cardActions.onRefresh,
                            )
                            else -> vitalsTabContent(
                                healthSnapshot = healthSnapshot,
                                healthDiagnostics = healthDiagnostics,
                                hcAvailable = healthRepo.isAvailable,
                                hcPermissionsGranted = hcPermissionsGranted,
                                samsungHealthSdkBundled = samsungHealthRepo.isSdkBundled,
                                samsungHealthInstalled = samsungHealthInstalled,
                                samsungHealthConnected = samsungHealthStatus.hasPermissions,
                                samsungHealthStatusMessage = samsungHealthStatus.lastError,
                                activityRecognitionGranted = activityRecognitionGranted,
                                dailyStepGoal = dailyStepGoal,
                                onSetDailyStepGoal = { goal -> scope.launch { dataStoreRepo.setDailyStepGoal(goal) } },
                                waterCups = waterCups,
                                onAddWater = {
                                    waterCups = (waterCups + 1).coerceAtMost(20)
                                    scope.launch { dataStoreRepo.saveWaterCups(waterCups) }
                                },
                                onRemoveWater = {
                                    waterCups = (waterCups - 1).coerceAtLeast(0)
                                    scope.launch { dataStoreRepo.saveWaterCups(waterCups) }
                                },
                                onConnectSamsungHealth = cardActions.onConnectSamsungHealth,
                                onRequestHealthPermissions = { hcPermissionLauncher.launch(healthRepo.requiredPermissions) },
                                onRequestActivityRecognition = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        activityRecognitionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                    }
                                },
                                onOpenSamsungHealth = cardActions.onOpenSamsungHealth,
                                onOpenHealthConnectSettings = {
                                    runCatching { context.startActivity(HealthAggregator.openHealthConnectIntent()) }
                                },
                                onRefreshHealth = {
                                    scope.launch {
                                        healthAggregator.getBestHealthSnapshot()
                                        healthDiagnostics = healthAggregator.diagnostics()
                                    }
                                },
                                speed = speed,
                                speedUnit = speedUnit,
                                compactSpeed = compactSpeed,
                                isSpeedMeterRunning = isSpeedRunning,
                                onToggleSpeedMeter = { enabled -> if (enabled) viewModel.startService() else viewModel.stopService() },
                                isWide = isTablet,
                            )
                        }
                    }
                }
            }
        }

        if (isTablet) {
            // Samsung Tablet Now Brief floating centered rounded card over blurred live wallpaper!
            val sheetShape = RoundedCornerShape(28.dp)
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (activePage != PAGE_BRIEF) activePage = PAGE_BRIEF else onDismissTabletSheet()
                        },
                    )
                    .padding(horizontal = 32.dp, vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                        .shadow(24.dp, sheetShape, ambientColor = OneUiGray.G100.copy(alpha = 0.20f), spotColor = OneUiGray.G100.copy(alpha = 0.25f))
                        .clip(sheetShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}, // consume clicks inside sheet
                        ),
                ) {
                    mainBriefContent()
                }
            }
        } else {
            // Phone full-bleed edge-to-edge Now Brief
            mainBriefContent()
        }
    }

    if (showCustomCardsDialog) {
        CustomCardsManagerDialog(
            cards = customCards,
            onAddCard = { title, lead, body, sched, actionUrl ->
                scope.launch { dataStoreRepo.addCustomBriefCard(title, lead, body, sched, actionUrl) }
            },
            onDeleteCard = { id -> scope.launch { dataStoreRepo.deleteCustomBriefCard(id) } },
            onDismiss = { showCustomCardsDialog = false },
        )
    }

    if (showAddTaskDialog) {
        var taskDraft by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showAddTaskDialog = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(OneUiShapes.Panel)
                    .background(OneUi.colors.surface)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Add reminder", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                Text(
                    "Pin a quick reminder or task directly in your Now Brief feed.",
                    style = OneUi.type.listSecondary,
                    color = OneUi.colors.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = taskDraft,
                    onValueChange = { taskDraft = it },
                    label = { Text("What do you want to remember?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OneUiTextButton("Cancel") { showAddTaskDialog = false }
                    Spacer(Modifier.width(8.dp))
                    OneUiCapsuleButton("Add", emphasized = true, enabled = taskDraft.isNotBlank()) {
                        scope.launch { dataStoreRepo.addBriefTask(taskDraft) }
                        showAddTaskDialog = false
                    }
                }
            }
        }
    }

    // One UI 9 Update Dialog
    updateInfo?.let { info ->
        Dialog(onDismissRequest = { if (downloadState != MainViewModel.DownloadState.DOWNLOADING) viewModel.clearUpdateDialog() }) {
            Column(
                Modifier.fillMaxWidth().clip(OneUiShapes.Panel).background(OneUi.colors.surface).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Update available", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                Text("NowBrief ${info.versionName} is ready to install.", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                if (info.releaseNotes.isNotBlank()) Text(info.releaseNotes.take(360), style = OneUi.type.listSecondary, color = OneUi.colors.onSurfaceVariant)
                when (downloadState) {
                    MainViewModel.DownloadState.DOWNLOADING -> {
                        LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth().clip(CircleShape), color = OneUi.colors.accent, trackColor = OneUi.colors.surfaceContainer)
                        Text("Downloading ${(downloadProgress * 100).toInt()}%", style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant)
                    }
                    MainViewModel.DownloadState.READY_TO_INSTALL -> Text("Download complete. Tap Install to continue.", style = OneUi.type.listSecondary, color = OneUi.colors.positive)
                    MainViewModel.DownloadState.ERROR -> Text("Download failed. Open GitHub to install manually.", style = OneUi.type.listSecondary, color = OneUi.colors.negative)
                    MainViewModel.DownloadState.IDLE -> Unit
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (downloadState != MainViewModel.DownloadState.DOWNLOADING) {
                        OneUiTextButton("Skip") { viewModel.skipUpdate(info.versionName) }
                        Spacer(Modifier.width(8.dp))
                    }
                    when (downloadState) {
                        MainViewModel.DownloadState.IDLE -> OneUiCapsuleButton("Download", emphasized = true) { viewModel.downloadAndInstallUpdate() }
                        MainViewModel.DownloadState.READY_TO_INSTALL -> OneUiCapsuleButton("Install", emphasized = true) { viewModel.installDownloadedApk() }
                        MainViewModel.DownloadState.ERROR -> OneUiCapsuleButton("Open GitHub", emphasized = true) { context.startActivity(Intent(Intent.ACTION_VIEW, info.htmlUrl.toUri())) }
                        MainViewModel.DownloadState.DOWNLOADING -> OneUiCapsuleButton("Downloading…", enabled = false) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun OneUiPopupMenuRow(
    title: String,
    accentText: Boolean = false,
    showDivider: Boolean = true,
    onClick: () -> Unit,
) {
    val c = OneUi.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .clip(OneUiShapes.TileSmall)
                .recoilClickable(RecoilKind.List, OneUiShapes.TileSmall, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = OneUi.type.body.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Medium),
                color = if (accentText) c.accent else c.onSurface,
                maxLines = 1,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                thickness = 0.5.dp,
                color = c.divider,
            )
        }
    }
}

private fun estimatedTabletCardHeight(card: com.kakao.taxi.data.RelevantBriefCard): Int = when (card) {
    is com.kakao.taxi.data.RelevantBriefCard.News -> 390
    is com.kakao.taxi.data.RelevantBriefCard.Weather -> 310
    is com.kakao.taxi.data.RelevantBriefCard.DigitalWellbeing -> 260
    is com.kakao.taxi.data.RelevantBriefCard.DeviceBatteries -> 210 + card.besDevices.size * 32
    is com.kakao.taxi.data.RelevantBriefCard.Events -> if (card.events.size == 1) 110 else 160 + card.events.size * 42
    is com.kakao.taxi.data.RelevantBriefCard.Gallery -> 240
    is com.kakao.taxi.data.RelevantBriefCard.Sleep -> 220
    is com.kakao.taxi.data.RelevantBriefCard.Energy -> 240
    is com.kakao.taxi.data.RelevantBriefCard.NextAlarm -> 195
    is com.kakao.taxi.data.RelevantBriefCard.FocusAndTasks -> 170 + card.tasks.size * 34
    is com.kakao.taxi.data.RelevantBriefCard.DailyRecap -> 210
    is com.kakao.taxi.data.RelevantBriefCard.HealthSetup -> 185
    is com.kakao.taxi.data.RelevantBriefCard.YouTube -> 200
    is com.kakao.taxi.data.RelevantBriefCard.Music -> 165
    is com.kakao.taxi.data.RelevantBriefCard.NanoBanana -> 175
    else -> 180
}

private fun balanceTabletColumns(
    cards: List<com.kakao.taxi.data.RelevantBriefCard>,
): Pair<List<com.kakao.taxi.data.RelevantBriefCard>, List<com.kakao.taxi.data.RelevantBriefCard>> {
    val left = mutableListOf<com.kakao.taxi.data.RelevantBriefCard>()
    val right = mutableListOf<com.kakao.taxi.data.RelevantBriefCard>()
    var leftHeight = 0
    var rightHeight = 0
    cards.forEach { card ->
        val h = estimatedTabletCardHeight(card)
        if (leftHeight <= rightHeight) {
            left.add(card)
            leftHeight += h
        } else {
            right.add(card)
            rightHeight += h
        }
    }
    return left to right
}

private const val SPOTIFY_PACKAGE = "com.spotify.music"

private fun isSpotifyInstalled(context: Context): Boolean = runCatching {
    context.packageManager.getPackageInfo(SPOTIFY_PACKAGE, 0)
    true
}.getOrDefault(false)

private fun launchSpotifyDirectly(context: Context, music: com.kakao.taxi.data.model.MusicRecommendation) {
    val spotifyInstalled = isSpotifyInstalled(context)
    val directTrackUri = music.spotifyUri.takeIf {
        it.startsWith("spotify:track:", true) ||
            it.startsWith("spotify:playlist:", true) ||
            it.startsWith("spotify:album:", true)
    }

    if (spotifyInstalled) {
        // 1. Direct spotify:track / playlist / album URI straight into Spotify app
        if (!directTrackUri.isNullOrBlank()) {
            val opened = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(directTrackUri)).apply {
                    setPackage(SPOTIFY_PACKAGE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (opened) return
        }

        // 2. For dynamic AI-proposed songs, ask Spotify directly to play/search the exact track
        val query = "${music.title} ${music.artist}".trim()
        val played = runCatching {
            val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                setPackage(SPOTIFY_PACKAGE)
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
                putExtra(MediaStore.EXTRA_MEDIA_TITLE, music.title)
                putExtra(MediaStore.EXTRA_MEDIA_ARTIST, music.artist)
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (played) return

        // 3. Fallback: Spotify native search URI
        val searched = runCatching {
            val uri = music.spotifyUri.ifBlank { "spotify:search:${Uri.encode(query)}" }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
                setPackage(SPOTIFY_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (searched) return
    }

    // 4. Web fallback if Spotify app is not installed
    val webUrl = music.spotifyWebUrl.ifBlank {
        "https://open.spotify.com/search/${Uri.encode("${music.title} ${music.artist}".trim())}"
    }
    runCatching { CustomTabsIntent.Builder().build().launchUrl(context, webUrl.toUri()) }
        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, webUrl.toUri())) } }
}

private fun launchCustomActionDirectly(context: Context, rawUrl: String) {
    val clean = rawUrl.trim()
    if (clean.isBlank()) return
    if (RemoteImageCache.isSpotifyLink(clean)) {
        val nativeUri = RemoteImageCache.toSpotifyNativeUri(clean)
        if (isSpotifyInstalled(context) && nativeUri != null) {
            val opened = runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(nativeUri)).apply {
                        setPackage(SPOTIFY_PACKAGE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            }.getOrDefault(false)
            if (opened) return
        }
        val web = RemoteImageCache.toSpotifyWebUrl(clean) ?: clean
        runCatching { CustomTabsIntent.Builder().build().launchUrl(context, web.toUri()) }
            .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, web.toUri())) } }
        return
    }
    val normalized = if (clean.contains("://") || clean.startsWith("spotify:", true)) clean else "https://$clean"
    runCatching { CustomTabsIntent.Builder().build().launchUrl(context, normalized.toUri()) }
        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, normalized.toUri())) } }
}
