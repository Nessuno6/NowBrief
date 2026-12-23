package com.kakao.taxi.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kakao.taxi.R
import com.kakao.taxi.data.BriefMoment
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiGray
import com.kakao.taxi.oneui.OneUiSectionLabel
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.OneUiSwitch
import com.kakao.taxi.oneui.OneUiTheme
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.recoilClickable
import java.util.Calendar

/**
 * Authentic Samsung One UI 9 "Widget settings" screen:
 * - Live interactive widget preview over dark wallpaper stage
 * - Background ON/OFF switch
 * - Background type radio group (Basic / Dynamic colour)
 * - Opacity slider with checkered icon & 0% / 50% / 100% guides
 * - Colours (Match phone setting / Light / Dark)
 * - Floating bottom glass capsule bar (Cancel | Done)
 */
class NowBriefWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val initialConfig = NowBriefWidgetCache.loadStyleConfig(this, appWidgetId)
        val snapshot = NowBriefWidgetCache.load(this)
        val providerClass = AppWidgetManager.getInstance(this)
            .getAppWidgetInfo(appWidgetId)?.provider?.className.orEmpty()
        val widgetKind = when {
            providerClass.endsWith("NowBriefBannerWidgetProvider") -> "4x1"
            providerClass.endsWith("NowBriefExpandedWidgetProvider") -> "4x2"
            else -> "2x2"
        }

        setContent {
            OneUiTheme {
                WidgetSettingsScreen(
                    initialConfig = initialConfig,
                    snapshot = snapshot,
                    widgetKind = widgetKind,
                    onCancel = { finish() },
                    onDone = { saved ->
                        NowBriefWidgetCache.saveStyleConfig(this, appWidgetId, saved)
                        NowBriefWidgetUpdater.updateSingleWidget(this, appWidgetId)
                        setResult(
                            RESULT_OK,
                            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                        )
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun WidgetSettingsScreen(
    initialConfig: WidgetStyleConfig,
    snapshot: NowBriefWidgetSnapshot,
    widgetKind: String,
    onCancel: () -> Unit,
    onDone: (WidgetStyleConfig) -> Unit,
) {
    val c = OneUi.colors
    val context = LocalContext.current
    var bgEnabled by remember { mutableStateOf(initialConfig.backgroundEnabled) }
    var dynamicColor by remember { mutableStateOf(initialConfig.dynamicColor) }
    var opacity by remember { mutableFloatStateOf(initialConfig.opacity) }
    var colorMode by remember { mutableStateOf(initialConfig.colorMode) }

    val currentConfig = WidgetStyleConfig(
        backgroundEnabled = bgEnabled,
        dynamicColor = dynamicColor,
        opacity = opacity,
        colorMode = colorMode,
    )
    val moment = remember { BriefMoment.fromHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    val previewDark = NowBriefWidgetUpdater.isDarkForConfig(context, currentConfig, moment)
    val previewColors = NowBriefWidgetUpdater.gradientColorsFor(currentConfig, moment, previewDark)
        .map { Color(it).copy(alpha = if (bgEnabled) opacity else 0f) }
    val useLightText = previewDark || !bgEnabled || opacity < 0.35f
    val previewPrimaryInk = if (useLightText) OneUiGray.G01 else OneUiGray.G95
    val previewSecondaryInk = previewPrimaryInk.copy(alpha = 0.76f)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        Modifier
            .fillMaxSize()
            .background(c.background),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = navBottom + 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Widget settings",
                style = OneUi.type.sectionHeader.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                color = c.onSurface,
                modifier = Modifier.padding(start = 10.dp, top = 14.dp, bottom = 6.dp),
            )

            // Live Dark Wallpaper Preview Stage (matches Samsung One UI 9 Widget settings)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .clip(OneUiShapes.Card)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF393E58), Color(0xFF282C3F), Color(0xFF1F2233)),
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val (wDp, hDp) = when (widgetKind) {
                    "4x1" -> 280.dp to 74.dp
                    "4x2" -> 286.dp to 160.dp
                    else -> 168.dp to 176.dp
                }
                Box(
                    modifier = Modifier
                        .size(width = wDp, height = hDp)
                        .clip(OneUiShapes.Card)
                        .background(Brush.linearGradient(previewColors)),
                ) {
                    if (widgetKind == "4x1") {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Image(painterResource(R.drawable.nb_widget_sunrise_badge), null, Modifier.size(38.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Now brief", style = OneUi.type.body.copy(fontWeight = FontWeight.Bold), color = previewPrimaryInk, maxLines = 1)
                                Text(snapshot.vibe, style = OneUi.type.caption, color = previewSecondaryInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (snapshot.hasWeather) {
                                Text("${snapshot.tempC}°", style = OneUi.type.body.copy(fontWeight = FontWeight.Bold), color = previewPrimaryInk)
                            }
                        }
                    } else {
                        Column(
                            Modifier.fillMaxSize().padding(14.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Image(painterResource(R.drawable.nb_widget_sunrise_badge), null, Modifier.size(34.dp))
                                if (widgetKind == "4x2" && snapshot.hasWeather) {
                                    Text(
                                        "${snapshot.tempC}° · ${snapshot.city}",
                                        style = OneUi.type.caption.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = previewSecondaryInk,
                                    )
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "Now brief",
                                style = OneUi.type.listPrimary.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                                color = previewPrimaryInk,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = snapshot.vibe.ifBlank { "Get today's highlights" },
                                style = OneUi.type.caption.copy(fontSize = 11.sp),
                                color = previewSecondaryInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Card 1: Background toggle
            OneUiCardGroup {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .recoilClickable(RecoilKind.List, OneUiShapes.Card) { bgEnabled = !bgEnabled }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Background", style = OneUi.type.listPrimary, color = c.onSurface)
                    OneUiSwitch(checked = bgEnabled, onCheckedChange = { bgEnabled = it })
                }
            }

            // Card 2: Background type radio group
            OneUiSectionLabel("Background type")
            OneUiCardGroup {
                OneUiRadioRow(
                    label = "Basic",
                    selected = !dynamicColor,
                    enabled = bgEnabled,
                    showDivider = true,
                    onClick = { dynamicColor = false },
                )
                OneUiRadioRow(
                    label = "Dynamic colour",
                    selected = dynamicColor,
                    enabled = bgEnabled,
                    showDivider = false,
                    onClick = { dynamicColor = true },
                )
            }

            // Card 3: Opacity slider with checkered icon
            OneUiCardGroup {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Opacity", style = OneUi.type.listPrimary, color = if (bgEnabled) c.onSurface else c.onSurfaceTertiary)
                        Text("${(opacity * 100).toInt()}%", style = OneUi.type.caption, color = c.accent)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CheckeredOpacityIcon(Modifier.size(22.dp))
                        Slider(
                            value = opacity,
                            onValueChange = { opacity = it },
                            enabled = bgEnabled,
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = c.accent,
                                activeTrackColor = c.accent,
                                inactiveTrackColor = c.surfaceContainer,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Card 4: Colours selector
            OneUiCardGroup {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .recoilClickable(RecoilKind.List, OneUiShapes.Card) { colorMode = colorMode.next() }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Colours", style = OneUi.type.listPrimary, color = c.onSurface)
                    Text(colorMode.label, style = OneUi.type.listSecondary, color = c.accent)
                }
            }
        }

        // Floating Bottom One UI 9 Frosted Capsule Bar: Cancel | Done
        val barFill = if (c.isDark) Color(0xE6222530) else Color(0xF5FCFCFF)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBottom + 18.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = OneUiGray.G100.copy(alpha = 0.08f),
                    spotColor = OneUiGray.G100.copy(alpha = 0.14f),
                )
                .clip(CircleShape)
                .background(barFill)
                .border(0.75.dp, c.glassRim, CircleShape)
                .height(52.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onCancel)
                    .padding(horizontal = 28.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Cancel", style = OneUi.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            }
            Box(Modifier.width(1.dp).height(18.dp).background(c.divider))
            Box(
                Modifier
                    .clip(CircleShape)
                    .recoilClickable(RecoilKind.Button, CircleShape) { onDone(currentConfig) }
                    .padding(horizontal = 28.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Done", style = OneUi.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = c.onSurface)
            }
        }
    }
}

@Composable
private fun OneUiRadioRow(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val c = OneUi.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .recoilClickable(RecoilKind.List, OneUiShapes.TileSmall, enabled = enabled, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (selected) 2.dp else 1.5.dp,
                        color = when {
                            !enabled -> c.onSurfaceTertiary
                            selected -> c.accent
                            else -> c.onSurfaceVariant
                        },
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(if (enabled) c.accent else c.onSurfaceTertiary),
                    )
                }
            }
            Text(
                text = label,
                style = OneUi.type.listPrimary,
                color = if (enabled) c.onSurface else c.onSurfaceTertiary,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 58.dp, end = 20.dp),
                thickness = 0.5.dp,
                color = c.divider,
            )
        }
    }
}

@Composable
private fun CheckeredOpacityIcon(modifier: Modifier = Modifier) {
    val darkSquare = OneUi.colors.onSurfaceVariant.copy(alpha = 0.55f)
    val lightSquare = OneUi.colors.surfaceContainer
    Canvas(modifier.clip(CircleShape).border(1.dp, darkSquare, CircleShape)) {
        val cells = 4
        val step = size.width / cells
        for (r in 0 until cells) {
            for (col in 0 until cells) {
                drawRect(
                    color = if ((r + col) % 2 == 0) darkSquare else lightSquare,
                    topLeft = Offset(col * step, r * step),
                    size = Size(step, step),
                )
            }
        }
    }
}
