package com.kakao.taxi.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kakao.taxi.R
import com.kakao.taxi.data.model.MediaAccountsState
import com.kakao.taxi.data.model.YouTubeChannelRef
import com.kakao.taxi.media.MediaAccountsManager
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiGray
import com.kakao.taxi.oneui.OneUiSectionLabel
import com.kakao.taxi.oneui.OneUiTextButton
import com.kakao.taxi.oneui.RecoilKind
import com.kakao.taxi.oneui.recoilClickable

/**
 * Samsung One UI 9 "YouTube & Spotify" accounts and personalization page.
 * Supports BOTH:
 * 1. Real OAuth 2.0 PKCE sign-in (Spotify top/recent tracks + YouTube subscriptions)
 * 2. Instant zero-login personalization (favorite Spotify artists/playlists + YouTube @handles)
 */
fun LazyListScope.mediaAccountsContent(
    state: MediaAccountsState,
    appSha1: String,
    isResolvingChannel: Boolean,
    statusBanner: String?,
    onSaveSpotifyClientId: (String) -> Unit,
    onSignInSpotify: (String) -> Unit,
    onSignOutSpotify: () -> Unit,
    onAddSpotifyArtist: (String) -> Unit,
    onRemoveSpotifyArtist: (String) -> Unit,
    onAddSpotifyPlaylist: (String) -> Unit,
    onRemoveSpotifyPlaylist: (String) -> Unit,
    onSaveYouTubeClientId: (String) -> Unit,
    onSignInYouTube: (String) -> Unit,
    onSyncYouTubeSubscriptions: () -> Unit,
    onSignOutYouTube: () -> Unit,
    onAddYouTubeChannel: (String) -> Unit,
    onRemoveYouTubeChannel: (String) -> Unit,
    onApplyAndRefresh: () -> Unit,
) {
    item(key = "ma-intro") {
        Text(
            text = "Sign in with OAuth PKCE to pull your real Spotify tracks and YouTube subscriptions, or add favorite artists and @channels directly for instant personalization.",
            style = OneUi.type.body,
            color = OneUi.colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }

    if (!statusBanner.isNullOrBlank()) {
        item(key = "ma-banner") {
            OneUiCardGroup(Modifier.padding(bottom = 10.dp)) {
                Text(
                    text = statusBanner,
                    style = OneUi.type.listSecondary.copy(fontWeight = FontWeight.Medium),
                    color = OneUi.colors.accent,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                )
            }
        }
    }

    item(key = "ma-spotify") {
        OneUiSectionLabel("Spotify")
        SpotifyAccountCard(
            state = state,
            onSaveClientId = onSaveSpotifyClientId,
            onSignIn = onSignInSpotify,
            onSignOut = onSignOutSpotify,
            onAddArtist = onAddSpotifyArtist,
            onRemoveArtist = onRemoveSpotifyArtist,
            onAddPlaylist = onAddSpotifyPlaylist,
            onRemovePlaylist = onRemoveSpotifyPlaylist,
        )
    }

    item(key = "ma-youtube") {
        OneUiSectionLabel("YouTube")
        YouTubeAccountCard(
            state = state,
            appSha1 = appSha1,
            isResolvingChannel = isResolvingChannel,
            onSaveClientId = onSaveYouTubeClientId,
            onSignIn = onSignInYouTube,
            onSyncSubscriptions = onSyncYouTubeSubscriptions,
            onSignOut = onSignOutYouTube,
            onAddChannel = onAddYouTubeChannel,
            onRemoveChannel = onRemoveYouTubeChannel,
        )
    }

    item(key = "ma-apply") {
        Spacer(Modifier.height(14.dp))
        OneUiCardGroup(Modifier.padding(bottom = 18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Update brief picks now",
                    style = OneUi.type.listSecondary,
                    color = OneUi.colors.onSurfaceVariant,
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
private fun SpotifyAccountCard(
    state: MediaAccountsState,
    onSaveClientId: (String) -> Unit,
    onSignIn: (String) -> Unit,
    onSignOut: () -> Unit,
    onAddArtist: (String) -> Unit,
    onRemoveArtist: (String) -> Unit,
    onAddPlaylist: (String) -> Unit,
    onRemovePlaylist: (String) -> Unit,
) {
    val context = LocalContext.current
    val c = OneUi.colors
    val sp = state.spotify
    var clientIdDraft by rememberSaveable(sp.clientId) { mutableStateOf(sp.clientId) }
    var tasteDraft by rememberSaveable { mutableStateOf("") }
    var showSetupHelp by rememberSaveable { mutableStateOf(!sp.isSignedIn) }

    fun submitTaste() {
        val clean = tasteDraft.trim()
        if (clean.isBlank()) return
        if (clean.contains("spotify.com/", ignoreCase = true)) {
            onAddPlaylist(clean)
        } else {
            onAddArtist(clean)
        }
        tasteDraft = ""
    }

    OneUiCardGroup {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Spotify account",
                        style = OneUi.type.listPrimary.copy(fontWeight = FontWeight.SemiBold),
                        color = c.onSurface,
                    )
                    Text(
                        text = sp.statusSummary(),
                        style = OneUi.type.listSecondary,
                        color = if (sp.isSignedIn) c.accent else c.onSurfaceVariant,
                    )
                }
                if (sp.isSignedIn) {
                    OneUiTextButton("Sign out", onClick = onSignOut)
                }
            }

            if (!sp.isSignedIn) {
                CapsuleInputField(
                    value = clientIdDraft,
                    onValueChange = {
                        clientIdDraft = it
                        onSaveClientId(it)
                    },
                    placeholder = "Spotify Client ID (PKCE)",
                    onDone = { onSignIn(clientIdDraft) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OneUiCapsuleButton(
                        text = "Sign in with Spotify",
                        emphasized = true,
                        enabled = clientIdDraft.isNotBlank(),
                        onClick = { onSignIn(clientIdDraft) },
                    )
                    OneUiTextButton(
                        text = if (showSetupHelp) "Hide setup" else "Setup help",
                        onClick = { showSetupHelp = !showSetupHelp },
                    )
                }

                if (showSetupHelp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(com.kakao.taxi.oneui.OneUiShapes.TileSmall)
                            .background(c.surfaceContainer)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Create a free app at developer.spotify.com/dashboard, add the redirect URI below, and paste its Client ID (no secret needed):",
                            style = OneUi.type.caption,
                            color = c.onSurfaceVariant,
                        )
                        Text(
                            text = MediaAccountsManager.SPOTIFY_REDIRECT_URI,
                            style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = c.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallActionPill("Copy redirect URI") {
                                copyToClipboard(context, "Spotify Redirect URI", MediaAccountsManager.SPOTIFY_REDIRECT_URI)
                            }
                            SmallActionPill("Open dashboard ↗") {
                                openExternalUrl(context, "https://developer.spotify.com/dashboard")
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = c.divider)

            Text(
                text = "Favorite artists or Spotify playlist URL",
                style = OneUi.type.listSecondary.copy(fontWeight = FontWeight.Medium),
                color = c.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CapsuleInputField(
                    value = tasteDraft,
                    onValueChange = { if (it.length <= 180) tasteDraft = it },
                    placeholder = "Artist name or playlist link",
                    onDone = ::submitTaste,
                    modifier = Modifier.weight(1f),
                )
                OneUiCapsuleButton(
                    text = "Add",
                    emphasized = false,
                    enabled = tasteDraft.isNotBlank(),
                    onClick = ::submitTaste,
                )
            }

            if (sp.favoriteArtists.isNotEmpty() || sp.favoritePlaylists.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sp.favoriteArtists.forEach { artist ->
                        RemovableMediaChip(label = artist, onRemove = { onRemoveArtist(artist) })
                    }
                    sp.favoritePlaylists.forEachIndexed { idx, url ->
                        val shortLabel = "Playlist ${idx + 1}"
                        RemovableMediaChip(label = shortLabel, onRemove = { onRemovePlaylist(url) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YouTubeAccountCard(
    state: MediaAccountsState,
    appSha1: String,
    isResolvingChannel: Boolean,
    onSaveClientId: (String) -> Unit,
    onSignIn: (String) -> Unit,
    onSyncSubscriptions: () -> Unit,
    onSignOut: () -> Unit,
    onAddChannel: (String) -> Unit,
    onRemoveChannel: (String) -> Unit,
) {
    val context = LocalContext.current
    val c = OneUi.colors
    val yt = state.youtube
    var clientIdDraft by rememberSaveable(yt.clientId) { mutableStateOf(yt.clientId) }
    var channelDraft by rememberSaveable { mutableStateOf("") }
    var showSetupHelp by rememberSaveable { mutableStateOf(false) }

    fun submitChannel() {
        val clean = channelDraft.trim()
        if (clean.isNotBlank() && !isResolvingChannel) {
            onAddChannel(clean)
            channelDraft = ""
        }
    }

    OneUiCardGroup {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "YouTube account",
                        style = OneUi.type.listPrimary.copy(fontWeight = FontWeight.SemiBold),
                        color = c.onSurface,
                    )
                    Text(
                        text = yt.statusSummary(),
                        style = OneUi.type.listSecondary,
                        color = if (yt.isSignedIn || yt.channels.isNotEmpty()) c.accent else c.onSurfaceVariant,
                    )
                }
                if (yt.isSignedIn) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OneUiTextButton("Sync", onClick = onSyncSubscriptions)
                        OneUiTextButton("Sign out", onClick = onSignOut)
                    }
                }
            }

            if (!yt.isSignedIn) {
                CapsuleInputField(
                    value = clientIdDraft,
                    onValueChange = {
                        clientIdDraft = it
                        onSaveClientId(it)
                    },
                    placeholder = "Google Android OAuth Client ID",
                    onDone = { onSignIn(clientIdDraft) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OneUiCapsuleButton(
                        text = "Sign in with YouTube",
                        emphasized = true,
                        enabled = clientIdDraft.isNotBlank(),
                        onClick = { onSignIn(clientIdDraft) },
                    )
                    OneUiTextButton(
                        text = if (showSetupHelp) "Hide setup" else "Setup help",
                        onClick = { showSetupHelp = !showSetupHelp },
                    )
                }

                if (showSetupHelp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(com.kakao.taxi.oneui.OneUiShapes.TileSmall)
                            .background(c.surfaceContainer)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "In Google Cloud Console → Credentials, enable YouTube Data API v3 and create an Android OAuth Client ID with this package & SHA-1:",
                            style = OneUi.type.caption,
                            color = c.onSurfaceVariant,
                        )
                        Text(
                            text = "Package: ${context.packageName}",
                            style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = c.onSurface,
                        )
                        Text(
                            text = "SHA-1: $appSha1",
                            style = OneUi.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = c.onSurface,
                            maxLines = 2,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SmallActionPill("Copy package") {
                                copyToClipboard(context, "Package name", context.packageName)
                            }
                            SmallActionPill("Copy SHA-1") {
                                copyToClipboard(context, "App SHA-1", appSha1)
                            }
                            SmallActionPill("Google Cloud ↗") {
                                openExternalUrl(context, "https://console.cloud.google.com/apis/credentials")
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = c.divider)

            Text(
                text = "Followed channels (instant, no login required)",
                style = OneUi.type.listSecondary.copy(fontWeight = FontWeight.Medium),
                color = c.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CapsuleInputField(
                    value = channelDraft,
                    onValueChange = { if (it.length <= 120) channelDraft = it },
                    placeholder = "Add @handle (e.g. @MKBHD)",
                    onDone = ::submitChannel,
                    modifier = Modifier.weight(1f),
                )
                OneUiCapsuleButton(
                    text = if (isResolvingChannel) "Adding…" else "Follow",
                    emphasized = false,
                    enabled = channelDraft.isNotBlank() && !isResolvingChannel,
                    onClick = ::submitChannel,
                )
            }

            if (yt.channels.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    yt.channels.forEach { ch: YouTubeChannelRef ->
                        RemovableMediaChip(
                            label = ch.title,
                            onRemove = { onRemoveChannel(ch.channelId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(c.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = OneUi.type.body,
                color = c.onSurfaceTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = OneUi.type.body.copy(color = c.onSurface),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SmallActionPill(label: String, onClick: () -> Unit) {
    val c = OneUi.colors
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(c.surface)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = OneUi.type.caption.copy(fontWeight = FontWeight.Medium),
            color = c.accent,
        )
    }
}

@Composable
private fun RemovableMediaChip(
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
