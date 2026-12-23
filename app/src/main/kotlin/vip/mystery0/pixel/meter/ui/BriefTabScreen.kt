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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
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
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.CustomBriefCard
import com.kakao.taxi.data.model.NewsArticle
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.WeatherData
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

/**
 * Full Samsung One UI 9 Now Brief editorial feed supporting all 18 "Content to include" categories.
 */
fun LazyListScope.samsungNowBriefFeed(
    state: BriefState,
    enabledCategories: Set<String>,
    customCards: List<CustomBriefCard>,
    healthSnapshot: HealthConnectRepository.HealthSnapshot?,
    waterCups: Int,
    isWide: Boolean,
    isNowBarActive: Boolean,
    onToggleNowBar: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDownloadAiCore: () -> Unit,
    onRequestSiPermission: () -> Unit,
    onOpenSystemIntelligence: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onOpenContentToInclude: () -> Unit,
    onOpenWeatherDetail: () -> Unit,
    onOpenNewsDetail: () -> Unit,
    onOpenVitalsDetail: () -> Unit,
    onOpenArticle: (NewsArticle) -> Unit,
    onOpenMaps: (String) -> Unit,
    onOpenYouTubeSearch: (String) -> Unit,
    onCopyNanoBananaPrompt: (String) -> Unit,
) {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val briefHeadline = when {
        hour < 12 -> "Morning brief"
        hour < 17 -> "Afternoon brief"
        hour < 22 -> "Evening brief"
        else -> "Night brief"
    }
    val vibeSubtitle = state.summary.greeting.ifBlank { "Clouds bring a tranquil vibe." }
    fun isOn(cat: BriefCategory) = cat.key in enabledCategories

    // ── Editorial Hero Header ──
    item(key = "nb-hero") {
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 14.dp, end = 14.dp, top = 56.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = briefHeadline,
                style = OneUi.type.hero.copy(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
                color = OneUi.colors.onSurface,
            )
            Text(
                text = vibeSubtitle,
                style = OneUi.type.listPrimary.copy(fontSize = 17.sp, lineHeight = 23.sp),
                color = OneUi.colors.onSurface.copy(alpha = 0.85f),
            )
        }
    }

    if (state.isLoading && state.lastUpdated == 0L) {
        item(key = "nb-loading") {
            BriefEditorialLead("Preparing your on-device briefing.")
            FrostedBriefCard {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Gathering weather, health, and System Intelligence…", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        color = OneUi.colors.accent,
                        trackColor = OneUi.colors.surfaceContainer,
                    )
                }
            }
        }
        return
    }

    // 0. Custom cards
    customCards.forEach { custom ->
        item(key = "nb-custom-${custom.id}") {
            BriefEditorialLead(custom.leadText)
            FrostedBriefCard(onClick = onOpenContentToInclude) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(custom.title, style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface)
                        CardCornerActionDot(onClick = onOpenContentToInclude)
                    }
                    if (custom.body.isNotBlank()) {
                        Text(custom.body, style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }

    // 1. Health and wellness (Sleep score + hypnogram) & 2. Weather (paired on tablet)
    if (isWide && (isOn(BriefCategory.HEALTH_WELLNESS) || isOn(BriefCategory.WEATHER))) {
        item(key = "nb-wide-sleep-weather") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (isOn(BriefCategory.HEALTH_WELLNESS)) {
                    Column(Modifier.weight(1f)) {
                        BriefEditorialLead("Here's a summary of how you slept.")
                        SleepScoreBriefCard(sleep = healthSnapshot?.sleep?.primary, onOpenDetail = onOpenVitalsDetail)
                    }
                }
                if (isOn(BriefCategory.WEATHER)) {
                    Column(Modifier.weight(1f)) {
                        BriefEditorialLead(buildWeatherLeadSentence(state.weather))
                        SamsungWeatherGradientCard(
                            weather = state.weather,
                            weatherAdvice = state.summary.weatherAdvice,
                            onOpenDetail = onOpenWeatherDetail,
                        )
                    }
                }
            }
        }
    } else {
        if (isOn(BriefCategory.HEALTH_WELLNESS)) {
            item(key = "nb-sleep") {
                BriefEditorialLead("Here's a summary of how you slept.")
                SleepScoreBriefCard(sleep = healthSnapshot?.sleep?.primary, onOpenDetail = onOpenVitalsDetail)
            }
        }
        if (isOn(BriefCategory.WEATHER)) {
            item(key = "nb-weather") {
                BriefEditorialLead(buildWeatherLeadSentence(state.weather))
                SamsungWeatherGradientCard(
                    weather = state.weather,
                    weatherAdvice = state.summary.weatherAdvice,
                    onOpenDetail = onOpenWeatherDetail,
                )
            }
        }
    }

    // 3. Health and wellness (Energy score)
    if (isOn(BriefCategory.HEALTH_WELLNESS)) {
        item(key = "nb-energy") {
            BriefEditorialLead("Have you checked your energy score yet?")
            EnergyScoreBriefCard(health = healthSnapshot, waterCups = waterCups, onOpenDetail = onOpenVitalsDetail)
        }
    }

    // 4. Digital Wellbeing
    if (isOn(BriefCategory.DIGITAL_WELLBEING)) {
        item(key = "nb-wellbeing") {
            BriefEditorialLead("Here's a look at your screen time today.")
            DigitalWellbeingBriefCard(
                snapshot = state.telemetry.wellbeing,
                onGrantUsageAccess = onRequestUsageAccess,
            )
        }
    }

    // 5. Events and tasks (System Intelligence Calendar)
    if (isOn(BriefCategory.EVENTS_TASKS)) {
        item(key = "nb-events") {
            BriefEditorialLead(scheduleLeadSentence(state))
            ScheduleBriefCard(
                state = state,
                onRequestPermission = onRequestSiPermission,
                onOpenSystemIntelligence = onOpenSystemIntelligence,
            )
        }
    }

    // 6. Travel (System Intelligence bookings/flights/trains)
    if (isOn(BriefCategory.TRAVEL) && state.telemetry.travelItems.isNotEmpty()) {
        item(key = "nb-travel") {
            BriefEditorialLead("Here's your upcoming travel details.")
            SiCategoryBriefCard(
                title = "Travel",
                accentColor = Color(0xFF3D7CFF),
                items = state.telemetry.travelItems,
            )
        }
    }

    // 7. Traffic updates
    if (isOn(BriefCategory.TRAFFIC_UPDATES)) {
        item(key = "nb-traffic") {
            BriefEditorialLead("Check road conditions before you head out.")
            TrafficBriefCard(
                note = state.telemetry.trafficNote,
                destination = state.telemetry.trafficDestination,
                city = state.weather.cityName,
                onOpenMaps = {
                    val target = state.telemetry.trafficDestination.ifBlank { state.weather.cityName }
                    onOpenMaps(target)
                },
            )
        }
    }

    // 8. Text messages (System Intelligence messaging notifications)
    if (isOn(BriefCategory.TEXT_MESSAGES) && state.telemetry.textMessageItems.isNotEmpty()) {
        item(key = "nb-messages") {
            BriefEditorialLead("Recent messages you might want to check.")
            SiCategoryBriefCard(
                title = "Text messages",
                accentColor = Color(0xFF3D7CFF),
                items = state.telemetry.textMessageItems,
            )
        }
    }

    // 9. Communication (System Intelligence calls/emails/contacts)
    if (isOn(BriefCategory.COMMUNICATION) && state.telemetry.communicationItems.isNotEmpty()) {
        item(key = "nb-communication") {
            BriefEditorialLead("Here's what you might have missed.")
            SiCategoryBriefCard(
                title = "Communication",
                accentColor = Color(0xFFEE6627),
                items = state.telemetry.communicationItems,
                summary = state.summary.personalSummary,
            )
        }
    }

    // 10. Smart home
    if (isOn(BriefCategory.SMART_HOME) && state.telemetry.smartHomeItems.isNotEmpty()) {
        item(key = "nb-smarthome") {
            BriefEditorialLead("Updates from your smart home.")
            SiCategoryBriefCard(
                title = "Smart home",
                accentColor = Color(0xFFF7BC3D),
                items = state.telemetry.smartHomeItems,
            )
        }
    }

    // 11. Wearable battery alerts
    if (isOn(BriefCategory.WEARABLE_BATTERY)) {
        val wearables = state.telemetry.wearables
        if (wearables.isNotEmpty() || !state.telemetry.hasBluetoothPermission) {
            item(key = "nb-wearables") {
                BriefEditorialLead(
                    if (wearables.any { it.batteryPercent <= 25 }) "One of your wearables is running low."
                    else "Keep an eye on your connected wearables."
                )
                WearableBatteryBriefCard(
                    wearables = wearables,
                    hasPermission = state.telemetry.hasBluetoothPermission,
                    onRequestBluetooth = onRequestBluetoothPermission,
                )
            }
        }
    }

    // 12. Car information
    if (isOn(BriefCategory.CAR_INFORMATION) && state.telemetry.carDevices.isNotEmpty()) {
        item(key = "nb-car") {
            BriefEditorialLead("Your paired vehicle status.")
            FrostedBriefCard {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Car information", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface)
                    state.telemetry.carDevices.forEach { car ->
                        Text("${car.deviceName} · Paired via Bluetooth", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }

    // 13. Device management
    if (isOn(BriefCategory.DEVICE_MANAGEMENT)) {
        item(key = "nb-device") {
            BriefEditorialLead("Here's how your Galaxy is running.")
            DeviceManagementBriefCard(
                mgmt = state.telemetry.deviceManagement,
                siIndexedCount = state.siSnapshot.stats?.totalItems ?: 0,
            )
        }
    }

    // 14. Gallery stories (real photo memories from System Intelligence PHOTO index!)
    if (isOn(BriefCategory.GALLERY_STORIES) && state.telemetry.galleryStories.isNotEmpty()) {
        item(key = "nb-gallery") {
            BriefEditorialLead("Rediscover recent moments from your gallery.")
            GalleryStoriesBriefCard(photos = state.telemetry.galleryStories)
        }
    }

    // 15. News
    if (isOn(BriefCategory.NEWS)) {
        item(key = "nb-news") {
            BriefEditorialLead("Here's what's making headlines today.")
            HeadlinesBriefCard(
                state = state,
                onOpenArticle = onOpenArticle,
                onOpenAllNews = onOpenNewsDetail,
            )
        }
    }

    // 16. Music and podcasts
    if (isOn(BriefCategory.MUSIC_PODCASTS)) {
        item(key = "nb-music") {
            BriefEditorialLead("Set the mood for your day.")
            MusicAndFocusBriefCard(state = state)
        }
    }

    // 17. YouTube
    if (isOn(BriefCategory.YOUTUBE) && state.telemetry.youtubePicks.isNotEmpty()) {
        item(key = "nb-youtube") {
            BriefEditorialLead("Videos picked for this time of day.")
            YouTubeBriefCard(
                picks = state.telemetry.youtubePicks,
                onSelectPick = { onOpenYouTubeSearch(it.query) },
            )
        }
    }

    // 18. Nano Banana image creation
    if (isOn(BriefCategory.NANO_BANANA) && state.telemetry.nanoBananaPrompt.isNotBlank()) {
        item(key = "nb-nanobanana") {
            BriefEditorialLead("Try creating something new with Nano Banana.")
            NanoBananaBriefCard(
                prompt = state.telemetry.nanoBananaPrompt,
                onCopyPrompt = { onCopyNanoBananaPrompt(state.telemetry.nanoBananaPrompt) },
            )
        }
    }

    // ── Calm Footer Controls (Content to include + On-Device AICore + Samsung Now Bar live pill) ──
    item(key = "nb-footer-controls") {
        Spacer(Modifier.height(26.dp))
        FrostedBriefCard {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(OneUiAiGradient.Stops)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.oui_tw_ic_ai_assistant), null, tint = OneUiGray.G01, modifier = Modifier.size(18.dp))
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
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Now Bar live pill", style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = OneUi.colors.onSurface)
                        Text(
                            if (isNowBarActive) "Showing live brief in status bar" else "Off",
                            style = OneUi.type.caption,
                            color = if (isNowBarActive) OneUi.colors.accent else OneUi.colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OneUiSwitch(checked = isNowBarActive, onCheckedChange = onToggleNowBar)
                }
                HorizontalDivider(thickness = 0.5.dp, color = OneUi.colors.divider)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Content to include", style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = OneUi.colors.onSurface)
                    OneUiTextButton("Customize", onClick = onOpenContentToInclude)
                }
            }
        }
    }

    if (state.error != null) {
        item(key = "nb-error") {
            Spacer(Modifier.height(14.dp))
            FrostedBriefCard {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Couldn't refresh everything", style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUi.colors.negative)
                    Text(state.error, style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant)
                    OneUiCapsuleButton("Try again", onClick = onRefresh)
                }
            }
        }
    }
}

