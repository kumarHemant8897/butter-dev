package com.yourcompany.musicsocial.feature.profile.presentation.screen

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yourcompany.musicsocial.core.designsystem.component.AppTextField
import com.yourcompany.musicsocial.core.designsystem.component.ButtonSize
import com.yourcompany.musicsocial.core.designsystem.component.EmptyState
import com.yourcompany.musicsocial.core.designsystem.component.LoadingIndicator
import com.yourcompany.musicsocial.core.designsystem.component.PersonRow
import com.yourcompany.musicsocial.core.designsystem.component.SecondaryButton
import com.yourcompany.musicsocial.core.designsystem.component.SectionHeader
import com.yourcompany.musicsocial.core.designsystem.icon.AppIcons
import com.yourcompany.musicsocial.core.designsystem.theme.ButterTheme
import com.yourcompany.musicsocial.core.designsystem.theme.Spacing
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.ui.error.AppErrorView
import com.yourcompany.musicsocial.core.ui.error.toErrorCopy
import com.yourcompany.musicsocial.feature.profile.R
import com.yourcompany.musicsocial.feature.profile.presentation.viewmodel.BlockedPeopleUiState
import com.yourcompany.musicsocial.feature.profile.presentation.viewmodel.BlockedPeopleViewModel
import com.yourcompany.musicsocial.feature.profile.presentation.viewmodel.SettingsDialog
import com.yourcompany.musicsocial.feature.profile.presentation.viewmodel.SettingsUiState
import com.yourcompany.musicsocial.feature.profile.presentation.viewmodel.SettingsViewModel

@Composable
internal fun SettingsRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenBlocked: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    SettingsScreen(
        state = state,
        contentPadding = contentPadding,
        actions = SettingsActions(
            onBack = onBack,
            onEditProfile = onEditProfile,
            onOpenRequests = onOpenRequests,
            onOpenBlocked = onOpenBlocked,
            onPrivacyPolicy = viewModel.privacyPolicyUrl?.let { url -> { uriHandler.openUri(url) } },
            onSignOut = viewModel::onSignOut,
            onOpenDialog = viewModel::onOpenDialog,
            onDismissDialog = viewModel::onDismissDialog,
            onChangePassword = viewModel::onChangePassword,
            onDeleteAccount = viewModel::onDeleteAccount,
        ),
    )
}

internal data class SettingsActions(
    val onBack: () -> Unit = {},
    val onEditProfile: () -> Unit = {},
    val onOpenRequests: () -> Unit = {},
    val onOpenBlocked: () -> Unit = {},
    /** Null hides the row. */
    val onPrivacyPolicy: (() -> Unit)? = null,
    val onSignOut: () -> Unit = {},
    val onOpenDialog: (SettingsDialog) -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onChangePassword: (current: String, new: String) -> Unit = { _, _ -> },
    val onDeleteAccount: () -> Unit = {},
)

@Composable
internal fun SettingsScreen(state: SettingsUiState, contentPadding: PaddingValues, actions: SettingsActions, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "title") { TitleBar(stringResource(R.string.settings_title), actions.onBack) }

        item(key = "profile-title") { SectionHeader(stringResource(R.string.settings_section_profile)) }
        item(key = "edit") { SettingsRow(AppIcons.Edit, stringResource(R.string.profile_edit), actions.onEditProfile) }
        item(key = "password") {
            SettingsRow(
                AppIcons.Settings,
                stringResource(R.string.settings_change_password),
                onClick = { actions.onOpenDialog(SettingsDialog.CHANGE_PASSWORD) },
                note = if (state.passwordChanged) stringResource(R.string.settings_password_changed) else null,
            )
        }

        item(key = "people-title") { SectionHeader(stringResource(R.string.settings_section_people)) }
        item(key = "requests") { SettingsRow(AppIcons.Profile, stringResource(R.string.profile_requests), actions.onOpenRequests) }
        item(key = "blocked") { SettingsRow(AppIcons.Error, stringResource(R.string.settings_blocked), actions.onOpenBlocked) }

        item(key = "account-title") { SectionHeader(stringResource(R.string.settings_section_account)) }
        actions.onPrivacyPolicy?.let { open ->
            item(key = "privacy") { SettingsRow(AppIcons.ArrowUpRight, stringResource(R.string.profile_privacy_policy), open) }
        }
        item(key = "sign-out") {
            SettingsRow(AppIcons.Back, stringResource(R.string.profile_sign_out), actions.onSignOut, isBusy = state.isSigningOut)
        }
        state.signOutError?.let { error -> item(key = "sign-out-error") { ErrorLine(error) } }
        item(key = "delete") {
            SettingsRow(
                AppIcons.Error,
                stringResource(R.string.profile_delete_account),
                onClick = { actions.onOpenDialog(SettingsDialog.DELETE_ACCOUNT) },
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    when (state.dialog) {
        SettingsDialog.CHANGE_PASSWORD -> ChangePasswordDialog(state, actions.onChangePassword, actions.onDismissDialog)
        SettingsDialog.DELETE_ACCOUNT ->
            DeleteAccountDialog(actions.onDeleteAccount, actions.onDismissDialog, deleting = state.isWorking, error = state.dialogError)
        null -> Unit
    }
}

@Composable
private fun SettingsRow(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.onSurface,
    note: String? = null,
    isBusy: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !isBusy, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(start = Spacing.lg)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = ButterTheme.colors.live)
        }
        if (isBusy) LoadingIndicator()
    }
}

