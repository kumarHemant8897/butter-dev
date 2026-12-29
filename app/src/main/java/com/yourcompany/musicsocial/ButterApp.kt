package com.yourcompany.musicsocial

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yourcompany.musicsocial.core.designsystem.component.LoadingView
import com.yourcompany.musicsocial.core.domain.model.AuthState
import com.yourcompany.musicsocial.core.domain.link.AppLink
import com.yourcompany.musicsocial.core.domain.playback.PlaybackController
import com.yourcompany.musicsocial.core.domain.repository.AuthRepository
import com.yourcompany.musicsocial.core.domain.repository.DailySongRepository
import com.yourcompany.musicsocial.core.domain.repository.LibraryRepository
import com.yourcompany.musicsocial.core.domain.repository.UserRepository
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.domain.result.AppResult
import com.yourcompany.musicsocial.feature.auth.presentation.screen.AuthRoute
import com.yourcompany.musicsocial.feature.auth.presentation.screen.NewPasswordRoute
import com.yourcompany.musicsocial.navigation.MusicSocialAppShell
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Which top-level experience to show. Derived from [AuthState] so a token refresh never rebuilds the app. */
enum class AppGate { RESTORING_SESSION, SIGN_IN, NEW_PASSWORD, MAIN }

/** A link that could not be opened; shown as a short message. */
enum class LinkProblem { RESET_EXPIRED, PERSON_NOT_FOUND, FAILED }

@HiltViewModel
class AppViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val libraryRepository: LibraryRepository,
    private val dailySongRepository: DailySongRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    val gate: StateFlow<AppGate> = combine(authRepository.authState, authRepository.isRecoveringPassword) { state, recovering ->
            when (state) {
                AuthState.Initializing -> AppGate.RESTORING_SESSION
                // Recovering while signed out: the reset link is being checked.
                AuthState.SignedOut -> if (recovering) AppGate.RESTORING_SESSION else AppGate.SIGN_IN
                is AuthState.SignedIn -> if (recovering) AppGate.NEW_PASSWORD else AppGate.MAIN
                // No backend in this build: the main app runs on sample data instead of blocking on sign-in.
                AuthState.Unavailable -> AppGate.MAIN
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppGate.RESTORING_SESSION)

    private val _openProfile = MutableStateFlow<String?>(null)

    /** Id of the person an invite link points to. Kept until the main app is showing and opens it. */
    val openProfile: StateFlow<String?> = _openProfile.asStateFlow()

    private val _linkProblem = MutableStateFlow<LinkProblem?>(null)
    val linkProblem: StateFlow<LinkProblem?> = _linkProblem.asStateFlow()

    init {
        viewModelScope.launch {
            var lastUserId: String? = null
            // Initializing means "not known yet", never "signed out": treating it as a sign-out would
            // stop music whenever the session is reloaded.
            authRepository.authState.filter { it != AuthState.Initializing }.collect { auth ->
                val userId = (auth as? AuthState.SignedIn)?.userId
                // Music, hearts and picks belong to the account that just left this phone.
                if (lastUserId != null && userId != lastUserId) {
                    playbackController.reset()
                    libraryRepository.clearMine()
                    dailySongRepository.clear()
                    _openProfile.value = null
                }
                lastUserId = userId
            }
        }
    }

    fun onLink(address: String?) {
        when (val link = AppLink.parse(address)) {
            null -> Unit
            is AppLink.Profile -> viewModelScope.launch {
                // Profiles can only be read when signed in; an invite opened before that waits.
                authRepository.authState.first { it is AuthState.SignedIn }
                when (val result = userRepository.getProfileByUsername(link.username)) {
                    is AppResult.Success -> _openProfile.value = result.data.id
                    is AppResult.Failure ->
                        _linkProblem.value = if (result.error == AppError.NotFound) LinkProblem.PERSON_NOT_FOUND else LinkProblem.FAILED
                }
            }
            is AppLink.PasswordReset -> viewModelScope.launch {
                // A link can start the app. Restoring the old session must finish first, or it would
                // overwrite the one the link brings.
                authRepository.authState.first { it != AuthState.Initializing }
                val result = authRepository.openPasswordReset(link.code)
                if (result is AppResult.Failure) {
                    _linkProblem.value = if (result.error is AppError.Network) LinkProblem.FAILED else LinkProblem.RESET_EXPIRED
                }
            }
            AppLink.PasswordResetExpired -> _linkProblem.value = LinkProblem.RESET_EXPIRED
        }
    }

    fun onProfileOpened() {
        _openProfile.value = null
    }

    fun onLinkProblemShown() {
        _linkProblem.value = null
    }
}

@Composable
fun ButterApp(viewModel: AppViewModel = hiltViewModel()) {
    val gate by viewModel.gate.collectAsStateWithLifecycle()
    val openProfile by viewModel.openProfile.collectAsStateWithLifecycle()
    val problem by viewModel.linkProblem.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(problem) {
        val message = when (problem) {
            null -> return@LaunchedEffect
            LinkProblem.RESET_EXPIRED -> R.string.link_reset_expired
            LinkProblem.PERSON_NOT_FOUND -> R.string.link_person_not_found
            LinkProblem.FAILED -> R.string.link_failed
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        viewModel.onLinkProblemShown()
    }
    // Text outside a Scaffold (sign-in, loading) takes its colour from the nearest Surface. Without
    // this one it falls back to Material's default black, which is invisible on the dark background.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Crossfade(targetState = gate, label = "appGate") { current ->
            when (current) {
                AppGate.RESTORING_SESSION -> LoadingView()
                AppGate.SIGN_IN -> AuthRoute()
                AppGate.NEW_PASSWORD -> NewPasswordRoute()
                AppGate.MAIN -> MusicSocialAppShell(openProfileId = openProfile, onProfileOpened = viewModel::onProfileOpened)
            }
        }
    }
}
