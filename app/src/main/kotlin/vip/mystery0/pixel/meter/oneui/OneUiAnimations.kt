package com.kakao.taxi.oneui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val OneUiSineInOut = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)

/**
 * Authentic Samsung One UI 4-dot orbiting progress spinner (`sesl_progress_circle`).
 * Four rounded dots (One UI Blue & Mint/Teal) orbit smoothly with a gentle radial breath.
 */
@Composable
fun OneUiDotSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    spinning: Boolean = true,
    pullFraction: Float = 1f,
) {
    val infinite = rememberInfiniteTransition(label = "oneui-dots")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "oneui-dot-angle",
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, easing = OneUiSineInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "oneui-dot-breathe",
    )

    val dotColors = remember {
        listOf(
            Color(0xFF387AFF), // One UI Primary Blue
            Color(0xFF1DB9B3), // Samsung Mint-Teal
            Color(0xFF5C9DFF), // Sky Blue
            Color(0xFF04B29D), // Emerald Teal
        )
    }

    Canvas(modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxOrbit = this.size.minDimension * 0.30f
        val clampedPull = pullFraction.coerceIn(0f, 1.2f)
        val orbit = if (spinning) maxOrbit * breathe else maxOrbit * clampedPull.coerceIn(0.25f, 1.0f)
        val dotRadius = this.size.minDimension * (if (spinning) 0.135f else 0.125f * clampedPull.coerceIn(0.4f, 1f))
        val baseAngle = if (spinning) spinAngle else clampedPull * 210f

        for (i in 0 until 4) {
            val rad = (baseAngle + i * 90f) * (PI / 180.0)
            val dx = cx + (cos(rad) * orbit).toFloat()
            val dy = cy + (sin(rad) * orbit).toFloat()
            drawCircle(
                color = dotColors[i],
                radius = dotRadius,
                center = Offset(dx, dy),
            )
        }
    }
}

/**
 * Samsung One UI Pull-to-Refresh indicator replacing Material 3's default arc spinner.
 * Renders a frosted circular floating badge containing the One UI 4-dot animation.
 */
@Composable
fun OneUiPullToRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val fraction = state.distanceFraction.coerceIn(0f, 1.35f)
    if (!isRefreshing && fraction <= 0.02f) return

    val visibleAlpha = if (isRefreshing) 1f else (fraction / 0.45f).coerceIn(0f, 1f)
    val visibleScale = if (isRefreshing) 1f else (0.65f + 0.35f * fraction.coerceIn(0f, 1f))
    val offsetY = if (isRefreshing) 14.dp else (fraction * 34f - 10f).dp
    val pillFill = if (c.isDark) Color(0xEB222530) else Color(0xF5FCFCFF)

    Box(
        modifier = modifier
            .padding(top = offsetY.coerceAtLeast(4.dp))
            .graphicsLayer {
                alpha = visibleAlpha
                scaleX = visibleScale
                scaleY = visibleScale
            }
            .size(44.dp)
            .shadow(
                elevation = 6.dp,
                shape = CircleShape,
                ambientColor = OneUiGray.G100.copy(alpha = 0.08f),
                spotColor = OneUiGray.G100.copy(alpha = 0.14f),
            )
            .clip(CircleShape)
            .background(pillFill)
            .border(0.75.dp, c.glassRim, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        OneUiDotSpinner(
            size = 24.dp,
            spinning = isRefreshing,
            pullFraction = fraction,
        )
    }
}

/**
 * Shared Galaxy AI light-sweep brush (solid ink -> sky blue -> mint -> warm gold -> solid ink).
 * Driven across both the sparkle glyph AND the greeting text in lockstep so the glyph
 * illuminates with the exact same light wave and settles to the text ink color (light & dark).
 */
private fun galaxyAiSweepBrush(
    baseColor: Color,
    progress: Float,
    widthPx: Float,
): Brush = Brush.linearGradient(
    colorStops = arrayOf(
        0.0f to baseColor,
        (progress - 0.24f).coerceIn(0f, 1f) to baseColor,
        (progress - 0.06f).coerceIn(0f, 1f) to Color(0xFF60B8FF),
        (progress + 0.10f).coerceIn(0f, 1f) to Color(0xFF75DFC2),
        (progress + 0.24f).coerceIn(0f, 1f) to Color(0xFFF3DC72),
        (progress + 0.42f).coerceIn(0f, 1f) to baseColor,
        1.0f to baseColor,
    ),
    start = Offset(0f, 0f),
    end = Offset(widthPx.coerceAtLeast(180f), 0f),
)

/**
 * Animates and returns the shared Galaxy AI light-sweep progress for a Now Brief header.
 * Plays smoothly on mount / greeting change, loops softly while loading, and settles cleanly.
 */
@Composable
fun rememberNowBriefSweepProgress(
    text: String,
    isLoading: Boolean,
    replayTrigger: Int = 0,
): Float {
    val sweepProgress = remember { Animatable(-0.35f) }
    LaunchedEffect(isLoading, text, replayTrigger) {
        if (isLoading) {
            while (true) {
                sweepProgress.snapTo(-0.35f)
                sweepProgress.animateTo(
                    targetValue = 1.48f,
                    animationSpec = tween(durationMillis = 1000, easing = OneUiEasing.Default),
                )
            }
        } else {
            sweepProgress.snapTo(-0.35f)
            sweepProgress.animateTo(
                targetValue = 1.55f,
                animationSpec = tween(durationMillis = 1000, easing = OneUiEasing.Default),
            )
        }
    }
    return sweepProgress.value
}

