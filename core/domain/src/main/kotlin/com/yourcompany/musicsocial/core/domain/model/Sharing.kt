package com.yourcompany.musicsocial.core.domain.model

import java.time.Instant

/** The song someone picked for today, shown as a story. Visible to their approved followers for 24 hours. */
data class DailySong(
    val user: UserSummary,
    val song: Song,
    val pickedAt: Instant,
    /** The signed-in user has watched it. Always false for their own. */
    val isSeen: Boolean = false,
    /** How many people watched it. Only known for the signed-in user's own; 0 otherwise. */
    val viewCount: Int = 0,
)

/** Someone who watched the signed-in user's story. */
data class StoryViewer(val user: UserSummary, val viewedAt: Instant)

/** How much the signed-in user's liked and saved songs overlap with another person's. */
data class TasteMatch(
    /** 0 to 100. */
    val percent: Int,
    val sharedSongs: Int,
    val sharedArtists: List<String>,
)
