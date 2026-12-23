package com.kakao.taxi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiAiGlowCard
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiSectionLabel
import com.kakao.taxi.oneui.OneUiStatTile

fun LazyListScope.weatherTabContent(
    weather: WeatherData,
    weatherSummary: String,
    weatherAdvice: String,
    isWide: Boolean,
) {
    item(key = "weather-hero-card") {
        OneUiAiGlowCard(Modifier.padding(bottom = 12.dp)) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(weather.cityName, style = OneUi.type.sectionLabel, color = OneUi.colors.onSurfaceVariant)
                        Text("${weather.temperature.toInt()}°", style = OneUi.type.displayLight, color = OneUi.colors.onSurface)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(weather.condition, style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                        Text("Feels like ${weather.feelsLike.toInt()}°", style = OneUi.type.listSecondary, color = OneUi.colors.accent)
                    }
                }
                if (weatherSummary.isNotBlank() || weatherAdvice.isNotBlank()) {
                    HorizontalDivider(thickness = 0.5.dp, color = OneUi.colors.divider)
                    if (weatherSummary.isNotBlank()) {
                        Text(weatherSummary, style = OneUi.type.body, color = OneUi.colors.onSurface)
                    }
                    if (weatherAdvice.isNotBlank()) {
                        Text(weatherAdvice, style = OneUi.type.listSecondary, color = OneUi.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }

    item(key = "weather-metrics-label") {
        OneUiSectionLabel("Current conditions")
    }

    val tiles = listOf(
        MetricTileData("Humidity", "${weather.humidity}%", if (weather.humidity > 75) "Humid" else "Comfortable"),
        MetricTileData("Wind", "${weather.windSpeed.toInt()} km/h", if (weather.windSpeed > 25) "Breezy" else "Calm"),
        MetricTileData("Rain chance", "${weather.rainChance}%", if (weather.rainChance >= 50) "Umbrella advised" else "Low"),
        MetricTileData("UV index", "${weather.uvIndex}", uvLabel(weather.uvIndex)),
        MetricTileData("Visibility", "${"%.1f".format(weather.visibility)} km", if (weather.visibility >= 8.0) "Clear" else "Reduced"),
        MetricTileData("Air quality", if (weather.airQualityIndex > 0) "${weather.airQualityIndex}" else "—", weather.airQualityLabel.ifBlank { "European AQI" }),
    )

    val cols = if (isWide) 3 else 2
    val rows = tiles.chunked(cols)
    items(rows.size, key = { "weather-row-$it" }) { rIdx ->
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rows[rIdx].forEach { t ->
                OneUiStatTile(
                    caption = t.caption,
                    value = t.value,
                    status = t.status,
                    statusColor = OneUi.colors.accent,
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(cols - rows[rIdx].size) {
                Spacer(Modifier.weight(1f))
            }
        }
    }

    item(key = "weather-sun") {
        OneUiSectionLabel("Daylight")
        OneUiCardGroup(Modifier.padding(bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Sunrise", style = OneUi.type.sectionLabel, color = OneUi.colors.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(weather.sunrise, style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Sunset", style = OneUi.type.sectionLabel, color = OneUi.colors.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(weather.sunset, style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                }
            }
        }
    }
}

private data class MetricTileData(val caption: String, val value: String, val status: String)

private fun uvLabel(uv: Int): String = when {
    uv >= 8 -> "Very high"
    uv >= 6 -> "High"
    uv >= 3 -> "Moderate"
    else -> "Low"
}
