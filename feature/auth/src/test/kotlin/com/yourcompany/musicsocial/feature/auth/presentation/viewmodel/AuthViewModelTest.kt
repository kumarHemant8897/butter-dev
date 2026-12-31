package com.yourcompany.musicsocial.feature.auth.presentation.viewmodel

import com.yourcompany.musicsocial.core.testing.fake.FakeWelcomeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import com.yourcompany.musicsocial.core.domain.model.SignUpOutcome
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.core.domain.usecase.UsernameRule
import com.yourcompany.musicsocial.core.domain.usecase.ValidateDisplayNameUseCase
import com.yourcompany.musicsocial.core.domain.usecase.ValidateEmailUseCase
import com.yourcompany.musicsocial.core.domain.usecase.ValidatePasswordUseCase
import com.yourcompany.musicsocial.core.domain.usecase.ValidateUsernameUseCase
import com.yourcompany.musicsocial.core.domain.usecase.Validated
import com.yourcompany.musicsocial.core.testing.MainDispatcherRule
import com.yourcompany.musicsocial.core.testing.fake.FakeAuthRepository
import com.yourcompany.musicsocial.feature.auth.presentation.state.AuthMode
import com.yourcompany.musicsocial.feature.auth.presentation.state.AuthNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AuthViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val welcome = FakeWelcomeState()
    private val viewModel = AuthViewModel(
        auth,
        welcome,
        ValidateEmailUseCase(),
        ValidatePasswordUseCase(),
        ValidateUsernameUseCase(),
        ValidateDisplayNameUseCase(),
    )

    private fun fillSignIn(email: String = "hemant@example.com", password: String = "secret-pass") {
        viewModel.onEmailChange(email)
        viewModel.onPasswordChange(password)
    }

    @Test
    fun `sign-in with invalid fields shows errors and never calls the backend`() {
        viewModel.onEmailChange("not-an-email")

        viewModel.onSubmit()

        val state = viewModel.uiState.value
        assertEquals(Validated.Rule.INVALID_FORMAT, state.emailError)
        assertEquals(Validated.Rule.BLANK, state.passwordError)
        assertEquals(emptyList<Pair<String, String>>(), auth.signInAttempts)
    }

    @Test
    fun `sign-in trims the email and sends the password untouched`() {
        fillSignIn(email = "  hemant@example.com ", password = " pass word ")

        viewModel.onSubmit()

        assertEquals(listOf("hemant@example.com" to " pass word "), auth.signInAttempts)
        assertFalse(viewModel.uiState.value.isSubmitting)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `wrong credentials surface the backend error and keep the form`() {
        auth.signInResult = AppResult.Failure(AppError.Auth.InvalidCredentials)
        fillSignIn()

        viewModel.onSubmit()

        val state = viewModel.uiState.value
        assertEquals(AppError.Auth.InvalidCredentials, state.error)
        assertEquals("hemant@example.com", state.email)
        assertFalse(state.isSubmitting)
    }

    @Test
    fun `editing a field clears the previous error`() {
        auth.signInResult = AppResult.Failure(AppError.Network.Unavailable)
        fillSignIn()
        viewModel.onSubmit()

        viewModel.onPasswordChange("another")

        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `sign-up validates every field, including the username rules`() {
        viewModel.onModeChange(AuthMode.SIGN_UP)
        fillSignIn(password = "short")
        viewModel.onUsernameChange("Bad Name!")
        viewModel.onDisplayNameChange("   ")

        viewModel.onSubmit()

        val state = viewModel.uiState.value
        assertEquals(Validated.Rule.TOO_SHORT, state.passwordError)
        assertEquals(UsernameRule.INVALID_CHARACTERS, state.usernameError)
        assertEquals(Validated.Rule.BLANK, state.displayNameError)
        assertEquals(emptyList<List<String>>(), auth.signUpAttempts)
    }

    @Test
    fun `sign-up sends normalised values`() {
        viewModel.onModeChange(AuthMode.SIGN_UP)
        fillSignIn()
        viewModel.onUsernameChange("  HemantKumar ")
        viewModel.onDisplayNameChange("  Hemant   Kumar ")

        viewModel.onSubmit()
        assertEquals("not without the age check", emptyList<List<String>>(), auth.signUpAttempts)
        assertEquals(true, viewModel.uiState.value.isAdultMissing)
        viewModel.onAdultChange(true)

        viewModel.onSubmit()

        assertEquals(
            listOf(listOf("hemant@example.com", "secret-pass", "hemantkumar", "Hemant Kumar")),
            auth.signUpAttempts,
        )
    }

    @Test
    fun `when email confirmation is required the user is sent back to sign in with a notice`() {
        auth.signUpResult = AppResult.Success(SignUpOutcome.EMAIL_CONFIRMATION_REQUIRED)
        viewModel.onModeChange(AuthMode.SIGN_UP)
        fillSignIn()
        viewModel.onUsernameChange("hemantkumar")
        viewModel.onDisplayNameChange("Hemant Kumar")
        viewModel.onAdultChange(true)

        viewModel.onSubmit()

        val state = viewModel.uiState.value
        assertEquals(AuthMode.SIGN_IN, state.mode)
        assertEquals(AuthNotice.CONFIRM_EMAIL, state.notice)
        assertEquals("hemant@example.com", state.email)
        assertEquals("", state.password)
    }

    @Test
    fun `signing up asks for the welcome screen, a failed sign-up does not`() = runTest {
        fun signUp() {
            viewModel.onModeChange(AuthMode.SIGN_UP)
            fillSignIn()
            viewModel.onUsernameChange("hemantkumar")
            viewModel.onDisplayNameChange("Hemant Kumar")
            viewModel.onAdultChange(true)
            viewModel.onSubmit()
        }
        auth.signUpResult = AppResult.Failure(AppError.Network.Unavailable)
        signUp()
        assertFalse(welcome.isPending.first())

        auth.signUpResult = AppResult.Success(SignUpOutcome.SIGNED_IN)
        signUp()
        assertTrue(welcome.isPending.first())
    }

    @Test
    fun `switching mode keeps the email but drops everything else`() {
        fillSignIn()
        viewModel.onModeChange(AuthMode.SIGN_UP)

        val state = viewModel.uiState.value
        assertEquals("hemant@example.com", state.email)
        assertEquals("", state.password)
        assertEquals(AuthMode.SIGN_UP, state.mode)
    }

    @Test
    fun `forgot password emails a link and returns to sign-in without saying whether the account exists`() {
        viewModel.onModeChange(AuthMode.FORGOT_PASSWORD)
        viewModel.onEmailChange(" luna@example.com ")

        viewModel.onSubmit()

        val state = viewModel.uiState.value
        assertEquals(listOf("luna@example.com"), auth.resetEmails)
        assertEquals(AuthMode.SIGN_IN, state.mode)
        assertEquals(AuthNotice.RESET_EMAIL_SENT, state.notice)
        assertEquals("luna@example.com", state.email)
    }

    @Test
    fun `forgot password needs a valid email and shows a failure`() {
        viewModel.onModeChange(AuthMode.FORGOT_PASSWORD)
        viewModel.onEmailChange("nope")
        viewModel.onSubmit()
        assertEquals(Validated.Rule.INVALID_FORMAT, viewModel.uiState.value.emailError)
        assertEquals(emptyList<String>(), auth.resetEmails)

        auth.passwordResult = AppResult.Failure(AppError.Network.Unavailable)
        viewModel.onEmailChange("luna@example.com")
        viewModel.onSubmit()
        assertEquals(AppError.Network.Unavailable, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `a new password is checked, saved and ends recovery`() {
        auth.isRecoveringPassword.value = true
        val newPassword = NewPasswordViewModel(auth, ValidatePasswordUseCase())

        newPassword.onSubmit()
        assertEquals(Validated.Rule.BLANK, newPassword.uiState.value.passwordError)

        newPassword.onPasswordChange("a-better-secret")
        newPassword.onSubmit()
        assertEquals(listOf("a-better-secret"), auth.newPasswords)
        assertFalse(auth.isRecoveringPassword.value)
    }
}
