package com.university.proiect.mobile.computing.ui.auth

import com.university.proiect.mobile.computing.data.auth.AuthError
import com.university.proiect.mobile.computing.data.auth.AuthRepository
import com.university.proiect.mobile.computing.data.auth.AuthResult
import com.university.proiect.mobile.computing.data.auth.AuthState
import com.university.proiect.mobile.computing.data.auth.LocalUserData
import com.university.proiect.mobile.computing.ui.screens.auth.AuthMode
import com.university.proiect.mobile.computing.ui.screens.auth.AuthUiState
import com.university.proiect.mobile.computing.ui.screens.auth.AuthViewModel
import com.university.proiect.mobile.computing.ui.screens.auth.CHECK_EMAIL_MESSAGE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private class FakeAuthRepository : AuthRepository {
        override val authState = MutableStateFlow<AuthState>(AuthState.SignedOut)
        var nextResult: AuthResult = AuthResult.Success
        val calls = mutableListOf<String>()

        override suspend fun signIn(email: String, password: String): AuthResult {
            calls += "signIn $email"
            return nextResult
        }

        override suspend fun signUp(email: String, password: String): AuthResult {
            calls += "signUp $email"
            return nextResult
        }

        override suspend fun signOut(): AuthResult {
            calls += "signOut"
            return nextResult
        }
    }

    private class FakeLocalUserData : LocalUserData {
        var pending = false
        var cleared = false
        override suspend fun hasPendingChanges() = pending
        override suspend fun clear() {
            cleared = true
        }
    }

    private val repository = FakeAuthRepository()
    private val localData = FakeLocalUserData()
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = AuthViewModel(repository, localData)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun fillForm(email: String = "ana@example.com", password: String = "secret1") {
        viewModel.onEmailChange(email)
        viewModel.onPasswordChange(password)
    }

    @Test
    fun invalidForm_showsMessage_andSendsNothing() {
        fillForm(email = "ana")
        viewModel.submit()

        assertEquals("This email address is not valid.", viewModel.uiState.value.errorMessage)
        assertEquals(emptyList<String>(), repository.calls)
    }

    @Test
    fun signInSuccess_clearsTheForm() {
        fillForm()
        viewModel.submit()

        assertEquals(listOf("signIn ana@example.com"), repository.calls)
        assertEquals(AuthUiState(), viewModel.uiState.value)
    }

    @Test
    fun signInFailure_showsTheErrorMessage() {
        repository.nextResult = AuthResult.Failure(AuthError.InvalidCredentials)
        fillForm()
        viewModel.submit()

        val state = viewModel.uiState.value
        assertEquals("Wrong email or password.", state.errorMessage)
        assertFalse(state.isLoading)
        assertEquals("secret1", state.password) // kept, so the user can fix a typo
    }

    @Test
    fun signUpSuccess_asksToConfirmEmail_andSwitchesToSignIn() {
        viewModel.toggleMode()
        fillForm()
        viewModel.submit()

        val state = viewModel.uiState.value
        assertEquals(listOf("signUp ana@example.com"), repository.calls)
        assertEquals(AuthMode.SignIn, state.mode)
        assertEquals("ana@example.com", state.email)
        assertEquals("", state.password)
        assertEquals(CHECK_EMAIL_MESSAGE, state.infoMessage)
    }

    @Test
    fun toggleMode_keepsEmail_andClearsPasswordAndMessages() {
        fillForm(email = "ana")
        viewModel.submit() // produces an error message
        viewModel.toggleMode()

        val state = viewModel.uiState.value
        assertEquals(AuthMode.SignUp, state.mode)
        assertEquals("ana", state.email)
        assertEquals("", state.password)
        assertNull(state.errorMessage)
    }

    @Test
    fun signOut_withoutPendingChanges_signsOutAndClearsLocalData() {
        viewModel.requestSignOut()

        assertEquals(listOf("signOut"), repository.calls)
        assertTrue(localData.cleared)
        assertFalse(viewModel.uiState.value.showSignOutWarning)
    }

    @Test
    fun signOut_withPendingChanges_asksFirst() {
        localData.pending = true
        viewModel.requestSignOut()

        assertTrue(viewModel.uiState.value.showSignOutWarning)
        assertEquals(emptyList<String>(), repository.calls)
        assertFalse(localData.cleared)

        viewModel.confirmSignOut()
        assertEquals(listOf("signOut"), repository.calls)
        assertTrue(localData.cleared)
        assertFalse(viewModel.uiState.value.showSignOutWarning)
    }

    @Test
    fun signOut_cancelled_keepsEverything() {
        localData.pending = true
        viewModel.requestSignOut()
        viewModel.dismissSignOutWarning()

        assertFalse(viewModel.uiState.value.showSignOutWarning)
        assertEquals(emptyList<String>(), repository.calls)
        assertFalse(localData.cleared)
    }

    @Test
    fun signOutFailure_keepsLocalData() {
        repository.nextResult = AuthResult.Failure(AuthError.Unknown("boom"))
        viewModel.requestSignOut()

        assertFalse(localData.cleared)
    }

    @Test
    fun authState_followsTheRepository() {
        repository.authState.value = AuthState.SignedIn("user-1", "ana@example.com")
        assertEquals(AuthState.SignedIn("user-1", "ana@example.com"), viewModel.authState.value)
    }

    @Test
    fun authState_keepsSignedIn_whileTheSessionIsCheckedAgain() {
        val signedIn = AuthState.SignedIn("user-1", "ana@example.com")
        repository.authState.value = signedIn

        // Supabase reports "initializing" again, e.g. when the app comes back from the background.
        repository.authState.value = AuthState.Loading
        assertEquals(signedIn, viewModel.authState.value)

        repository.authState.value = AuthState.SignedOut
        assertEquals(AuthState.SignedOut, viewModel.authState.value)
    }

    @Test
    fun authState_isLoading_untilTheFirstAnswer() {
        val repo = FakeAuthRepository().apply { authState.value = AuthState.Loading }
        val vm = AuthViewModel(repo, localData)
        assertEquals(AuthState.Loading, vm.authState.value)

        repo.authState.value = AuthState.SignedOut
        assertEquals(AuthState.SignedOut, vm.authState.value)
    }
}
