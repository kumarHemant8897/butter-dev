package com.yourcompany.musicsocial.core.domain.playback

import com.yourcompany.musicsocial.core.domain.model.Song
import kotlin.random.Random

/**
 * Order in which songs play: current position, shuffle and repeat. Pure Kotlin so the rules are
 * unit-tested without a player.
 *
 * Shuffle keeps the current song first and shuffles only the rest, so turning it on never skips
 * or restarts what the user is hearing.
 */
class PlaybackQueue(
    private val songs: List<Song>,
    startIndex: Int,
    shuffle: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.OFF,
    private val random: Random = Random.Default,
) {
    init {
        require(songs.isNotEmpty()) { "queue needs at least one song" }
        require(startIndex in songs.indices) { "startIndex $startIndex is outside 0..${songs.lastIndex}" }
    }

    /** Indices into [songs] in play order, and where we are in that order. */
    private var order: List<Int> = buildOrder(startIndex, shuffle)
    private var position: Int = order.indexOf(startIndex)

    var shuffle: Boolean = shuffle
        private set

    var repeatMode: RepeatMode = repeatMode

    val current: Song get() = songs[order[position]]

    val hasNext: Boolean get() = position < order.lastIndex || repeatMode == RepeatMode.ALL
    val hasPrevious: Boolean get() = position > 0 || repeatMode == RepeatMode.ALL

    /**
     * The song after the current one, or null when the queue is finished. Only for a "next" the
     * user asked for: previews never play on by themselves (see docs/IMPLEMENTATION_STATUS.md, v0.3.3).
     */
    fun next(): Song? {
        position = when {
            position < order.lastIndex -> position + 1
            repeatMode == RepeatMode.ALL -> 0
            else -> return null
        }
        return current
    }

    /**
     * Moves on when a song ends by itself. Only from one full song to another: Apple's previews may
     * promote a song but not play one after the other. Null (and no move) when playback should stop.
     */
    fun nextAutomatically(): Song? {
        val upcoming = when {
            position < order.lastIndex -> position + 1
            repeatMode == RepeatMode.ALL -> 0
            else -> return null
        }
        return if (current.isFullLength && songs[order[upcoming]].isFullLength) next() else null
    }

    /** The previous song; at the start of the queue it wraps only with [RepeatMode.ALL]. */
    fun previous(): Song {
        position = when {
            position > 0 -> position - 1
            repeatMode == RepeatMode.ALL -> order.lastIndex
            else -> 0
        }
        return current
    }

    fun setShuffle(enabled: Boolean) {
        if (enabled == shuffle) return
        val currentIndex = order[position]
        shuffle = enabled
        order = buildOrder(currentIndex, enabled)
        position = order.indexOf(currentIndex)
    }

    private fun buildOrder(firstIndex: Int, shuffled: Boolean): List<Int> =
        if (shuffled) {
            listOf(firstIndex) + songs.indices.filter { it != firstIndex }.shuffled(random)
        } else {
            songs.indices.toList()
        }
}
