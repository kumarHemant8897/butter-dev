package com.yourcompany.musicsocial.core.domain.link

import com.yourcompany.musicsocial.core.domain.model.Song
import java.net.URI

/**
 * The song's address in Apple Music, or null when it does not lead to Apple. Songs in chats, stories
 * and other people's playlists carry an address sent by another phone, so it is checked before the
 * app offers it as "Open in Apple Music".
 */
val Song.appleMusicUrl: String?
    get() = externalUrl?.takeIf { address ->
        val uri = runCatching { URI(address) }.getOrNull() ?: return@takeIf false
        uri.scheme == "https" && uri.rawUserInfo == null && uri.host?.let { it == "apple.com" || it.endsWith(".apple.com") } == true
    }
