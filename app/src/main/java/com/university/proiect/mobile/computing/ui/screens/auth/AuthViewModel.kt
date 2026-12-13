package com.university.proiect.mobile.computing.ui.screens.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.auth.AuthError
import com.university.proiect.mobile.computing.data.auth.AuthRepository
import com.university.proiect.mobile.computing.data.auth.AuthResult
import com.university.proiect.mobile.computing.data.auth.AuthState
import com.university.proiect.mobile.computing.data.auth.LocalUserData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The two modes of the sign-in screen. */
enum class AuthMode { SignIn, SignUp }

/** Everything the sign-in screen shows. */
data class AuthUiState(
    val mode: AuthMode = AuthMode.SignIn,
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    /** Shown in red: what went wrong. */
    val errorMessage: String? = null,
    /** Shown in normal colour: e.g. "check your email" after creating an account. */
    val infoMessage: String? = null,
    /** Sign out was pressed while some edits are not uploaded yet: ask before deleting them. */
    val showSignOutWarning: Boolean = false
)

/**
 * State and actions of the sign-in screen (#78). Gets the repository through the constructor;
 * with Hilt (#67) this becomes `@HiltViewModel` + `@Inject constructor` and [Factory] goes away.
 */
class AuthViewModel(
    private val authRepository: AuthRepository,
    private val localUserData: LocalUserData
) : ViewModel() {

    /**
     * Signed in or not; MainActivity picks the screen from this.
     *
     * [AuthState.Loading] is shown only until the first answer. Supabase can report "initializing"
     * again later, for example when the app comes back from the background. Passing that on would
     * swap the app for the loading screen for a moment and throw away its back stack, so the
     * last signed-in or signed-out state is kept until the next real answer.
     */
    val authState: StateFlow<AuthState> = authRepository.authState
        .scan<AuthState, AuthState>(AuthState.Loading) { previous, next ->
            if (next is AuthState.Loading && previous !is AuthState.Loading) previous else next
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AuthState.Loading)

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun onEmailChange(email: String) =
        _uiState.update { it.copy(email = email, errorMessage = null) }

    fun onPasswordChange(password: String) =
        _uiState.update { it.copy(password = password, errorMessage = null) }

    /** Switches between "Sign in" and "Create account"; keeps the email. */
    fun toggleMode() = _uiState.update {
        it.copy(
            mode = if (it.mode == AuthMode.SignIn) AuthMode.SignUp else AuthMode.SignIn,
            password = "",
            errorMessage = null,
            infoMessage = null
        )
    }

    /** The main button: signs in or creates the account, depending on the mode. */
    fun submit() {
        val state = _uiState.value
        if (state.isLoading) return
        validateCredentials(state.email, state.password, state.mode)?.let { message ->
            _uiState.update { it.copy(errorMessage = message, infoMessage = null) }
            return
        }
        _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val result = when (state.mode) {
                AuthMode.SignIn -> authRepository.signIn(state.email, state.password)
                AuthMode.SignUp -> authRepository.signUp(state.email, state.password)
            }
            _uiState.update { current ->
                when {
                    result is AuthResult.Failure -> {
                        logIfUnknown(result.error)
                        current.copy(isLoading = false, errorMessage = result.error.toMessage())
                    }
                    // Signed in: authState changes and MainActivity shows the app.
                    state.mode == AuthMode.SignIn -> AuthUiState()
                    // Account created: no session until the email is confirmed.
                    else -> current.copy(
                        mode = AuthMode.SignIn,
                        password = "",
                        isLoading = false,
                        infoMessage = CHECK_EMAIL_MESSAGE
                    )
                }
            }
        }
    }

    /** Profile menu → "Sign out". Asks first if some edits would be lost. */
    fun requestSignOut() {
        viewModelScope.launch {
            if (localUserData.hasPendingChanges()) {
                _uiState.update { it.copy(showSignOutWarning = true) }
            } else {
                signOut()
            }
        }
    }

    /** "Sign out anyway" in the warning dialog. */
    fun confirmSignOut() {
        _uiState.update { it.copy(showSignOutWarning = false) }
        viewModelScope.launch { signOut() }
    }

    fun dismissSignOutWarning() = _uiState.update { it.copy(showSignOutWarning = false) }

    /**
     * Session first, then the local data: if forgetting the session failed, the user stays
     * signed in and keeps their data. signOut() also works offline (see SupabaseAuthRepository).
     */
    private suspend fun signOut() {
        val result = authRepository.signOut()
        if (result is AuthResult.Failure) {
            logIfUnknown(result.error)
            return
        }
        localUserData.clear()
        _uiState.value = AuthUiState()
    }

    private fun logIfUnknown(error: AuthError) {
        if (error is AuthError.Unknown) {
            runCatching { Log.w(TAG, "Auth failed: ${error.message}") } // Log is missing in unit tests
        }
    }

    /** Builds the ViewModel by hand until Hilt is added (#67). */
    class Factory(
        private val authRepository: AuthRepository,
        private val localUserData: LocalUserData
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AuthViewModel(authRepository, localUserData) as T
    }

    private companion object {
        const val TAG = "AuthViewModel"
    }
}
