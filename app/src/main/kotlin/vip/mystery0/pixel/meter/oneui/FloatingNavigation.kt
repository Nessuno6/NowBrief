// Floating bottom navigation pill + top action pill + go-to-top + adaptive tablet left drawer (references/06, 09).
package com.kakao.taxi.oneui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlin.math.PI
import kotlin.math.sin

enum class OneUiNavIconMotion {
    DirectionalNudge,
    Rotate,
    Ring,
    Pop,
    Tilt,
}

data class OneUiNavItem(
    val label: String,
    val icon: Painter,
    val selectedIcon: Painter = icon,
    val iconMotion: OneUiNavIconMotion = OneUiNavIconMotion.DirectionalNudge,
)

@Composable
fun OneUiFloatingBottomBar(
    items: List<OneUiNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    iconOnly: Boolean = false,
    itemWidth: Dp = if (iconOnly) OneUiDimens.BottomNavItemIconOnly else OneUiDimens.BottomNavItemTypical,
) {
    val c = OneUi.colors
    val pad = if (items.size >= 5) 2.dp else OneUiDimens.BottomNavPadding
    val prevIndexRef = remember { mutableIntStateOf(selectedIndex) }
    val travelDirRef = remember { mutableFloatStateOf(0f) }
    val switchTick = remember { mutableIntStateOf(0) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex != prevIndexRef.intValue) {
            travelDirRef.floatValue = if (selectedIndex > prevIndexRef.intValue) 1f else -1f
            prevIndexRef.intValue = selectedIndex
            switchTick.intValue++
        }
    }
    val resolvedItemWidth = itemWidth.coerceIn(OneUiDimens.BottomNavItemMin, OneUiDimens.BottomNavItemMax)
    val indicatorOffset by animateDpAsState(
        targetValue = resolvedItemWidth * selectedIndex,
        animationSpec = tween(durationMillis = OneUiDuration.NavIconAnim, easing = OneUiEasing.Default),
        label = "nav_pill_slide",
    )
    val pillPulse = remember { Animatable(0f) }
    LaunchedEffect(switchTick.intValue) {
        if (switchTick.intValue > 0) {
            pillPulse.snapTo(1f)
            pillPulse.animateTo(0f, tween(OneUiDuration.RecoilRelease, easing = OneUiEasing.Default))
        }
    }

    Box(
        modifier
            .widthIn(max = OneUiDimens.BottomNavMaxWidth)
            .height(OneUiDimens.BottomNavHeight)
            .oneUiGlass(hazeState, CircleShape)
            .padding(horizontal = pad),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = indicatorOffset)
                .width(resolvedItemWidth)
                .height(OneUiDimens.BottomNavHeight)
                .padding(vertical = OneUiDimens.SelectedInset)
                .graphicsLayer {
                    scaleX = 1f + 0.08f * pillPulse.value
                    scaleY = 1f - 0.06f * pillPulse.value
                }
                .background(
                    c.selectedCapsule.copy(alpha = (c.selectedCapsule.alpha * (1f + 1.3f * pillPulse.value)).coerceAtMost(0.55f)),
                    CircleShape,
                ),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, item ->
                val selected = i == selectedIndex
                val iconAnim = remember { Animatable(1f) }
                val itemDir = remember { mutableFloatStateOf(0f) }
                val contentTint by animateColorAsState(
                    targetValue = if (selected) c.accent else c.onSurface,
                    animationSpec = tween(OneUiDuration.Default, easing = OneUiEasing.Default),
                    label = "nav_tint",
                )
                LaunchedEffect(switchTick.intValue) {
                    if (selected && switchTick.intValue > 0) {
                        itemDir.floatValue = travelDirRef.floatValue
                        iconAnim.snapTo(0f)
                        val easing = if (item.iconMotion == OneUiNavIconMotion.Pop) OneUiEasing.Overshoot else OneUiEasing.Default
                        iconAnim.animateTo(1f, tween(OneUiDuration.NavIconAnim, easing = easing))
                    } else if (!selected) {
                        iconAnim.snapTo(1f)
                    }
                }
                Box(
                    Modifier
                        .width(resolvedItemWidth)
                        .height(OneUiDimens.BottomNavHeight)
                        .padding(vertical = OneUiDimens.SelectedInset)
                        .recoilClickable(RecoilKind.Button, CircleShape, role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(
                            if (selected) item.selectedIcon else item.icon,
                            contentDescription = if (iconOnly) item.label else null,
                            tint = contentTint,
                            modifier = Modifier
                                .size(OneUiDimens.IconSize)
                                .graphicsLayer {
                                    val t = iconAnim.value
                                    if (t == 1f) return@graphicsLayer
                                    when (item.iconMotion) {
                                        OneUiNavIconMotion.Rotate -> {
                                            rotationZ = -90f * (1f - t)
                                            val s = 0.85f + 0.15f * t
                                            scaleX = s; scaleY = s
                                        }
                                        OneUiNavIconMotion.Ring -> {
                                            transformOrigin = TransformOrigin(0.5f, 0.15f)
                                            rotationZ = sin(t.coerceIn(0f, 1f) * 3f * PI.toFloat()) * (1f - t.coerceIn(0f, 1f)) * -20f
                                            val s = 0.85f + 0.15f * t
                                            scaleX = s; scaleY = s
                                        }
                                        OneUiNavIconMotion.Pop -> {
                                            val s = 0.78f + 0.22f * t
                                            scaleX = s; scaleY = s
                                            translationY = -4.dp.toPx() * sin(t.coerceIn(0f, 1f) * PI.toFloat())
                                        }
                                        OneUiNavIconMotion.Tilt -> {
                                            val arch = sin(t.coerceIn(0f, 1f) * PI.toFloat())
                                            rotationZ = -20f * arch
                                            val s = 1f + 0.12f * arch
                                            scaleX = s; scaleY = s
                                        }
                                        OneUiNavIconMotion.DirectionalNudge -> {
                                            translationX = -itemDir.floatValue * 6.dp.toPx() * (1f - t)
                                            val s = 0.86f + 0.14f * t
                                            scaleX = s; scaleY = s
                                        }
                                    }
                                },
                        )
                        if (!iconOnly) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.label,
                                style = OneUi.type.navLabel.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                                color = contentTint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive One UI 9 left navigation drawer / collapsible rail for medium & expanded windows (>= 600dp).
 * Spec (references/09 §2): 264dp drawer <-> 72dp rail, page background, 48dp rows with 14dp rounded selection.
 */
@Composable
fun OneUiLeftNavigationDrawer(
    items: List<OneUiNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    menuIcon: Painter,
    settingsIcon: Painter,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val drawerWidth by animateDpAsState(
        targetValue = if (collapsed) OneUiDimens.RailWidth else OneUiDimens.DrawerWidth,
        animationSpec = tween(OneUiDuration.Default, easing = OneUiEasing.Default),
        label = "drawer_width",
    )

    Column(
        modifier = modifier
            .width(drawerWidth)
            .fillMaxHeight()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(OneUiDimens.TopPillHeight)
                .padding(horizontal = 4.dp),
            horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onToggleCollapse),
                contentAlignment = Alignment.Center,
            ) {
                Icon(menuIcon, "Toggle navigation rail", tint = c.onSurface, modifier = Modifier.size(OneUiDimens.IconSize))
            }
            if (!collapsed) {
                Box(
                    Modifier
                        .size(44.dp)
                        .recoilClickable(RecoilKind.Button, CircleShape, onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(settingsIcon, "Settings", tint = c.onSurface, modifier = Modifier.size(OneUiDimens.IconSize))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(OneUiShapes.DrawerSelection)
                    .background(if (selected) c.selectedCapsule else Color.Transparent)
                    .recoilClickable(RecoilKind.List, OneUiShapes.DrawerSelection, role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = if (collapsed) 0.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.Start,
            ) {
                Icon(
                    if (selected) item.selectedIcon else item.icon,
                    contentDescription = item.label,
                    tint = if (selected) c.accent else c.onSurface,
                    modifier = Modifier.size(OneUiDimens.IconSize),
                )
                if (!collapsed) {
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = item.label,
                        style = OneUi.type.listPrimary.copy(
                            fontSize = OneUi.type.body.fontSize,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (selected) c.accent else c.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }

        if (collapsed) {
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(44.dp)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onOpenSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(settingsIcon, "Settings", tint = c.onSurface, modifier = Modifier.size(OneUiDimens.IconSize))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

data class OneUiAction(val icon: Painter, val label: String, val onClick: () -> Unit)

@Composable
fun OneUiTopActionPill(actions: List<OneUiAction>, hazeState: HazeState, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(OneUiDimens.TopPillHeight)
            .oneUiGlass(hazeState, CircleShape)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { a ->
            Box(
                Modifier
                    .size(OneUiDimens.ActionSlot)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = a.onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(a.icon, a.label, tint = OneUi.colors.onSurface, modifier = Modifier.size(OneUiDimens.IconSize))
            }
        }
    }
}

@Composable
fun OneUiGoToTop(visible: Boolean, icon: Painter, hazeState: HazeState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    AnimatedVisibility(
        visible,
        modifier,
        enter = fadeIn(tween(OneUiDuration.GoToTop, easing = OneUiEasing.Default)) +
            scaleIn(tween(OneUiDuration.GoToTop, easing = OneUiEasing.Default), 0.8f),
        exit = fadeOut(tween(OneUiDuration.Short)) + scaleOut(tween(OneUiDuration.Short), 0.8f),
    ) {
        Box(
            Modifier
                .size(OneUiDimens.GoToTop)
                .oneUiGlass(hazeState, CircleShape)
                .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, "Scroll to top", tint = OneUi.colors.onSurface, modifier = Modifier.size(20.dp))
        }
    }
}
