package com.kakao.taxi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.kakao.taxi.R
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.NetworkRepository
import com.kakao.taxi.data.source.NetSpeedData
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiListRow
import com.kakao.taxi.oneui.OneUiSectionLabel
import com.kakao.taxi.oneui.OneUiStatTile
import com.kakao.taxi.oneui.OneUiSwitch

fun LazyListScope.vitalsTabContent(
    healthSnapshot: HealthConnectRepository.HealthSnapshot?,
    hcAvailable: Boolean,
    hcPermissionsGranted: Boolean,
    waterCups: Int,
    onAddWater: () -> Unit,
    onRemoveWater: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onRefreshHealth: () -> Unit,
    speed: NetSpeedData,
    speedUnit: String,
    compactSpeed: Boolean,
    isSpeedMeterRunning: Boolean,
    onToggleSpeedMeter: (Boolean) -> Unit,
    isWide: Boolean,
) {
    if (hcAvailable && !hcPermissionsGranted) {
        item(key = "vitals-hc-perm") {
            OneUiCardGroup(Modifier.padding(bottom = 12.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Connect Health Connect", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                    Text(
                        "Grant read access to steps, sleep, heart rate, and blood oxygen so your vitals appear directly inside NowBrief.",
                        style = OneUi.type.body,
                        color = OneUi.colors.onSurfaceVariant,
                    )
                    OneUiCapsuleButton("Allow Health Connect", emphasized = true, onClick = onRequestHealthPermissions)
                }
            }
        }
    }

    val stepsVal = healthSnapshot?.steps?.takeIf { it >= 0L }?.let { "%,d".format(it) } ?: "—"
    val calsVal = healthSnapshot?.calories?.takeIf { it >= 0.0 }?.let { "${it.toInt()} kcal" } ?: "—"
    val distVal = healthSnapshot?.distanceKm?.takeIf { it >= 0.0 }?.let { "${"%.1f".format(it)} km" } ?: "—"
    val hrVal = healthSnapshot?.heartRate?.latestBpm?.let { "$it bpm" } ?: "—"
    val spo2Val = healthSnapshot?.spO2?.let { "${it.toInt()}%" } ?: "—"
    val sleepMinutes = healthSnapshot?.sleep?.primary?.actualMinutes ?: 0L
    val sleepVal = if (sleepMinutes > 0L) "${sleepMinutes / 60}h ${sleepMinutes % 60}m" else "—"

    val statTiles = listOf(
        Triple("Steps", stepsVal, "Today"),
        Triple("Active energy", calsVal, "Burned"),
        Triple("Distance", distVal, "Walk & run"),
        Triple("Heart rate", hrVal, "Latest"),
        Triple("Sleep", sleepVal, "Last session"),
        Triple("SpO₂", spo2Val, "Blood oxygen"),
    )

    val cols = if (isWide) 3 else 2
    val rows = statTiles.chunked(cols)
    items(rows.size, key = { "vitals-row-$it" }) { rIdx ->
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rows[rIdx].forEach { (label, value, status) ->
                OneUiStatTile(
                    caption = label,
                    value = value,
                    status = status,
                    statusColor = OneUi.colors.positive,
                    modifier = Modifier.weight(1f),
                    onClick = onRefreshHealth,
                )
            }
            repeat(cols - rows[rIdx].size) { Spacer(Modifier.weight(1f)) }
        }
    }

    // Hydration card
    item(key = "vitals-hydration") {
        OneUiSectionLabel("Hydration")
        val goal = 8
        val progress = (waterCups.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
        OneUiCardGroup(Modifier.padding(bottom = 12.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("$waterCups of $goal cups", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                        Text("${waterCups * 250} ml today", style = OneUi.type.listSecondary, color = OneUi.colors.accent)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OneUiCapsuleButton("−", enabled = waterCups > 0, onClick = onRemoveWater)
                        OneUiCapsuleButton("+ Cup", emphasized = true, onClick = onAddWater)
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = OneUi.colors.accent,
                    trackColor = OneUi.colors.surfaceContainer,
                )
            }
        }
    }

    // Optional NowBar Network Speed Meter card (preserved from upstream cleanly in One UI 9 style)
    item(key = "vitals-speed-meter") {
        OneUiSectionLabel("Now Bar network meter")
        OneUiCardGroup(Modifier.padding(bottom = 12.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Live speed indicator", style = OneUi.type.listPrimary, color = OneUi.colors.onSurface)
                        Text(
                            if (isSpeedMeterRunning) "Active in status bar / Now Bar" else "Inactive",
                            style = OneUi.type.listSecondary,
                            color = if (isSpeedMeterRunning) OneUi.colors.positive else OneUi.colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OneUiSwitch(checked = isSpeedMeterRunning, onCheckedChange = onToggleSpeedMeter)
                }
                HorizontalDivider(thickness = 0.5.dp, color = OneUi.colors.divider)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Total", style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant)
                        Text(
                            NetworkRepository.formatSpeedLine(speed.totalSpeed, speedUnit, compactSpeed),
                            style = OneUi.type.sectionHeader,
                            color = OneUi.colors.accent,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "Down: ${NetworkRepository.formatSpeedLine(speed.downloadSpeed, speedUnit, compactSpeed)}",
                            style = OneUi.type.listSecondary,
                            color = OneUi.colors.onSurface,
                        )
                        Text(
                            "Up: ${NetworkRepository.formatSpeedLine(speed.uploadSpeed, speedUnit, compactSpeed)}",
                            style = OneUi.type.listSecondary,
                            color = OneUi.colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    healthSnapshot?.batteryLevel?.takeIf { it >= 0 }?.let { bat ->
        item(key = "vitals-device-battery") {
            OneUiCardGroup(Modifier.padding(bottom = 12.dp)) {
                OneUiListRow(
                    title = "Device battery",
                    value = "$bat%${if (healthSnapshot.batteryCharging) " · Charging" else ""}",
                    leadingIcon = painterResource(R.drawable.oui_ic_category_battery_performance),
                    tintLeadingIcon = false,
                    showDivider = false,
                )
            }
        }
    }
}
