package com.example.expensetracking.feature.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.model.AutoLockTimeout
import com.example.expensetracking.core.security.AuthResult
import com.example.expensetracking.core.security.DeviceAuthenticator
import com.example.expensetracking.core.ui.component.SectionHeader
import com.example.expensetracking.core.ui.mvi.CollectEffects

@Composable
fun SettingsRoute(
    onManageAccounts: () -> Unit,
    onManageCategories: () -> Unit,
    onManageBudgets: () -> Unit,
    onRecurring: () -> Unit,
    onBackup: () -> Unit,
    onLockNow: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as? FragmentActivity
    val context = LocalContext.current

    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            SettingsEffect.RequestAuthToDisableLock -> {
                if (activity == null || !DeviceAuthenticator.isAvailable(context)) {
                    viewModel.onIntent(SettingsIntent.DisableAppLockConfirmed)
                } else {
                    DeviceAuthenticator.authenticate(activity, title = "Confirm it's you", subtitle = "Turn off app lock") {
                        if (it == AuthResult.Success) viewModel.onIntent(SettingsIntent.DisableAppLockConfirmed)
                    }
                }
            }
        }
    }

    val automation = rememberAutomationPermissions(viewModel::onIntent)
    SettingsScreen(
        state = state,
        onIntent = viewModel::onIntent,
        onManageAccounts = onManageAccounts,
        onManageCategories = onManageCategories,
        onLockNow = onLockNow,
        automation = automation,
        extraData = {
            NavigationItem("Budgets", "Monthly limits with alerts at 80% and 100%", onManageBudgets)
            NavigationItem("Recurring payments", "Rent, EMIs, OTT, SIPs — found automatically", onRecurring)
            NavigationItem("Backup & export", "Encrypted backup, restore, CSV for Sheets", onBackup)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
    onManageAccounts: () -> Unit,
    onManageCategories: () -> Unit,
    onLockNow: () -> Unit,
    automation: AutomationPermissions,
    extraData: @Composable () -> Unit = {},
) {
    val prefs = state.preferences
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader("Your data")
            NavigationItem("Accounts", "Banks, cards and cash you pay from", onManageAccounts)
            NavigationItem("Categories", "What you spend on — food, rent, OTT…", onManageCategories)
            extraData()

            AutomationSection(prefs, automation, onIntent, canPinWidget = state.canPinWidget)

            SectionHeader("Security")
            ListItem(
                headlineContent = { Text("App lock") },
                supportingContent = { Text("Fingerprint, face or screen lock to open the app") },
                trailingContent = {
                    Switch(
                        checked = prefs.appLockEnabled,
                        onCheckedChange = { onIntent(SettingsIntent.AppLockToggled(it)) },
                    )
                },
                modifier = Modifier.clickable { onIntent(SettingsIntent.AppLockToggled(!prefs.appLockEnabled)) },
            )
            if (prefs.appLockEnabled) {
                ListItem(
                    headlineContent = { Text("Lock automatically") },
                    supportingContent = { Text(prefs.autoLockTimeout.label + " in background") },
                    modifier = Modifier.clickable { onIntent(SettingsIntent.TimeoutPickerVisibility(true)) },
                )
                ListItem(
                    headlineContent = { Text("Lock now") },
                    leadingContent = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onLockNow),
                )
            }
            SecurityInfoCard()
        }
    }

    if (state.showReminderTimePicker) {
        ReminderTimeDialog(
            initial = prefs.reminderTime,
            onConfirm = { onIntent(SettingsIntent.ReminderTimeSelected(it)) },
            onDismiss = { onIntent(SettingsIntent.ReminderTimePickerVisibility(false)) },
        )
    }
    automation.DeniedDialogIfNeeded()

    if (state.showTimeoutPicker) {
        TimeoutDialog(
            selected = prefs.autoLockTimeout,
            onSelect = { onIntent(SettingsIntent.TimeoutSelected(it)) },
            onDismiss = { onIntent(SettingsIntent.TimeoutPickerVisibility(false)) },
        )
    }
}

@Composable
private fun NavigationItem(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SecurityInfoCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("How your data is protected", style = MaterialTheme.typography.titleSmall)
            listOf(
                "Stored only on this phone — nothing is uploaded.",
                "Database encrypted with AES-256 (SQLCipher).",
                "Encryption keys live in the Android Keystore hardware.",
                "Settings file is encrypted too.",
                "Bank SMS (if you turn it on) are read on this phone only; the app has no internet access.",
                "Screenshots and recent-apps previews are blocked.",
                "Excluded from cloud backups and device transfers.",
            ).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•")
                    Text(line, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun TimeoutDialog(
    selected: AutoLockTimeout,
    onSelect: (AutoLockTimeout) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lock automatically") },
        text = {
            Column {
                AutoLockTimeout.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = option == selected,
                                onClick = { onSelect(option) },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(option.label, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