/**
 * Samsung Now Brief twin Galaxy AI four-pointed sparkles (top-left above greeting).
 * Follows the exact same light sweep and ink color as [NowBriefSweepingGreeting] — never
 * hardcoded to a static blue color.
 */
@Composable
fun NowBriefSparkleGlyph(
    isAnimating: Boolean,
    modifier: Modifier = Modifier,
    sweepProgress: Float? = null,
    headerWidthPx: Float = 0f,
) {
    val baseColor = OneUi.colors.onSurface
    val infinite = rememberInfiniteTransition(label = "nb-sparkle")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = OneUiSineInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "nb-sparkle-pulse",
    )
    val scale = if (isAnimating) pulse else 1f
    val p = sweepProgress ?: if (isAnimating) 0.10f else 1.55f
    val isSweeping = isAnimating || p < 1.50f

    Canvas(
        modifier
            .size(width = 28.dp, height = 22.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        val effectiveWidth = if (headerWidthPx > size.width) headerWidthPx else size.width * 7.5f
        val brush = if (isSweeping) galaxyAiSweepBrush(baseColor, p, effectiveWidth) else null

        fun drawFourPointStar(cx: Float, cy: Float, r: Float, alpha: Float) {
            val inner = r * 0.28f
            val path = Path().apply {
                moveTo(cx, cy - r)
                quadraticTo(cx + inner * 0.4f, cy - inner * 0.4f, cx + r, cy)
                quadraticTo(cx + inner * 0.4f, cy + inner * 0.4f, cx, cy + r)
                quadraticTo(cx - inner * 0.4f, cy + inner * 0.4f, cx - r, cy)
                quadraticTo(cx - inner * 0.4f, cy - inner * 0.4f, cx, cy - r)
                close()
            }
            if (brush != null) {
                drawPath(path, brush = brush, alpha = alpha)
            } else {
                drawPath(path, color = baseColor.copy(alpha = alpha))
            }
        }
        // Primary Galaxy AI star + companion sparkle — both driven by the shared light wave & ink
        drawFourPointStar(size.width * 0.36f, size.height * 0.58f, size.height * 0.40f, 1.0f)
        drawFourPointStar(size.width * 0.74f, size.height * 0.28f, size.height * 0.22f, 0.88f)
    }
}

/**
 * Samsung Now Brief signature greeting with left-to-right Galaxy AI colour sweep
 * synchronized with [NowBriefSparkleGlyph].
 */
@Composable
fun NowBriefSweepingGreeting(
    text: String,
    isLoading: Boolean,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    sweepProgress: Float? = null,
    onMeasuredWidthPx: ((Float) -> Unit)? = null,
) {
    val baseColor = OneUi.colors.onSurface
    val fallbackProgress = if (sweepProgress == null) {
        rememberNowBriefSweepProgress(text = text, isLoading = isLoading)
    } else {
        sweepProgress
    }
    var measuredWidthPx by remember { mutableFloatStateOf(640f) }

    val p = sweepProgress ?: fallbackProgress
    val isSweeping = isLoading || p < 1.50f
    val style = OneUi.type.hero.copy(
        fontSize = fontSize,
        lineHeight = (fontSize.value + 5f).sp,
        fontWeight = FontWeight.Bold,
    )

    val sizeModifier = modifier.onSizeChanged { sz ->
        val w = sz.width.toFloat().coerceAtLeast(180f)
        measuredWidthPx = w
        onMeasuredWidthPx?.invoke(w)
    }

    if (isSweeping) {
        val brush = galaxyAiSweepBrush(baseColor, p, measuredWidthPx)
        Text(
            text = text,
            style = style.merge(TextStyle(brush = brush)),
            modifier = sizeModifier,
        )
    } else {
        Text(
            text = text,
            style = style,
            color = baseColor,
            modifier = sizeModifier,
        )
    }
}

/**
 * Animated 3-bar audio waveform indicator for Samsung Now Brief's "Listen" audio briefing pill.
 */
@Composable
fun NowBriefAudioWaveIcon(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "nb-audio-wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "nb-audio-phase",
    )

    Canvas(modifier.size(16.dp)) {
        val barWidth = 2.2.dp.toPx()
        val xs = listOf(size.width * 0.20f, size.width * 0.50f, size.width * 0.80f)
        val staticFracs = listOf(0.42f, 0.78f, 0.52f)
        xs.forEachIndexed { idx, x ->
            val frac = if (isPlaying) {
                0.32f + 0.58f * ((sin(phase + idx * 1.4f) + 1f) * 0.5f)
            } else {
                staticFracs[idx]
            }
            val barH = size.height * frac
            val top = (size.height - barH) / 2f
            drawLine(
                color = color,
                start = Offset(x, top),
                end = Offset(x, top + barH),
                strokeWidth = barWidth,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
    }
}

/**
 * One UI staggered entrance choreography (`08-motion.md` §6):
 * 45ms stagger per card, 260ms fade + 16dp upward glide using `OneUiEasing.Default` (zero bounce).
 */
@Composable
fun NowBriefStaggeredItem(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val alphaAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(22f) }

    LaunchedEffect(Unit) {
        delay((140L + index.coerceAtMost(8) * 45L))
        launch {
            alphaAnim.animateTo(1f, tween(durationMillis = OneUiDuration.Default, easing = LinearEasing))
        }
        launch {
            offsetYAnim.animateTo(0f, tween(durationMillis = OneUiDuration.PopupEnter, easing = OneUiEasing.Default))
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            alpha = alphaAnim.value
            translationY = offsetYAnim.value * density
        }
    ) {
        content()
    }
}
