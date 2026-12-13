package com.university.proiect.mobile.computing.data.auth

import kotlinx.coroutines.flow.Flow

/** What the app needs to know about the user's session (#78). */
sealed interface AuthState {
    /** The saved session is still being read from the device. */
    data object Loading : AuthState

    /** Nobody is signed in: show the sign-in screen. */
    data object SignedOut : AuthState

    /**
     * Someone is signed in. [userId] and [email] are null when the app started offline with an
     * expired session: it is the same user as before, who keeps working while supabase-kt
     * refreshes the session once online.
     */
    data class SignedIn(val userId: String?, val email: String?) : AuthState
}

/** Why sign-in, sign-up or sign-out failed. The screen turns each one into a message. */
sealed interface AuthError {
    data object InvalidCredentials : AuthError
    data object EmailNotConfirmed : AuthError
    data object EmailAlreadyUsed : AuthError
    data object WeakPassword : AuthError
    data object InvalidEmail : AuthError
    data object TooManyRequests : AuthError
    data object NoNetwork : AuthError
    data class Unknown(val message: String?) : AuthError
}

sealed interface AuthResult {
    data object Success : AuthResult
    data class Failure(val error: AuthError) : AuthResult
}

/**
 * Sign-in, sign-up and sign-out. Screens talk to this interface, never to Supabase directly,
 * so a ViewModel can be tested with a fake implementation.
 */
interface AuthRepository {
    /** Emits a new value every time the user signs in or out. */
    val authState: Flow<AuthState>

    suspend fun signIn(email: String, password: String): AuthResult

    /**
     * Creates the account. Success means Supabase sent the confirmation email:
     * there is no session until the user clicks the link and then signs in.
     */
    suspend fun signUp(email: String, password: String): AuthResult

    /** Forgets the session on this phone. Works offline too. */
    suspend fun signOut(): AuthResult
}
