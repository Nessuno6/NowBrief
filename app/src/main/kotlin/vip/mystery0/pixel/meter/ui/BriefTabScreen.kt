package com.kakao.taxi.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kakao.taxi.R
import com.kakao.taxi.ai.AiCoreAvailability
import com.kakao.taxi.data.BriefMoment
import com.kakao.taxi.data.BriefRelevanceEngine
import com.kakao.taxi.data.RelevantBriefCard
import com.kakao.taxi.data.model.BesDeviceBattery
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.BriefTaskItem
import com.kakao.taxi.data.model.CustomBriefCard
import com.kakao.taxi.data.model.DailyFocus
import com.kakao.taxi.data.model.MusicRecommendation
import com.kakao.taxi.data.model.NewsArticle
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.model.WearableBatteryItem
import com.kakao.taxi.data.model.YouTubePick
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiAiGradient
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiGray
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.OneUiSwitch
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.recoilClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class BriefCardActions(
    val onRefresh: () -> Unit,
    val onDownloadAiCore: () -> Unit,
    val onRequestSiPermission: () -> Unit,
    val onOpenSystemIntelligence: () -> Unit,
    val onGrantBesPermission: () -> Unit,
    val onOpenBesApp: () -> Unit,
    val onOpenContentToInclude: () -> Unit,
    val onOpenWeatherDetail: () -> Unit,
    val onOpenNewsDetail: () -> Unit,
    val onOpenVitalsDetail: () -> Unit,
    val onRequestHealthPermissions: () -> Unit,
    val onConnectSamsungHealth: () -> Unit,
    val onOpenSamsungHealth: () -> Unit,
    val onQuickAddWater: () -> Unit,
    val onOpenClock: () -> Unit,
    val onOpenDndSettings: () -> Unit,
    val onOpenCalendar: (Long) -> Unit,
    val onOpenDeviceCare: () -> Unit,
    val onOpenPhoto: (String) -> Unit,
    val onToggleFocusCompleted: () -> Unit,
    val onToggleTask: (String) -> Unit,
    val onAddTaskClick: () -> Unit,
    val onOpenArticle: (NewsArticle) -> Unit,
    val onOpenMaps: (String) -> Unit,
    val onOpenYouTubePick: (YouTubePick) -> Unit,
    val onCopyNanoBananaPrompt: (String) -> Unit,
    val onOpenSpotify: (MusicRecommendation) -> Unit,
    val onOpenMediaAccounts: () -> Unit,
    val onOpenCustomAction: (String) -> Unit,
    val onDismissForToday: (String) -> Unit,
)

fun briefHeadlineForHour(hour: Int): String = when (BriefMoment.fromHour(hour)) {
    BriefMoment.MORNING -> "Good morning"
    BriefMoment.AFTERNOON -> "Good afternoon"
    BriefMoment.EVENING -> "Good evening"
    BriefMoment.NIGHT -> "Good night"
}

/**
 * Renders a single context-relevant Now Brief block (conversational lead sentence + translucent card).
 * Used identically by both the phone single-column feed and the tablet 2-column floating sheet.
 */
