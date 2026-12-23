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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * Samsung Now Brief twin Galaxy AI four-pointed sparkles (top-left above greeting).
 */
@Composable
fun NowBriefSparkleGlyph(
    isAnimating: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "nb-sparkle")
    val pulse by infinite.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = OneUiSineInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "nb-sparkle-pulse",
    )
    val scale = if (isAnimating) pulse else 1f

    Canvas(
        modifier
            .size(width = 28.dp, height = 22.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        fun drawFourPointStar(cx: Float, cy: Float, r: Float, color: Color) {
            val inner = r * 0.28f
            val path = Path().apply {
                moveTo(cx, cy - r)
                quadraticTo(cx + inner * 0.4f, cy - inner * 0.4f, cx + r, cy)
                quadraticTo(cx + inner * 0.4f, cy + inner * 0.4f, cx, cy + r)
                quadraticTo(cx - inner * 0.4f, cy + inner * 0.4f, cx - r, cy)
                quadraticTo(cx - inner * 0.4f, cy - inner * 0.4f, cx, cy - r)
                close()
            }
            drawPath(path, color = color)
        }
        // Primary sky-blue Galaxy AI star
        drawFourPointStar(size.width * 0.36f, size.height * 0.58f, size.height * 0.40f, Color(0xFF5DA9FF))
        // Small companion aqua sparkle top-right
        drawFourPointStar(size.width * 0.74f, size.height * 0.28f, size.height * 0.22f, Color(0xFF72D6F5))
    }
}

/**
 * Samsung Now Brief signature greeting with left-to-right Galaxy AI colour sweep
 * (solid ink -> sky blue -> mint -> pale yellow -> settles back to solid ink).
 */
@Composable
fun NowBriefSweepingGreeting(
    text: String,
    isLoading: Boolean,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val baseColor = OneUi.colors.onSurface
    val sweepProgress = remember { Animatable(0f) }

    // Play the opening sweep on mount, and loop softly while loading
    LaunchedEffect(isLoading, text) {
        if (isLoading) {
            while (true) {
                sweepProgress.snapTo(-0.35f)
                sweepProgress.animateTo(
                    targetValue = 1.45f,
                    animationSpec = tween(durationMillis = 1000, easing = OneUiEasing.Default),
                )
            }
        } else {
            sweepProgress.snapTo(-0.30f)
            sweepProgress.animateTo(
                targetValue = 1.55f,
                animationSpec = tween(durationMillis = 1000, easing = OneUiEasing.Default),
            )
        }
    }

    val p = sweepProgress.value
    val isSweeping = isLoading || p < 1.50f
    val style = OneUi.type.hero.copy(
        fontSize = fontSize,
        lineHeight = (fontSize.value + 5f).sp,
        fontWeight = FontWeight.Bold,
    )

    if (isSweeping) {
        val brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to baseColor,
                (p - 0.22f).coerceIn(0f, 1f) to baseColor,
                (p - 0.04f).coerceIn(0f, 1f) to Color(0xFF60B8FF),
                (p + 0.12f).coerceIn(0f, 1f) to Color(0xFF75DFC2),
                (p + 0.26f).coerceIn(0f, 1f) to Color(0xFFF3DC72),
                (p + 0.44f).coerceIn(0f, 1f) to baseColor,
                1.0f to baseColor,
            ),
            start = Offset(0f, 0f),
            end = Offset(780f, 0f),
        )
        Text(
            text = text,
            style = style.merge(TextStyle(brush = brush)),
            modifier = modifier,
        )
    } else {
        Text(
            text = text,
            style = style,
            color = baseColor,
            modifier = modifier,
        )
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
