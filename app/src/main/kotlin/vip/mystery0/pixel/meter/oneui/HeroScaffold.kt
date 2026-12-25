// One UI 9 Sub-page / Hero Scaffold with scroll-linked collapsing hero & floating glass pills (references/06, 09).
package com.kakao.taxi.oneui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@Composable
fun OneUiHeroScaffold(
    title: String,
    subtitle: String? = null,
    actions: List<OneUiAction>,
    upIcon: Painter,
    hazeState: HazeState = remember { HazeState() },
    listState: LazyListState = rememberLazyListState(),
    useAiGradientTitle: Boolean = false,
    transparentBackground: Boolean = false,
    compactHeader: Boolean = false,
    backAction: OneUiAction? = null,
    maxContentWidth: Dp = Dp.Unspecified,
    bottomBar: (@Composable (Modifier) -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val c = OneUi.colors
    val scope = rememberCoroutineScope()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(if (transparentBackground) Modifier else Modifier.background(c.background))
    ) {
        val compactHeight = compactHeader || maxHeight < 480.dp
        val heroHeight = if (compactHeight) OneUiDimens.ToolbarHeight + 24.dp else maxHeight * OneUiDimens.HeroFraction
        val heroPx = with(LocalDensity.current) { heroHeight.toPx() }
        val collapse by remember(compactHeight, heroPx) {
            derivedStateOf {
                if (compactHeight) 1f
                else if (listState.firstVisibleItemIndex > 0) 1f
                else (listState.firstVisibleItemScrollOffset / (heroPx - 64f).coerceAtLeast(1f)).coerceIn(0f, 1f)
            }
        }
        val showGoTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottomClear = if (bottomBar != null) OneUiDimens.BottomNavHeight + OneUiDimens.BottomNavOffset + 40.dp else 40.dp

        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .then(if (maxContentWidth != Dp.Unspecified) Modifier.widthIn(max = maxContentWidth) else Modifier)
                    .fillMaxSize()
                    .hazeSource(hazeState),
                contentPadding = PaddingValues(
                    start = OneUiDimens.PageMargin,
                    end = OneUiDimens.PageMargin,
                    bottom = navBottom + bottomClear,
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                item(key = "oneui-hero") {
                    if (compactHeight) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(
                                    top = OneUiDimens.TopPillTopOffset + OneUiDimens.TopPillHeight + 12.dp,
                                    start = 8.dp,
                                    end = 8.dp,
                                    bottom = 14.dp,
                                ),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = title,
                                style = if (useAiGradientTitle) OneUi.type.hero.copy(brush = Brush.linearGradient(OneUiAiGradient.Stops))
                                else OneUi.type.hero,
                                color = if (useAiGradientTitle) Color.Unspecified else c.onSurface,
                                maxLines = 1,
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(subtitle, style = OneUi.type.heroSubtitle, color = c.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().height(heroHeight).statusBarsPadding()) {
                            Column(
                                Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 24.dp)
                                    .graphicsLayer {
                                        val s = 1f - 0.35f * collapse
                                        scaleX = s
                                        scaleY = s
                                        alpha = (1f - collapse * 1.6f).coerceIn(0f, 1f)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = title,
                                    style = if (useAiGradientTitle) OneUi.type.hero.copy(brush = Brush.linearGradient(OneUiAiGradient.Stops))
                                    else OneUi.type.hero,
                                    color = if (useAiGradientTitle) Color.Unspecified else c.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                if (!subtitle.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(subtitle, style = OneUi.type.heroSubtitle, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
                                }
                            }
                            if (actions.isNotEmpty()) {
                                Row(
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .height(OneUiDimens.ToolbarHeight)
                                        .padding(end = 2.dp)
                                        .graphicsLayer { alpha = 1f - collapse },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    actions.forEach { a ->
                                        Box(
                                            Modifier
                                                .size(OneUiDimens.ActionSlot)
                                                .recoilClickable(RecoilKind.Button, CircleShape, onClick = a.onClick),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(a.icon, a.label, tint = c.onSurface, modifier = Modifier.size(OneUiDimens.IconSize))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                content()
            }
        }

        // Only draw the solid-surface edge veil when the scaffold owns an opaque background;
        // on full-bleed pastel atmospheres, an opaque gray top veil creates a hard seam under the status bar.
        if (!transparentBackground) {
            OneUiTopEdgeVeil(hazeState, Modifier.align(Alignment.TopCenter))
            if (bottomBar != null) OneUiBottomEdgeVeil(hazeState, Modifier.align(Alignment.BottomCenter))
        }

        if (backAction != null) {
            OneUiTopActionPill(
                actions = listOf(backAction),
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(top = OneUiDimens.TopPillTopOffset, start = OneUiDimens.TopPillEndMargin),
            )
        }

        val pillAlpha = if (compactHeight) 1f else ((collapse - 0.7f) / 0.3f).coerceIn(0f, 1f)
        if (actions.isNotEmpty() && pillAlpha > 0f) {
            OneUiTopActionPill(
                actions = actions,
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = OneUiDimens.TopPillTopOffset, end = OneUiDimens.TopPillEndMargin)
                    .graphicsLayer { alpha = pillAlpha },
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OneUiGoToTop(showGoTop, upIcon, hazeState) { scope.launch { listState.animateScrollToItem(0) } }
            Spacer(Modifier.height(8.dp))
            if (bottomBar != null) {
                bottomBar(Modifier.padding(bottom = OneUiDimens.BottomNavOffset))
            }
        }
    }
}