@Composable
fun RelevantBriefBlock(
    card: RelevantBriefCard,
    state: BriefState,
    waterCups: Int,
    dailyStepGoal: Int = 8000,
    isTablet: Boolean,
    actions: BriefCardActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        BriefEditorialLead(
            text = card.leadSentence,
            showDismiss = card.dismissibleForToday,
            onDismiss = { actions.onDismissForToday(card.stableKey) },
        )
        when (card) {
            is RelevantBriefCard.Custom -> {
                CustomBriefActionCard(
                    card = card.card,
                    onOpenAction = { url -> actions.onOpenCustomAction(url) },
                    onEdit = actions.onOpenContentToInclude,
                )
            }
            is RelevantBriefCard.Sleep -> {
                SleepScoreBriefCard(sleep = card.breakdown, onOpenDetail = actions.onOpenVitalsDetail)
            }
            is RelevantBriefCard.Weather -> {
                SamsungWeatherGradientCard(
                    weather = state.weather,
                    weatherAdvice = state.summary.weatherAdvice,
                    showHourlyStrip = isTablet || state.weather.hourlyForecast.isNotEmpty(),
                    focusTomorrow = card.focusTomorrow,
                    onOpenDetail = actions.onOpenWeatherDetail,
                )
            }
            is RelevantBriefCard.Events -> {
                EventsSmartBriefCard(
                    events = card.events,
                    isTomorrowPreview = card.isTomorrowPreview,
                    imminentMinutes = card.imminentMinutes,
                    onOpenEvent = actions.onOpenCalendar,
                )
            }
            is RelevantBriefCard.Travel -> {
                SiCategoryBriefCard("Travel", Color(0xFF3D7CFF), card.items)
            }
            is RelevantBriefCard.Traffic -> {
                TrafficBriefCard(
                    note = card.note,
                    destination = card.destination,
                    city = state.weather.cityName,
                    onOpenMaps = { actions.onOpenMaps(card.destination.ifBlank { state.weather.cityName }) },
                )
            }
            is RelevantBriefCard.DeviceBatteries -> {
                BesAndWearableBatteriesCard(
                    besDevices = card.besDevices,
                    btWearables = card.btWearables,
                    needsBesPermission = card.needsBesPermission,
                    onGrantBes = actions.onGrantBesPermission,
                    onOpenBes = actions.onOpenBesApp,
                )
            }
            is RelevantBriefCard.Energy -> {
                EnergyScoreBriefCard(
                    health = card.health,
                    waterCups = waterCups,
                    dailyStepGoal = dailyStepGoal,
                    onQuickAddWater = actions.onQuickAddWater,
                    onOpenDetail = actions.onOpenVitalsDetail,
                )
            }
            is RelevantBriefCard.DigitalWellbeing -> {
                DigitalWellbeingBarCard(
                    snapshot = state.telemetry.wellbeing,
                    isWeeklyReport = card.isWeeklyReport,
                )
            }
            is RelevantBriefCard.Messages -> {
                SiCategoryBriefCard("Text messages", Color(0xFF3D7CFF), card.items)
            }
            is RelevantBriefCard.Communication -> {
                SiCategoryBriefCard("Communication", Color(0xFFEE6627), card.items, summary = state.summary.personalSummary)
            }
            is RelevantBriefCard.SmartHome -> {
                SiCategoryBriefCard("Smart home", Color(0xFFF7BC3D), card.items)
            }
            is RelevantBriefCard.DeviceHealth -> {
                DeviceManagementBriefCard(
                    mgmt = state.telemetry.deviceManagement,
                    siIndexedCount = state.siSnapshot.stats?.totalItems ?: 0,
                    updateAvailable = card.updateAvailable,
                    onOpenDeviceCare = actions.onOpenDeviceCare,
                )
            }
            is RelevantBriefCard.CarInfo -> {
                FrostedBriefCard {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Car information", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface)
                        if (card.advisoryNote.isNotBlank()) {
                            Text(card.advisoryNote, style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                        }
                        state.telemetry.carDevices.forEach { car ->
                            val status = if (car.isConnected) "Connected" else "Paired"
                            Text("${car.deviceName} · $status", style = OneUi.type.caption, color = if (car.isConnected) OneUi.colors.positive else OneUi.colors.onSurfaceVariant)
                        }
                        card.notifications.take(2).forEach { notif ->
                            HorizontalDivider(thickness = 0.5.dp, color = OneUi.colors.divider)
                            Text(notif.title, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = OneUi.colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            is RelevantBriefCard.Gallery -> {
                GalleryStoriesBriefCard(photos = card.photos, onOpenPhoto = actions.onOpenPhoto)
            }
            is RelevantBriefCard.News -> {
                HeadlinesBriefCard(state = state, onOpenArticle = actions.onOpenArticle, onOpenAllNews = actions.onOpenNewsDetail)
            }
            is RelevantBriefCard.Music -> {
                SpotifyMusicBriefCard(
                    state = state,
                    onOpenSpotify = actions.onOpenSpotify,
                    onOpenMediaAccounts = actions.onOpenMediaAccounts,
                )
            }
            is RelevantBriefCard.YouTube -> {
                YouTubeBriefCard(
                    picks = state.telemetry.youtubePicks,
                    onSelectPick = actions.onOpenYouTubePick,
                    onOpenMediaAccounts = actions.onOpenMediaAccounts,
                )
            }
            is RelevantBriefCard.NanoBanana -> {
                NanoBananaBriefCard(prompt = state.telemetry.nanoBananaPrompt, onCopyPrompt = { actions.onCopyNanoBananaPrompt(state.telemetry.nanoBananaPrompt) })
            }
            is RelevantBriefCard.SystemIntelligenceConnect -> {
                FrostedBriefCard {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("System Intelligence", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface)
                        if (card.status == SiConnectionStatus.PERMISSION_REQUIRED) {
                            Text("Grant access so NowBrief can remind you of today's and tomorrow's events privately on-device.", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                            OneUiCapsuleButton("Grant access", emphasized = true, onClick = actions.onRequestSiPermission)
                        } else {
                            Text("Approve NowBrief inside System Intelligence → Privacy to enable personal schedule and message reminders.", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                            OneUiCapsuleButton("Open System Intelligence", emphasized = true, onClick = actions.onOpenSystemIntelligence)
                        }
                    }
                }
            }
            is RelevantBriefCard.HealthSetup -> {
                HealthSetupBriefCard(
                    samsungHealthInstalled = card.samsungHealthInstalled,
                    samsungHealthSdkBundled = card.samsungHealthSdkBundled,
                    samsungHealthNeedsDevMode = card.samsungHealthNeedsDevMode,
                    onConnectSamsungHealth = actions.onConnectSamsungHealth,
                    onAllowHealthConnect = actions.onRequestHealthPermissions,
                    onOpenSamsungHealth = actions.onOpenSamsungHealth,
                    onOpenVitals = actions.onOpenVitalsDetail,
                )
            }
            is RelevantBriefCard.WellbeingSetup -> {
                FrostedBriefCard(onClick = actions.onOpenDeviceCare) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Digital Wellbeing", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface)
                        Text("Grant Usage Access so NowBrief can show your daily screen time and weekly app breakdown.", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                    }
                }
            }
            is RelevantBriefCard.NextAlarm -> {
                NextAlarmBriefCard(
                    card = card,
                    onOpenClock = actions.onOpenClock,
                    onOpenDnd = actions.onOpenDndSettings,
                )
            }
            is RelevantBriefCard.FocusAndTasks -> {
                FocusAndTasksBriefCard(
                    focus = card.focus,
                    tasks = card.tasks,
                    focusCompleted = card.focusCompleted,
                    onToggleFocus = actions.onToggleFocusCompleted,
                    onToggleTask = actions.onToggleTask,
                    onAddTask = actions.onAddTaskClick,
                )
            }
            is RelevantBriefCard.DailyRecap -> {
                DailyRecapBriefCard(
                    card = card,
                    state = state,
                    waterCups = waterCups,
                )
            }
        }
    }
}

@Composable
fun BriefQuietFooterCard(
    state: BriefState,
    isNowBarActive: Boolean,
    onToggleNowBar: (Boolean) -> Unit,
    onDownloadAiCore: () -> Unit,
    onOpenContentToInclude: () -> Unit,
) {
    FrostedBriefCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(Brush.linearGradient(OneUiAiGradient.Stops)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.oui_tw_ic_ai_assistant), null, tint = OneUiGray.G01, modifier = Modifier.size(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(state.aiEngineLabel, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface)
                    val detail = when {
                        state.aiCoreStatus.isDownloading -> state.aiCoreStatus.label
                        state.aiCoreStatus.isReady -> "On-device NPU · Zero API keys"
                        state.aiCoreStatus.availability == AiCoreAvailability.DOWNLOADABLE -> "Gemini Nano ready to download"
                        else -> state.aiCoreStatus.label
                    }
                    Text(detail, style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant)
                }
                if (state.aiCoreStatus.availability == AiCoreAvailability.DOWNLOADABLE) {
                    OneUiCapsuleButton("Download", emphasized = true, onClick = onDownloadAiCore)
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = OneUi.colors.divider)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Now Bar live pill", style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = OneUi.colors.onSurface)
                    Text(
                        if (isNowBarActive) "Live in status bar" else "Off",
                        style = OneUi.type.caption,
                        color = if (isNowBarActive) OneUi.colors.accent else OneUi.colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                OneUiSwitch(checked = isNowBarActive, onCheckedChange = onToggleNowBar)
            }
            HorizontalDivider(thickness = 0.5.dp, color = OneUi.colors.divider)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Content to include", style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = OneUi.colors.onSurface)
                OneUiTextButton("Customize", onClick = onOpenContentToInclude)
            }
        }
    }
}

@Composable
private fun BriefEditorialLead(
    text: String,
    showDismiss: Boolean = false,
    onDismiss: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 20.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = text,
            style = OneUi.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal),
            color = OneUi.colors.onSurface.copy(alpha = 0.88f),
            modifier = Modifier.weight(1f),
        )
        if (showDismiss) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Hide",
                style = OneUi.type.caption,
                color = OneUi.colors.onSurfaceTertiary,
                modifier = Modifier
                    .clip(CircleShape)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onDismiss)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun FrostedBriefCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = OneUi.colors
    val fill = if (c.isDark) Color(0xBD1B1E28) else Color(0xBAFCFCFF)
    val rim = if (c.isDark) Color(0x1EFFFFFF) else Color(0x99FCFCFF)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(OneUiShapes.Card)
            .background(fill)
            .border(0.75.dp, rim, OneUiShapes.Card)
            .then(if (onClick != null) Modifier.recoilClickable(RecoilKind.Card, OneUiShapes.Card, onClick = onClick) else Modifier),
        content = content,
    )
}

@Composable
private fun CardCornerActionDot(
    onDarkSurface: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        onDarkSurface -> OneUiGray.G01.copy(alpha = 0.22f)
        OneUi.colors.isDark -> OneUiGray.G01.copy(alpha = 0.10f)
        else -> OneUiGray.G100.copy(alpha = 0.08f)
    }
    val tint = if (onDarkSurface) OneUiGray.G01 else OneUi.colors.onSurfaceVariant
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(bg)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.oui_subscreen_notification_icon_open_app), "Open details", tint = tint, modifier = Modifier.size(13.dp))
    }
}

// ─── COMPACT SAMSUNG EVENT CARD (| 14:30  Esercizi style!) ────────────
private fun cleanEventSubtitle(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    // Strip leading "2026-12-26 01:00 • " prefix emitted by System Intelligence
    val stripped = trimmed.replace(Regex("""^\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}\s*[•·-]\s*"""), "").trim()
    return stripped
}

