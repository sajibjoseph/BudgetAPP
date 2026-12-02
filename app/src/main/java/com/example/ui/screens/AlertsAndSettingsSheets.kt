package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertType
import com.example.data.model.FinanceAlert
import com.example.security.BiometricAvailability
import com.example.ui.components.FinanceFormatters
import com.example.ui.theme.CurrencyBodyStyle
import com.example.ui.viewmodel.DashboardUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsBottomSheet(
    alerts: List<FinanceAlert>,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Notifications & Activity",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
                if (alerts.any { !it.read }) {
                    TextButton(onClick = onMarkAllRead) {
                        Text("Mark all read")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (alerts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("You're all caught up", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Real-time transaction alerts, budget warnings, and credit card due reminders appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(380.dp)
                ) {
                    items(alerts, key = { it.id }) { alert ->
                        val icon = when (AlertType.fromWire(alert.alertType)) {
                            AlertType.CARD_DUE -> Icons.Default.CreditCard
                            AlertType.BUDGET_WARNING -> Icons.Default.Warning
                            AlertType.GMAIL_SYNC -> Icons.Default.Mail
                            AlertType.TRANSACTION -> Icons.Default.ReceiptLong
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (!alert.read) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(alert.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = alert.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = FinanceFormatters.shortDateTime(alert.alertEpochMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    state: DashboardUiState,
    userEmail: String,
    biometricAvailability: BiometricAvailability,
    onConnectOrScanGmail: () -> Unit,
    onDisconnectGmail: () -> Unit,
    onToggleGmailAutoScan: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onTogglePrivacyMask: () -> Unit,
    onSetThemeMode: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onSetLargeExpenseThreshold: (Double) -> Unit,
    onSetDueReminderDays: (Int) -> Unit,
    onDeleteAllData: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var showDisconnectGmailConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Settings & Privacy",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                if (userEmail.isNotBlank()) {
                    Text(
                        text = "Signed in as $userEmail",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Gmail Auto-Scan Connection (Connect / Scan / Disconnect)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Mail, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Gmail Statement Auto-Scan", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (state.preferences.gmailConnected) {
                            val label = state.preferences.gmailEmail.ifBlank { userEmail }
                            "Connected ($label). Last scan: ${FinanceFormatters.shortDateTime(state.preferences.lastGmailSyncEpochMs)}"
                        } else {
                            "Disconnected. Connect read-only Gmail access to auto-scan statements. If Google shows an unverified app notice, tap Advanced → Go to Cash Craft, or use Paste/Share Email and CSV Import without Gmail OAuth."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onConnectOrScanGmail,
                            enabled = !state.isSyncingGmail,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_connect_gmail_button")
                        ) {
                            if (state.isSyncingGmail) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Scanning...")
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.preferences.gmailConnected) "Scan Now" else "Connect Gmail")
                            }
                        }

                        if (state.preferences.gmailConnected) {
                            OutlinedButton(
                                onClick = { showDisconnectGmailConfirm = true },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.testTag("settings_disconnect_gmail_button")
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Disconnect")
                            }
                        }
                    }

                    if (state.preferences.gmailConnected) {
                        SettingSwitchRow(
                            title = "Background Auto-Scan",
                            subtitle = "Periodically check Gmail for new statements & alerts",
                            checked = state.preferences.gmailAutoScanEnabled,
                            onCheckedChange = onToggleGmailAutoScan
                        )
                    }
                }
            }

            // 2. Security, Biometric Vault & Theme
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Security & Display", style = MaterialTheme.typography.titleMedium)
                    }

                    SettingSwitchRow(
                        title = "Biometric App Lock",
                        subtitle = when (biometricAvailability) {
                            BiometricAvailability.AVAILABLE -> "Require fingerprint, face, or device PIN on launch"
                            BiometricAvailability.NOT_ENROLLED -> "Enroll biometrics or a screen lock in Android Settings"
                            BiometricAvailability.UNAVAILABLE -> "Biometric hardware unavailable on this device"
                        },
                        checked = state.preferences.biometricLockEnabled,
                        enabled = biometricAvailability == BiometricAvailability.AVAILABLE || state.preferences.biometricLockEnabled,
                        onCheckedChange = onToggleBiometricLock
                    )

                    SettingSwitchRow(
                        title = "Privacy Balance Mask",
                        subtitle = "Hide monetary amounts across dashboard & charts",
                        checked = state.preferences.privacyMaskEnabled,
                        onCheckedChange = { onTogglePrivacyMask() }
                    )

                    Column {
                        Text("Material You Appearance", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SYSTEM" to "System", "LIGHT" to "Light", "DARK" to "Dark").forEach { (key, label) ->
                                FilterChip(
                                    selected = state.preferences.themeMode == key,
                                    onClick = { onSetThemeMode(key) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // 3. Real-Time Transaction & Due Notifications
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Real-Time Alerts", style = MaterialTheme.typography.titleMedium)
                    }

                    SettingSwitchRow(
                        title = "Transaction & Due Notifications",
                        subtitle = "Instant local alerts on new expenses, budgets & card dues",
                        checked = state.preferences.notificationsEnabled,
                        onCheckedChange = onToggleNotifications
                    )

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Large Expense Alert", style = MaterialTheme.typography.labelMedium)
                            Text(
                                FinanceFormatters.currency(state.preferences.largeExpenseThreshold),
                                style = CurrencyBodyStyle
                            )
                        }
                        Slider(
                            value = state.preferences.largeExpenseThreshold.toFloat().coerceIn(50f, 2000f),
                            onValueChange = { onSetLargeExpenseThreshold((it / 25f).roundToInt() * 25.0) },
                            valueRange = 50f..2000f
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Card Due Reminder Lead", style = MaterialTheme.typography.labelMedium)
                            Text("${state.preferences.dueReminderDays} day(s) before", style = CurrencyBodyStyle)
                        }
                        Slider(
                            value = state.preferences.dueReminderDays.toFloat().coerceIn(1f, 14f),
                            onValueChange = { onSetDueReminderDays(it.roundToInt()) },
                            valueRange = 1f..14f
                        )
                    }
                }
            }

            // 4. Data Management & Danger Zone (Delete All Data + Sign Out)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Data & Account",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Permanently erase all bank statements, credit card bills, transactions, budgets, loans, and alert history from cloud storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showDeleteAllConfirm = true },
                        enabled = !state.isDeletingAll,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_delete_all_data_button")
                    ) {
                        if (state.isDeletingAll) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onError
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Deleting All Data...")
                        } else {
                            Icon(Icons.Default.DeleteForever, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Delete All Data")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out of Google")
                    }
                }
            }
        }
    }

    if (showDisconnectGmailConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectGmailConfirm = false },
            title = { Text("Disconnect Gmail?") },
            text = {
                Text("Cash Craft will stop scanning your Gmail for bank statements and credit card alerts. Any records already saved will remain unless you choose Delete All Data.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectGmailConfirm = false
                        onDisconnectGmail()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Disconnect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectGmailConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text("Delete All Financial Data?") },
            text = {
                Text("This permanently deletes all your bank statements, credit card bills, transactions, monthly budgets, loan plans, and notification history from your cloud account. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllConfirm = false
                        onDeleteAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_all_data_button")
                ) {
                    Text("Delete Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
