package com.example.expensetracking.feature.settings.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.expensetracking.core.domain.repository.BackupResult
import com.example.expensetracking.core.domain.repository.BackupService
import com.example.expensetracking.core.ui.mvi.CollectEffects
import com.example.expensetracking.core.ui.mvi.MviViewModel
import com.example.expensetracking.core.ui.mvi.UiEffect
import com.example.expensetracking.core.ui.mvi.UiIntent
import com.example.expensetracking.core.ui.mvi.UiState
import com.example.expensetracking.feature.settings.BackButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class BackupUiState(val isWorking: Boolean = false) : UiState

sealed interface BackupIntent : UiIntent {
    class Export(val uri: String, val password: CharArray) : BackupIntent
    class Restore(val uri: String, val password: CharArray) : BackupIntent
    data class ExportCsv(val uri: String) : BackupIntent
}

sealed interface BackupEffect : UiEffect {
    data class Message(val text: String) : BackupEffect
}

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupService: BackupService,
) : MviViewModel<BackupUiState, BackupIntent, BackupEffect>(BackupUiState()) {

    override fun onIntent(intent: BackupIntent) {
        if (currentState.isWorking) return
        setState { copy(isWorking = true) }
        viewModelScope.launch {
            val (result, done) = when (intent) {
                is BackupIntent.Export ->
                    backupService.exportEncrypted(intent.uri, intent.password).also { intent.password.fill('\u0000') } to "Backed up"
                is BackupIntent.Restore ->
                    backupService.restoreEncrypted(intent.uri, intent.password).also { intent.password.fill('\u0000') } to "Restored"
                is BackupIntent.ExportCsv -> backupService.exportCsv(intent.uri) to "Exported"
            }
            setState { copy(isWorking = false) }
            sendEffect(
                BackupEffect.Message(
                    when (result) {
                        is BackupResult.Success -> "$done ${result.transactionCount} entries"
                        BackupResult.WrongPassword -> "Wrong password, or the file was changed"
                        BackupResult.NotABackup -> "That isn't an Expense Tracker backup file"
                        is BackupResult.Failed -> "Failed: ${result.reason}"
                    },
                ),
            )
        }
    }
}

private enum class PasswordFor { BACKUP, RESTORE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRoute(onBack: () -> Unit, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var askPasswordFor by remember { mutableStateOf<PasswordFor?>(null) }
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
    var restoreUri by remember { mutableStateOf<String?>(null) }
    var confirmCsv by remember { mutableStateOf(false) }

    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            is BackupEffect.Message -> snackbar.showSnackbar(effect.text)
        }
    }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val password = pendingPassword
        pendingPassword = null
        if (uri != null && password != null) viewModel.onIntent(BackupIntent.Export(uri.toString(), password))
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            restoreUri = uri.toString()
            askPasswordFor = PasswordFor.RESTORE
        }
    }
    val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.onIntent(BackupIntent.ExportCsv(uri.toString()))
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Backup & export") }, navigationIcon = { BackButton(onBack) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Encrypted backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Your data lives only on this phone, so keep a backup. The file is locked with a password you choose " +
                            "(AES-256 with a PBKDF2 key) — store it anywhere: Drive, email, a pen drive. " +
                            "Without the password nobody can open it, including you.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = { askPasswordFor = PasswordFor.BACKUP }, enabled = !state.isWorking) { Text("Create backup") }
                    OutlinedButton(onClick = { openBackup.launch(arrayOf("*/*")) }, enabled = !state.isWorking) {
                        Text("Restore from backup")
                    }
                    Text(
                        "Restoring merges: entries in the backup are added or updated, nothing on this phone is deleted.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export to a spreadsheet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "A CSV with the same columns as your Google Sheet (Date, Type, Amount, From, To, Category, For).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = { confirmCsv = true }, enabled = !state.isWorking) { Text("Export CSV") }
                }
            }
        }
    }

    askPasswordFor?.let { purpose ->
        PasswordDialog(
            confirm = purpose == PasswordFor.BACKUP,
            onDismiss = { askPasswordFor = null },
            onDone = { password ->
                askPasswordFor = null
                when (purpose) {
                    PasswordFor.BACKUP -> {
                        pendingPassword = password
                        createBackup.launch("expense-backup-${LocalDate.now()}.etbk")
                    }
                    PasswordFor.RESTORE -> restoreUri?.let { viewModel.onIntent(BackupIntent.Restore(it, password)) }
                }
            },
        )
    }
    if (confirmCsv) {
        AlertDialog(
            onDismissRequest = { confirmCsv = false },
            title = { Text("CSV files aren't encrypted") },
            text = { Text("Anyone who gets the file can read every amount and note. Use the encrypted backup to keep a copy safe.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCsv = false
                    createCsv.launch("expenses-${LocalDate.now()}.csv")
                }) { Text("Export anyway") }
            },
            dismissButton = { TextButton(onClick = { confirmCsv = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PasswordDialog(confirm: Boolean, onDismiss: () -> Unit, onDone: (CharArray) -> Unit) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val valid = password.length >= MIN_LENGTH && (!confirm || password == repeat)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (confirm) "Choose a backup password" else "Backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    supportingText = if (confirm) {
                        { Text("At least $MIN_LENGTH characters. It can't be recovered if forgotten.") }
                    } else {
                        null
                    },
                )
                if (confirm) {
                    OutlinedTextField(
                        value = repeat,
                        onValueChange = { repeat = it },
                        label = { Text("Repeat password") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        isError = repeat.isNotEmpty() && repeat != password,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(password.toCharArray()) }, enabled = valid) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val MIN_LENGTH = 8