@Composable
private fun EventsSmartBriefCard(
    events: List<SiContextItem>,
    isTomorrowPreview: Boolean,
    imminentMinutes: Int? = null,
    onOpenEvent: (Long) -> Unit = {},
) {
    val c = OneUi.colors
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dayTimeFmt = remember { SimpleDateFormat("EEE HH:mm", Locale.getDefault()) }
    val dayOnlyFmt = remember { SimpleDateFormat("EEE", Locale.getDefault()) }

    fun formatEventTime(ev: SiContextItem): String {
        if (ev.timestampMs <= 0L) return ""
        val isAllDay = BriefRelevanceEngine.isAllDayTimestamp(ev)
        return when {
            isAllDay && isTomorrowPreview -> "${dayOnlyFmt.format(Date(ev.timestampMs))} · All day"
            isAllDay -> "All day"
            isTomorrowPreview -> dayTimeFmt.format(Date(ev.timestampMs))
            else -> timeFmt.format(Date(ev.timestampMs))
        }
    }

    if (events.size == 1) {
        // Ultra-clean single-pill Samsung Now Brief event card
        val ev = events.first()
        val timeStr = formatEventTime(ev)
        FrostedBriefCard(onClick = { onOpenEvent(ev.timestampMs) }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.width(3.5.dp).height(18.dp).clip(CircleShape).background(if (imminentMinutes != null) c.accent else Color(0xFF7B61FF)))
                if (timeStr.isNotBlank()) {
                    Text(timeStr, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface)
                }
                Text(
                    ev.title,
                    style = OneUi.type.body,
                    color = c.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (imminentMinutes != null) {
                    Text(
                        text = if (imminentMinutes <= 1) "Now" else "In ${imminentMinutes}m",
                        style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = c.accent,
                    )
                }
            }
        }
        return
    }

    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            events.take(4).forEachIndexed { idx, ev ->
                if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                val timeStr = formatEventTime(ev)
                val cleanSub = cleanEventSubtitle(ev.subtitle)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(12.dp)) { onOpenEvent(ev.timestampMs) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.width(3.5.dp).height(26.dp).clip(CircleShape).background(c.accent))
                    if (timeStr.isNotBlank()) {
                        Text(timeStr, style = OneUi.type.listSecondary.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(ev.title, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (cleanSub.isNotBlank()) {
                            Text(cleanSub, style = OneUi.type.caption, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ─── BES CROSS-DEVICE + BLUETOOTH WEARABLE BATTERIES CARD ─────────────
@Composable
private fun BesAndWearableBatteriesCard(
    besDevices: List<BesDeviceBattery>,
    btWearables: List<WearableBatteryItem>,
    needsBesPermission: Boolean,
    onGrantBes: () -> Unit,
    onOpenBes: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Connected device batteries", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                if (!needsBesPermission) CardCornerActionDot(onClick = onOpenBes)
            }

            if (needsBesPermission) {
                Text(
                    "Grant NowBrief permission to read battery levels of your paired devices from Better Ecosystem Services.",
                    style = OneUi.type.body,
                    color = c.onSurfaceVariant,
                )
                OneUiCapsuleButton("Allow BES battery access", emphasized = true, onClick = onGrantBes)
            } else {
                besDevices.forEachIndexed { idx, dev ->
                    if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(dev.deviceName, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = buildList {
                                    if (dev.charging) add("Charging")
                                    if (dev.casePercent in 0..100) add("Case ${dev.casePercent}%")
                                    if (dev.via.isNotBlank() && dev.via != "offline") add("BES · ${dev.via.uppercase()}")
                                }.joinToString(" · ")
                                if (sub.isNotBlank()) Text(sub, style = OneUi.type.caption, color = c.onSurfaceVariant)
                            }
                            Text(
                                "${dev.percent}%",
                                style = OneUi.type.sectionHeader,
                                color = when {
                                    dev.charging -> c.positive
                                    dev.percent <= 20 -> c.negative
                                    dev.percent <= 35 -> c.warning
                                    else -> c.onSurface
                                },
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (dev.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = when {
                                dev.charging -> c.positive
                                dev.percent <= 20 -> c.negative
                                dev.percent <= 35 -> c.warning
                                else -> c.accent
                            },
                            trackColor = c.surfaceContainer,
                        )
                    }
                }
                btWearables.forEachIndexed { idx, w ->
                    if (besDevices.isNotEmpty() || idx > 0) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(w.deviceName, style = OneUi.type.body, color = c.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${w.batteryPercent}%",
                            style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold),
                            color = if (w.batteryPercent <= 25) c.negative else c.positive,
                        )
                    }
                }
            }
        }
    }
}

