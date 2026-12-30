package com.yourcompany.musicsocial.core.domain.repository

import com.yourcompany.musicsocial.core.domain.model.DailySong
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.model.StoryViewer
import com.yourcompany.musicsocial.core.domain.result.AppResult
import kotlinx.coroutines.flow.StateFlow

/** "Song of the day": one song per person per day, seen by approved followers for 24 hours. */
interface DailySongRepository {
    /** Id of the signed-in user's current pick, shared by Home and the Player. Null when there is none. */
    val myPickId: StateFlow<String?>

    /** Current picks of the signed-in user and the people they follow, newest first. Updates [myPickId]. */
    suspend fun getFeed(): AppResult<List<DailySong>>

    /** Makes [song] the signed-in user's pick, replacing an earlier one from today. */
    suspend fun pick(song: Song): AppResult<Unit>

    suspend fun removePick(songId: String): AppResult<Unit>

    /** Tells [story]'s owner that the signed-in user watched it. Doing it again changes nothing. */
    suspend fun markSeen(story: DailySong): AppResult<Unit>

    /** Who watched the signed-in user's current story, latest first (at most 200). */
    suspend fun getMyViewers(): AppResult<List<StoryViewer>>

    /** Forgets [myPickId]. Called when the account changes. */
    fun clear()
}