@Composable
private fun BriefEditorialLead(text: String) {
    Text(
        text = text,
        style = OneUi.type.body.copy(fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
        color = OneUi.colors.onSurface.copy(alpha = 0.88f),
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 10.dp),
    )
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
        Icon(
            painterResource(R.drawable.oui_subscreen_notification_icon_open_app),
            contentDescription = "Open details",
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
    }
}

// ─── SLEEP SCORE + HYPNOGRAM ──────────────────────────────────────────
@Composable
private fun SleepScoreBriefCard(
    sleep: HealthConnectRepository.SleepStageBreakdown?,
    onOpenDetail: () -> Unit,
) {
    val c = OneUi.colors
    val score = computeSleepScore(sleep)
    val rating = when {
        score == null -> "Connect Health"
        score >= 85 -> "Excellent"
        score >= 70 -> "Good"
        score >= 55 -> "Fair"
        else -> "Needs rest"
    }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }
    val startStr = sleep?.sessionStart?.let { fmt.format(it) } ?: "—"
    val endStr = sleep?.sessionEnd?.let { fmt.format(it) } ?: "—"

    FrostedBriefCard(onClick = onOpenDetail) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Sleep score", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenDetail)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.width(92.dp)) {
                    Text(score?.toString() ?: "—", style = OneUi.type.displayBold.copy(fontSize = 42.sp, lineHeight = 46.sp), color = c.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(rating, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                }
                Column(Modifier.weight(1f)) {
                    SleepHypnogramCanvas(
                        segments = sleep?.segments.orEmpty(),
                        hasData = sleep != null,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(startStr, style = OneUi.type.caption, color = c.onSurfaceVariant)
                        Text(endStr, style = OneUi.type.caption, color = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepHypnogramCanvas(
    segments: List<HealthConnectRepository.SleepStageSegment>,
    hasData: Boolean,
    modifier: Modifier = Modifier,
) {
    val awakeColor = Color(0xFFE94E8A)
    val remColor = Color(0xFFB5A8FA)
    val lightColor = Color(0xFF6B4FE8)
    val deepColor = Color(0xFF4721B8)
    val placeholderColor = OneUi.colors.onSurfaceVariant.copy(alpha = 0.22f)

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val yAwake = h * 0.14f
        val yRem = h * 0.42f
        val yLight = h * 0.68f
        val yDeep = h * 0.90f

        if (!hasData) {
            val pts = listOf(0.0f to yLight, 0.18f to yDeep, 0.34f to yRem, 0.52f to yLight, 0.68f to yDeep, 0.84f to yRem, 1.0f to yLight)
            for (i in 0 until pts.lastIndex) {
                val (x1, y1) = pts[i]
                val (x2, y2) = pts[i + 1]
                drawLine(placeholderColor, Offset(x1 * w, y1), Offset(x2 * w, y1), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(placeholderColor, Offset(x2 * w, y1), Offset(x2 * w, y2), strokeWidth = 1.5.dp.toPx())
            }
            return@Canvas
        }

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
                prevY?.let { py ->
                    drawLine(color.copy(alpha = 0.55f), Offset(x1, py), Offset(x1, y), strokeWidth = 1.5.dp.toPx())
                }
                drawLine(color, Offset(x1, y), Offset(x2, y), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                prevY = y
            }
        }
    }
}

private fun computeSleepScore(sleep: HealthConnectRepository.SleepStageBreakdown?): Int? {
    if (sleep == null || sleep.actualMinutes <= 0L) return null
    val durationScore = ((sleep.actualMinutes.toFloat() / 460f).coerceIn(0f, 1f) * 55f)
    val effScore = ((sleep.efficiency / 100f).coerceIn(0f, 1f) * 25f)
    val restorativeRatio = if (sleep.actualMinutes > 0) {
        ((sleep.deepMinutes + sleep.remMinutes).toFloat() / sleep.actualMinutes.toFloat()).coerceIn(0f, 0.5f) / 0.42f
    } else 0.5f
    val stageScore = if (sleep.hasStageData) (restorativeRatio.coerceIn(0f, 1f) * 20f) else 14f
    return (durationScore + effScore + stageScore).roundToInt().coerceIn(35, 99)
}

// ─── SAMSUNG BLUE GRADIENT WEATHER CARD ───────────────────────────────
@Composable
private fun SamsungWeatherGradientCard(
    weather: WeatherData,
    weatherAdvice: String,
    onOpenDetail: () -> Unit,
) {
    val isDark = OneUi.colors.isDark
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val isNight = hour < 6 || hour >= 20
    val gradColors = when {
        isDark || isNight -> listOf(Color(0xFF283E7A), Color(0xFF1A2D5C))
        weather.condition.contains("Rain", ignoreCase = true) || weather.condition.contains("Storm", ignoreCase = true) ->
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

    val tomorrowHeading = when {
        weather.tomorrowCondition.contains("Clear", ignoreCase = true) -> "Sunny Day Ahead"
        weather.tomorrowCondition.contains("Rain", ignoreCase = true) -> "Rain Ahead Tomorrow"
        weather.tomorrowCondition.isNotBlank() -> "Tomorrow's Outlook"
        else -> "Air Quality & UV"
    }
    val tomorrowBody = when {
        weather.tomorrowCondition.isNotBlank() && weather.tomorrowHighTemp != null && weather.tomorrowLowTemp != null ->
            "Expect ${weather.tomorrowCondition.lowercase()} tomorrow (${weather.tomorrowHighTemp.toInt()}° / ${weather.tomorrowLowTemp.toInt()}°)"
        weather.airQualityLabel.isNotBlank() ->
            "Air quality is ${weather.airQualityLabel} · UV index ${weather.uvIndex}"
        else -> weatherAdvice.ifBlank { "Sunrise ${weather.sunrise} · Sunset ${weather.sunset}" }
    }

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
                            style = OneUi.type.displayLight.copy(fontSize = 54.sp, lineHeight = 58.sp, fontWeight = FontWeight.Light),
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
                    WeatherIllustrationCanvas(condition = weather.condition, isNight = isNight, modifier = Modifier.size(54.dp))
                }
                Box(Modifier.align(Alignment.TopEnd)) {
                    CardCornerActionDot(onDarkSurface = true, onClick = onOpenDetail)
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.5.dp, color = OneUiGray.G01.copy(alpha = 0.22f))
            Spacer(Modifier.height(14.dp))

            Text("Today's Temperature", style = OneUi.type.listSecondary, color = OneUiGray.G01.copy(alpha = 0.78f))
            Spacer(Modifier.height(2.dp))
            Text(tempComparison, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUiGray.G01)

            Spacer(Modifier.height(14.dp))

            Text(tomorrowHeading, style = OneUi.type.listSecondary, color = OneUiGray.G01.copy(alpha = 0.78f))
            Spacer(Modifier.height(2.dp))
            Text(tomorrowBody, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUiGray.G01)
        }
    }
}

@Composable
private fun WeatherIllustrationCanvas(condition: String, isNight: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val isRain = condition.contains("Rain", ignoreCase = true) || condition.contains("Drizzle", ignoreCase = true) || condition.contains("Storm", ignoreCase = true)
        val isClear = condition.contains("Clear", ignoreCase = true)
        if (isClear) {
            drawCircle(if (isNight) Color(0xFFFFE58F) else Color(0xFFFFCE45), radius = w * 0.30f, center = Offset(w * 0.52f, h * 0.48f))
            return@Canvas
        }
        if (!isNight && !isRain) {
            drawCircle(Color(0xFFFFCE45), radius = w * 0.19f, center = Offset(w * 0.67f, h * 0.36f))
        }
        val cloudColor = OneUiGray.G01.copy(alpha = 0.96f)
        drawCircle(cloudColor, radius = w * 0.22f, center = Offset(w * 0.42f, h * 0.48f))
        drawCircle(cloudColor, radius = w * 0.17f, center = Offset(w * 0.64f, h * 0.54f))
        drawRoundRect(cloudColor, Offset(w * 0.16f, h * 0.48f), Size(w * 0.68f, h * 0.24f), CornerRadius(h * 0.14f, h * 0.14f))
        if (isRain) {
            val dropColor = Color(0xFFB3E5FC)
            listOf(0.32f, 0.50f, 0.68f).forEach { fx ->
                drawLine(dropColor, Offset(w * fx, h * 0.78f), Offset(w * fx - 3.dp.toPx(), h * 0.92f), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}

private fun buildWeatherLeadSentence(w: WeatherData): String {
    val hi = w.highTemp.roundToInt()
    val lo = w.lowTemp.roundToInt()
    return if (w.cityName != "Unknown" && (hi != 0 || lo != 0)) {
        "${w.condition}. Highs up to ${hi}°C and lows around ${lo}°C."
    } else {
        "${w.condition} in ${w.cityName} at ${w.temperature.roundToInt()}°C."
    }
}

// ─── ENERGY SCORE ─────────────────────────────────────────────────────
@Composable
private fun EnergyScoreBriefCard(
    health: HealthConnectRepository.HealthSnapshot?,
    waterCups: Int,
    onOpenDetail: () -> Unit,
) {
    val c = OneUi.colors
    val sleepScore = computeSleepScore(health?.sleep?.primary)
    val steps = health?.steps?.takeIf { it >= 0L }
    val energyScore = when {
        sleepScore != null && steps != null -> ((sleepScore * 0.65f) + ((steps / 8000f).coerceIn(0f, 1f) * 35f)).roundToInt().coerceIn(40, 99)
        sleepScore != null -> sleepScore
        steps != null -> (55 + ((steps / 8000f).coerceIn(0f, 1f) * 40f)).roundToInt()
        else -> null
    }
    val energyLabel = when {
        energyScore == null -> "Tap to sync Health Connect"
        energyScore >= 85 -> "High energy"
        energyScore >= 70 -> "Balanced"
        else -> "Take it easy"
    }

    FrostedBriefCard(onClick = onOpenDetail) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Energy score", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenDetail)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(energyScore?.toString() ?: "—", style = OneUi.type.displayBold.copy(fontSize = 42.sp, lineHeight = 46.sp), color = c.onSurface)
                    Text(energyLabel, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.positive)
                    val meta = buildList {
                        if (steps != null) add("%,d steps".format(steps))
                        health?.heartRate?.latestBpm?.let { add("$it bpm") }
                        if (waterCups > 0) add("$waterCups cups water")
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = OneUi.type.caption, color = c.onSurfaceVariant)
                }
                Canvas(Modifier.size(64.dp)) {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFF4ADE80), Color(0xFF22C55E).copy(alpha = 0.55f), Color.Transparent), Offset(size.width * 0.42f, size.height * 0.55f), size.width * 0.48f),
                        size.width * 0.48f, Offset(size.width * 0.42f, size.height * 0.55f),
                    )
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFF34D399), Color(0xFF10B981).copy(alpha = 0.45f), Color.Transparent), Offset(size.width * 0.64f, size.height * 0.46f), size.width * 0.42f),
                        size.width * 0.42f, Offset(size.width * 0.64f, size.height * 0.46f),
                    )
                }
            }
        }
    }
}

