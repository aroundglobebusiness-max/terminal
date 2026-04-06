package com.syncspend.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.syncspend.app.SyncSpendViewModel
import com.syncspend.app.data.AddEntryDraft
import com.syncspend.app.data.AssetKind
import com.syncspend.app.data.CreditCardMode
import com.syncspend.app.data.Entry
import com.syncspend.app.data.EntryBucket
import com.syncspend.app.data.EntryType
import com.syncspend.app.data.ExpenseSettlementMode
import com.syncspend.app.data.MoneyRollMode
import com.syncspend.app.data.PersonCategory
import com.syncspend.app.data.PersonKind
import com.syncspend.app.data.ReimbursableMode
import com.syncspend.app.data.SmsDirection
import com.syncspend.app.data.SmsImportCandidate
import com.syncspend.app.ui.theme.AppBackground
import com.syncspend.app.ui.theme.AppRed
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class RootTab(val title: String) {
    Home("Home"),
    Reimburse("Expenses"),
    Roll("Money Roll"),
    Cards("Cards"),
    Settings("Settings")
}

@Composable
fun SyncSpendApp(
    viewModel: SyncSpendViewModel,
    initialEntryType: String?,
    isUnlocked: Boolean,
    onEntryIntentConsumed: () -> Unit,
    onRequestAuthentication: (Boolean) -> Unit,
    onRequestPinFallback: () -> Unit,
    onRequestBiometricEnable: ((Boolean) -> Unit) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var rootTab by rememberSaveable { mutableStateOf(RootTab.Home) }
    var selectedPersonId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var pickerSheet by remember { mutableStateOf<PickerSheetType?>(null) }
    var entryToDelete by remember { mutableStateOf<Entry?>(null) }
    var smsCandidates by remember { mutableStateOf<List<SmsImportCandidate>>(emptyList()) }
    var showSmsSheet by remember { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = addEntryDraftSaver()) { mutableStateOf(AddEntryDraft()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val smsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            if (granted) {
                viewModel.scanPaymentSms().onSuccess {
                    smsCandidates = it
                    showSmsSheet = true
                }.onFailure {
                    snackbarHostState.showSnackbar("Could not read SMS")
                }
            } else {
                snackbarHostState.showSnackbar("SMS permission denied")
            }
        }
    }

    LaunchedEffect(state.settings.biometricEnabled) {
        onRequestAuthentication(state.settings.biometricEnabled)
    }
    LaunchedEffect(initialEntryType) {
        if (initialEntryType != null) {
            draft = viewModel.initialDraftFor(initialEntryType)
            showAddSheet = true
            onEntryIntentConsumed()
        }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { snackbarHostState.showSnackbar(it) }
    }

    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
        AnimatedContent(
            targetState = rootTab,
            transitionSpec = {
                (fadeIn(animationSpec = premiumFadeIn) + slideInVertically(animationSpec = spatialSpring) { it / 8 }) togetherWith
                    (fadeOut(animationSpec = premiumFadeOut) + slideOutVertically(animationSpec = spatialSpring) { -it / 12 })
            },
            modifier = Modifier.fillMaxSize()
        ) { tab ->
            when (tab) {
                RootTab.Home -> DashboardScreen(
                    state = state,
                    onShowAdd = { showAddSheet = true },
                    onDeleteEntry = { entryToDelete = it },
                    onToggleHideAmounts = { viewModel.updateHideBalances(!state.settings.hideBalances) },
                    onOpenSettings = { rootTab = RootTab.Settings }
                )

                RootTab.Reimburse -> ReimbursableScreen(
                    state = state,
                    onShowAdd = {
                        draft = AddEntryDraft(bucket = EntryBucket.Personal, type = EntryType.Expense)
                        showAddSheet = true
                    }
                )

                RootTab.Roll -> PeopleScreen(
                    state = state,
                    selectedPersonId = selectedPersonId,
                    onPersonSelected = { selectedPersonId = it },
                    onMarkCardPaid = viewModel::markCreditCardPaid,
                    onShowAdd = {
                        draft = AddEntryDraft(bucket = EntryBucket.MoneyRoll, type = EntryType.Lent)
                        showAddSheet = true
                    }
                )

                RootTab.Cards -> CreditCardsScreen(
                    state = state,
                    onMarkCardPaid = viewModel::markCreditCardPaid,
                    onShowAdd = {
                        draft = AddEntryDraft(bucket = EntryBucket.CreditCard, type = EntryType.Expense)
                        showAddSheet = true
                    }
                )

                RootTab.Settings -> SettingsScreen(
                    state = state,
                    onBiometricChanged = { enabled ->
                        if (enabled) {
                            onRequestBiometricEnable { success ->
                                scope.launch {
                                    if (success) {
                                        viewModel.updateBiometric(true)
                                        snackbarHostState.showSnackbar("Biometric unlock enabled")
                                    } else {
                                        snackbarHostState.showSnackbar("Biometric test failed")
                                    }
                                }
                            }
                        } else {
                            viewModel.updateBiometric(false)
                        }
                    },
                    onBillReminderChanged = viewModel::updateBillReminder,
                    onLocalStorageChanged = viewModel::updateLocalStorage,
                    onImportSms = {
                        when {
                            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED -> {
                                scope.launch {
                                    viewModel.scanPaymentSms().onSuccess {
                                        smsCandidates = it
                                        showSmsSheet = true
                                    }.onFailure {
                                        snackbarHostState.showSnackbar("Could not read SMS")
                                    }
                                }
                            }
                            else -> smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                        }
                    },
                    onDueDayChanged = viewModel::updateDueDay,
                    onCycleChanged = viewModel::updateCycle,
                    onUpdateAccount = viewModel::updateAccount,
                    onUpdatePerson = viewModel::updatePerson,
                    onClearAllData = viewModel::clearAllData,
                    onBackupData = { viewModel.backupData() },
                    onRestoreData = { viewModel.restoreData() },
                    onNotionSaved = { token, databaseId -> viewModel.saveNotion(token, databaseId) },
                    onSyncNow = { viewModel.syncNow() }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 126.dp)
        )

        FloatingTabBar(
            currentTab = rootTab,
            onTabSelected = { rootTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
        )

        if (rootTab != RootTab.Settings) {
            AddEntryFab(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp)
                    .zIndex(4f),
                onClick = {
                    draft = AddEntryDraft(bucket = EntryBucket.Personal, type = EntryType.Expense)
                    showAddSheet = true
                }
            )
        }

        if (!isUnlocked && state.settings.biometricEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE6F2F2F7)),
                contentAlignment = Alignment.Center
            ) {
                SolidCard {
                    Text("Unlocking SyncSpend...")
                    Text(
                        "If biometric does not appear, use your PIN fallback.",
                        modifier = Modifier.padding(top = 8.dp),
                        color = Color(0xFF8E8E93)
                    )
                    PrimaryButton(
                        "Use PIN",
                        modifier = Modifier.padding(top = 16.dp),
                        onClick = onRequestPinFallback
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddEntrySheet(
            draft = draft,
            state = state,
            onDismiss = { showAddSheet = false },
            onDraftChanged = { draft = it },
            onPickerRequested = { pickerSheet = it },
            onSave = {
                viewModel.addTransaction(it)
                showAddSheet = false
                draft = AddEntryDraft(type = it.type)
                scope.launch { snackbarHostState.showSnackbar("Entry saved ✓") }
            }
        )
    }

    if (showSmsSheet) {
        SmsImportSheet(
            candidates = smsCandidates,
            onDismiss = { showSmsSheet = false },
            onUseCandidate = { candidate ->
                draft = draftFromSmsCandidate(candidate)
                showSmsSheet = false
                showAddSheet = true
            }
        )
    }

    pickerSheet?.let { type ->
        SearchPickerSheet(
            type = type,
            state = state,
            draft = draft,
            onDismiss = { pickerSheet = null },
            onSelect = { id ->
                draft = when (type) {
                    PickerSheetType.Person -> draft.copy(personId = id)
                    PickerSheetType.Account -> draft.copy(accountId = id)
                    PickerSheetType.Gateway -> draft.copy(gateway = id)
                    PickerSheetType.Income -> draft.copy(incomeCategory = id)
                    PickerSheetType.Category -> draft.copy(categoryLabel = id)
                    PickerSheetType.ExpensePerson -> draft.copy(
                        settlementMode = ExpenseSettlementMode.Person,
                        settlementPersonId = id,
                        settlementCardId = null
                    )
                    PickerSheetType.ExpenseCard -> draft.copy(
                        settlementMode = ExpenseSettlementMode.Card,
                        settlementCardId = id,
                        settlementPersonId = null
                    )
                }
                pickerSheet = null
            },
            onAddNew = { name ->
                when (type) {
                    PickerSheetType.Person -> {
                        val (kind, category) = personConfigForDraft(draft)
                        viewModel.addPerson(name, kind, category)
                        draft = draft.copy(personId = name.trim().lowercase().replace(" ", "_"))
                        pickerSheet = null
                    }
                    PickerSheetType.ExpensePerson -> viewModel.addPerson(name, PersonKind.Pay, PersonCategory.MoneyRoll)
                    PickerSheetType.Account -> viewModel.addAccount(name, AssetKind.Bank)
                    PickerSheetType.ExpenseCard -> viewModel.addAccount(name, AssetKind.CreditCard)
                    PickerSheetType.Gateway -> viewModel.addGateway(name)
                    PickerSheetType.Income -> viewModel.addIncomeCategory(name)
                    PickerSheetType.Category -> Unit
                }
            }
        )
    }

    entryToDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            title = { Text("Delete transaction?") },
            text = { Text(entry.title) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteEntry(entry.id)
                    entryToDelete = null
                }) {
                    Text("Delete", color = AppRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { entryToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun draftFromSmsCandidate(candidate: SmsImportCandidate): AddEntryDraft {
    val note = candidate.merchant ?: candidate.personHint ?: candidate.sender
    return when (candidate.classification) {
        "repayment_received" -> AddEntryDraft(
            bucket = EntryBucket.MoneyRoll,
            type = EntryType.Received,
            amountText = candidate.amountText,
            entryDate = candidate.entryDate,
            moneyRollMode = MoneyRollMode.Collect,
            note = note
        )
        "family_transfer" -> AddEntryDraft(
            bucket = EntryBucket.Income,
            type = EntryType.Income,
            amountText = candidate.amountText,
            entryDate = candidate.entryDate,
            incomeCategory = "Family Transfer",
            note = note
        )
        "paid_on_behalf" -> AddEntryDraft(
            bucket = EntryBucket.MoneyRoll,
            type = EntryType.Lent,
            amountText = candidate.amountText,
            entryDate = candidate.entryDate,
            moneyRollMode = MoneyRollMode.Lend,
            gateway = candidate.sender,
            note = note
        )
        "paid_to_person" -> AddEntryDraft(
            bucket = EntryBucket.MoneyRoll,
            type = EntryType.Expense,
            amountText = candidate.amountText,
            entryDate = candidate.entryDate,
            moneyRollMode = MoneyRollMode.Repay,
            gateway = candidate.sender,
            note = note
        )
        "cc_bill_payment" -> AddEntryDraft(
            bucket = EntryBucket.CreditCard,
            type = EntryType.Expense,
            amountText = candidate.amountText,
            entryDate = candidate.entryDate,
            gateway = candidate.sender,
            note = note
        )
        else -> if (candidate.direction == SmsDirection.Credit) {
            AddEntryDraft(
                bucket = EntryBucket.Income,
                type = EntryType.Income,
                amountText = candidate.amountText,
                entryDate = candidate.entryDate,
                incomeCategory = "SMS Import",
                note = note
            )
        } else {
            AddEntryDraft(
                bucket = EntryBucket.Personal,
                type = EntryType.Expense,
                amountText = candidate.amountText,
                entryDate = candidate.entryDate,
                gateway = candidate.sender,
                categoryLabel = candidate.categoryHint,
                note = note
            )
        }
    }
}

private fun addEntryDraftSaver() = listSaver<AddEntryDraft, Any?>(
    save = {
        listOf(
            it.type.name,
            it.bucket.name,
            it.amountText,
            it.entryDate,
            it.personId,
            it.accountId,
            it.settlementMode.name,
            it.settlementPersonId,
            it.settlementCardId,
            it.gateway,
            it.incomeCategory,
            it.reimbursementMode.name,
            it.moneyRollMode.name,
            it.creditCardMode.name,
            it.categoryLabel,
            it.interestAmountText,
            it.note
        )
    },
    restore = {
        AddEntryDraft(
            type = EntryType.valueOf(it[0] as String),
            bucket = EntryBucket.valueOf(it[1] as String),
            amountText = it[2] as String,
            entryDate = it[3] as String,
            personId = it[4] as String?,
            accountId = it[5] as String?,
            settlementMode = ExpenseSettlementMode.valueOf(it[6] as String),
            settlementPersonId = it[7] as String?,
            settlementCardId = it[8] as String?,
            gateway = it[9] as String?,
            incomeCategory = it[10] as String?,
            reimbursementMode = ReimbursableMode.valueOf(it[11] as String),
            moneyRollMode = MoneyRollMode.valueOf(it[12] as String),
            creditCardMode = CreditCardMode.valueOf(it[13] as String),
            categoryLabel = it[14] as String?,
            interestAmountText = it[15] as String,
            note = it[16] as String
        )
    }
)

private fun personConfigForDraft(draft: AddEntryDraft): Pair<PersonKind, PersonCategory> = when (draft.bucket) {
    EntryBucket.Reimbursable -> PersonKind.Receive to PersonCategory.Reimbursable
    EntryBucket.MoneyRoll -> when (draft.moneyRollMode) {
        MoneyRollMode.Lend, MoneyRollMode.Collect, MoneyRollMode.Interest -> PersonKind.Receive to PersonCategory.MoneyRoll
        MoneyRollMode.Borrow, MoneyRollMode.Repay -> PersonKind.Pay to PersonCategory.MoneyRoll
    }
    EntryBucket.Personal, EntryBucket.CreditCard, EntryBucket.Income -> PersonKind.Receive to PersonCategory.MoneyRoll
}