// ─── DIGITAL WELLBEING CARD (Samsung Donut + Real App Icons, OR Weekly Mon–Sun Bars!) ──
@Composable
private fun DigitalWellbeingBarCard(
    snapshot: com.kakao.taxi.data.model.DigitalWellbeingSnapshot,
    isWeeklyReport: Boolean = false,
) {
    val c = OneUi.colors
    val context = LocalContext.current
    val minsToShow = if (isWeeklyReport) snapshot.weeklyDailyAverageMinutes else snapshot.totalMinutesToday
    val h = minsToShow / 60
    val m = minsToShow % 60
    val totalStr = if (h > 0) "$h h $m m" else "$m m"
    val sliceColors = remember { listOf(Color(0xFF387AFF), Color(0xFF28B5C9), Color(0xFF4CC965)) }
    val otherColor = if (c.isDark) Color(0xFF4A4E5A) else Color(0xFFA0A5B0)

    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isWeeklyReport && snapshot.weeklyBars.isNotEmpty()) {
                Text(totalStr, style = OneUi.type.hero.copy(fontSize = 26.sp, lineHeight = 30.sp), color = c.onSurface)
                Text("Daily average screen time", style = OneUi.type.caption, color = c.onSurfaceVariant)
                val maxMin = snapshot.weeklyBars.maxOf { it.minutes }.coerceAtLeast(60L).toFloat()
                Spacer(Modifier.height(2.dp))
                Row(
                    Modifier.fillMaxWidth().height(92.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    snapshot.weeklyBars.forEach { day ->
                        val frac = if (day.minutes == 0L) 0.08f else (day.minutes / maxMin).coerceIn(0.14f, 1f)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Box(
                                Modifier
                                    .width(12.dp)
                                    .height((64.dp * frac))
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                    .background(if (day.minutes > 0L) c.accent else c.surfaceContainer)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(day.dayLetter, style = OneUi.type.caption, color = c.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            } else {
                // Exact Samsung Digital Wellbeing daily layout: total + Donut ring + Top 3 real apps
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Screen time today", style = OneUi.type.caption, color = c.onSurfaceVariant)
                        Text(totalStr, style = OneUi.type.hero.copy(fontSize = 30.sp, lineHeight = 34.sp), color = c.onSurface)
                    }
                    if (snapshot.totalMinutesToday > 0L) {
                        val totalF = snapshot.totalMinutesToday.toFloat().coerceAtLeast(1f)
                        val slices = buildList {
                            var used = 0f
                            snapshot.topApps.take(3).forEachIndexed { idx, app ->
                                val sweep = (app.minutes / totalF * 360f).coerceIn(8f, 360f - used)
                                add(sliceColors[idx % sliceColors.size] to sweep)
                                used += sweep
                            }
                            if (360f - used > 4f) {
                                add(otherColor to (360f - used))
                            }
                        }
                        Canvas(Modifier.size(74.dp)) {
                            val strokeW = 14.dp.toPx()
                            val inset = strokeW / 2f
                            val arcSize = Size(size.width - strokeW, size.height - strokeW)
                            var startAngle = -90f
                            slices.forEach { (col, sweep) ->
                                drawArc(
                                    color = col,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokeW),
                                )
                                startAngle += sweep
                            }
                        }
                    }
                }

                if (snapshot.topApps.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        snapshot.topApps.take(3).forEachIndexed { idx, app ->
                            val iconBmp = remember(app.packageName) {
                                if (app.packageName.isBlank()) null
                                else runCatching {
                                    context.packageManager.getApplicationIcon(app.packageName).toBitmap(64, 64)
                                }.getOrNull()
                            }
                            val durStr = if (app.minutes >= 60L) {
                                "${app.minutes / 60} h ${app.minutes % 60} m"
                            } else {
                                "${app.minutes} m"
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier
                                        .width(3.5.dp)
                                        .height(18.dp)
                                        .clip(CircleShape)
                                        .background(sliceColors[idx % sliceColors.size])
                                )
                                if (iconBmp != null) {
                                    Image(
                                        bitmap = iconBmp.asImageBitmap(),
                                        contentDescription = app.appName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(8.dp)),
                                    )
                                }
                                Text(
                                    text = app.appName,
                                    style = OneUi.type.body.copy(fontWeight = FontWeight.Medium),
                                    color = c.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = durStr,
                                    style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── SLEEP SCORE + HYPNOGRAM ──────────────────────────────────────────
@Composable
private fun SleepScoreBriefCard(
    sleep: HealthConnectRepository.SleepStageBreakdown,
    onOpenDetail: () -> Unit,
) {
    val c = OneUi.colors
    val isOfficial = sleep.officialSleepScore != null
    val score = sleep.officialSleepScore ?: computeSleepScore(sleep)
    val rating = when {
        score >= 85 -> "Excellent"
        score >= 70 -> "Good"
        score >= 55 -> "Fair"
        else -> "Needs rest"
    }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }
    val startStr = sleep.sessionStart?.let { fmt.format(it) } ?: "—"
    val endStr = sleep.sessionEnd?.let { fmt.format(it) } ?: "—"

    FrostedBriefCard(onClick = onOpenDetail) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sleep score", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                    if (isOfficial) {
                        Text("Samsung Health", style = OneUi.type.caption, color = c.accent)
                    }
                }
                CardCornerActionDot(onClick = onOpenDetail)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.width(96.dp)) {
                    Text(score.toString(), style = OneUi.type.displayBold.copy(fontSize = 42.sp, lineHeight = 46.sp), color = c.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(rating, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                    val durH = sleep.actualMinutes / 60
                    val durM = sleep.actualMinutes % 60
                    Text("${durH}h ${durM}m", style = OneUi.type.caption, color = c.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    SleepHypnogramCanvas(segments = sleep.segments, modifier = Modifier.fillMaxWidth().height(64.dp))
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(startStr, style = OneUi.type.caption, color = c.onSurfaceVariant)
                        Text("${sleep.efficiency}% eff.", style = OneUi.type.caption, color = c.onSurfaceTertiary)
                        Text(endStr, style = OneUi.type.caption, color = c.onSurfaceVariant)
                    }
                }
            }
            if (sleep.hasStageData && (sleep.deepMinutes > 0 || sleep.remMinutes > 0)) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Spacer(Modifier.height(8.dp))
                val stagesText = buildList {
                    if (sleep.deepMinutes > 0) add("Deep ${sleep.deepMinutes}m")
                    if (sleep.remMinutes > 0) add("REM ${sleep.remMinutes}m")
                    if (sleep.lightMinutes > 0) add("Light ${sleep.lightMinutes}m")
                }.joinToString(" · ")
                Text(stagesText, style = OneUi.type.caption, color = c.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SleepHypnogramCanvas(
    segments: List<HealthConnectRepository.SleepStageSegment>,
    modifier: Modifier = Modifier,
) {
    val awakeColor = Color(0xFFE94E8A)
    val remColor = Color(0xFFB5A8FA)
    val lightColor = Color(0xFF6B4FE8)
    val deepColor = Color(0xFF4721B8)

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val yAwake = h * 0.14f
        val yRem = h * 0.42f
        val yLight = h * 0.68f
        val yDeep = h * 0.90f

        val effectiveSegments = segments.ifEmpty {
            listOf(
                HealthConnectRepository.SleepStageSegment(2, 0.00f, 0.14f),
                HealthConnectRepository.SleepStageSegment(3, 0.14f, 0.28f),
                HealthConnectRepository.SleepStageSegment(2, 0.28f, 0.42f),
                HealthConnectRepository.SleepStageSegment(1, 0.42f, 0.55f),
                HealthConnectRepository.SleepStageSegment(2, 0.55f, 0.72f),
                HealthConnectRepository.SleepStageSegment(3, 0.72f, 0.80f),
                HealthConnectRepository.SleepStageSegment(1, 0.80f, 0.92f),
                HealthConnectRepository.SleepStageSegment(2, 0.92f, 1.00f),
            )
        }

        var prevY: Float? = null
        effectiveSegments.forEach { seg ->
            val x1 = seg.startFraction * w
            val x2 = (seg.endFraction * w).coerceAtLeast(x1 + 2.dp.toPx())
            if (seg.stage == 0) {
                drawLine(awakeColor, Offset(x1, yAwake - 5.dp.toPx()), Offset(x1, yAwake + 5.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            } else {
                val (y, color) = when (seg.stage) {
                    1 -> yRem to remColor
                    3 -> yDeep to deepColor
                    else -> yLight to lightColor
                }
                prevY?.let { py -> drawLine(color.copy(alpha = 0.55f), Offset(x1, py), Offset(x1, y), strokeWidth = 1.5.dp.toPx()) }
                drawLine(color, Offset(x1, y), Offset(x2, y), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                prevY = y
            }
        }
    }
}

private fun computeSleepScore(sleep: HealthConnectRepository.SleepStageBreakdown): Int {
    val durationScore = ((sleep.actualMinutes.toFloat() / 460f).coerceIn(0f, 1f) * 55f)
    val effScore = ((sleep.efficiency / 100f).coerceIn(0f, 1f) * 25f)
    val restorativeRatio = if (sleep.actualMinutes > 0) {
        ((sleep.deepMinutes + sleep.remMinutes).toFloat() / sleep.actualMinutes.toFloat()).coerceIn(0f, 0.5f) / 0.42f
    } else 0.5f
    val stageScore = if (sleep.hasStageData) (restorativeRatio.coerceIn(0f, 1f) * 20f) else 14f
    return (durationScore + effScore + stageScore).roundToInt().coerceIn(35, 99)
}

// ─── SAMSUNG BLUE GRADIENT WEATHER CARD (with hourly strip!) ──────────
@Composable
private fun SamsungWeatherGradientCard(
    weather: WeatherData,
    weatherAdvice: String,
    showHourlyStrip: Boolean,
    focusTomorrow: Boolean,
    onOpenDetail: () -> Unit,
) {
    val isDark = OneUi.colors.isDark
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val isNight = hour < 6 || hour >= 20
    val gradColors = when {
        isDark || isNight -> listOf(Color(0xFF283E7A), Color(0xFF1A2D5C))
        weather.condition.contains("Rain", true) || weather.condition.contains("Storm", true) ->
            listOf(Color(0xFF6B85C2), Color(0xFF7CA4DC))
        else -> listOf(Color(0xFF87A7F8), Color(0xFF7CC1F7))
    }

    val tempComparison = weather.yesterdayHighTemp?.let { yest ->
        val diff = (weather.highTemp - yest).roundToInt()
        when {
            diff >= 3 -> "Noticeably warmer than yesterday (+${diff}°)"
            diff >= 1 -> "Temperatures a little higher than yesterday"
            diff <= -3 -> "Noticeably cooler than yesterday (${diff}°)"
            diff <= -1 -> "Temperatures a little lower than yesterday"
            else -> "Similar temperatures to yesterday"
        }
    } ?: weatherAdvice.ifBlank { "Feels like ${weather.feelsLike.toInt()}°C right now" }

    val tomorrowBody = if (weather.tomorrowCondition.isNotBlank() && weather.tomorrowHighTemp != null && weather.tomorrowLowTemp != null) {
        "Expect ${weather.tomorrowCondition.lowercase()} tomorrow (${weather.tomorrowHighTemp.toInt()}° / ${weather.tomorrowLowTemp.toInt()}°)"
    } else weatherAdvice.ifBlank { "Sunrise ${weather.sunrise} · Sunset ${weather.sunset}" }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(OneUiShapes.Card)
            .background(Brush.verticalGradient(gradColors))
            .recoilClickable(RecoilKind.Card, OneUiShapes.Card, onClick = onOpenDetail)
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(end = 30.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            "${weather.temperature.roundToInt()}°",
                            style = OneUi.type.displayLight.copy(fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Light),
                            color = OneUiGray.G01,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "${weather.condition}  ↑${weather.highTemp.roundToInt()}° / ↓${weather.lowTemp.roundToInt()}°",
                                style = OneUi.type.body.copy(fontWeight = FontWeight.Medium),
                                color = OneUiGray.G01,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(weather.cityName, style = OneUi.type.listSecondary, color = OneUiGray.G01.copy(alpha = 0.85f), maxLines = 1)
                        }
                    }
                    WeatherIllustrationCanvas(condition = weather.condition, isNight = isNight, modifier = Modifier.size(50.dp))
                }
                Box(Modifier.align(Alignment.TopEnd)) {
                    CardCornerActionDot(onDarkSurface = true, onClick = onOpenDetail)
                }
            }

            if (showHourlyStrip && weather.hourlyForecast.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                val sunriseHour = parseHourOfDay(weather.sunrise, fallback = 6)
                val sunsetHour = parseHourOfDay(weather.sunset, fallback = 20)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    weather.hourlyForecast.take(6).forEach { slot ->
                        val slotHour = slot.hourLabel.substringBefore(":").toIntOrNull()
                        val slotIsNight = if (slotHour != null) {
                            slotHour < sunriseHour || slotHour >= sunsetHour
                        } else isNight
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(slot.hourLabel, style = OneUi.type.caption, color = OneUiGray.G01.copy(alpha = 0.78f))
                            WeatherIllustrationCanvas(condition = slot.condition, isNight = slotIsNight, modifier = Modifier.size(22.dp))
                            Text("${slot.tempC}°", style = OneUi.type.listSecondary.copy(fontWeight = FontWeight.SemiBold), color = OneUiGray.G01)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.5.dp, color = OneUiGray.G01.copy(alpha = 0.22f))
            Spacer(Modifier.height(12.dp))

            if (focusTomorrow) {
                Text("Tomorrow's Outlook", style = OneUi.type.listSecondary, color = OneUiGray.G01.copy(alpha = 0.78f))
                Spacer(Modifier.height(2.dp))
                Text(tomorrowBody, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUiGray.G01)
            } else {
                Text("Today's Temperature", style = OneUi.type.listSecondary, color = OneUiGray.G01.copy(alpha = 0.78f))
                Spacer(Modifier.height(2.dp))
                Text(tempComparison, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUiGray.G01)
                Spacer(Modifier.height(12.dp))
                Text("Tomorrow's Outlook", style = OneUi.type.listSecondary, color = OneUiGray.G01.copy(alpha = 0.78f))
                Spacer(Modifier.height(2.dp))
                Text(tomorrowBody, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUiGray.G01)
            }
        }
    }
}

private fun parseHourOfDay(timeLabel: String, fallback: Int): Int {
    val clean = timeLabel.trim().uppercase()
    val digits = clean.substringBefore(":").filter { it.isDigit() }.toIntOrNull() ?: return fallback
    return when {
        clean.contains("PM") && digits in 1..11 -> digits + 12
        clean.contains("AM") && digits == 12 -> 0
        else -> digits.coerceIn(0, 23)
    }
}

@Composable
private fun WeatherIllustrationCanvas(condition: String, isNight: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val isRain = condition.contains("Rain", true) || condition.contains("Drizzle", true) || condition.contains("Storm", true)
        val isSnow = condition.contains("Snow", true)
        val isClear = condition.contains("Clear", true)

        fun drawCrescentMoon(cx: Float, cy: Float, r: Float) {
            val moonPath = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
            }
            val cutoutPath = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(cx - r * 0.42f, cy - r * 1.18f, cx + r * 1.38f, cy + r * 0.62f))
            }
            val crescent = androidx.compose.ui.graphics.Path.combine(
                androidx.compose.ui.graphics.PathOperation.Difference,
                moonPath,
                cutoutPath,
            )
            drawPath(crescent, color = Color(0xFFFFE79A))
        }

        if (isClear) {
            if (isNight) {
                drawCrescentMoon(w * 0.48f, h * 0.52f, w * 0.30f)
                // Subtle night star accents
                drawCircle(Color(0xFFE6EEFF), radius = w * 0.045f, center = Offset(w * 0.78f, h * 0.28f))
                drawCircle(Color(0xFFC8DCFF), radius = w * 0.03f, center = Offset(w * 0.72f, h * 0.68f))
            } else {
                drawCircle(Color(0xFFFFCE45), radius = w * 0.30f, center = Offset(w * 0.52f, h * 0.48f))
            }
            return@Canvas
        }
        if (!isRain && !isSnow) {
            if (isNight) {
                drawCrescentMoon(w * 0.68f, h * 0.34f, w * 0.19f)
            } else {
                drawCircle(Color(0xFFFFCE45), radius = w * 0.19f, center = Offset(w * 0.67f, h * 0.36f))
            }
        }
        val cloudColor = OneUiGray.G01.copy(alpha = 0.96f)
        drawCircle(cloudColor, radius = w * 0.22f, center = Offset(w * 0.42f, h * 0.48f))
        drawCircle(cloudColor, radius = w * 0.17f, center = Offset(w * 0.64f, h * 0.54f))
        drawRoundRect(cloudColor, Offset(w * 0.16f, h * 0.48f), Size(w * 0.68f, h * 0.24f), CornerRadius(h * 0.14f, h * 0.14f))
        if (isRain) {
            val dropColor = Color(0xFFB3E5FC)
            listOf(0.32f, 0.50f, 0.68f).forEach { fx ->
                drawLine(dropColor, Offset(w * fx, h * 0.78f), Offset(w * fx - 2.dp.toPx(), h * 0.92f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
        } else if (isSnow) {
            val flakeColor = OneUiGray.G01.copy(alpha = 0.92f)
            listOf(0.32f, 0.50f, 0.68f).forEach { fx ->
                drawCircle(flakeColor, radius = w * 0.045f, center = Offset(w * fx, h * 0.85f))
            }
        }
    }
}

// ─── ENERGY SCORE + ACTIVITY + QUICK WATER ────────────────────────────
@Composable
private fun EnergyScoreBriefCard(
    health: HealthConnectRepository.HealthSnapshot,
    waterCups: Int,
    dailyStepGoal: Int = 8000,
    onQuickAddWater: () -> Unit = {},
    onOpenDetail: () -> Unit,
) {
    val c = OneUi.colors
    val goal = dailyStepGoal.coerceAtLeast(1000)
    val sleepScore = health.sleepScore ?: health.sleep?.primary?.let { it.officialSleepScore ?: computeSleepScore(it) }
    val steps = health.steps.takeIf { it >= 0L }
    val isOfficialEnergy = health.energyScore != null
    val energyScore = health.energyScore ?: when {
        sleepScore != null && steps != null -> ((sleepScore * 0.65f) + ((steps.toFloat() / goal).coerceIn(0f, 1f) * 35f)).roundToInt().coerceIn(40, 99)
        sleepScore != null -> sleepScore
        steps != null -> (55 + ((steps.toFloat() / goal).coerceIn(0f, 1f) * 40f)).roundToInt().coerceIn(40, 99)
        else -> 75
    }
    val energyLabel = when {
        energyScore >= 85 -> "High energy"
        energyScore >= 70 -> "Balanced"
        else -> "Take it easy"
    }

    FrostedBriefCard(onClick = onOpenDetail) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isOfficialEnergy) "Energy score" else "Health & energy",
                        style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        color = c.onSurface,
                    )
                    if (isOfficialEnergy) {
                        Text("Samsung Health", style = OneUi.type.caption, color = c.positive)
                    }
                }
                CardCornerActionDot(onClick = onOpenDetail)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(energyScore.toString(), style = OneUi.type.displayBold.copy(fontSize = 42.sp, lineHeight = 46.sp), color = c.onSurface)
                    Text(energyLabel, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.positive)
                    val meta = buildList {
                        if (steps != null) add("%,d / %,d steps".format(steps, goal))
                        health.calories.takeIf { it > 0.0 }?.let { add("${it.toInt()} kcal") }
                        health.distanceKm.takeIf { it > 0.05 }?.let { add("${"%.1f".format(it)} km") }
                        health.heartRate?.latestBpm?.let { add("$it bpm") }
                        health.spO2?.let { add("SpO₂ ${it.toInt()}%") }
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = OneUi.type.caption, color = c.onSurfaceVariant)
                }
                Spacer(Modifier.width(10.dp))
                Canvas(Modifier.size(64.dp)) {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFF4ADE80), Color(0xFF22C55E).copy(alpha = 0.72f), Color.Transparent), Offset(size.width * 0.42f, size.height * 0.54f), size.width * 0.46f),
                        size.width * 0.46f, Offset(size.width * 0.42f, size.height * 0.54f),
                    )
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFF34D399), Color(0xFF10B981).copy(alpha = 0.65f), Color.Transparent), Offset(size.width * 0.62f, size.height * 0.48f), size.width * 0.42f),
                        size.width * 0.42f, Offset(size.width * 0.62f, size.height * 0.48f),
                    )
                    val eyeColor = OneUiGray.G95
                    drawCircle(eyeColor, radius = 2.4.dp.toPx(), center = Offset(size.width * 0.42f, size.height * 0.46f))
                    drawCircle(eyeColor, radius = 2.4.dp.toPx(), center = Offset(size.width * 0.58f, size.height * 0.46f))
                }
            }
            if (steps != null) {
                LinearProgressIndicator(
                    progress = { (steps.toFloat() / goal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                    color = c.positive,
                    trackColor = c.surfaceContainer,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Hydration · $waterCups / 8 cups (${waterCups * 250} ml)",
                    style = OneUi.type.caption,
                    color = c.onSurfaceVariant,
                )
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(c.accent.copy(alpha = 0.14f))
                        .recoilClickable(RecoilKind.Button, CircleShape, onClick = onQuickAddWater)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text("+1 cup", style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                }
            }
        }
    }
}

