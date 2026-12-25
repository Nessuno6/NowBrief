package com.kakao.taxi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kakao.taxi.R
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.HealthDiagnostics
import com.kakao.taxi.data.repository.NetworkRepository
import com.kakao.taxi.data.source.NetSpeedData
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiGray
import com.kakao.taxi.oneui.OneUiListRow
import com.kakao.taxi.oneui.OneUiSectionLabel
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.OneUiSwitch
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.recoilClickable
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Redesigned Samsung Health One UI 9 Vitals Dashboard:
 * - Full-bleed pastel atmosphere with translucent frosted 26dp bento cards
 * - Hero Energy Score card with radial score arc & readiness summary
 * - Iconic Samsung Health concentric Activity Rings (Steps / Calories / Distance) + inline goal pills
 * - Sleep Score + Hypnogram stages card (Deep / REM / Light / Awake)
 * - Heart Rate pulse wave & SpO₂ side-by-side bento tiles
 * - Interactive 8-cup visual Hydration tracker
 * - Clean grouped Data Sources & Now Bar meter controls at bottom (only surfaces setup banner if needed)
 */
fun LazyListScope.vitalsTabContent(
    healthSnapshot: HealthConnectRepository.HealthSnapshot?,
    healthDiagnostics: HealthDiagnostics? = null,
    hcAvailable: Boolean,
    hcPermissionsGranted: Boolean,
    samsungHealthSdkBundled: Boolean = false,
    samsungHealthInstalled: Boolean = false,
    samsungHealthConnected: Boolean = false,
    samsungHealthStatusMessage: String? = null,
    activityRecognitionGranted: Boolean = true,
    dailyStepGoal: Int = 8000,
    onSetDailyStepGoal: (Int) -> Unit = {},
    waterCups: Int,
    onAddWater: () -> Unit,
    onRemoveWater: () -> Unit,
    onConnectSamsungHealth: () -> Unit = {},
    onRequestHealthPermissions: () -> Unit,
    onRequestActivityRecognition: () -> Unit = {},
    onOpenSamsungHealth: () -> Unit = {},
    onOpenHealthConnectSettings: () -> Unit = {},
    onRefreshHealth: () -> Unit,
    speed: NetSpeedData,
    speedUnit: String,
    compactSpeed: Boolean,
    isSpeedMeterRunning: Boolean,
    onToggleSpeedMeter: (Boolean) -> Unit,
    isWide: Boolean,
) {
    // ── 1. Actionable setup banner ONLY when something actually needs user action ──
    val needsSamsungConnect = samsungHealthSdkBundled && samsungHealthInstalled && !samsungHealthConnected
    val needsHcConnect = hcAvailable && !hcPermissionsGranted && !samsungHealthConnected
    val needsDevMode = healthDiagnostics?.samsungHealthNeedsDevMode == true

    if (needsSamsungConnect || needsDevMode) {
        item(key = "vitals-setup-shealth") {
            VitalsFrostedCard(modifier = Modifier.padding(bottom = 12.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (needsDevMode) "Enable Samsung Health Developer Mode" else "Connect Samsung Health",
                        style = OneUi.type.sectionHeader,
                        color = OneUi.colors.onSurface,
                    )
                    Text(
                        text = samsungHealthStatusMessage
                            ?: "Pull your official Energy Score, Sleep Score, sleep stages, steps, and heart rate directly from Samsung Health.",
                        style = OneUi.type.body,
                        color = OneUi.colors.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OneUiCapsuleButton("Connect", emphasized = true, onClick = onConnectSamsungHealth)
                        OneUiTextButton("Open Samsung Health", onClick = onOpenSamsungHealth)
                    }
                }
            }
        }
    } else if (needsHcConnect) {
        item(key = "vitals-setup-hc") {
            VitalsFrostedCard(modifier = Modifier.padding(bottom = 12.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Connect Health Connect", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                    Text(
                        "Grant read access to steps, sleep, heart rate, and blood oxygen so your vitals sync privately on-device.",
                        style = OneUi.type.body,
                        color = OneUi.colors.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OneUiCapsuleButton("Allow access", emphasized = true, onClick = onRequestHealthPermissions)
                        OneUiTextButton("Settings", onClick = onOpenHealthConnectSettings)
                    }
                }
            }
        }
    }

    if (!activityRecognitionGranted && !samsungHealthConnected && !hcPermissionsGranted) {
        item(key = "vitals-setup-sensor") {
            VitalsFrostedCard(modifier = Modifier.padding(bottom = 12.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enable step sensor", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                    Text(
                        "Allow Physical Activity so NowBrief can count steps directly from your device sensor.",
                        style = OneUi.type.body,
                        color = OneUi.colors.onSurfaceVariant,
                    )
                    OneUiCapsuleButton("Allow sensor", emphasized = true, onClick = onRequestActivityRecognition)
                }
            }
        }
    }

    // ── 2. Hero Energy Score & Sleep Score ──
    if (isWide) {
        item(key = "vitals-hero-wide") {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                EnergyScoreHeroCard(
                    health = healthSnapshot,
                    dailyStepGoal = dailyStepGoal,
                    onClick = onRefreshHealth,
                    modifier = Modifier.weight(1f),
                )
                SleepScoreDetailCard(
                    health = healthSnapshot,
                    onClick = onRefreshHealth,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    } else {
        item(key = "vitals-energy-hero") {
            EnergyScoreHeroCard(
                health = healthSnapshot,
                dailyStepGoal = dailyStepGoal,
                onClick = onRefreshHealth,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
    }

    // ── 3. Daily Activity Rings (Steps · Active Calories · Distance) + Step Goal ──
    item(key = "vitals-activity-rings") {
        DailyActivityRingsCard(
            health = healthSnapshot,
            dailyStepGoal = dailyStepGoal,
            onSetDailyStepGoal = onSetDailyStepGoal,
            onClick = onRefreshHealth,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }

    // ── 4. Sleep Score & Hypnogram (Phone single-column) ──
    if (!isWide) {
        item(key = "vitals-sleep-card") {
            SleepScoreDetailCard(
                health = healthSnapshot,
                onClick = onRefreshHealth,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
    }

    // ── 5. Heart Rate & SpO₂ Bento Row ──
    item(key = "vitals-hr-spo2") {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HeartRateBentoCard(
                hr = healthSnapshot?.heartRate,
                onClick = onRefreshHealth,
                modifier = Modifier.weight(1f),
            )
            SpO2BentoCard(
                spO2 = healthSnapshot?.spO2,
                onClick = onRefreshHealth,
                modifier = Modifier.weight(1f),
            )
        }
    }

    // ── 6. Interactive Hydration Card ──
    item(key = "vitals-hydration") {
        HydrationInteractiveCard(
            waterCups = waterCups,
            onAddWater = onAddWater,
            onRemoveWater = onRemoveWater,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }

    // ── 7. Connected Sources & Utilities (Clean One UI 9 Grouped List) ──
    item(key = "vitals-sources-section") {
        OneUiSectionLabel("Connected sources & utilities")
        OneUiCardGroup(Modifier.padding(bottom = 12.dp)) {
            if (samsungHealthInstalled) {
                val shState = when {
                    samsungHealthConnected -> "Connected · Official Energy & Sleep scores"
                    samsungHealthSdkBundled -> "Tap to connect Samsung Health"
                    else -> "Syncing via Health Connect"
                }
                OneUiListRow(
                    title = "Samsung Health",
                    value = shState,
                    leadingIcon = painterResource(R.drawable.nb_ic_vitals),
                    onClick = {
                        if (samsungHealthSdkBundled && !samsungHealthConnected) onConnectSamsungHealth()
                        else onOpenSamsungHealth()
                    },
                )
            }
            if (hcAvailable) {
                OneUiListRow(
                    title = "Health Connect",
                    value = if (hcPermissionsGranted) "Connected" else "Tap to grant access",
                    leadingIcon = painterResource(R.drawable.oui_list_ic_general_device),
                    onClick = {
                        if (!hcPermissionsGranted) onRequestHealthPermissions()
                        else onOpenHealthConnectSettings()
                    },
                )
            }
            OneUiListRow(
                title = "Now Bar network meter",
                value = if (isSpeedMeterRunning) {
                    "${NetworkRepository.formatSpeedLine(speed.totalSpeed, speedUnit, compactSpeed)}  ·  ↓ ${NetworkRepository.formatSpeedLine(speed.downloadSpeed, speedUnit, compactSpeed)}  ↑ ${NetworkRepository.formatSpeedLine(speed.uploadSpeed, speedUnit, compactSpeed)}"
                } else null,
                summary = if (!isSpeedMeterRunning) "Optional live speed chip in status bar" else null,
                leadingIcon = painterResource(R.drawable.ic_speed),
                trailing = { OneUiSwitch(checked = isSpeedMeterRunning, onCheckedChange = onToggleSpeedMeter) },
                showDivider = (healthSnapshot?.batteryLevel ?: -1) >= 0,
                onClick = { onToggleSpeedMeter(!isSpeedMeterRunning) },
            )
            healthSnapshot?.batteryLevel?.takeIf { it >= 0 }?.let { bat ->
                OneUiListRow(
                    title = "Device battery",
                    value = "$bat%${if (healthSnapshot.batteryCharging) " · Charging" else ""}",
                    leadingIcon = painterResource(R.drawable.oui_keyguard_battery_protection),
                    showDivider = false,
                )
            }
        }
    }
}

// ─── FROSTED TINTED BENTO CONTAINER ────────────────────────────────────

@Composable
private fun VitalsFrostedCard(
    modifier: Modifier = Modifier,
    tintAccent: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = OneUi.colors
    val baseFill = if (c.isDark) Color(0xCC181B24) else Color(0xD9FCFCFF)
    val rim = if (c.isDark) Color(0x1EFFFFFF) else Color(0xAAFFFFFF)
    val tintAlpha = if (c.isDark) 0.14f else 0.09f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(OneUiShapes.Card)
            .background(baseFill)
            .then(
                if (tintAccent != null) {
                    Modifier.background(
                        Brush.linearGradient(
                            listOf(
                                tintAccent.copy(alpha = tintAlpha),
                                tintAccent.copy(alpha = tintAlpha * 0.25f),
                                Color.Transparent,
                            )
                        )
                    )
                } else Modifier
            )
            .border(0.75.dp, rim, OneUiShapes.Card)
            .then(if (onClick != null) Modifier.recoilClickable(RecoilKind.Card, OneUiShapes.Card, onClick = onClick) else Modifier),
        content = content,
    )
}

@Composable
private fun SourcePillBadge(text: String, color: Color) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = OneUi.type.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
        )
    }
}

// ─── 1. ENERGY SCORE HERO CARD ─────────────────────────────────────────

@Composable
private fun EnergyScoreHeroCard(
    health: HealthConnectRepository.HealthSnapshot?,
    dailyStepGoal: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val official = health?.energyScore
    val steps = health?.steps?.takeIf { it >= 0L }
    val displayScore = official ?: when {
        steps != null -> (55 + ((steps.toFloat() / dailyStepGoal.coerceAtLeast(1000)).coerceIn(0f, 1f) * 40f)).roundToInt().coerceIn(40, 99)
        else -> null
    }
    val scoreColor = when {
        displayScore == null -> c.onSurfaceVariant
        displayScore >= 85 -> Color(0xFF16A34A)
        displayScore >= 70 -> Color(0xFF22C55E)
        displayScore >= 55 -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
    val rating = when {
        displayScore == null -> "Waiting for data"
        displayScore >= 85 -> "Excellent readiness"
        displayScore >= 70 -> "Balanced"
        displayScore >= 55 -> "Fair · Pace yourself"
        else -> "Rest recommended"
    }

    VitalsFrostedCard(
        modifier = modifier,
        tintAccent = Color(0xFF22C55E),
        onClick = onClick,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Energy score",
                    style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                    color = c.onSurface,
                )
                SourcePillBadge(
                    text = if (official != null) "Samsung Health" else "Estimated",
                    color = if (official != null) Color(0xFF16A34A) else c.onSurfaceVariant,
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = displayScore?.toString() ?: "—",
                        style = OneUi.type.displayBold.copy(fontSize = 52.sp, lineHeight = 56.sp),
                        color = c.onSurface,
                    )
                    Text(
                        text = rating,
                        style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold),
                        color = scoreColor,
                    )
                }

                // Samsung Health style open circular energy gauge
                val fraction = ((displayScore ?: 0) / 100f).coerceIn(0f, 1f)
                val trackColor = if (c.isDark) Color(0x28FFFFFF) else Color(0x18000000)
                Canvas(Modifier.size(84.dp)) {
                    val strokeW = 9.dp.toPx()
                    val inset = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    val startAngle = 140f
                    val maxSweep = 260f

                    // Track
                    drawArc(
                        color = trackColor,
                        startAngle = startAngle,
                        sweepAngle = maxSweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                    // Progress arc
                    if (fraction > 0.01f) {
                        val sweep = maxSweep * fraction
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(Color(0xFF2DD4BF), Color(0xFF22C55E), Color(0xFF4ADE80), Color(0xFF2DD4BF))
                            ),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        )
                    }
                    // Soft inner aura mascot
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.minDimension * 0.24f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF4ADE80).copy(alpha = 0.85f), Color(0xFF10B981).copy(alpha = 0.15f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = r * 1.4f,
                        ),
                        radius = r * 1.4f,
                        center = Offset(cx, cy),
                    )
                    drawCircle(OneUiGray.G95, radius = 2.dp.toPx(), center = Offset(cx - r * 0.34f, cy - r * 0.08f))
                    drawCircle(OneUiGray.G95, radius = 2.dp.toPx(), center = Offset(cx + r * 0.34f, cy - r * 0.08f))
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = c.divider)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniReadinessMetric(
                    label = "Steps",
                    value = steps?.let { "%,d".format(it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                MiniReadinessMetric(
                    label = "Heart rate",
                    value = health?.heartRate?.latestBpm?.let { "$it bpm" } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                MiniReadinessMetric(
                    label = "Active",
                    value = health?.calories?.takeIf { it >= 0.0 }?.let { "${it.toInt()} kcal" } ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MiniReadinessMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant, maxLines = 1)
        Text(value, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface, maxLines = 1)
    }
}

// ─── 2. SAMSUNG HEALTH CONCENTRIC ACTIVITY RINGS CARD ──────────────────

@Composable
private fun DailyActivityRingsCard(
    health: HealthConnectRepository.HealthSnapshot?,
    dailyStepGoal: Int,
    onSetDailyStepGoal: (Int) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val steps = (health?.steps ?: -1L).coerceAtLeast(0L)
    val hasSteps = (health?.steps ?: -1L) >= 0L
    val cals = (health?.calories ?: -1.0).coerceAtLeast(0.0)
    val hasCals = (health?.calories ?: -1.0) >= 0.0
    val distKm = (health?.distanceKm ?: -1.0).coerceAtLeast(0.0)
    val hasDist = (health?.distanceKm ?: -1.0) >= 0.0

    val stepFrac = (steps.toFloat() / dailyStepGoal.coerceAtLeast(1000)).coerceIn(0f, 1f)
    val calFrac = (cals.toFloat() / 500f).coerceIn(0f, 1f)
    val distFrac = (distKm.toFloat() / 6f).coerceIn(0f, 1f)

    val stepsColor = Color(0xFF22C55E)
    val calColor = Color(0xFFF97316)
    val distColor = Color(0xFF387AFF)
    val trackAlpha = if (c.isDark) 0.20f else 0.14f

    VitalsFrostedCard(modifier = modifier, onClick = onClick) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Daily activity",
                    style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                    color = c.onSurface,
                )
                Text(
                    text = "${(stepFrac * 100f).roundToInt()}% of goal",
                    style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = stepsColor,
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 3-ring concentric Samsung Health Activity dial
                Canvas(Modifier.size(104.dp)) {
                    val strokeW = 9.dp.toPx()
                    val gap = 4.dp.toPx()
                    val rings = listOf(
                        Triple(stepsColor, stepFrac, 0),
                        Triple(calColor, calFrac, 1),
                        Triple(distColor, distFrac, 2),
                    )
                    rings.forEach { (col, frac, idx) ->
                        val inset = strokeW / 2f + idx * (strokeW + gap)
                        val arcSize = Size(
                            (size.width - inset * 2f).coerceAtLeast(8f),
                            (size.height - inset * 2f).coerceAtLeast(8f),
                        )
                        drawArc(
                            color = col.copy(alpha = trackAlpha),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        )
                        val sweep = (frac * 360f).coerceAtLeast(if (frac > 0f) 10f else 0f)
                        if (sweep > 0f) {
                            drawArc(
                                color = col,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                            )
                        }
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActivityRingRow(
                        color = stepsColor,
                        label = "Steps",
                        value = if (hasSteps) "%,d".format(steps) else "—",
                        target = "/ %,d".format(dailyStepGoal),
                    )
                    ActivityRingRow(
                        color = calColor,
                        label = "Active calories",
                        value = if (hasCals) "${cals.toInt()} kcal" else "—",
                        target = "",
                    )
                    ActivityRingRow(
                        color = distColor,
                        label = "Distance",
                        value = if (hasDist) "${"%.1f".format(distKm)} km" else "—",
                        target = "",
                    )
                }
            }

            // Compact inline step-goal selector capsule
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(c.surfaceContainer.copy(alpha = 0.72f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(6000, 8000, 10000, 12000).forEach { goalOpt ->
                    val selected = goalOpt == dailyStepGoal
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) c.surface else Color.Transparent)
                            .recoilClickable(RecoilKind.Button, CircleShape) { onSetDailyStepGoal(goalOpt) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${goalOpt / 1000}k goal",
                            style = OneUi.type.caption.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) c.onSurface else c.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRingRow(
    color: Color,
    label: String,
    value: String,
    target: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(4.dp).height(26.dp).clip(CircleShape).background(color))
        Column {
            Text(label, style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant, maxLines = 1)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(value, style = OneUi.type.body.copy(fontWeight = FontWeight.Bold), color = OneUi.colors.onSurface, maxLines = 1)
                if (target.isNotBlank()) {
                    Text(target, style = OneUi.type.caption, color = OneUi.colors.onSurfaceTertiary, maxLines = 1)
                }
            }
        }
    }
}

// ─── 3. SLEEP SCORE & HYPNOGRAM CARD ───────────────────────────────────

@Composable
private fun SleepScoreDetailCard(
    health: HealthConnectRepository.HealthSnapshot?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val sleep = health?.sleep?.primary
    val officialScore = sleep?.officialSleepScore ?: health?.sleepScore
    val estimatedScore = sleep?.let {
        val dur = ((it.actualMinutes.toFloat() / 460f).coerceIn(0f, 1f) * 55f)
        val eff = ((it.efficiency / 100f).coerceIn(0f, 1f) * 25f)
        val stg = if (it.hasStageData && it.actualMinutes > 0) {
            (((it.deepMinutes + it.remMinutes).toFloat() / it.actualMinutes.toFloat()) / 0.42f).coerceIn(0f, 1f) * 20f
        } else 14f
        (dur + eff + stg).roundToInt().coerceIn(35, 99)
    }
    val score = officialScore ?: estimatedScore
    val sleepAccent = Color(0xFF7C5CFC)
    val rating = when {
        score == null -> "No recent sleep session"
        score >= 85 -> "Excellent"
        score >= 70 -> "Good"
        score >= 55 -> "Fair"
        else -> "Needs rest"
    }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }
    val startStr = sleep?.sessionStart?.let { fmt.format(it) } ?: "—"
    val endStr = sleep?.sessionEnd?.let { fmt.format(it) } ?: "—"

    VitalsFrostedCard(
        modifier = modifier,
        tintAccent = sleepAccent,
        onClick = onClick,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sleep",
                    style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                    color = c.onSurface,
                )
                SourcePillBadge(
                    text = if (officialScore != null) "Samsung Health" else "Last sleep",
                    color = sleepAccent,
                )
            }

            if (sleep != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.width(96.dp)) {
                        Text(
                            text = score?.toString() ?: "—",
                            style = OneUi.type.displayBold.copy(fontSize = 44.sp, lineHeight = 48.sp),
                            color = c.onSurface,
                        )
                        Text(rating, style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = sleepAccent)
                        Text(
                            text = "${sleep.actualMinutes / 60}h ${sleep.actualMinutes % 60}m",
                            style = OneUi.type.caption,
                            color = c.onSurfaceVariant,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        VitalsHypnogramCanvas(
                            segments = sleep.segments,
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(startStr, style = OneUi.type.caption, color = c.onSurfaceVariant)
                            Text("${sleep.efficiency}% eff.", style = OneUi.type.caption, color = c.onSurfaceTertiary)
                            Text(endStr, style = OneUi.type.caption, color = c.onSurfaceVariant)
                        }
                    }
                }
                if (sleep.hasStageData && (sleep.deepMinutes > 0 || sleep.remMinutes > 0 || sleep.lightMinutes > 0)) {
                    HorizontalDivider(thickness = 0.5.dp, color = c.divider)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SleepStagePill("Deep", "${sleep.deepMinutes}m", Color(0xFF4F46E5))
                        SleepStagePill("REM", "${sleep.remMinutes}m", Color(0xFFA78BFA))
                        SleepStagePill("Light", "${sleep.lightMinutes}m", Color(0xFF60A5FA))
                        if (sleep.awakMinutes > 0) SleepStagePill("Awake", "${sleep.awakMinutes}m", Color(0xFFEC4899))
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("—", style = OneUi.type.displayBold.copy(fontSize = 38.sp, lineHeight = 42.sp), color = c.onSurface)
                        Text(
                            "Wear your Galaxy Watch or Ring overnight to record sleep score and stages.",
                            style = OneUi.type.listSecondary,
                            color = c.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepStagePill(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Column {
            Text(label, style = OneUi.type.caption.copy(fontSize = 11.sp), color = OneUi.colors.onSurfaceVariant)
            Text(value, style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold), color = OneUi.colors.onSurface)
        }
    }
}

