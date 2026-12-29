package com.yourcompany.musicsocial.feature.profile.presentation.viewmodel

import com.yourcompany.musicsocial.core.domain.link.PrivacyPolicy
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.model.UserProfile
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.usecase.ValidatePasswordUseCase
import com.yourcompany.musicsocial.core.domain.usecase.Validated
import com.yourcompany.musicsocial.core.testing.MainDispatcherRule
import com.yourcompany.musicsocial.core.testing.fake.FakeAuthRepository
import com.yourcompany.musicsocial.core.testing.fake.FakeUserRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val auth = FakeAuthRepository(AuthState.SignedIn("me", "me@example.com"))
    private val viewModel = SettingsViewModel(auth, ValidatePasswordUseCase(), PrivacyPolicy("https://butter.example/privacy"))
    private val state get() = viewModel.uiState.value

    @Test
    fun `sign out calls the repository once`() {
        viewModel.onSignOut()
        viewModel.onSignOut()

        assertEquals(1, auth.signOutCount)
    }

    @Test
    fun `deleting the account asks first and runs once`() {
        viewModel.onOpenDialog(SettingsDialog.DELETE_ACCOUNT)
        assertEquals(0, auth.deleteAccountCount)

        viewModel.onDeleteAccount()
        viewModel.onDeleteAccount()

        assertEquals(1, auth.deleteAccountCount)
    }

    @Test
    fun `a failed deletion keeps the dialog open and can be retried`() {
        auth.deleteAccountResult = AppResult.Failure(AppError.Network.Unavailable)
        viewModel.onOpenDialog(SettingsDialog.DELETE_ACCOUNT)

        viewModel.onDeleteAccount()

        assertEquals(SettingsDialog.DELETE_ACCOUNT, state.dialog)
        assertFalse(state.isWorking)
        assertEquals(AppError.Network.Unavailable, state.dialogError)
        viewModel.onDeleteAccount()
        assertEquals(2, auth.deleteAccountCount)
    }

    @Test
    fun `changing the password checks the current one first`() {
        viewModel.onOpenDialog(SettingsDialog.CHANGE_PASSWORD)

        viewModel.onChangePassword("old password", "new password")

        assertEquals(listOf("me@example.com" to "old password"), auth.signInAttempts)
        assertEquals(listOf("new password"), auth.newPasswords)
        assertNull(state.dialog)
        assertTrue(state.passwordChanged)
    }

    @Test
    fun `a wrong current password changes nothing`() {
        auth.signInResult = AppResult.Failure(AppError.Auth.InvalidCredentials)
        viewModel.onOpenDialog(SettingsDialog.CHANGE_PASSWORD)

        viewModel.onChangePassword("wrong one", "new password")

        assertTrue(auth.newPasswords.isEmpty())
        assertEquals(AppError.Auth.InvalidCredentials, state.dialogError)
        assertEquals(SettingsDialog.CHANGE_PASSWORD, state.dialog)
    }

    @Test
    fun `a short new password is refused before any call`() {
        viewModel.onChangePassword("old password", "short")

        assertEquals(Validated.Rule.TOO_SHORT, state.newPasswordError)
        assertTrue(auth.signInAttempts.isEmpty())
    }

    @Test
    fun `the privacy link needs an https address`() {
        assertEquals("https://butter.example/privacy", viewModel.privacyPolicyUrl)
        assertNull(PrivacyPolicy("").url)
        assertNull(PrivacyPolicy("http://butter.example").url)
    }

    @Test
    fun `unblocking takes the person off the blocked list`() {
        val luna = UserProfile("u2", "luna", "Luna", null, null, 0, 0)
        val users = FakeUserRepository(meId = "me", initialProfiles = listOf(luna))
        users.blocked += "u2"
        val blocked = BlockedPeopleViewModel(users)
        assertEquals(listOf(luna), blocked.uiState.value.people)

        users.failWith = AppError.Network.Unavailable
        blocked.onUnblock("u2")
        assertEquals(listOf(luna), blocked.uiState.value.people)
        assertEquals(AppError.Network.Unavailable, blocked.uiState.value.actionError)

        users.failWith = null
        blocked.onUnblock("u2")
        assertTrue(blocked.uiState.value.people.isEmpty())
        assertTrue(users.blocked.isEmpty())
    }
}
