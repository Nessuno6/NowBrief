package com.kakao.taxi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kakao.taxi.R
import com.kakao.taxi.data.model.BriefCategory
import com.kakao.taxi.data.model.CustomBriefCard
import com.kakao.taxi.data.model.CustomCardSchedule
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiGray
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.OneUiSwitch
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.recoilClickable

/**
 * Exact Samsung One UI 9 "Content to include" screen matching the user's reference screenshot:
 * all 17 toggleable categories in the exact 6 groups + Custom cards manager.
 */
fun LazyListScope.contentToIncludeList(
    enabledKeys: Set<String>,
    customCards: List<CustomBriefCard>,
    onToggleCategory: (BriefCategory, Boolean) -> Unit,
    onOpenCustomCards: () -> Unit,
) {
    item(key = "cti-desc") {
        Text(
            text = "Choose which types of content to show in your Now brief. Content from categories you select will appear when relevant content is available. For categories you don't select, content won't be shown at all.",
            style = OneUi.type.body,
            color = OneUi.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
        Spacer(Modifier.height(6.dp))
    }

    // Group 0: Custom cards
    item(key = "cti-custom") {
        OneUiCardGroup(Modifier.padding(bottom = 14.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF4FD1C5), Color(0xFF6382FA), Color(0xFF8A5CFF)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.nb_cat_custom), null, tint = Color.Unspecified, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Custom cards", style = OneUi.type.listPrimary, color = OneUi.colors.onSurface)
                    if (customCards.isNotEmpty()) {
                        Text("${customCards.size} active", style = OneUi.type.listSecondary, color = OneUi.colors.accent)
                    }
                }
                OneUiTextButton("Manage", onClick = onOpenCustomCards)
            }
        }
    }

    // Group 1: Health and wellness, Digital Wellbeing, Smart home
    item(key = "cti-group-1") {
        OneUiCardGroup(Modifier.padding(bottom = 14.dp)) {
            CategoryToggleRow(BriefCategory.HEALTH_WELLNESS, R.drawable.nb_cat_health, Color(0xFF4BC844), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.DIGITAL_WELLBEING, R.drawable.nb_cat_wellbeing, Color(0xFF53C64C), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.SMART_HOME, R.drawable.nb_cat_smarthome, Color(0xFFF7BC3D), enabledKeys, onToggleCategory, showDivider = false)
        }
    }

    // Group 2: Weather, Travel, Events and tasks, Communication, Text messages, Wearable battery alerts
    item(key = "cti-group-2") {
        OneUiCardGroup(Modifier.padding(bottom = 14.dp)) {
            CategoryToggleRow(BriefCategory.WEATHER, R.drawable.nb_cat_weather, Color(0xFF3D7CFF), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.TRAVEL, R.drawable.nb_cat_travel, Color(0xFF3D7CFF), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.EVENTS_TASKS, R.drawable.nb_cat_events, Color(0xFF3D7CFF), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.ROUTINES_ALARMS, R.drawable.oui_tw_ic_audio_alarm_mtrl, Color(0xFF6B5CE7), enabledKeys, onToggleCategory, tintIcon = OneUiGray.G01)
            CategoryToggleRow(BriefCategory.COMMUNICATION, R.drawable.nb_cat_communication, Color(0xFFEE6627), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.TEXT_MESSAGES, R.drawable.nb_cat_messages, Color(0xFF3D7CFF), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.WEARABLE_BATTERY, 0, Color(0xFF3D7CFF), enabledKeys, onToggleCategory, badgeText = "Wear", showDivider = false)
        }
    }

    // Group 3: Device management
    item(key = "cti-group-3") {
        OneUiCardGroup(Modifier.padding(bottom = 14.dp)) {
            CategoryToggleRow(BriefCategory.DEVICE_MANAGEMENT, R.drawable.nb_cat_device, Color(0xFF6B7394), enabledKeys, onToggleCategory, showDivider = false)
        }
    }

    // Group 4: Traffic updates, Car information
    item(key = "cti-group-4") {
        OneUiCardGroup(Modifier.padding(bottom = 14.dp)) {
            CategoryToggleRow(BriefCategory.TRAFFIC_UPDATES, R.drawable.nb_cat_car, Color(0xFF3D7CFF), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.CAR_INFORMATION, R.drawable.nb_cat_car, Color(0xFFF7BC3D), enabledKeys, onToggleCategory, showDivider = false)
        }
    }

    // Group 5: Gallery stories
    item(key = "cti-group-5") {
        OneUiCardGroup(Modifier.padding(bottom = 14.dp)) {
            CategoryToggleRow(BriefCategory.GALLERY_STORIES, R.drawable.nb_cat_gallery, Color(0xFFEC4E79), enabledKeys, onToggleCategory, showDivider = false)
        }
    }

    // Group 6: News, Music and podcasts, YouTube, Nano Banana image creation
    item(key = "cti-group-6") {
        OneUiCardGroup(Modifier.padding(bottom = 16.dp)) {
            CategoryToggleRow(BriefCategory.NEWS, R.drawable.nb_cat_news, Color(0xFFE34039), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.MUSIC_PODCASTS, R.drawable.nb_cat_music, Color(0xFF8852F6), enabledKeys, onToggleCategory)
            CategoryToggleRow(BriefCategory.YOUTUBE, R.drawable.nb_cat_youtube, OneUiGray.G01, enabledKeys, onToggleCategory, iconSizeDp = 24)
            CategoryToggleRow(BriefCategory.NANO_BANANA, R.drawable.nb_cat_nanobanana, Color(0xFF3D7CFF), enabledKeys, onToggleCategory, showDivider = false)
        }
    }
}

