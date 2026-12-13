package com.university.proiect.mobile.computing.ui.auth

import com.university.proiect.mobile.computing.ui.screens.auth.AuthMode
import com.university.proiect.mobile.computing.ui.screens.auth.validateCredentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthMessagesTest {

    @Test
    fun validForm_hasNoMessage() {
        assertNull(validateCredentials("ana@example.com", "secret1", AuthMode.SignUp))
        assertNull(validateCredentials("  ana@example.com ", "x", AuthMode.SignIn))
    }

    @Test
    fun emptyEmail_isRejected() {
        assertEquals("Enter your email.", validateCredentials(" ", "secret1", AuthMode.SignIn))
    }

    @Test
    fun malformedEmail_isRejected() {
        val message = "This email address is not valid."
        assertEquals(message, validateCredentials("ana", "secret1", AuthMode.SignIn))
        assertEquals(message, validateCredentials("@example.com", "secret1", AuthMode.SignIn))
        assertEquals(message, validateCredentials("ana@example", "secret1", AuthMode.SignIn))
        assertEquals(message, validateCredentials("ana@example.", "secret1", AuthMode.SignIn))
        assertEquals(message, validateCredentials("a na@example.com", "secret1", AuthMode.SignIn))
    }

    @Test
    fun emptyPassword_isRejected() {
        assertEquals("Enter your password.",
            validateCredentials("ana@example.com", "", AuthMode.SignIn)
        )
    }

    @Test
    fun shortPassword_isRejectedOnlyWhenCreatingAccount() {
        assertEquals(
            "The password must have at least 6 characters.",
            validateCredentials("ana@example.com", "12345", AuthMode.SignUp)
        )
        assertNull(validateCredentials("ana@example.com", "12345", AuthMode.SignIn))
    }
}
