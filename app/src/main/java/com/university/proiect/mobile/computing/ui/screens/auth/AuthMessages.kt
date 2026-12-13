package com.university.proiect.mobile.computing.ui.screens.auth

import com.university.proiect.mobile.computing.data.auth.AuthError

/** Shortest password Supabase accepts by default. */
const val MIN_PASSWORD_LENGTH = 6

/**
 * Checks the form before anything is sent, so simple mistakes get an answer even offline.
 * Returns the message to show, or null when the form is fine.
 */
fun validateCredentials(email: String, password: String, mode: AuthMode): String? {
    val trimmed = email.trim()
    return when {
        trimmed.isEmpty() -> "Enter your email."
        !looksLikeEmail(trimmed) -> "This email address is not valid."
        password.isEmpty() -> "Enter your password."
        mode == AuthMode.SignUp && password.length < MIN_PASSWORD_LENGTH ->
            "The password must have at least $MIN_PASSWORD_LENGTH characters."
        else -> null
    }
}

/** Something@something.something, without spaces. Supabase does the real check. */
private fun looksLikeEmail(email: String): Boolean {
    val at = email.indexOf('@')
    return at > 0 &&
        email.lastIndexOf('.') > at + 1 &&
        !email.endsWith('.') &&
        email.none { it.isWhitespace() }
}

/** The message shown under the form for each error. */
fun AuthError.toMessage(): String = when (this) {
    AuthError.InvalidCredentials -> "Wrong email or password."
    AuthError.EmailNotConfirmed -> "Please confirm your email first. Check your inbox for the link."
    AuthError.EmailAlreadyUsed -> "An account with this email already exists. Try signing in."
    AuthError.WeakPassword -> "This password is too weak. Try a longer one."
    AuthError.InvalidEmail -> "This email address is not valid."
    AuthError.TooManyRequests -> "Too many attempts. Please wait a minute and try again."
    AuthError.NoNetwork -> "No internet connection. Check your connection and try again."
    is AuthError.Unknown -> "Something went wrong. Please try again."
}

const val CHECK_EMAIL_MESSAGE = "Check your email for a confirmation link, then sign in."