// ─── DIGITAL WELLBEING ────────────────────────────────────────────────
@Composable
private fun DigitalWellbeingBriefCard(
    snapshot: com.kakao.taxi.data.model.DigitalWellbeingSnapshot,
    onGrantUsageAccess: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Digital Wellbeing", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            if (!snapshot.hasUsagePermission) {
                Text("Allow Usage Access to see your daily screen time and top apps.", style = OneUi.type.body, color = c.onSurfaceVariant)
                OneUiCapsuleButton("Allow Usage Access", onClick = onGrantUsageAccess)
            } else {
                val h = snapshot.totalMinutesToday / 60
                val m = snapshot.totalMinutesToday % 60
                Text(if (h > 0) "${h}h ${m}m" else "${m}m", style = OneUi.type.hero, color = c.onSurface)
                if (snapshot.topApps.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        snapshot.topApps.forEach { app ->
                            Column(Modifier.weight(1f)) {
                                Text(app.appName, style = OneUi.type.caption.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${app.minutes}m", style = OneUi.type.caption, color = c.positive)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── SCHEDULE (SYSTEM INTELLIGENCE) ───────────────────────────────────
private fun scheduleLeadSentence(state: BriefState): String = when (state.siSnapshot.status) {
    SiConnectionStatus.CONNECTED ->
        if (state.siSnapshot.calendarEvents.isNotEmpty()) "Here's what's coming up on your schedule."
        else "Your upcoming schedule looks clear."
    SiConnectionStatus.PERMISSION_REQUIRED -> "Connect System Intelligence to see your schedule."
    SiConnectionStatus.LOCKED_IN_SI -> "Approve NowBrief inside System Intelligence."
    SiConnectionStatus.NOT_INSTALLED -> "Personalize your brief with System Intelligence."
}

@Composable
private fun ScheduleBriefCard(
    state: BriefState,
    onRequestPermission: () -> Unit,
    onOpenSystemIntelligence: () -> Unit,
) {
    val c = OneUi.colors
    val snap = state.siSnapshot
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Events and tasks", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                if (snap.status == SiConnectionStatus.CONNECTED) {
                    Text("${snap.stats?.totalItems ?: 0} indexed", style = OneUi.type.caption, color = c.onSurfaceVariant)
                }
            }
            when (snap.status) {
                SiConnectionStatus.CONNECTED -> {
                    if (snap.calendarEvents.isEmpty()) {
                        Text("No calendar events scheduled over the next 7 days.", style = OneUi.type.body, color = c.onSurfaceVariant)
                    } else {
                        snap.calendarEvents.take(4).forEachIndexed { idx, ev ->
                            val timeLabel = if (ev.timestampMs > 0L) {
                                SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(ev.timestampMs))
                            } else ""
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.width(3.5.dp).height(34.dp).clip(CircleShape).background(c.accent))
                                Column(Modifier.weight(1f)) {
                                    Text(ev.title, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val sub = listOf(timeLabel, ev.subtitle).filter { it.isNotBlank() }.joinToString(" · ")
                                    if (sub.isNotBlank()) Text(sub, style = OneUi.type.caption, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (idx < snap.calendarEvents.take(4).lastIndex) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                        }
                    }
                }
                SiConnectionStatus.PERMISSION_REQUIRED -> {
                    Text("Grant on-device access to System Intelligence for private calendar and notification awareness.", style = OneUi.type.body, color = c.onSurfaceVariant)
                    OneUiCapsuleButton("Grant access", emphasized = true, onClick = onRequestPermission)
                }
                SiConnectionStatus.LOCKED_IN_SI -> {
                    Text("System Intelligence's Zero-Trust Privacy lock is active. Open System Intelligence → Privacy to approve NowBrief.", style = OneUi.type.body, color = c.onSurfaceVariant)
                    OneUiCapsuleButton("Open System Intelligence", emphasized = true, onClick = onOpenSystemIntelligence)
                }
                SiConnectionStatus.NOT_INSTALLED -> {
                    Text("Install System Intelligence to bring private on-device calendar and notification context into NowBrief.", style = OneUi.type.body, color = c.onSurfaceVariant)
                }
            }
        }
    }
}

// ─── SYSTEM INTELLIGENCE BUCKET CARD (Travel / Comm / Messages / Smart Home) ──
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
            if (summary.isNotBlank()) {
                Text(summary, style = OneUi.type.body, color = c.onSurfaceVariant)
            }
            items.take(3).forEachIndexed { idx, item ->
                if (idx > 0 || summary.isNotBlank()) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(accentColor))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val detail = item.shortDescription.ifBlank { item.subtitle }
                        if (detail.isNotBlank()) {
                            Text(detail, style = OneUi.type.caption, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ─── WEARABLE BATTERY ALERTS ──────────────────────────────────────────
@Composable
private fun WearableBatteryBriefCard(
    wearables: List<com.kakao.taxi.data.model.WearableBatteryItem>,
    hasPermission: Boolean,
    onRequestBluetooth: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Wearable battery alerts", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            if (!hasPermission) {
                Text("Allow Nearby Devices access to monitor connected Galaxy Watch or Buds battery levels.", style = OneUi.type.body, color = c.onSurfaceVariant)
                OneUiCapsuleButton("Allow Bluetooth", onClick = onRequestBluetooth)
            } else {
                wearables.forEachIndexed { idx, w ->
                    if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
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

// ─── DEVICE MANAGEMENT ────────────────────────────────────────────────
@Composable
private fun DeviceManagementBriefCard(
    mgmt: com.kakao.taxi.data.model.DeviceManagementSnapshot,
    siIndexedCount: Int,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Device management", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Battery", style = OneUi.type.caption, color = c.onSurfaceVariant)
                    Text(
                        if (mgmt.batteryPercent >= 0) "${mgmt.batteryPercent}%" else "—",
                        style = OneUi.type.sectionHeader,
                        color = if (mgmt.isCharging) c.positive else c.onSurface,
                    )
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
            if (siIndexedCount > 0) {
                Text("System Intelligence index healthy · $siIndexedCount items on-device", style = OneUi.type.caption, color = c.accent)
            }
        }
    }
}

// ─── TRAFFIC UPDATES ──────────────────────────────────────────────────
@Composable
private fun TrafficBriefCard(
    note: String,
    destination: String,
    city: String,
    onOpenMaps: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard(onClick = onOpenMaps) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Traffic updates", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenMaps)
            }
            Text(note, style = OneUi.type.body, color = c.onSurfaceVariant)
            Text(
                if (destination.isNotBlank()) "Check route to $destination" else "Check live traffic around $city",
                style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                color = c.accent,
            )
        }
    }
}