// ─── SYSTEM INTELLIGENCE BUCKET CARD ──────────────────────────────────
@Composable
private fun SiCategoryBriefCard(
    title: String,
    accentColor: Color,
    items: List<SiContextItem>,
    summary: String = "",
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            if (summary.isNotBlank()) Text(summary, style = OneUi.type.body, color = c.onSurfaceVariant)
            items.take(3).forEachIndexed { idx, item ->
                if (idx > 0 || summary.isNotBlank()) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(accentColor))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val detail = item.shortDescription.ifBlank { item.subtitle }
                        if (detail.isNotBlank()) Text(detail, style = OneUi.type.caption, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ─── DEVICE MANAGEMENT ────────────────────────────────────────────────
@Composable
private fun DeviceManagementBriefCard(
    mgmt: com.kakao.taxi.data.model.DeviceManagementSnapshot,
    siIndexedCount: Int,
    updateAvailable: Boolean = false,
    onOpenDeviceCare: () -> Unit = {},
) {
    val c = OneUi.colors
    FrostedBriefCard(onClick = onOpenDeviceCare) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Device management", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenDeviceCare)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Battery", style = OneUi.type.caption, color = c.onSurfaceVariant)
                    Text(if (mgmt.batteryPercent >= 0) "${mgmt.batteryPercent}%" else "—", style = OneUi.type.sectionHeader, color = if (mgmt.batteryPercent in 1..25) c.negative else c.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text("Free storage", style = OneUi.type.caption, color = c.onSurfaceVariant)
                    Text("${"%.0f".format(mgmt.freeStorageGb)} GB", style = OneUi.type.sectionHeader, color = c.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text("Free RAM", style = OneUi.type.caption, color = c.onSurfaceVariant)
                    Text("${"%.1f".format(mgmt.availableRamGb)} GB", style = OneUi.type.sectionHeader, color = c.onSurface)
                }
            }
            if (updateAvailable) {
                Text("NowBrief update available on GitHub Releases", style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
            } else if (siIndexedCount > 0) {
                Text("System Intelligence · $siIndexedCount items indexed", style = OneUi.type.caption, color = c.accent)
            }
        }
    }
}

