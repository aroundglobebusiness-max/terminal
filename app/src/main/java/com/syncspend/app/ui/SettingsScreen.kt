package com.syncspend.app.ui

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncspend.app.data.Account
import com.syncspend.app.data.AssetKind
import com.syncspend.app.data.EncryptedSecrets
import com.syncspend.app.data.FinanceState
import com.syncspend.app.data.PersonBalance
import com.syncspend.app.data.PersonKind
import com.syncspend.app.data.asCurrency
import com.syncspend.app.data.normalizeNotionDatabaseId
import com.syncspend.app.integration.formatSyncTimestamp
import com.syncspend.app.ui.theme.AppBlue
import com.syncspend.app.ui.theme.AppDivider
import com.syncspend.app.ui.theme.AppGreen
import com.syncspend.app.ui.theme.AppRed
import com.syncspend.app.ui.theme.AppSecondary
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    state: FinanceState,
    onBiometricChanged: (Boolean) -> Unit,
    onBillReminderChanged: (Boolean) -> Unit,
    onLocalStorageChanged: (Boolean) -> Unit,
    onImportSms: () -> Unit,
    onDueDayChanged: (String, Int) -> Unit,
    onCycleChanged: (String, Int, Int) -> Unit,
    onUpdateAccount: (String, String, Double, Double?, Double?) -> Unit,
    onUpdatePerson: (String, String, Double) -> Unit,
    onClearAllData: () -> Unit,
    onBackupData: suspend () -> Result<String>,
    onRestoreData: suspend () -> Result<String>,
    onNotionSaved: suspend (String, String) -> Result<Unit>,
    onSyncNow: suspend () -> Result<Unit>
) {
    val context = LocalContext.current
    val secrets = remember(context) { EncryptedSecrets(context) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var editingPerson by remember { mutableStateOf<PersonBalance?>(null) }
    var token by remember { mutableStateOf(secrets.getToken()) }
    var databaseId by remember { mutableStateOf(secrets.getDbId()) }
    var tokenVisible by remember { mutableStateOf(false) }
    var notionStatus by remember { mutableStateOf<String?>(null) }
    var showClearDataConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp),
        modifier = Modifier.statusBarsPadding()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Settings", fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black, letterSpacing = (-2).sp)
                Text("App Configuration & Data", fontSize = 16.sp, color = AppSecondary, fontWeight = FontWeight.Medium)
            }
        }
        item {
            SettingsSection("Preferences") {
                SettingRow(title = "Biometric unlock", subtitle = "Confirm before enabling", showDivider = true) {
                    Switch(checked = state.settings.biometricEnabled, onCheckedChange = onBiometricChanged)
                }
                SettingRow(title = "Bill reminders", subtitle = "Notifications for 5th and 15th", showDivider = false) {
                    Switch(checked = state.settings.billReminderEnabled, onCheckedChange = onBillReminderChanged)
                }
            }
        }
        if (state.accounts.any { it.kind == AssetKind.CreditCard }) {
            item {
                SettingsSection("Credit Card Billing Cycles") {
                    val cards = state.accounts.filter { it.kind == AssetKind.CreditCard }
                    cards.forEachIndexed { index, card ->
                        SettingRow(title = card.name, showDivider = index != cards.lastIndex) {
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Due: ${card.dueDay ?: 15}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text("Edit Config", color = AppBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.noRippleClickable { editingAccount = card })
                            }
                        }
                    }
                }
            }
        }
        item {
            SettingsSection("Manage Data") {
                SettingRow(title = "Use device storage", subtitle = "Automatically save everything on this phone", showDivider = true) {
                    Switch(checked = state.settings.localStorageEnabled, onCheckedChange = onLocalStorageChanged)
                }
                SettingRow(title = "Import payment SMS", subtitle = "Fetch payment messages and confirm manually", showDivider = true, onClick = onImportSms) {
                    Text("Scan", color = AppBlue, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                SettingRow(title = "Manage Accounts", onClick = {}) {
                    Text("${state.accounts.size} Cards & Banks", color = AppSecondary, fontSize = 14.sp)
                }
                SettingRow(title = "Notion Sync", onClick = {}) {
                    Text(if (state.settings.notionConfigured) "Connected" else "Not Configured", color = if (state.settings.notionConfigured) AppGreen else AppSecondary, fontSize = 14.sp)
                }
                SettingRow(title = "Create Backup", onClick = {
                    scope.launch { onBackupData() }
                    Toast.makeText(context, "Backup triggered", Toast.LENGTH_SHORT).show()
                }) {
                    Text(formatSyncTimestamp(state.settings.lastBackupAt) ?: "Never", color = AppSecondary, fontSize = 14.sp)
                }
                SettingRow(title = "Restore Backup", onClick = {
                    scope.launch { onRestoreData() }
                    Toast.makeText(context, "Restore triggered", Toast.LENGTH_SHORT).show()
                }) {
                    Text("From storage", color = AppSecondary, fontSize = 14.sp)
                }
                SettingRow(title = "Clear All Data", showDivider = false, onClick = { showClearDataConfirm = true }) {
                    Text("Danger Zone", color = AppRed, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("App version: v1.1.0", color = AppSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text("Crafted with ♥ by Soorya", color = AppSecondary, fontSize = 13.sp)
            }
        }
    }

    editingAccount?.let { account ->
        EditAccountSheet(account = account, onDismiss = { editingAccount = null }, onSave = { name, balance, limit, outstanding ->
            onUpdateAccount(account.id, name, balance, limit, outstanding)
            editingAccount = null
        })
    }
    editingPerson?.let { person ->
        EditPersonSheet(
            person = person,
            onDismiss = { editingPerson = null },
            onSave = { name, amount ->
                onUpdatePerson(person.id, name, amount)
                editingPerson = null
            }
        )
    }

    if (showClearDataConfirm) {
        AlertDialog(
            onDismissRequest = { showClearDataConfirm = false },
            title = { Text("Clear all data?") },
            text = { Text("This will delete all transactions and reset all balances. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearAllData()
                    showClearDataConfirm = false
                }) { Text("Delete", color = AppRed) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF3F4F6), androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                .border(1.dp, Color(0xFFE5E7EB), androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
            content = content
        )
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String? = null, showDivider: Boolean = true, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.noRippleClickable(onClick) else Modifier)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                if (subtitle != null) {
                    Text(subtitle, color = Color(0xFF6B7280), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            content()
        }
        if (showDivider) {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(1.dp).background(Color(0xFFE5E7EB)))
        }
    }
}

@Composable
private fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, color = AppSecondary, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AccountRow(account: Account, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Color.White, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).border(1.dp, AppDivider, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).noRippleClickable(onClick).padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(account.name, fontWeight = FontWeight.Medium)
            Text(if (account.kind == AssetKind.Bank) account.balance.asCurrency() else account.outstanding.asCurrency(), color = AppSecondary, fontSize = 13.sp)
        }
        Text("Edit", color = AppBlue)
    }
}

