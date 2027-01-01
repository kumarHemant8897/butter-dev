package com.yourcompany.musicsocial.core.domain.playback

import com.yourcompany.musicsocial.core.domain.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * [PlaybackController] for builds without previews. "Playing" a song only selects it, so it can
 * still be liked, saved, shared and picked as song of the day. There is never any sound.
 */
class SelectionOnlyController : PlaybackController {
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _recentlyPlayed = MutableStateFlow<List<Song>>(emptyList())
    override val recentlyPlayed: StateFlow<List<Song>> = _recentlyPlayed.asStateFlow()

    override fun play(songs: List<Song>, startIndex: Int) {
        val song = songs.getOrNull(startIndex) ?: return
        _recentlyPlayed.update { recent -> (listOf(song) + recent.filterNot { it.id == song.id }).take(RECENT_LIMIT) }
        _state.value = PlaybackState(song = song, status = PlaybackState.Status.PAUSED)
    }

    override fun stop() {
        _state.value = PlaybackState()
    }

    override fun reset() {
        stop()
        _recentlyPlayed.value = emptyList()
    }

    override fun togglePlayPause() = Unit
    override fun pause() = Unit
    override fun next() = Unit
    override fun previous() = Unit
    override fun seekTo(positionMs: Long) = Unit
    override fun setShuffle(enabled: Boolean) = Unit
    override fun cycleRepeatMode() = Unit

    private companion object {
        const val RECENT_LIMIT = 12
    }
}
