// One UI 9 content components (references/07).
package com.kakao.taxi.oneui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Flat One UI 9 grouped card: 26dp radius, surface colour, no shadow/border. */
@Composable
fun OneUiCardGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(OneUiShapes.Card)
            .background(OneUi.colors.surface),
        content = content,
    )
}

/** One UI 9 Galaxy AI glow card: surface card with subtle AI gradient inner tint. */
@Composable
fun OneUiAiGlowCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = OneUi.colors
    val glowAlpha = if (c.isDark) 0.14f else 0.10f
    Column(
        modifier
            .fillMaxWidth()
            .clip(OneUiShapes.Card)
            .background(c.surface)
            .background(
                Brush.linearGradient(
                    listOf(
                        OneUiAiGradient.Cyan.copy(alpha = glowAlpha),
                        OneUiAiGradient.Blue.copy(alpha = glowAlpha * 0.55f),
                        OneUiAiGradient.Violet.copy(alpha = glowAlpha),
                    )
                )
            ),
        content = content,
    )
}

/** Section label between cards: 13sp medium gray, 14dp start inset. */
@Composable
fun OneUiSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = OneUi.type.sectionLabel,
        color = OneUi.colors.onSurfaceVariant,
        modifier = modifier.padding(start = 14.dp, top = 16.dp, bottom = 8.dp),
    )
}

/** Standard One UI list row with optional colored circular icon badge, accent value, and inset hairline divider. */
@Composable
fun OneUiListRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    value: String? = null,
    leadingIcon: Painter? = null,
    leadingCircleColor: Color? = null,
    tintLeadingIcon: Boolean = true,
    showDivider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = OneUi.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (summary != null || value != null) OneUiDimens.ListRowDouble else OneUiDimens.ListRowSingle)
                .then(if (onClick != null) Modifier.recoilClickable(RecoilKind.List, RectangleShape, onClick = onClick) else Modifier)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                if (leadingCircleColor != null) {
                    Box(Modifier.size(30.dp).background(leadingCircleColor, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(leadingIcon, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Icon(
                        leadingIcon,
                        null,
                        tint = if (tintLeadingIcon) c.onSurface else Color.Unspecified,
                        modifier = Modifier.size(if (tintLeadingIcon) OneUiDimens.IconSize else 28.dp),
                    )
                }
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = OneUi.type.listPrimary, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!value.isNullOrBlank()) {
                    Text(value, style = OneUi.type.listSecondary, color = c.accent, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (!summary.isNullOrBlank()) {
                    Text(summary, style = OneUi.type.listSecondary, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        if (showDivider) {
            HorizontalDivider(
                Modifier.padding(start = if (leadingIcon != null) 64.dp else 18.dp, end = 18.dp),
                thickness = 0.5.dp,
                color = c.divider,
            )
        }
    }
}

/** Tonal capsule button (44dp+ height, full radius 999dp, recoil feedback). */
@Composable
fun OneUiCapsuleButton(
    text: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = OneUi.colors
    val bg = if (emphasized) c.accent else c.surfaceContainer
    val fg = if (emphasized) OneUiGray.G01 else c.onSurface
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(bg.copy(alpha = if (enabled) 1f else 0.45f))
            .recoilClickable(RecoilKind.Button, CircleShape, enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = OneUi.type.button, color = fg.copy(alpha = if (enabled) 1f else 0.5f))
    }
}

/** Accent text button (sentence case, no all-caps). */
@Composable
fun OneUiTextButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(CircleShape)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text, style = OneUi.type.button, color = OneUi.colors.accent)
    }
}

/** Filter / category chip: selected = gray capsule, unselected = clean text. */
@Composable
fun OneUiChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = OneUi.colors
    Box(
        modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(if (selected) c.selectedCapsule else Color.Transparent)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = OneUi.type.chip, color = if (selected) c.onSurface else c.onSurfaceVariant)
    }
}

/** Dashboard stat tile: caption, big numeral, optional status word. */
@Composable
fun OneUiStatTile(
    caption: String,
    value: String,
    status: String? = null,
    statusColor: Color = OneUi.colors.accent,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val c = OneUi.colors
    Column(
        modifier
            .clip(OneUiShapes.Card)
            .background(c.surface)
            .then(if (onClick != null) Modifier.recoilClickable(RecoilKind.Card, OneUiShapes.Card, onClick = onClick) else Modifier)
            .padding(18.dp),
    ) {
        Text(caption, style = OneUi.type.sectionLabel, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Text(value, style = OneUi.type.hero, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!status.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(status, style = OneUi.type.listSecondary, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