@Composable
private fun CategoryToggleRow(
    category: BriefCategory,
    iconRes: Int,
    badgeColor: Color,
    enabledKeys: Set<String>,
    onToggle: (BriefCategory, Boolean) -> Unit,
    badgeText: String? = null,
    iconSizeDp: Int = 20,
    tintIcon: Color = Color.Unspecified,
    showDivider: Boolean = true,
) {
    val checked = category.key in enabledKeys
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .recoilClickable(RecoilKind.List, OneUiShapes.TileSmall) { onToggle(category, !checked) }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center,
            ) {
                if (!badgeText.isNullOrBlank()) {
                    Text(
                        text = badgeText,
                        style = OneUi.type.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
                        color = OneUiGray.G01,
                        maxLines = 1,
                    )
                } else if (iconRes != 0) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = tintIcon,
                        modifier = Modifier.size(iconSizeDp.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Text(
                text = category.label,
                style = OneUi.type.listPrimary,
                color = OneUi.colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            OneUiSwitch(checked = checked, onCheckedChange = { onToggle(category, it) })
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 68.dp, end = 18.dp),
                thickness = 0.5.dp,
                color = OneUi.colors.divider,
            )
        }
    }
}

@Composable
fun CustomCardsManagerDialog(
    cards: List<CustomBriefCard>,
    onAddCard: (title: String, leadText: String, body: String, schedule: CustomCardSchedule, actionUrl: String) -> Unit,
    onDeleteCard: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var lead by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var actionUrl by remember { mutableStateOf("") }
    var schedule by remember { mutableStateOf(CustomCardSchedule.ALWAYS) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(OneUiShapes.Panel)
                .background(OneUi.colors.surface)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Custom cards", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
            if (cards.isNotEmpty()) {
                cards.forEach { card ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(card.title, style = OneUi.type.body, color = OneUi.colors.onSurface)
                            val sub = listOfNotNull(
                                card.schedule.label,
                                if (card.actionUrl.isNotBlank()) "Direct link" else null,
                                card.body.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            Text(sub, style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant, maxLines = 1)
                        }
                        OneUiTextButton("Remove") { onDeleteCard(card.id) }
                    }
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Card title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = lead,
                onValueChange = { lead = it },
                label = { Text("Intro sentence (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Card content") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = actionUrl,
                onValueChange = { actionUrl = it },
                label = { Text("Spotify link or URL (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("When to show", style = OneUi.type.caption, color = OneUi.colors.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CustomCardSchedule.entries.forEach { opt ->
                    val selected = opt == schedule
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (selected) OneUi.colors.accent else OneUi.colors.surfaceContainer)
                            .recoilClickable(RecoilKind.Button, CircleShape) { schedule = opt }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            opt.label,
                            style = OneUi.type.caption,
                            color = if (selected) OneUiGray.G01 else OneUi.colors.onSurface,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OneUiTextButton("Close", onClick = onDismiss)
                Spacer(Modifier.width(8.dp))
                OneUiCapsuleButton("Add card", emphasized = true, enabled = title.isNotBlank()) {
                    onAddCard(title, lead, body, schedule, actionUrl)
                    title = ""
                    lead = ""
                    body = ""
                    actionUrl = ""
                    schedule = CustomCardSchedule.ALWAYS
                }
            }
        }
    }
}