// ─── TRAFFIC ──────────────────────────────────────────────────────────
@Composable
private fun TrafficBriefCard(note: String, destination: String, city: String, onOpenMaps: () -> Unit) {
    val c = OneUi.colors
    FrostedBriefCard(onClick = onOpenMaps) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Traffic updates", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenMaps)
            }
            Text(note, style = OneUi.type.body, color = c.onSurfaceVariant)
            Text(if (destination.isNotBlank()) "Check route to $destination" else "Check live traffic in $city", style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
        }
    }
}

// ─── GALLERY STORIES ──────────────────────────────────────────────────
@Composable
private fun GalleryStoriesBriefCard(
    photos: List<SiContextItem>,
    onOpenPhoto: (String) -> Unit = {},
) {
    val c = OneUi.colors
    val context = LocalContext.current
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Gallery stories", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                photos.take(6).forEach { photo ->
                    var thumb by remember(photo.uri) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(photo.uri) {
                        thumb = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openInputStream(Uri.parse(photo.uri))?.use { stream ->
                                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                    BitmapFactory.decodeStream(stream, null, opts)
                                }
                            }.getOrNull()
                        }
                    }
                    Box(
                        Modifier
                            .size(width = 112.dp, height = 136.dp)
                            .clip(OneUiShapes.TileSmall)
                            .background(c.surfaceContainer)
                            .recoilClickable(RecoilKind.Card, OneUiShapes.TileSmall) { onOpenPhoto(photo.uri) },
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        thumb?.let { bmp -> Image(bmp.asImageBitmap(), photo.title, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
                        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, OneUiGray.G100.copy(alpha = 0.7f)))).padding(8.dp)) {
                            Text(photo.shortDescription.ifBlank { photo.title }.take(28), style = OneUi.type.caption, color = OneUiGray.G01, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ─── CUSTOM BRIEF CARD (with direct Spotify / URL launch + oEmbed art!) ──
@Composable
private fun CustomBriefActionCard(
    card: CustomBriefCard,
    onOpenAction: (String) -> Unit,
    onEdit: () -> Unit,
) {
    val c = OneUi.colors
    val hasAction = card.actionUrl.isNotBlank()
    val isSpotify = hasAction && RemoteImageCache.isSpotifyLink(card.actionUrl)
    var spotifyThumbUrl by remember(card.actionUrl) { mutableStateOf<String?>(null) }
    LaunchedEffect(card.actionUrl) {
        if (isSpotify) {
            spotifyThumbUrl = RemoteImageCache.resolveSpotifyOEmbedThumbnail(card.actionUrl)
        }
    }
    val thumbBmp = rememberRemoteBitmap(spotifyThumbUrl)

    FrostedBriefCard(
        onClick = { if (hasAction) onOpenAction(card.actionUrl) else onEdit() }
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isSpotify) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1DB954).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (thumbBmp != null) {
                            Image(thumbBmp.asImageBitmap(), card.title, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp))
                        } else {
                            SpotifyBrandBadge(sizeDp = 28)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(card.title, style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                    if (card.body.isNotBlank()) {
                        Text(card.body, style = OneUi.type.body, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                CardCornerActionDot(onClick = { if (hasAction) onOpenAction(card.actionUrl) else onEdit() })
            }
            if (hasAction) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isSpotify) SpotifyBrandBadge(sizeDp = 16)
                    Text(
                        text = if (isSpotify) "Open directly in Spotify ↗" else "Open link ↗",
                        style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isSpotify) Color(0xFF1DB954) else c.accent,
                    )
                }
            }
        }
    }
}

