package com.university.proiect.mobile.computing.data.auth

import io.github.jan.supabase.auth.exception.AuthErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AuthErrorMappingTest {

    @Test
    fun knownSupabaseCodes_becomeTypedErrors() {
        assertEquals(AuthError.InvalidCredentials, authErrorFor(AuthErrorCode.InvalidCredentials))
        assertEquals(AuthError.EmailNotConfirmed, authErrorFor(AuthErrorCode.EmailNotConfirmed))
        assertEquals(AuthError.EmailAlreadyUsed, authErrorFor(AuthErrorCode.UserAlreadyExists))
        assertEquals(AuthError.EmailAlreadyUsed, authErrorFor(AuthErrorCode.EmailExists))
        assertEquals(AuthError.WeakPassword, authErrorFor(AuthErrorCode.WeakPassword))
        assertEquals(AuthError.InvalidEmail, authErrorFor(AuthErrorCode.EmailAddressInvalid))
        assertEquals(AuthError.TooManyRequests, authErrorFor(AuthErrorCode.OverEmailSendRateLimit))
        assertEquals(AuthError.TooManyRequests, authErrorFor(AuthErrorCode.OverRequestRateLimit))
    }

    @Test
    fun otherOrMissingCode_isUnknown() {
        assertEquals(AuthError.Unknown("signup_disabled"), authErrorFor(AuthErrorCode.SignupDisabled))
        assertEquals(AuthError.Unknown(null), authErrorFor(null))
    }

    @Test
    fun networkException_isNoNetwork() {
        assertEquals(AuthError.NoNetwork, IOException("offline").toAuthError())
    }

    @Test
    fun otherException_isUnknownWithMessage() {
        val error = IllegalStateException("boom").toAuthError()
        assertTrue(error is AuthError.Unknown)
        assertEquals("boom", (error as AuthError.Unknown).message)
    }
}
