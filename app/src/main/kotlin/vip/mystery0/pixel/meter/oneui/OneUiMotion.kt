// One UI 9 motion specs for Compose [DECODED].
package com.kakao.taxi.oneui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin

object OneUiEasing {
    val Default: Easing = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)
    val Push: Easing = CubicBezierEasing(0.22f, 0.5f, 0f, 1f)
    val Decelerate2: Easing = CubicBezierEasing(0.4f, 0.6f, 0f, 1f)
    val Exit: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val Overshoot: Easing = CubicBezierEasing(0.365f, 0.483f, 0f, 1.215f)
}

object OneUiDuration {
    const val PushEnter = 450
    const val PushExitFade = 150
    const val PopEnter = 400
    const val PopExit = 400
    const val PopupEnter = 350
    const val PopupAlpha = 200
    const val PopupExit = 200
    const val Dialog = 300
    const val RecoilPress = 100
    const val RecoilRelease = 350
    const val NavIconAnim = 350
    const val Short = 150
    const val Default = 220
    const val Switch = 250
    const val GoToTop = 200
}

fun oneUiPopupEnter(origin: TransformOrigin = TransformOrigin(1f, 0f)): EnterTransition =
    scaleIn(tween(OneUiDuration.PopupEnter, easing = OneUiEasing.Default), initialScale = 0.8f, transformOrigin = origin) +
        fadeIn(tween(OneUiDuration.PopupAlpha, easing = LinearEasing))

fun oneUiPopupExit(origin: TransformOrigin = TransformOrigin(1f, 0f)): ExitTransition =
    scaleOut(tween(OneUiDuration.PopupExit, easing = OneUiEasing.Exit), targetScale = 0.8f, transformOrigin = origin) +
        fadeOut(tween(OneUiDuration.PopupExit, easing = OneUiEasing.Exit))
