package com.kakao.taxi.data.model

data class YouTubeChannelRef(
    val channelId: String,
    val title: String,
    val handle: String = "",
    val fromOAuth: Boolean = false,
)

data class SpotifyAccountState(
    val clientId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val displayName: String = "",
    val favoriteArtists: List<String> = emptyList(),
    val favoritePlaylists: List<String> = emptyList(),
) {
    val isSignedIn: Boolean get() = accessToken.isNotBlank() || refreshToken.isNotBlank()
    val isPersonalized: Boolean get() = isSignedIn || favoriteArtists.isNotEmpty() || favoritePlaylists.isNotEmpty()

    fun statusSummary(): String = when {
        isSignedIn && displayName.isNotBlank() -> "Signed in as $displayName"
        isSignedIn -> "Signed in via Spotify"
        favoriteArtists.isNotEmpty() || favoritePlaylists.isNotEmpty() -> {
            val count = favoriteArtists.size + favoritePlaylists.size
            "$count taste ${if (count == 1) "item" else "items"} saved"
        }
        else -> "Not connected"
    }
}

data class YouTubeAccountState(
    val clientId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val channelTitle: String = "",
    val channels: List<YouTubeChannelRef> = emptyList(),
) {
    val isSignedIn: Boolean get() = accessToken.isNotBlank() || refreshToken.isNotBlank()
    val isPersonalized: Boolean get() = isSignedIn || channels.isNotEmpty()

    fun statusSummary(): String = when {
        isSignedIn && channelTitle.isNotBlank() -> "Signed in as $channelTitle · ${channels.size} channels"
        isSignedIn -> "Signed in · ${channels.size} channels"
        channels.isNotEmpty() -> "${channels.size} ${if (channels.size == 1) "channel" else "channels"} followed"
        else -> "Not connected"
    }
}

data class MediaAccountsState(
    val spotify: SpotifyAccountState = SpotifyAccountState(),
    val youtube: YouTubeAccountState = YouTubeAccountState(),
) {
    fun settingsSummary(): String {
        val parts = mutableListOf<String>()
        if (spotify.isSignedIn) parts += "Spotify signed in"
        else if (spotify.isPersonalized) parts += "Spotify taste"
        if (youtube.isSignedIn) parts += "YouTube signed in"
        else if (youtube.channels.isNotEmpty()) parts += "YouTube (${youtube.channels.size} ch)"
        return if (parts.isEmpty()) "Sign in or add your favorite channels & artists" else parts.joinToString(" · ")
    }
}
