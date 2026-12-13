package com.university.proiect.mobile.computing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.university.proiect.mobile.computing.data.auth.AuthState
import com.university.proiect.mobile.computing.data.remote.SupabaseProvider
import com.university.proiect.mobile.computing.ui.screens.auth.AuthViewModel
import com.university.proiect.mobile.computing.ui.screens.auth.LoadingScreen
import com.university.proiect.mobile.computing.ui.screens.auth.SignInScreen
import com.university.proiect.mobile.computing.ui.screens.SpoonfulApp
import com.university.proiect.mobile.computing.ui.theme.ProiectMobileComputingTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Created on first use, so a build without Supabase settings never touches the client.
    private val authViewModel: AuthViewModel by viewModels {
        val app = application as SpoonfulApplication
        AuthViewModel.Factory(app.authRepository, app.localUserData)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ProiectMobileComputingTheme {
                if (SupabaseProvider.isConfigured) AuthGate(authViewModel) else NotConfiguredScreen()
            }
        }
    }
}

/**
 * Picks the screen from the session (#78): a spinner while the saved session is read,
 * the sign-in screen when nobody is signed in, otherwise the app.
 */
@Composable
private fun AuthGate(viewModel: AuthViewModel) {
    val authState by viewModel.authState.collectAsState()
    when (authState) {
        AuthState.Loading -> LoadingScreen()
        AuthState.SignedOut -> {
            val uiState by viewModel.uiState.collectAsState()
            Surface(modifier = Modifier.fillMaxSize()) {
                SignInScreen(
                    state = uiState,
                    onEmailChange = viewModel::onEmailChange,
                    onPasswordChange = viewModel::onPasswordChange,
                    onSubmit = viewModel::submit,
                    onToggleMode = viewModel::toggleMode,
                    modifier = Modifier.safeDrawingPadding()
                )
            }
        }
        is AuthState.SignedIn -> {
            val uiState by viewModel.uiState.collectAsState()
            SpoonfulApp(
                accountEmail = (authState as AuthState.SignedIn).email,
                onSignOutClick = viewModel::requestSignOut
            )
            if (uiState.showSignOutWarning) {
                SignOutWarningDialog(
                    onConfirm = viewModel::confirmSignOut,
                    onDismiss = viewModel::dismissSignOutWarning
                )
            }
        }
    }
}

@Composable
private fun SignOutWarningDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign out?") },
        text = {
            Text(
                "You have changes that are not uploaded yet. If you sign out now, " +
                    "they will be deleted from this phone."
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Sign out anyway") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Only seen by developers who did not add SUPABASE_URL / SUPABASE_ANON_KEY to local.properties. */
@Composable
private fun NotConfiguredScreen() {
    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY " +
                    "to local.properties and rebuild.",
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