// ─── GALLERY STORIES (System Intelligence Photos) ─────────────────────
@Composable
private fun GalleryStoriesBriefCard(photos: List<SiContextItem>) {
    val c = OneUi.colors
    val context = LocalContext.current
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Gallery stories", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                            .background(c.surfaceContainer),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        thumb?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = photo.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, OneUiGray.G100.copy(alpha = 0.7f))))
                                .padding(8.dp),
                        ) {
                            Text(
                                photo.shortDescription.ifBlank { photo.title }.take(28),
                                style = OneUi.type.caption,
                                color = OneUiGray.G01,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── HEADLINES ────────────────────────────────────────────────────────
@Composable
private fun HeadlinesBriefCard(
    state: BriefState,
    onOpenArticle: (NewsArticle) -> Unit,
    onOpenAllNews: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("News", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
                CardCornerActionDot(onClick = onOpenAllNews)
            }
            if (state.summary.newsSummary.isNotBlank()) {
                Text(state.summary.newsSummary, style = OneUi.type.body, color = c.onSurfaceVariant)
            }
            state.news.take(3).forEach { article ->
                HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(12.dp), enabled = article.url.isNotBlank()) { onOpenArticle(article) }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(article.title, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(article.source, article.publishedAt).filter { it.isNotBlank() }.joinToString(" · "), style = OneUi.type.caption, color = c.onSurfaceTertiary)
                }
            }
        }
    }
}