@Composable
private fun ChangePasswordDialog(state: SettingsUiState, onChange: (String, String) -> Unit, onDismiss: () -> Unit) {
    // remember, not rememberSaveable: passwords must not be written to the saved instance state.
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_change_password)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AppTextField(
                    value = current,
                    onValueChange = { current = it },
                    label = stringResource(R.string.settings_current_password),
                    enabled = !state.isWorking,
                    isPassword = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppTextField(
                    value = new,
                    onValueChange = { new = it },
                    label = stringResource(R.string.settings_new_password),
                    errorText = state.newPasswordError?.let { stringResource(R.string.settings_password_rule) },
                    enabled = !state.isWorking,
                    isPassword = true,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
                )
                state.dialogError?.let { error ->
                    DialogError(
                        when {
                            error == AppError.Auth.InvalidCredentials -> R.string.settings_password_wrong
                            error is AppError.Validation && error.rule == "same" -> R.string.settings_password_same
                            error is AppError.Validation && error.rule == "weak" -> R.string.settings_password_weak
                            else -> error.toErrorCopy().message
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onChange(current, new) }, enabled = !state.isWorking && current.isNotEmpty() && new.isNotEmpty()) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.isWorking) { Text(stringResource(R.string.profile_cancel)) } },
    )
}

@Composable
private fun DialogError(message: Int) {
    Text(
        stringResource(message),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = Spacing.sm),
    )
}

/** Deleting cannot be undone, so the user types a word first; a stray tap is not enough. */
@Composable
private fun DeleteAccountDialog(onDelete: () -> Unit, onDismiss: () -> Unit, deleting: Boolean, error: AppError?) {
    var typed by rememberSaveable { mutableStateOf("") }
    val word = stringResource(R.string.profile_delete_word)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_delete_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.profile_delete_message))
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text(stringResource(R.string.profile_delete_type, word)) },
                    singleLine = true,
                    enabled = !deleting,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
                )
                if (error != null) DialogError(error.toErrorCopy().message)
            }
        },
        confirmButton = {
            val enabled = !deleting && typed.trim().equals(word, ignoreCase = true)
            TextButton(onClick = onDelete, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(if (deleting) R.string.profile_delete_running else R.string.profile_delete_account))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !deleting) { Text(stringResource(R.string.profile_cancel)) } },
    )
}

// ---- Blocked people -----------------------------------------------------------------------------

@Composable
internal fun BlockedPeopleRoute(contentPadding: PaddingValues, onBack: () -> Unit, viewModel: BlockedPeopleViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BlockedPeopleScreen(state, contentPadding, onBack, viewModel::onUnblock, viewModel::load)
}

@Composable
internal fun BlockedPeopleScreen(
    state: BlockedPeopleUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onUnblock: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "title") { TitleBar(stringResource(R.string.settings_blocked), onBack) }
        state.actionError?.let { error -> item(key = "action-error") { ErrorLine(error) } }
        when {
            state.loadError != null -> item(key = "error") {
                AppErrorView(error = state.loadError, onRetry = onRetry, modifier = Modifier.fillMaxWidth().height(320.dp))
            }
            state.isLoading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            }
            state.people.isEmpty() -> item(key = "empty") {
                EmptyState(
                    icon = AppIcons.Profile,
                    title = stringResource(R.string.settings_blocked_empty_title),
                    message = stringResource(R.string.settings_blocked_empty_message),
                    modifier = Modifier.height(320.dp),
                )
            }
            else -> items(state.people, key = { it.id }) { person ->
                PersonRow(name = person.displayName, subtitle = "@${person.username}", avatarUrl = person.avatarUrl, onClick = null) {
                    SecondaryButton(
                        stringResource(R.string.profile_unblock),
                        onClick = { onUnblock(person.id) },
                        loading = person.id in state.unblocking,
                        size = ButtonSize.Compact,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0F, heightDp = 700)
@Composable
private fun SettingsScreenPreview() {
    ButterTheme { SettingsScreen(SettingsUiState(), PaddingValues(), SettingsActions(onPrivacyPolicy = {})) }
}
