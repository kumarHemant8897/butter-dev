package com.yourcompany.musicsocial.core.playback.di

import com.yourcompany.musicsocial.core.domain.playback.PlaybackController
import com.yourcompany.musicsocial.core.domain.playback.PreviewSettings
import com.yourcompany.musicsocial.core.domain.playback.SelectionOnlyController
import com.yourcompany.musicsocial.core.playback.ExoPlaybackController
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object PlaybackModule {

    /** Without previews the audio player is never created. */
    @Provides
    @Singleton
    fun providePlaybackController(settings: PreviewSettings, exo: Provider<ExoPlaybackController>): PlaybackController =
        if (settings.isEnabled) exo.get() else SelectionOnlyController()
}
