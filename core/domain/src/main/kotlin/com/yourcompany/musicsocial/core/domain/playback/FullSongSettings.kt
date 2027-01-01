package com.yourcompany.musicsocial.core.domain.playback

/**
 * Whether this build offers the full songs from Audius (FULL_SONGS_ENABLED in local.properties).
 * TESTING ONLY for now: on in dev builds, off in prod builds.
 */
class FullSongSettings(val isEnabled: Boolean)
