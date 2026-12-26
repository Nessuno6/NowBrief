package com.kakao.taxi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.kakao.taxi.R
import com.kakao.taxi.data.model.NewsInterestGroup
import com.kakao.taxi.data.model.NewsInterestTopic
import com.kakao.taxi.data.model.NewsInterestsConfig
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiGray
import com.kakao.taxi.oneui.OneUiSectionLabel
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.recoilClickable

private val QUICK_CUSTOM_SUGGESTIONS = listOf(
    "Formula 1",
    "Android",
    "Photography",
    "SpaceX",
    "Startups",
    "Cinema",
)

/**
 * Samsung One UI 9 "News interests" sub-page:
 * - Custom keyword / topic search feeds (100% keyless Google News RSS)
 * - Grouped built-in topic pills with recoil feedback and monochrome checkmarks
 * - Instant apply & refresh into Headlines and the Now Brief News card
 */
@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.newsInterestsContent(
    config: NewsInterestsConfig,
    onToggleTopic: (NewsInterestTopic) -> Unit,
    onAddCustomTopic: (String) -> Unit,
    onRemoveCustomTopic: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onApplyAndRefresh: () -> Unit,
) {
    item(key = "ni-intro") {
        Text(
            text = "Pick the topics and custom keywords you want in Headlines and your Now brief. Feeds stay keyless via open RSS.",
            style = OneUi.type.body,
            color = OneUi.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }

    // Custom keyword / topic feeds
    item(key = "ni-custom") {
        OneUiSectionLabel("Custom topics")
        CustomTopicsCard(
            customTopics = config.customTopics,
            onAddCustomTopic = onAddCustomTopic,
            onRemoveCustomTopic = onRemoveCustomTopic,
        )
    }

    // Built-in topic groups
    NewsInterestGroup.entries.forEach { group ->
        val topics = NewsInterestTopic.entries.filter { it.group == group }
        item(key = "ni-group-${group.name}") {
            OneUiSectionLabel(group.label)
            OneUiCardGroup(Modifier.padding(bottom = 4.dp)) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    topics.forEach { topic ->
                        val selected = topic.key in config.selectedTopics
                        InterestToggleChip(
                            label = topic.label,
                            selected = selected,
                            onClick = { onToggleTopic(topic) },
                        )
                    }
                }
            }
        }
    }

    // Footer actions: Apply & refresh + Reset defaults
    item(key = "ni-actions") {
        Spacer(Modifier.height(14.dp))
        OneUiCardGroup(Modifier.padding(bottom = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                OneUiTextButton(
                    text = "Reset defaults",
                    onClick = onResetDefaults,
                )
                OneUiCapsuleButton(
                    text = "Apply & refresh",
                    emphasized = true,
                    onClick = onApplyAndRefresh,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomTopicsCard(
    customTopics: List<String>,
    onAddCustomTopic: (String) -> Unit,
    onRemoveCustomTopic: (String) -> Unit,
) {
    val c = OneUi.colors
    var draft by rememberSaveable { mutableStateOf("") }

    fun submitDraft() {
        val clean = draft.trim()
        if (clean.isNotBlank()) {
            onAddCustomTopic(clean)
            draft = ""
        }
    }

    OneUiCardGroup(Modifier.padding(bottom = 4.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Follow any team, city, company, or hobby",
                style = OneUi.type.listSecondary,
                color = c.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(CircleShape)
                        .background(c.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "Add topic (e.g. Formula 1)",
                            style = OneUi.type.body,
                            color = c.onSurfaceTertiary,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 40) draft = it },
                        singleLine = true,
                        textStyle = OneUi.type.body.copy(color = c.onSurface),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitDraft() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OneUiCapsuleButton(
                    text = "Add",
                    emphasized = true,
                    enabled = draft.isNotBlank(),
                    onClick = ::submitDraft,
                )
            }

            if (customTopics.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    customTopics.forEach { topic ->
                        RemovableCustomChip(
                            label = topic,
                            onRemove = { onRemoveCustomTopic(topic) },
                        )
                    }
                }
            }

            val remainingSuggestions = QUICK_CUSTOM_SUGGESTIONS.filter { sug ->
                customTopics.none { it.equals(sug, ignoreCase = true) }
            }
            if (remainingSuggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Quick add",
                        style = OneUi.type.caption.copy(fontWeight = FontWeight.Medium),
                        color = c.onSurfaceTertiary,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        remainingSuggestions.forEach { suggestion ->
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceContainer)
                                    .recoilClickable(RecoilKind.Button, CircleShape) {
                                        onAddCustomTopic(suggestion)
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+ $suggestion",
                                    style = OneUi.type.caption.copy(fontWeight = FontWeight.Medium),
                                    color = c.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InterestToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = OneUi.colors
    val bg = if (selected) c.accent else c.surfaceContainer
    val fg = if (selected) OneUiGray.G01 else c.onSurface
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(bg)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.nb_ic_check),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = OneUi.type.chip.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = fg,
        )
    }
}

@Composable
private fun RemovableCustomChip(
    label: String,
    onRemove: () -> Unit,
) {
    val c = OneUi.colors
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(c.accent)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onRemove)
            .padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = OneUi.type.chip.copy(fontWeight = FontWeight.SemiBold),
            color = OneUiGray.G01,
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            painter = painterResource(R.drawable.nb_ic_close),
            contentDescription = "Remove $label",
            tint = OneUiGray.G01,
            modifier = Modifier.size(13.dp),
        )
    }
}