@Composable
private fun VitalsHypnogramCanvas(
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
                HealthConnectRepository.SleepStageSegment(2, 0.00f, 0.16f),
                HealthConnectRepository.SleepStageSegment(3, 0.16f, 0.32f),
                HealthConnectRepository.SleepStageSegment(2, 0.32f, 0.48f),
                HealthConnectRepository.SleepStageSegment(1, 0.48f, 0.62f),
                HealthConnectRepository.SleepStageSegment(2, 0.62f, 0.82f),
                HealthConnectRepository.SleepStageSegment(1, 0.82f, 0.94f),
                HealthConnectRepository.SleepStageSegment(2, 0.94f, 1.00f),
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

// ─── 4. HEART RATE & SPO2 BENTO TILES ──────────────────────────────────

@Composable
private fun HeartRateBentoCard(
    hr: HealthConnectRepository.HeartRateResult?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val rose = Color(0xFFEC4899)
    VitalsFrostedCard(
        modifier = modifier,
        tintAccent = rose,
        onClick = onClick,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(rose))
                Text("Heart rate", style = OneUi.type.sectionLabel, color = c.onSurfaceVariant, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = hr?.latestBpm?.toString() ?: "—",
                    style = OneUi.type.displayBold.copy(fontSize = 36.sp, lineHeight = 40.sp),
                    color = c.onSurface,
                    maxLines = 1,
                )
                if (hr != null) {
                    Text("bpm", style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold), color = rose, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            // Subtle ECG pulse wave motif
            Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                val midY = size.height * 0.58f
                val path = Path().apply {
                    moveTo(0f, midY)
                    lineTo(size.width * 0.28f, midY)
                    lineTo(size.width * 0.36f, size.height * 0.14f)
                    lineTo(size.width * 0.44f, size.height * 0.90f)
                    lineTo(size.width * 0.52f, size.height * 0.34f)
                    lineTo(size.width * 0.60f, midY)
                    lineTo(size.width, midY)
                }
                drawPath(
                    path = path,
                    color = rose.copy(alpha = if (hr != null) 0.72f else 0.25f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            Text(
                text = if (hr != null && hr.minBpm != hr.maxBpm) "Range ${hr.minBpm}–${hr.maxBpm} bpm" else if (hr != null) "Latest reading" else "No readings yet",
                style = OneUi.type.caption,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SpO2BentoCard(
    spO2: Double?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val teal = Color(0xFF06B6D4)
    val pct = spO2?.roundToInt()
    val status = when {
        pct == null -> "Not measured today"
        pct >= 95 -> "Normal range"
        pct >= 90 -> "Slightly low"
        else -> "Check reading"
    }

    VitalsFrostedCard(
        modifier = modifier,
        tintAccent = teal,
        onClick = onClick,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(teal))
                Text("Blood oxygen", style = OneUi.type.sectionLabel, color = c.onSurfaceVariant, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = pct?.toString() ?: "—",
                    style = OneUi.type.displayBold.copy(fontSize = 36.sp, lineHeight = 40.sp),
                    color = c.onSurface,
                    maxLines = 1,
                )
                if (pct != null) {
                    Text("%", style = OneUi.type.body.copy(fontWeight = FontWeight.SemiBold), color = teal, modifier = Modifier.padding(bottom = 5.dp))
                }
            }
            // Oxygen saturation bar
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(teal.copy(alpha = 0.16f)))
                if (pct != null) {
                    val frac = ((pct - 80f) / 20f).coerceIn(0.1f, 1f)
                    Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(CircleShape).background(teal))
                }
            }
            Text(
                text = status,
                style = OneUi.type.caption,
                color = if (pct != null && pct >= 95) teal else c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ─── 5. INTERACTIVE HYDRATION CARD ─────────────────────────────────────

@Composable
private fun HydrationInteractiveCard(
    waterCups: Int,
    onAddWater: () -> Unit,
    onRemoveWater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val goal = 8
    val aqua = Color(0xFF0EA5E9)

    VitalsFrostedCard(
        modifier = modifier,
        tintAccent = aqua,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Water intake",
                        style = OneUi.type.listPrimary.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        color = c.onSurface,
                    )
                    Text(
                        text = "$waterCups of $goal cups · ${waterCups * 250} ml",
                        style = OneUi.type.listSecondary.copy(fontWeight = FontWeight.Medium),
                        color = aqua,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(c.surfaceContainer.copy(alpha = if (waterCups > 0) 1f else 0.45f))
                            .recoilClickable(RecoilKind.Button, CircleShape, enabled = waterCups > 0, onClick = onRemoveWater),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("−", style = OneUi.type.sectionHeader, color = c.onSurface.copy(alpha = if (waterCups > 0) 1f else 0.4f))
                    }
                    Box(
                        Modifier
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(aqua)
                            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onAddWater)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+ Cup", style = OneUi.type.button.copy(fontSize = 14.sp), color = OneUiGray.G01)
                    }
                }
            }

            // 8 visual hydration cup capsules
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (idx in 0 until goal) {
                    val filled = idx < waterCups
                    Box(
                        Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(if (filled) aqua else aqua.copy(alpha = 0.16f))
                            .recoilClickable(RecoilKind.Button, CircleShape) {
                                if (filled) onRemoveWater() else onAddWater()
                            },
                    )
                }
            }
        }
    }
}
