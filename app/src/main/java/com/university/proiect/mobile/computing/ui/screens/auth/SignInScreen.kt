package com.university.proiect.mobile.computing.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.university.proiect.mobile.computing.ui.theme.ProiectMobileComputingTheme

/**
 * Sign in or create an account (#78). One screen with two modes; the button at the bottom
 * switches between them. Stateless: everything comes from [state], so it can be previewed.
 */
@Composable
fun SignInScreen(
    state: AuthUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSignIn = state.mode == AuthMode.SignIn
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Spoonful",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = if (isSignIn) "Sign in to your account" else "Create a new account",
            style = MaterialTheme.typography.titleMedium
        )

        OutlinedTextField(
            value = state.email,
            onValueChange = onEmailChange,
            label = { Text("Email") },
            singleLine = true,
            enabled = !state.isLoading,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.password,
            onValueChange = onPasswordChange,
            label = { Text("Password") },
            supportingText = if (isSignIn) null else {
                { Text("At least $MIN_PASSWORD_LENGTH characters") }
            },
            singleLine = true,
            enabled = !state.isLoading,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier.fillMaxWidth()
        )

        state.errorMessage?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error)
        }
        state.infoMessage?.let {
            Text(text = it, color = MaterialTheme.colorScheme.secondary)
        }

        Button(
            onClick = onSubmit,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(if (isSignIn) "Sign in" else "Create account")
            }
        }
        TextButton(onClick = onToggleMode, enabled = !state.isLoading) {
            Text(
                if (isSignIn) "Don't have an account? Create one"
                else "Already have an account? Sign in"
            )
        }
    }
}

/** Shown while the saved session is read from the device, so the sign-in screen does not flash. */
@Composable
fun LoadingScreen(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Preview(showBackground = true)
@Composable
private fun SignInScreenPreview() {
    ProiectMobileComputingTheme {
        SignInScreen(
            state = AuthUiState(email = "ana@example.com", errorMessage = "Wrong email or password."),
            onEmailChange = {}, onPasswordChange = {}, onSubmit = {}, onToggleMode = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateAccountPreview() {
    ProiectMobileComputingTheme {
        SignInScreen(
            state = AuthUiState(mode = AuthMode.SignUp),
            onEmailChange = {}, onPasswordChange = {}, onSubmit = {}, onToggleMode = {}
        )
    }
}
