package com.yourcompany.musicsocial.di

import com.yourcompany.musicsocial.core.domain.playback.FullSongSettings
import com.yourcompany.musicsocial.core.domain.playback.PreviewSettings
import com.yourcompany.musicsocial.BuildConfig
import com.yourcompany.musicsocial.core.domain.link.InviteLinks
import com.yourcompany.musicsocial.core.domain.link.PrivacyPolicy
import com.yourcompany.musicsocial.core.network.BackendConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Bindings that need values only the app module has (BuildConfig). Everything else is bound in
 * the module that owns the implementation.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    fun provideInviteLinks(): InviteLinks = InviteLinks(BuildConfig.INVITE_WEB_URL)

    @Provides
    fun providePrivacyPolicy(): PrivacyPolicy = PrivacyPolicy(BuildConfig.PRIVACY_POLICY_URL)

    @Provides
    fun providePreviewSettings(): PreviewSettings = PreviewSettings(BuildConfig.PREVIEWS_ENABLED)

    /** Full songs need the audio player, which builds without previews do not have. */
    @Provides
    fun provideFullSongSettings(): FullSongSettings = FullSongSettings(BuildConfig.FULL_SONGS_ENABLED && BuildConfig.PREVIEWS_ENABLED)

    @Provides
    @Singleton
    fun provideBackendConfig(): BackendConfig = BackendConfig(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseAnonKey = BuildConfig.SUPABASE_ANON_KEY,
        enableHttpLogging = BuildConfig.DEBUG,
    )
}
