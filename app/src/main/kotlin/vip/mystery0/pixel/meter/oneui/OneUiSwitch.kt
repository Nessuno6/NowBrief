// One UI 9 toggle switch (250ms default easing, pill track, accent ON / gray OFF).
package com.kakao.taxi.oneui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun OneUiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = OneUi.colors
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> c.surfaceContainerHigh.copy(alpha = 0.5f)
            checked -> c.accent
            else -> if (c.isDark) OneUiGray.G70 else OneUiGray.G30
        },
        animationSpec = tween(OneUiDuration.Switch, easing = OneUiEasing.Default),
        label = "switch_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = tween(OneUiDuration.Switch, easing = OneUiEasing.Default),
        label = "switch_thumb",
    )
    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .recoilClickable(RecoilKind.Button, CircleShape, enabled = enabled, role = Role.Switch) {
                onCheckedChange(!checked)
            }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (enabled) OneUiGray.G01 else OneUiGray.G01.copy(alpha = 0.7f))
        )
    }
}
