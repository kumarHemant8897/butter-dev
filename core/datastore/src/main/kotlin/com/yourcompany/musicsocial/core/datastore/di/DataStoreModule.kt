package com.yourcompany.musicsocial.core.datastore.di

import com.yourcompany.musicsocial.core.datastore.AppPreferencesDataSource
import com.yourcompany.musicsocial.core.domain.system.WelcomeState
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.yourcompany.musicsocial.core.common.coroutines.ApplicationScope
import com.yourcompany.musicsocial.core.common.coroutines.IoDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.plus
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DataStoreModule {

    @Provides
    fun provideWelcomeState(preferences: AppPreferencesDataSource): WelcomeState = preferences

    /** Exactly one DataStore instance per file is allowed, hence @Singleton. */
    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = scope + ioDispatcher,
        produceFile = { context.preferencesDataStoreFile("app_preferences") },
    )
}