@Composable
private fun PersonRow(person: PersonBalance, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .border(1.dp, AppDivider, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .noRippleClickable(onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(person.name, fontWeight = FontWeight.Medium)
            Text(
                if (person.kind == PersonKind.Pay) "To be paid" else "Expected payment",
                color = AppSecondary,
                fontSize = 13.sp
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(person.amount.asCurrency(), color = accent, fontWeight = FontWeight.SemiBold)
            Text("Edit", color = AppBlue, fontSize = 13.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditAccountSheet(
    account: Account,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double?, Double?) -> Unit
) {
    var name by remember(account.id) { mutableStateOf(account.name) }
    var balance by remember(account.id) { mutableStateOf(account.balance.toString()) }
    var limit by remember(account.id) { mutableStateOf(account.limit?.toString().orEmpty()) }
    var outstanding by remember(account.id) { mutableStateOf(account.outstanding.toString()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Edit Account", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            OutlinedValueField("Account name", name, { name = it })
            OutlinedValueField("Balance", balance, { balance = it.filter { ch -> ch.isDigit() || ch == '.' } })
            if (account.kind == AssetKind.CreditCard) {
                OutlinedValueField("Limit", limit, { limit = it.filter { ch -> ch.isDigit() || ch == '.' } })
                OutlinedValueField("Outstanding", outstanding, { outstanding = it.filter { ch -> ch.isDigit() || ch == '.' } })
            }
            PrimaryButton("Save Changes", modifier = Modifier.fillMaxWidth(), onClick = {
                onSave(name, balance.toDoubleOrNull() ?: 0.0, limit.toDoubleOrNull(), outstanding.toDoubleOrNull())
            })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPersonSheet(
    person: PersonBalance,
    onDismiss: () -> Unit,
    onSave: (String, Double) -> Unit
) {
    var name by remember(person.id) { mutableStateOf(person.name) }
    var amount by remember(person.id) { mutableStateOf(person.amount.toString()) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                if (person.kind == PersonKind.Pay) "Edit Payable Person" else "Edit Receivable Person",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedValueField("Person name", name, { name = it })
            OutlinedValueField("Amount", amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' } })
            PrimaryButton(
                "Save Changes",
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSave(name, amount.toDoubleOrNull() ?: 0.0) }
            )
        }
    }
}

@Composable
private fun SettingsValue(title: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, color = AppSecondary)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StepperRow(title: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = AppSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallCircleButton("-", onMinus)
            Text(value.toString(), fontWeight = FontWeight.SemiBold)
            SmallCircleButton("+", onPlus)
        }
    }
}
