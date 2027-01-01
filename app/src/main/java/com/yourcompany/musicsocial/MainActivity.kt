package com.yourcompany.musicsocial

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.CompositionLocalProvider
import com.yourcompany.musicsocial.core.ui.preview.LocalPreviewsEnabled
import com.yourcompany.musicsocial.core.datastore.AppPreferencesDataSource
import com.yourcompany.musicsocial.core.datastore.ThemeMode
import com.yourcompany.musicsocial.core.designsystem.theme.ButterTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var preferences: AppPreferencesDataSource

    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(darkTheme = true)
        super.onCreate(savedInstanceState)
        // Not again after a rotation, nor when reopened from Recents: the link was handled already.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) openLink(intent)

        setContent {
            val themeMode by preferences.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.DARK)
            val darkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
            }

            // Keep system bar icon colours readable when the theme changes.
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(darkTheme)
                onDispose {}
            }

            ButterTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalPreviewsEnabled provides BuildConfig.PREVIEWS_ENABLED) {
                    ButterApp(appViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openLink(intent)
    }

    private fun openLink(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) appViewModel.onLink(intent.dataString)
    }

    private fun enableEdgeToEdge(darkTheme: Boolean) {
        val style = if (darkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