// ─── MUSIC & PODCASTS + FOCUS ─────────────────────────────────────────
@Composable
private fun MusicAndFocusBriefCard(state: BriefState) {
    val c = OneUi.colors
    val checkedSteps = remember { mutableStateMapOf<Int, Boolean>() }
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Music and podcasts", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            state.summary.music?.let { m ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).background(Color(0xFF8852F6).copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.oui_ic_audio_media_note), null, tint = Color(0xFF8852F6), modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(m.title, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface)
                        Text("${m.artist} · ${m.mood}", style = OneUi.type.caption, color = c.accent)
                    }
                }
            }
            val focus = state.summary.focus
            if (focus != null && focus.goal.isNotBlank()) {
                HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Text("Today's focus", style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.accent)
                Text(focus.goal, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface)
                focus.steps.split(".").map { it.trim() }.filter { it.isNotBlank() }.forEachIndexed { idx, step ->
                    val done = checkedSteps[idx] == true
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(OneUiShapes.TileSmall)
                            .recoilClickable(RecoilKind.List, OneUiShapes.TileSmall) { checkedSteps[idx] = !done }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(if (done) c.positive else c.surfaceContainer), contentAlignment = Alignment.Center) {
                            if (done) Icon(painterResource(R.drawable.nb_ic_check), null, tint = OneUiGray.G01, modifier = Modifier.size(13.dp))
                        }
                        Text(
                            step,
                            style = OneUi.type.listSecondary.copy(textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None),
                            color = if (done) c.onSurfaceTertiary else c.onSurfaceVariant,
                        )
                    }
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
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("YouTube", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            picks.forEachIndexed { idx, pick ->
                if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(12.dp)) { onSelectPick(pick) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFFF1E1E).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.oui_subscreen_notification_icon_open_app), null, tint = Color(0xFFFF1E1E), modifier = Modifier.size(16.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(pick.title, style = OneUi.type.body.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pick.channel, style = OneUi.type.caption, color = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ─── NANO BANANA IMAGE CREATION ───────────────────────────────────────
@Composable
private fun NanoBananaBriefCard(
    prompt: String,
    onCopyPrompt: () -> Unit,
) {
    val c = OneUi.colors
    FrostedBriefCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(Brush.linearGradient(OneUiAiGradient.Stops)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.oui_tw_ic_ai_assistant), null, tint = OneUiGray.G01, modifier = Modifier.size(16.dp))
                }
                Text("Nano Banana image creation", style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            }
            Text(prompt, style = OneUi.type.body, color = c.onSurfaceVariant)
            OneUiCapsuleButton("Copy prompt & create", emphasized = true, onClick = onCopyPrompt)
        }
    }
}
