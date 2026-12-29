package com.yourcompany.musicsocial.core.domain.model

import java.time.Instant

/** The song someone picked for today. Visible to their approved followers for 24 hours. */
data class DailySong(val user: UserSummary, val song: Song, val pickedAt: Instant)

/** How much the signed-in user's liked and saved songs overlap with another person's. */
data class TasteMatch(
    /** 0 to 100. */
    val percent: Int,
    val sharedSongs: Int,
    val sharedArtists: List<String>,
)
