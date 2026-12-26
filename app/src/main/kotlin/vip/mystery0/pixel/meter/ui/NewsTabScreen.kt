package com.kakao.taxi.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kakao.taxi.R
import com.kakao.taxi.data.model.NewsArticle
import com.kakao.taxi.data.model.NewsInterestsConfig
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiChip
import com.kakao.taxi.oneui.OneUiShapes
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.recoilClickable

fun LazyListScope.newsTabContent(
    articles: List<NewsArticle>,
    interests: NewsInterestsConfig,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    onOpenInterests: () -> Unit,
    isWide: Boolean,
    onOpenArticle: (NewsArticle) -> Unit,
    onRefresh: () -> Unit,
) {
    val categories = listOf("All") + articles.map { it.category }.filter { it.isNotBlank() }.distinct()
    val effectiveCategory = if (selectedCategory in categories) selectedCategory else "All"
    val filtered = if (effectiveCategory == "All") articles else articles.filter { it.category.equals(effectiveCategory, ignoreCase = true) }

    item(key = "news-chips") {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val c = OneUi.colors
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(c.surfaceContainer)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onOpenInterests)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.oui_tw_ic_ab_edit_mtrl),
                    contentDescription = "News interests",
                    tint = c.onSurface,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (interests.totalCount > 0) "Interests (${interests.totalCount})" else "Interests",
                    style = OneUi.type.chip.copy(fontWeight = FontWeight.Medium),
                    color = c.onSurface,
                )
            }
            categories.forEach { cat ->
                OneUiChip(
                    text = cat,
                    selected = cat == effectiveCategory,
                    onClick = { onSelectCategory(cat) },
                )
            }
        }
    }

    if (filtered.isEmpty()) {
        item(key = "news-empty") {
            OneUiCardGroup(Modifier.padding(bottom = 12.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("No headlines yet", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                    Text("Pulling open RSS feeds without API keys. Tap refresh to retry.", style = OneUi.type.body, color = OneUi.colors.onSurfaceVariant)
                    OneUiCapsuleButton("Refresh", onClick = onRefresh)
                }
            }
        }
        return
    }

    if (isWide) {
        val pairs = filtered.chunked(2)
        items(pairs.size, key = { "news-pair-$it" }) { idx ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pairs[idx].forEach { article ->
                    NewsArticleCard(
                        article = article,
                        onClick = { onOpenArticle(article) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pairs[idx].size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        items(filtered.size, key = { "news-${filtered[it].title.hashCode()}-$it" }) { idx ->
            NewsArticleCard(
                article = filtered[idx],
                onClick = { onOpenArticle(filtered[idx]) },
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun NewsArticleCard(
    article: NewsArticle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val thumb = rememberRemoteBitmap(article.imageUrl)
    val hostLink = article.sourceDomain.ifBlank {
        runCatching { Uri.parse(article.url).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
    }
    OneUiCardGroup(
        modifier.recoilClickable(RecoilKind.Card, OneUiShapes.Card, enabled = article.url.isNotBlank(), onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NewsPublisherBadge(
                        source = article.source,
                        domain = article.sourceDomain,
                        faviconUrl = article.faviconUrl,
                        sizeDp = 20,
                    )
                    Text(
                        article.source,
                        style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = c.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (article.publishedAt.isNotBlank()) {
                        Text("· ${article.publishedAt}", style = OneUi.type.caption, color = c.onSurfaceTertiary, maxLines = 1)
                    }
                }
                Text(
                    article.title,
                    style = OneUi.type.listPrimary.copy(fontWeight = FontWeight.Medium),
                    color = c.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (article.description.isNotBlank()) {
                    Text(
                        article.description,
                        style = OneUi.type.listSecondary,
                        color = c.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hostLink.isNotBlank()) {
                    Text(
                        "$hostLink ↗",
                        style = OneUi.type.caption.copy(fontWeight = FontWeight.Medium),
                        color = c.accent,
                        maxLines = 1,
                    )
                }
            }
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = article.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(68.dp).clip(RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}