// ─── PUBLISHER FAVICON / BRANDED ICON + HEADLINES CARD ────────────────
@Composable
fun NewsPublisherBadge(
    source: String,
    domain: String,
    faviconUrl: String?,
    sizeDp: Int = 22,
) {
    val bmp = rememberRemoteBitmap(faviconUrl)
    val lower = "$source $domain".lowercase()
    val (bgColor, abbr) = when {
        lower.contains("bbc") -> Color(0xFFBB1919) to "BBC"
        lower.contains("ansa") -> Color(0xFF0055A4) to "AN"
        lower.contains("repubblica") -> Color(0xFF1A3A6C) to "R"
        lower.contains("corriere") -> Color(0xFF0D2C54) to "C"
        lower.contains("npr") -> Color(0xFF1D1D1F) to "NPR"
        lower.contains("techcrunch") -> Color(0xFF0A9E01) to "TC"
        lower.contains("guardian") -> Color(0xFF052962) to "G"
        lower.contains("nytimes") || lower.contains("ny times") -> Color(0xFF121212) to "NYT"
        lower.contains("spiegel") -> Color(0xFFE64415) to "SP"
        lower.contains("lemonde") || lower.contains("le monde") -> Color(0xFF1F2937) to "LM"
        lower.contains("elpais") || lower.contains("el país") -> Color(0xFF00599C) to "EP"
        else -> OneUi.colors.accent to source.take(2).uppercase()
    }
    Box(
        Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (bmp != null) OneUiGray.G01 else bgColor),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = source,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(sizeDp.dp),
            )
        } else {
            Text(
                text = abbr,
                style = OneUi.type.caption.copy(fontSize = if (abbr.length >= 3) 8.sp else 10.sp, fontWeight = FontWeight.Bold),
                color = OneUiGray.G01,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HeadlinesBriefCard(state: BriefState, onOpenArticle: (NewsArticle) -> Unit, onOpenAllNews: () -> Unit) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("News", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenAllNews)
            }
            if (state.summary.newsSummary.isNotBlank()) Text(state.summary.newsSummary, style = OneUi.type.body, color = c.onSurfaceVariant)
            state.news.take(3).forEach { article ->
                val thumb = rememberRemoteBitmap(article.imageUrl)
                HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(12.dp), enabled = article.url.isNotBlank()) { onOpenArticle(article) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NewsPublisherBadge(
                                source = article.source,
                                domain = article.sourceDomain,
                                faviconUrl = article.faviconUrl,
                                sizeDp = 20,
                            )
                            Text(
                                text = article.source,
                                style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = c.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (article.publishedAt.isNotBlank()) {
                                Text("· ${article.publishedAt}", style = OneUi.type.caption, color = c.onSurfaceTertiary, maxLines = 1)
                            }
                        }
                        Text(
                            article.title,
                            style = OneUi.type.body.copy(fontWeight = FontWeight.Medium),
                            color = c.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val hostLink = article.sourceDomain.ifBlank {
                            runCatching { Uri.parse(article.url).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
                        }
                        if (hostLink.isNotBlank()) {
                            Text(
                                text = "$hostLink ↗",
                                style = OneUi.type.caption.copy(fontWeight = FontWeight.Medium),
                                color = c.accent,
                                maxLines = 1,
                            )
                        }
                    }
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = article.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }
        }
    }
}

// ─── SPOTIFY DIRECT MUSIC CARD (real album artwork + direct launch!) ──
@Composable
private fun SpotifyBrandBadge(sizeDp: Int = 24) {
    Canvas(Modifier.size(sizeDp.dp)) {
        val r = size.minDimension / 2f
        drawCircle(Color(0xFF1DB954), radius = r)
        val stroke = size.minDimension * 0.095f
        val cx = size.width / 2f
        // Three iconic Spotify arcs
        listOf(
            Triple(0.36f, 0.28f, 0.72f),
            Triple(0.52f, 0.31f, 0.69f),
            Triple(0.67f, 0.35f, 0.65f),
        ).forEach { (yFrac, xStartFrac, xEndFrac) ->
            val y = size.height * yFrac
            drawLine(
                color = OneUiGray.G100,
                start = Offset(size.width * xStartFrac, y + stroke * 0.35f),
                end = Offset(size.width * xEndFrac, y - stroke * 0.2f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun SpotifyMusicBriefCard(
    state: BriefState,
    onOpenSpotify: (MusicRecommendation) -> Unit,
    onOpenMediaAccounts: () -> Unit,
) {
    val c = OneUi.colors
    val music = state.summary.music ?: return
    val albumArt = rememberRemoteBitmap(music.thumbnailUrl)

    FrostedBriefCard(onClick = { onOpenSpotify(music) }) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpotifyBrandBadge(sizeDp = 22)
                    Text("Spotify", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!music.isPersonalized) {
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(c.accent.copy(alpha = 0.12f))
                                .recoilClickable(RecoilKind.Button, CircleShape, onClick = onOpenMediaAccounts)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                "Connect",
                                style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = c.accent,
                            )
                        }
                    }
                    CardCornerActionDot(onClick = { onOpenSpotify(music) })
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF1DB954), Color(0xFF15803D)))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (albumArt != null) {
                        Image(
                            bitmap = albumArt.asImageBitmap(),
                            contentDescription = music.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(58.dp),
                        )
                    } else {
                        Icon(painterResource(R.drawable.oui_ic_audio_media_note), null, tint = OneUiGray.G01, modifier = Modifier.size(26.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        music.title,
                        style = OneUi.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        color = c.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        music.artist,
                        style = OneUi.type.listSecondary,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleMeta = music.sourceLabel.ifBlank { music.mood }
                    Text(
                        "$subtitleMeta · Play on Spotify ↗",
                        style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF1DB954),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ─── YOUTUBE ──────────────────────────────────────────────────────────
@Composable
private fun YouTubeBriefCard(
    picks: List<YouTubePick>,
    onSelectPick: (YouTubePick) -> Unit,
    onOpenMediaAccounts: () -> Unit,
) {
    val c = OneUi.colors
    val isPersonalized = picks.any { it.isPersonalized }
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("YouTube", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (isPersonalized) c.surfaceContainer else c.accent.copy(alpha = 0.12f))
                        .recoilClickable(RecoilKind.Button, CircleShape, onClick = onOpenMediaAccounts)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (isPersonalized) "Channels" else "Connect",
                        style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isPersonalized) c.onSurfaceVariant else c.accent,
                    )
                }
            }
            picks.forEachIndexed { idx, pick ->
                if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                val thumbBmp = rememberRemoteBitmap(pick.thumbnailUrl)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(12.dp)) { onSelectPick(pick) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (thumbBmp != null) {
                        Image(
                            bitmap = thumbBmp.asImageBitmap(),
                            contentDescription = pick.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(84.dp)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    } else {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(OneUiGray.G01), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.nb_cat_youtube), null, tint = Color.Unspecified, modifier = Modifier.size(22.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            pick.title,
                            style = OneUi.type.body.copy(fontWeight = FontWeight.Medium),
                            color = c.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildString {
                            append(pick.channel)
                            if (pick.publishedAt.isNotBlank()) append(" · ${pick.publishedAt}")
                        }
                        Text(meta, style = OneUi.type.caption, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ─── NANO BANANA ──────────────────────────────────────────────────────
@Composable
private fun NanoBananaBriefCard(prompt: String, onCopyPrompt: () -> Unit) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Brush.linearGradient(OneUiAiGradient.Stops)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.oui_tw_ic_ai_assistant), null, tint = OneUiGray.G01, modifier = Modifier.size(16.dp))
                }
                Text("Nano Banana image creation", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            }
            Text(prompt, style = OneUi.type.body, color = c.onSurfaceVariant)
            OneUiCapsuleButton("Copy prompt & create", emphasized = true, onClick = onCopyPrompt)
        }
    }
}

