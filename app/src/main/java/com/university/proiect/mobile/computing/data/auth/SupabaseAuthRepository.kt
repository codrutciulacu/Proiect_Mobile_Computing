package com.university.proiect.mobile.computing.data.auth

import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Email + password sign-in with Supabase Auth (#78). supabase-kt saves the session on the
 * device and refreshes it, so later launches skip the sign-in screen.
 *
 * Gets [Auth] through the constructor instead of reading SupabaseProvider itself, so moving
 * to Hilt (#67) only needs `@Inject` here and a module that provides [Auth].
 */
class SupabaseAuthRepository(
    private val auth: Auth,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : AuthRepository {

    override val authState: Flow<AuthState> = auth.sessionStatus.map { it.toAuthState() }

    override suspend fun signIn(email: String, password: String) = authCall {
        auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    override suspend fun signUp(email: String, password: String) = authCall {
        auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    override suspend fun signOut() = authCall {
        try {
            auth.signOut()
        } catch (e: IOException) {
            // Offline: the server could not be told, but the phone must forget the session anyway.
            auth.clearSession()
        }
    }

    /** Runs the call off the main thread and turns any exception into an [AuthError]. */
    private suspend fun authCall(block: suspend () -> Unit): AuthResult =
        withContext(dispatcher) {
            try {
                block()
                AuthResult.Success
            } catch (e: CancellationException) {
                throw e // a cancelled coroutine must stay cancelled
            } catch (e: Exception) {
                AuthResult.Failure(e.toAuthError())
            }
        }
}

internal fun SessionStatus.toAuthState(): AuthState = when (this) {
    SessionStatus.Initializing -> AuthState.Loading
    is SessionStatus.Authenticated -> AuthState.SignedIn(session.user?.id, session.user?.email)
    // The session expired and could not be refreshed (usually no internet): stay signed in.
    is SessionStatus.RefreshFailure -> AuthState.SignedIn(userId = null, email = null)
    is SessionStatus.NotAuthenticated -> AuthState.SignedOut
}

internal fun Throwable.toAuthError(): AuthError = when (this) {
    is AuthRestException -> authErrorFor(errorCode)
    is IOException -> AuthError.NoNetwork // supabase-kt's HttpRequestException is an IOException
    else -> AuthError.Unknown(message)
}

/** Pure function, so it can be unit-tested without a server. */
internal fun authErrorFor(code: AuthErrorCode?): AuthError = when (code) {
    AuthErrorCode.InvalidCredentials -> AuthError.InvalidCredentials
    AuthErrorCode.EmailNotConfirmed -> AuthError.EmailNotConfirmed
    AuthErrorCode.UserAlreadyExists, AuthErrorCode.EmailExists -> AuthError.EmailAlreadyUsed
    AuthErrorCode.WeakPassword -> AuthError.WeakPassword
    AuthErrorCode.EmailAddressInvalid -> AuthError.InvalidEmail
    AuthErrorCode.OverEmailSendRateLimit, AuthErrorCode.OverRequestRateLimit -> AuthError.TooManyRequests
    else -> AuthError.Unknown(code?.value)
}
