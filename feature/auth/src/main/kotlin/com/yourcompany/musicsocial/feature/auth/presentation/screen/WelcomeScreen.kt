package com.yourcompany.musicsocial.feature.auth.presentation.screen

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yourcompany.musicsocial.core.ui.preview.LocalPreviewsEnabled
import com.yourcompany.musicsocial.core.designsystem.component.PrimaryButton
import com.yourcompany.musicsocial.core.designsystem.component.ScreenTitle
import com.yourcompany.musicsocial.core.designsystem.icon.AppIcons
import com.yourcompany.musicsocial.core.designsystem.theme.ButterTheme
import com.yourcompany.musicsocial.core.designsystem.theme.Spacing
import com.yourcompany.musicsocial.feature.auth.R

/** Shown once after signing up: what Butter does, and the first useful step (finding friends). */
@Composable
fun WelcomeScreen(onFindFriends: () -> Unit, onExplore: () -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        ScreenTitle(eyebrow = stringResource(R.string.welcome_eyebrow), title = stringResource(R.string.welcome_title))
        Column(Modifier.padding(horizontal = Spacing.screenHorizontal), verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
            Point(AppIcons.Headphones, R.string.welcome_listen_title, if (LocalPreviewsEnabled.current) R.string.welcome_listen else R.string.welcome_listen_no_preview)
            Point(AppIcons.Profile, R.string.welcome_follow_title, R.string.welcome_follow)
            Point(AppIcons.Message, R.string.welcome_share_title, R.string.welcome_share)
            Spacer(Modifier.height(Spacing.sm))
            Column {
                PrimaryButton(stringResource(R.string.welcome_find_friends), onClick = onFindFriends, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = onExplore, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.welcome_explore), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun Point(@DrawableRes icon: Int, @StringRes title: Int, @StringRes text: Int) {
    Row {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(Spacing.lg))
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = ButterTheme.colors.textSecondary)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0F, heightDp = 700)
@Composable
private fun WelcomeScreenPreview() {
    ButterTheme { WelcomeScreen(onFindFriends = {}, onExplore = {}) }
}
