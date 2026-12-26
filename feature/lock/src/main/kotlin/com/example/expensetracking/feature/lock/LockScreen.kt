package com.example.expensetracking.feature.lock

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.security.AuthResult
import com.example.expensetracking.core.security.DeviceAuthenticator

@Composable
fun LockScreen(viewModel: LockViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as? FragmentActivity
    val context = LocalContext.current
    val deviceSecure = remember { DeviceAuthenticator.isAvailable(context) }

    val authenticate: () -> Unit = {
        if (activity != null) {
            DeviceAuthenticator.authenticate(
                activity = activity,
                title = "Unlock Expense Tracker",
                subtitle = "Your financial data is protected",
            ) { result ->
                viewModel.onIntent(
                    when (result) {
                        AuthResult.Success -> LockIntent.AuthSucceeded
                        AuthResult.Cancelled -> LockIntent.AuthCancelled
                        is AuthResult.Error -> LockIntent.AuthFailed(result.message)
                    },
                )
            }
        }
    }

    // Prompt straight away so unlocking is a single touch.
    LaunchedEffect(deviceSecure) { if (deviceSecure) authenticate() }

    LockContent(
        deviceSecure = deviceSecure,
        errorMessage = state.errorMessage,
        onUnlock = authenticate,
        onOpenSecuritySettings = {
            context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        onContinue = { viewModel.onIntent(LockIntent.ContinueWithoutDeviceLock) },
    )
}

@Composable
private fun LockContent(
    deviceSecure: Boolean,
    errorMessage: String?,
    onUnlock: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onContinue: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            Text("Expense Tracker is locked", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (deviceSecure) {
                    "Use your fingerprint, face or screen lock to continue."
                } else {
                    "Your phone has no screen lock, so the app can't verify it's you. " +
                        "Set a PIN, pattern or fingerprint to protect your banking data."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (errorMessage != null) {
                Spacer(Modifier.height(12.dp))
                Text(errorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(32.dp))
            if (deviceSecure) {
                Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) { Text("Unlock") }
            } else {
                Button(onClick = onOpenSecuritySettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Set up screen lock")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                    Text("Continue for now")
                }
            }
        }
    }
}
