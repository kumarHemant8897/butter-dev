package com.yourcompany.musicsocial.core.domain.link

import com.yourcompany.musicsocial.core.domain.model.Song
import java.net.URI

/** The song's page on Audius, or null when its address does not lead there. */
val Song.audiusUrl: String?
    get() = externalUrl?.takeIf { address ->
        val uri = runCatching { URI(address) }.getOrNull() ?: return@takeIf false
        uri.scheme == "https" && uri.rawUserInfo == null && uri.host == "audius.co"
    }

/** The licence Audius songs are streamed under. It asks for a notice next to the song. */
const val AUDIUS_LICENSE_URL = "https://audius.org/open-music-license.pdf"
