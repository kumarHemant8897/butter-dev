package com.yourcompany.musicsocial.core.domain.playback

/**
 * Whether this build may play Apple's 30-second previews (PREVIEWS_ENABLED in local.properties).
 * When off, no audio is requested or played and songs open in Apple Music instead.
 */
class PreviewSettings(val isEnabled: Boolean)