// ─── HEALTH SETUP CARD (Samsung Health Data SDK + Health Connect!) ───
@Composable
private fun HealthSetupBriefCard(
    samsungHealthInstalled: Boolean,
    samsungHealthSdkBundled: Boolean = false,
    samsungHealthNeedsDevMode: Boolean = false,
    onConnectSamsungHealth: () -> Unit = {},
    onAllowHealthConnect: () -> Unit,
    onOpenSamsungHealth: () -> Unit,
    onOpenVitals: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard(onClick = onOpenVitals) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Health and wellness", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenVitals)
            }
            Text(
                when {
                    samsungHealthSdkBundled && samsungHealthInstalled && samsungHealthNeedsDevMode ->
                        "Turn on Developer Mode in Samsung Health (Settings → About Samsung Health → tap version 10×), then tap Connect to pull your real Energy Score & Sleep Score."
                    samsungHealthSdkBundled && samsungHealthInstalled ->
                        "Connect directly to Samsung Health to pull your real Energy Score, Sleep Score, steps, and heart rate privately on-device."
                    samsungHealthInstalled ->
                        "Grant Health Connect access so your Samsung Health steps, sleep score, and heart rate appear here privately on-device."
                    else ->
                        "Grant Health Connect access to bring your steps, sleep score, and heart rate right into your daily brief."
                },
                style = OneUi.type.body,
                color = c.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (samsungHealthSdkBundled && samsungHealthInstalled) {
                    OneUiCapsuleButton("Connect Samsung Health", emphasized = true, onClick = onConnectSamsungHealth)
                    OneUiTextButton("Health Connect", onClick = onAllowHealthConnect)
                } else {
                    OneUiCapsuleButton("Allow Health Connect", emphasized = true, onClick = onAllowHealthConnect)
                    if (samsungHealthInstalled) {
                        OneUiTextButton("Samsung Health", onClick = onOpenSamsungHealth)
                    }
                }
            }
        }
    }
}

// ─── NEXT ALARM & BEDTIME / MORNING ROUTINE CARD ──────────────────────
@Composable
private fun NextAlarmBriefCard(
    card: RelevantBriefCard.NextAlarm,
    onOpenClock: () -> Unit,
    onOpenDnd: () -> Unit,
) {
    val c = OneUi.colors
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dayFmt = remember { SimpleDateFormat("EEEE", Locale.getDefault()) }

    FrostedBriefCard(onClick = onOpenClock) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (card.isSet) c.accent.copy(alpha = 0.14f) else c.warning.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.oui_tw_ic_audio_alarm_mtrl),
                            contentDescription = "Alarm",
                            tint = if (card.isSet) c.accent else c.warning,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = if (card.isBedtimeCheck) "Alarm & bedtime routine" else "Next alarm",
                        style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        color = c.onSurface,
                    )
                }
                CardCornerActionDot(onClick = onOpenClock)
            }

            if (card.isSet && card.triggerTimeMs > 0L) {
                val alarmTime = timeFmt.format(Date(card.triggerTimeMs))
                val alarmDay = dayFmt.format(Date(card.triggerTimeMs))
                val diffMs = (card.triggerTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
                val h = diffMs / 3_600_000L
                val m = (diffMs % 3_600_000L) / 60_000L
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = alarmTime,
                        style = OneUi.type.displayBold.copy(fontSize = 38.sp, lineHeight = 42.sp),
                        color = c.onSurface,
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(alarmDay, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = c.onSurface)
                        Text(
                            text = if (h > 0L) "Rings in ${h}h ${m}m" else "Rings in ${m}m",
                            style = OneUi.type.caption,
                            color = c.accent,
                        )
                    }
                }
            } else {
                Text(
                    "No alarm is currently scheduled for tomorrow morning. Tap below to set one in Clock.",
                    style = OneUi.type.body,
                    color = c.onSurfaceVariant,
                )
            }

            if (card.isBedtimeCheck) {
                HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OneUiCapsuleButton(
                        text = if (card.isSet) "Adjust alarm" else "Set alarm",
                        emphasized = !card.isSet,
                        onClick = onOpenClock,
                    )
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (card.isDndActive) c.accent.copy(alpha = 0.16f) else c.surfaceContainer)
                            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onOpenDnd)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = if (card.isDndActive) "Do Not Disturb · On" else "Do Not Disturb",
                            style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = if (card.isDndActive) c.accent else c.onSurface,
                        )
                    }
                }
            }
        }
    }
}

// ─── INTERACTIVE DAILY FOCUS & QUICK REMINDERS CARD ───────────────────
@Composable
private fun FocusAndTasksBriefCard(
    focus: DailyFocus?,
    tasks: List<BriefTaskItem>,
    focusCompleted: Boolean,
    onToggleFocus: () -> Unit,
    onToggleTask: (String) -> Unit,
    onAddTask: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Focus & reminders", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(c.accent.copy(alpha = 0.14f))
                        .recoilClickable(RecoilKind.Button, CircleShape, onClick = onAddTask)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text("+ Add", style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                }
            }

            if (focus != null && focus.goal.isNotBlank()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(12.dp), onClick = onToggleFocus)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.oui_ms_check_circle),
                        contentDescription = "Toggle focus",
                        tint = if (focusCompleted) c.positive else c.onSurfaceTertiary,
                        modifier = Modifier.padding(top = 2.dp).size(20.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = focus.goal,
                            style = OneUi.type.body.copy(
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = if (focusCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            color = if (focusCompleted) c.onSurfaceVariant else c.onSurface,
                        )
                        if (focus.steps.isNotBlank()) {
                            Text(focus.steps, style = OneUi.type.caption, color = c.onSurfaceVariant)
                        }
                    }
                }
            }

            tasks.take(5).forEach { task ->
                HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(12.dp)) { onToggleTask(task.id) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.oui_ms_check_circle),
                        contentDescription = "Toggle reminder",
                        tint = if (task.done) c.positive else c.accent,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = task.title,
                        style = OneUi.type.body.copy(
                            textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = if (task.done) c.onSurfaceTertiary else c.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// ─── AI DAILY RECAP / EVENING WRAP-UP CARD ────────────────────────────
@Composable
private fun DailyRecapBriefCard(
    card: RelevantBriefCard.DailyRecap,
    state: BriefState,
    waterCups: Int,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Brush.linearGradient(OneUiAiGradient.Stops)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.oui_tw_ic_ai_assistant), null, tint = OneUiGray.G01, modifier = Modifier.size(15.dp))
                }
                Text(
                    text = if (card.isEveningWrapUp) "Daily wrap-up" else "On-device AI brief",
                    style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                    color = c.onSurface,
                )
            }
            if (card.daySummary.isNotBlank()) {
                Text(card.daySummary, style = OneUi.type.body, color = c.onSurface)
            }
            if (card.personalSummary.isNotBlank() && card.personalSummary != card.daySummary) {
                Text(card.personalSummary, style = OneUi.type.listSecondary, color = c.onSurfaceVariant)
            }
            if (card.isEveningWrapUp) {
                val wbMins = state.telemetry.wellbeing.totalMinutesToday
                val chips = buildList {
                    if (wbMins > 0L) {
                        val h = wbMins / 60
                        val m = wbMins % 60
                        add(if (h > 0L) "Screen ${h}h ${m}m" else "Screen ${m}m")
                    }
                    if (waterCups > 0) add("$waterCups cups water")
                    val photoCount = state.telemetry.galleryStories.size
                    if (photoCount > 0) add("$photoCount photos")
                }
                if (chips.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        chips.forEach { label ->
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(c.surfaceContainer)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(label, style = OneUi.type.caption.copy(fontWeight = FontWeight.Medium), color = c.onSurface)
                            }
                        }
                    }
                }
            }
            card.tips.forEach { tip ->
                Text("• $tip", style = OneUi.type.caption, color = c.onSurfaceVariant)
            }
            if (card.quote.isNotBlank()) {
                HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Text("“${card.quote}”", style = OneUi.type.caption, color = c.onSurfaceTertiary)
            }
        }
    }
}
