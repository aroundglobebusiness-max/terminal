package com.syncspend.app.ui

import android.app.DatePickerDialog
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncspend.app.data.AddEntryDraft
import com.syncspend.app.data.CreditCardMode
import com.syncspend.app.data.EntryBucket
import com.syncspend.app.data.EntryType
import com.syncspend.app.data.FinanceState
import com.syncspend.app.data.MoneyRollMode
import com.syncspend.app.data.PersonCategory
import com.syncspend.app.data.PersonKind
import com.syncspend.app.data.ReimbursableMode
import com.syncspend.app.data.SmsDirection
import com.syncspend.app.data.SmsImportCandidate
import com.syncspend.app.data.personalCategories
import com.syncspend.app.data.reimbursableCategories
import com.syncspend.app.ui.theme.AppBlue
import com.syncspend.app.ui.theme.AppDivider
import com.syncspend.app.ui.theme.AppSecondary
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class PickerSheetType { Person, Account, Gateway, Income, Category, ExpensePerson, ExpenseCard }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntrySheet(
    draft: AddEntryDraft,
    state: FinanceState,
    onDismiss: () -> Unit,
    onDraftChanged: (AddEntryDraft) -> Unit,
    onPickerRequested: (PickerSheetType) -> Unit,
    onSave: (AddEntryDraft) -> Unit
) {
    val canSave = draft.amountText.isNotBlank() && when (draft.bucket) {
        EntryBucket.Personal -> draft.accountId != null
        EntryBucket.Reimbursable -> draft.personId != null && draft.accountId != null
        EntryBucket.MoneyRoll -> draft.personId != null && (draft.moneyRollMode == MoneyRollMode.Interest || draft.accountId != null)
        EntryBucket.CreditCard -> draft.accountId != null && draft.settlementCardId != null
        EntryBucket.Income -> draft.accountId != null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFFF5F7FA),
        scrimColor = Color(0x40000000)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.96f)
                .background(Color(0xFFF5F7FA))
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { EntryHeader(onDismiss) }
            item { SimpleAmountField(draft, onDraftChanged) }
            item { EntryRootTabs(draft.bucket) { onDraftChanged(resetDraftForBucket(draft, it)) } }
            if (draft.bucket == EntryBucket.Personal || draft.bucket == EntryBucket.Reimbursable) {
                item {
                    ExpenseTypeTabs(current = draft.bucket) {
                        onDraftChanged(draft.copy(bucket = it, type = EntryType.Expense))
                    }
                }
            }
            if (draft.bucket == EntryBucket.MoneyRoll) {
                item {
                    MoneyRollDirectionTabs(current = draft.moneyRollMode) { mode ->
                        onDraftChanged(draft.copy(moneyRollMode = mode, personId = if (shouldClearPerson(draft.moneyRollMode, mode)) null else draft.personId))
                    }
                }
            }
            item { SectionLabel(sectionTitleFor(draft)) }
            item { DateField(draft, onDraftChanged) }

            when (draft.bucket) {
                EntryBucket.Personal -> personalItems(state, draft, onPickerRequested)
                EntryBucket.Reimbursable -> homeItems(state, draft, onDraftChanged, onPickerRequested)
                EntryBucket.MoneyRoll -> moneyRollItems(state, draft, onDraftChanged, onPickerRequested)
                EntryBucket.CreditCard -> cardBillItems(state, draft, onPickerRequested)
                EntryBucket.Income -> incomeItems(state, draft, onPickerRequested)
            }

            item { NoteField(draft.note) { onDraftChanged(draft.copy(note = it)) } }
            item {
                PrimaryButton(
                    text = saveLabelFor(draft),
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    onClick = { if (canSave) onSave(draft) }
                )
            }
        }
    }
}

private fun LazyListScope.personalItems(
    state: FinanceState,
    draft: AddEntryDraft,
    onPickerRequested: (PickerSheetType) -> Unit
) {
    item {
        PickerField("Paid from", state.accounts.firstOrNull { it.id == draft.accountId }?.name ?: "Choose bank account or credit card", "The account or card used for this personal expense.", onClick = {
            onPickerRequested(PickerSheetType.Account)
        })
    }
    item {
        PickerField("Payment app", draft.gateway ?: "Choose app or payment method", "PhonePe, Google Pay, Cash, Bank Transfer and more.", onClick = {
            onPickerRequested(PickerSheetType.Gateway)
        })
    }
    item {
        PickerField("Category", draft.categoryLabel ?: "Choose personal category", "Food, travel, recharge, shopping and other personal spends.", onClick = {
            onPickerRequested(PickerSheetType.Category)
        })
    }
}

private fun LazyListScope.homeItems(
    state: FinanceState,
    draft: AddEntryDraft,
    onDraftChanged: (AddEntryDraft) -> Unit,
    onPickerRequested: (PickerSheetType) -> Unit
) {
    item { ReimbursableModeTabs(draft.reimbursementMode) { onDraftChanged(draft.copy(reimbursementMode = it)) } }
    item {
        PickerField(
            if (draft.reimbursementMode == ReimbursableMode.PaidOut) "Paid for" else "Received from",
            state.people.firstOrNull { it.id == draft.personId }?.name ?: if (draft.reimbursementMode == ReimbursableMode.PaidOut) "Choose home / person / place" else "Choose who reimbursed you",
            if (draft.reimbursementMode == ReimbursableMode.PaidOut) "This keeps track of what home still owes you." else "This reduces the pending home expense amount.",
            onClick = { onPickerRequested(PickerSheetType.Person) }
        )
    }
    item {
        PickerField(
            if (draft.reimbursementMode == ReimbursableMode.PaidOut) "Paid from" else "Received into",
            state.accounts.firstOrNull { it.id == draft.accountId }?.name ?: if (draft.reimbursementMode == ReimbursableMode.PaidOut) "Choose bank account or credit card" else "Choose bank account",
            if (draft.reimbursementMode == ReimbursableMode.PaidOut) "Use the account or card you used for the home expense." else "Choose the bank account where the reimbursement came in.",
            onClick = { onPickerRequested(PickerSheetType.Account) }
        )
    }
    item {
        PickerField("Payment app", draft.gateway ?: "Choose app or payment method", "Optional, but useful for history and clarity.", onClick = {
            onPickerRequested(PickerSheetType.Gateway)
        })
    }
    item {
        PickerField("Category", draft.categoryLabel ?: "Choose home expense category", "Fuel, electricity, bakery, stationery and others.", onClick = {
            onPickerRequested(PickerSheetType.Category)
        })
    }
}

private fun LazyListScope.moneyRollItems(
    state: FinanceState,
    draft: AddEntryDraft,
    onDraftChanged: (AddEntryDraft) -> Unit,
    onPickerRequested: (PickerSheetType) -> Unit
) {
    item {
        MoneyRollModeTabs(draft.moneyRollMode) { mode ->
            onDraftChanged(draft.copy(moneyRollMode = mode, personId = if (shouldClearPerson(draft.moneyRollMode, mode)) null else draft.personId))
        }
    }
    item {
        PickerField(moneyRollPersonLabel(draft.moneyRollMode), state.people.firstOrNull { it.id == draft.personId }?.name ?: moneyRollPersonPlaceholder(draft.moneyRollMode), moneyRollPersonHelper(draft.moneyRollMode), onClick = {
            onPickerRequested(PickerSheetType.Person)
        })
    }
    if (draft.moneyRollMode != MoneyRollMode.Interest) {
        item {
            PickerField(moneyRollAccountLabel(draft.moneyRollMode), state.accounts.firstOrNull { it.id == draft.accountId }?.name ?: moneyRollAccountPlaceholder(draft.moneyRollMode), moneyRollAccountHelper(draft.moneyRollMode), onClick = {
                onPickerRequested(PickerSheetType.Account)
            })
        }
        item {
            PickerField("Payment app", draft.gateway ?: "Choose app or payment method", "Track how the money moved for clearer history.", onClick = {
                onPickerRequested(PickerSheetType.Gateway)
            })
        }
    }
    if (draft.moneyRollMode == MoneyRollMode.Lend) {
        item {
            CompactValueField("Interest to add (optional)", draft.interestAmountText, "0") {
                onDraftChanged(draft.copy(interestAmountText = it.filter { ch -> ch.isDigit() || ch == '.' }))
            }
        }
    }
}

private fun LazyListScope.cardBillItems(
    state: FinanceState,
    draft: AddEntryDraft,
    onPickerRequested: (PickerSheetType) -> Unit
) {
    item {
        PickerField("Card bill", state.creditCards.firstOrNull { it.id == draft.settlementCardId }?.name ?: "Choose the credit card bill", "The card whose bill you are paying now.", onClick = {
            onPickerRequested(PickerSheetType.ExpenseCard)
        })
    }
    item {
        PickerField("Paid from", state.bankAccounts.firstOrNull { it.id == draft.accountId }?.name ?: "Choose bank account", "The bank account from which you paid the bill.", onClick = {
            onPickerRequested(PickerSheetType.Account)
        })
    }
    item {
        PickerField("Payment app", draft.gateway ?: "Choose app or payment method", "Useful when you pay through app or UPI.", onClick = {
            onPickerRequested(PickerSheetType.Gateway)
        })
    }
}

private fun LazyListScope.incomeItems(
    state: FinanceState,
    draft: AddEntryDraft,
    onPickerRequested: (PickerSheetType) -> Unit
) {
    item {
        PickerField("Received into", state.bankAccounts.firstOrNull { it.id == draft.accountId }?.name ?: "Choose bank account", "Which account received the income.", onClick = {
            onPickerRequested(PickerSheetType.Account)
        })
    }
    item {
        PickerField("Source", draft.incomeCategory ?: "Choose income source", "Salary, cashback, bank interest or work payment.", onClick = {
            onPickerRequested(PickerSheetType.Income)
        })
    }
}

@Composable
private fun EntryHeader(onDismiss: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("New Entry", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, AppDivider, CircleShape)
                .noRippleClickable(onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Close, contentDescription = null, tint = AppSecondary)
        }
    }
}

@Composable
private fun SimpleAmountField(draft: AddEntryDraft, onDraftChanged: (AddEntryDraft) -> Unit) {
    SolidCard {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Amount", fontSize = 13.sp, color = AppSecondary, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("₹", fontSize = 34.sp, color = AppSecondary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = draft.amountText,
                    onValueChange = { onDraftChanged(draft.copy(amountText = it.filter { ch -> ch.isDigit() || ch == '.' })) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, color = Color.Black, textAlign = TextAlign.Center),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (draft.amountText.isBlank()) Text("0", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC9CDD4))
                            inner()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun EntryRootTabs(current: EntryBucket, onSelected: (EntryBucket) -> Unit) {
    val items = listOf(
        EntryBucket.Personal to "Expense",
        EntryBucket.MoneyRoll to "Money Roll",
        EntryBucket.CreditCard to "Card Bill"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        items.forEach { (bucket, title) ->
            val selected = when (bucket) {
                EntryBucket.Personal -> current == EntryBucket.Personal || current == EntryBucket.Reimbursable
                else -> current == bucket
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) Color(0xFF1E1F27) else Color.White)
                    .border(1.dp, if (selected) Color(0xFF1E1F27) else AppDivider, RoundedCornerShape(16.dp))
                    .noRippleClickable { onSelected(bucket) }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(title, color = if (selected) Color.White else Color.Black, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ExpenseTypeTabs(current: EntryBucket, onSelected: (EntryBucket) -> Unit) {
    InlineModeSelector(
        title = "Expense type",
        items = listOf(
            "Personal" to (current == EntryBucket.Personal),
            "Home" to (current == EntryBucket.Reimbursable)
        ),
        onSelected = { index -> onSelected(if (index == 0) EntryBucket.Personal else EntryBucket.Reimbursable) }
    )
}

@Composable
private fun MoneyRollDirectionTabs(current: MoneyRollMode, onSelected: (MoneyRollMode) -> Unit) {
    val isReceive = current == MoneyRollMode.Lend || current == MoneyRollMode.Collect || current == MoneyRollMode.Interest
    InlineModeSelector(
        title = "Money roll side",
        items = listOf(
            "Need to Receive" to isReceive,
            "Need to Pay" to !isReceive
        ),
        onSelected = { index ->
            if (index == 0) onSelected(MoneyRollMode.Lend) else onSelected(MoneyRollMode.Borrow)
        }
    )
}

@Composable private fun SectionLabel(text: String) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppSecondary) }

@Composable
private fun ReimbursableModeTabs(current: ReimbursableMode, onSelected: (ReimbursableMode) -> Unit) =
    InlineModeSelector("Type", listOf("I paid" to (current == ReimbursableMode.PaidOut), "Got back" to (current == ReimbursableMode.Reimbursed))) {
        onSelected(if (it == 0) ReimbursableMode.PaidOut else ReimbursableMode.Reimbursed)
    }

@Composable
private fun MoneyRollModeTabs(current: MoneyRollMode, onSelected: (MoneyRollMode) -> Unit) {
    val items = if (current == MoneyRollMode.Lend || current == MoneyRollMode.Collect || current == MoneyRollMode.Interest) {
        listOf(MoneyRollMode.Lend to "Lend", MoneyRollMode.Collect to "Received Back", MoneyRollMode.Interest to "Interest")
    } else {
        listOf(MoneyRollMode.Borrow to "Borrow", MoneyRollMode.Repay to "Repaid")
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Action", color = AppSecondary, fontSize = 13.sp)
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (mode, title) ->
                    val selected = mode == current
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) Color.Black else Color.White, RoundedCornerShape(999.dp))
                            .border(1.dp, if (selected) Color.Black else AppDivider, RoundedCornerShape(999.dp))
                            .noRippleClickable { onSelected(mode) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(title, color = if (selected) Color.White else Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DateField(draft: AddEntryDraft, onDraftChanged: (AddEntryDraft) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val parsedDate = runCatching { LocalDate.parse(draft.entryDate) }.getOrDefault(LocalDate.now())
    PickerField(
        label = "Date",
        value = parsedDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy")),
        helper = "Defaults to today. Tap to change it.",
        onClick = {
            DatePickerDialog(
                context,
                { _, y, m, d -> onDraftChanged(draft.copy(entryDate = LocalDate.of(y, m + 1, d).toString())) },
                parsedDate.year,
                parsedDate.monthValue - 1,
                parsedDate.dayOfMonth
            ).show()
        },
        icon = { Icon(Icons.Default.DateRange, contentDescription = null, tint = AppSecondary, modifier = Modifier.size(18.dp)) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchPickerSheet(
    type: PickerSheetType,
    state: FinanceState,
    draft: AddEntryDraft,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onAddNew: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var newValue by remember { mutableStateOf("") }
    val options = when (type) {
        PickerSheetType.Person -> {
            val (kind, category) = when (draft.bucket) {
                EntryBucket.Reimbursable -> PersonKind.Receive to PersonCategory.Reimbursable
                EntryBucket.MoneyRoll -> when (draft.moneyRollMode) {
                    MoneyRollMode.Lend, MoneyRollMode.Collect, MoneyRollMode.Interest -> PersonKind.Receive to PersonCategory.MoneyRoll
                    MoneyRollMode.Borrow, MoneyRollMode.Repay -> PersonKind.Pay to PersonCategory.MoneyRoll
                }
                else -> PersonKind.Receive to PersonCategory.MoneyRoll
            }
            state.people.filter { it.kind == kind && it.category == category }.map { it.id to it.name }
        }
        PickerSheetType.ExpensePerson -> state.people.filter { it.kind == PersonKind.Pay && it.category == PersonCategory.MoneyRoll }.map { it.id to it.name }
        PickerSheetType.ExpenseCard -> state.creditCards.map { it.id to it.name }
        PickerSheetType.Account -> {
            val accounts = when (draft.bucket) {
                EntryBucket.Personal -> state.accounts
                EntryBucket.Reimbursable -> if (draft.reimbursementMode == ReimbursableMode.PaidOut) state.accounts else state.bankAccounts
                EntryBucket.MoneyRoll -> when (draft.moneyRollMode) {
                    MoneyRollMode.Lend, MoneyRollMode.Repay -> state.accounts
                    MoneyRollMode.Collect, MoneyRollMode.Borrow -> state.bankAccounts
                    MoneyRollMode.Interest -> emptyList()
                }
                EntryBucket.CreditCard -> state.bankAccounts
                EntryBucket.Income -> state.bankAccounts
            }
            accounts.map { it.id to it.name }
        }
        PickerSheetType.Gateway -> state.gateways.map { it to it }
        PickerSheetType.Income -> state.incomeCategories.map { it to it }
        PickerSheetType.Category -> when (draft.bucket) {
            EntryBucket.Personal -> personalCategories.map { it to it }
            EntryBucket.Reimbursable -> reimbursableCategories.map { it to it }
            EntryBucket.CreditCard -> personalCategories.map { it to it }
            else -> emptyList()
        }
    }.filter { it.second.contains(query, true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        scrimColor = Color(0x33000000)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .background(Color.White)
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Choose", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            OutlinedValueField(label = "Search", value = query, onValueChange = { query = it })
            LazyColumn(contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(options, key = { it.first }) { option ->
                    PickerField(option.second, "", null, { onSelect(option.first) }, hideChevron = true)
                }
            }
            if (type != PickerSheetType.ExpenseCard && type != PickerSheetType.Category) {
                if (showAddDialog) {
                    Box(modifier = Modifier.fillMaxWidth().background(Color(0xFFF5F7FA), RoundedCornerShape(20.dp)).padding(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("Add New", color = AppSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            BasicTextField(
                                value = newValue,
                                onValueChange = { newValue = it },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 18.sp, color = Color.Black, fontWeight = FontWeight.SemiBold),
                                decorationBox = { inner ->
                                    if (newValue.isBlank()) Text("Type name...", color = Color(0xFFA0AEC0), fontSize = 18.sp)
                                    inner()
                                }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(modifier = Modifier.weight(1f).noRippleClickable { showAddDialog = false }, color = Color(0xFFE2E8F0), shape = RoundedCornerShape(14.dp)) {
                                    Text("Cancel", modifier = Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                                }
                                Surface(modifier = Modifier.weight(1f).noRippleClickable {
                                    if (newValue.isNotBlank()) {
                                        onAddNew(newValue)
                                        newValue = ""
                                        showAddDialog = false
                                    }
                                }, color = AppBlue, shape = RoundedCornerShape(14.dp)) {
                                    Text("Save", modifier = Modifier.padding(vertical = 12.dp), color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().background(AppBlue.copy(alpha = 0.08f), RoundedCornerShape(20.dp)).noRippleClickable { showAddDialog = true }.padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+ Create New", color = AppBlue, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsImportSheet(
    candidates: List<SmsImportCandidate>,
    onDismiss: () -> Unit,
    onUseCandidate: (SmsImportCandidate) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        scrimColor = Color(0x33000000)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .background(Color.White)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Import Payment SMS", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    Text("Choose a detected payment message. Nothing is saved until you confirm it on the entry screen.", fontSize = 13.sp, color = AppSecondary)
                }
            }
            if (candidates.isEmpty()) {
                item {
                    SolidCard {
                        Text("No payment SMS found", fontWeight = FontWeight.SemiBold, color = Color.Black)
                        Text("Try again after new messages arrive or use manual entry.", color = AppSecondary, fontSize = 13.sp)
                    }
                }
            } else {
                items(candidates, key = { it.id }) { candidate ->
                    SolidCard(modifier = Modifier.noRippleClickable { onUseCandidate(candidate) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(candidate.merchant ?: candidate.sender, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.Black)
                                    Text(candidate.entryDate, fontSize = 12.sp, color = AppSecondary)
                                }
                                Text(
                                    (if (candidate.direction == SmsDirection.Credit) "+" else "-") + "₹" + candidate.amountText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = if (candidate.direction == SmsDirection.Credit) AppBlue else Color.Black
                                )
                            }
                            Text(candidate.reviewReason, fontSize = 12.sp, color = AppSecondary, lineHeight = 18.sp)
                            candidate.pendingQuestion?.let {
                                Text(it, fontSize = 12.sp, color = Color.Black, fontWeight = FontWeight.SemiBold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                candidate.accountHint?.let {
                                    StatusChip(label = it.replace('_', ' '))
                                }
                                candidate.personHint?.let {
                                    StatusChip(label = it)
                                }
                                candidate.categoryHint?.let {
                                    StatusChip(label = it.replace('_', ' '))
                                }
                                StatusChip(label = candidate.confidenceLabel)
                            }
                            Text(candidate.body, fontSize = 11.sp, color = AppSecondary, lineHeight = 17.sp)
                            Text("Tap to review and confirm", fontSize = 12.sp, color = AppBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFFF3F4F6))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun AddEntryFab(modifier: Modifier = Modifier, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (pressed) 0.94f else 1f, animationSpec = lowLatencySpring, label = "fabScale")
    Surface(
        modifier = modifier
            .size(68.dp)
            .scale(scale)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() }
                )
            },
        shape = CircleShape,
        color = Color(0xFF1E1F27),
        shadowElevation = 22.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text("+", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun InlineModeSelector(title: String, items: List<Pair<String, Boolean>>, onSelected: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = AppSecondary, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                val selected = item.second
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (selected) Color.Black else Color.White, RoundedCornerShape(999.dp))
                        .border(1.dp, if (selected) Color.Black else AppDivider, RoundedCornerShape(999.dp))
                        .noRippleClickable { onSelected(index) }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.first, color = if (selected) Color.White else Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun CompactValueField(label: String, value: String, placeholder: String, onValueChange: (String) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).border(1.dp, AppDivider, RoundedCornerShape(18.dp)).padding(18.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 16.sp, color = Color.Black, fontWeight = FontWeight.Medium),
            decorationBox = { inner ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(label, color = AppSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    if (value.isBlank()) Text(placeholder, color = AppSecondary.copy(alpha = 0.7f), fontSize = 16.sp)
                    inner()
                }
            }
        )
    }
}

@Composable
private fun PickerField(
    label: String,
    value: String,
    helper: String?,
    onClick: () -> Unit,
    hideChevron: Boolean = false,
    icon: @Composable (() -> Unit)? = null
) {
    Box(modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).border(1.dp, AppDivider, RoundedCornerShape(18.dp)).noRippleClickable(onClick).padding(18.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            if (icon != null) Box(modifier = Modifier.padding(top = 2.dp, end = 12.dp)) { icon() }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(label, color = AppSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(value, color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                helper?.let { Text(it, color = AppSecondary, fontSize = 12.sp, lineHeight = 17.sp) }
            }
        }
        if (!hideChevron) {
            Text(">", color = AppSecondary, fontSize = 20.sp, modifier = Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
private fun NoteField(value: String, onValueChange: (String) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().height(116.dp).background(Color.White, RoundedCornerShape(18.dp)).border(1.dp, AppDivider, RoundedCornerShape(18.dp)).padding(18.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(fontSize = 16.sp, color = Color.Black, fontWeight = FontWeight.Medium),
            decorationBox = { inner ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Note", color = AppSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    if (value.isBlank()) Text("Optional note like Jio recharge, bakery, petrol, paid to Anandhu...", color = AppSecondary.copy(alpha = 0.75f), fontSize = 14.sp)
                    inner()
                }
            }
        )
    }
}

private fun saveLabelFor(draft: AddEntryDraft): String = when (draft.bucket) {
    EntryBucket.Personal -> "Save Personal Expense"
    EntryBucket.Reimbursable -> if (draft.reimbursementMode == ReimbursableMode.PaidOut) "Save Home Expense" else "Save Reimbursement"
    EntryBucket.MoneyRoll -> when (draft.moneyRollMode) {
        MoneyRollMode.Lend -> "Save Lend Entry"
        MoneyRollMode.Collect -> "Save Collection"
        MoneyRollMode.Borrow -> "Save Borrow Entry"
        MoneyRollMode.Repay -> "Save Repayment"
        MoneyRollMode.Interest -> "Add Interest"
    }
    EntryBucket.CreditCard -> "Save Card Bill Payment"
    EntryBucket.Income -> "Save Income"
}

private fun sectionTitleFor(draft: AddEntryDraft): String = when (draft.bucket) {
    EntryBucket.Personal -> "Personal expense"
    EntryBucket.Reimbursable -> "Home expense"
    EntryBucket.MoneyRoll -> if (draft.moneyRollMode == MoneyRollMode.Borrow || draft.moneyRollMode == MoneyRollMode.Repay) "Money to repay" else "Money to receive"
    EntryBucket.CreditCard -> "Credit card bill payment"
    EntryBucket.Income -> "Income"
}

private fun resetDraftForBucket(current: AddEntryDraft, bucket: EntryBucket): AddEntryDraft = when (bucket) {
    EntryBucket.Personal -> current.copy(bucket = bucket, type = EntryType.Expense, personId = null, settlementCardId = null)
    EntryBucket.Reimbursable -> current.copy(bucket = bucket, type = EntryType.Expense, reimbursementMode = ReimbursableMode.PaidOut, settlementCardId = null)
    EntryBucket.MoneyRoll -> current.copy(bucket = bucket, type = EntryType.Lent, moneyRollMode = MoneyRollMode.Lend, settlementCardId = null)
    EntryBucket.CreditCard -> current.copy(bucket = bucket, type = EntryType.Expense, creditCardMode = CreditCardMode.PayBill, personId = null)
    EntryBucket.Income -> current.copy(bucket = bucket, type = EntryType.Income, personId = null, settlementCardId = null)
}

private fun shouldClearPerson(old: MoneyRollMode, new: MoneyRollMode): Boolean {
    val oldReceive = old == MoneyRollMode.Lend || old == MoneyRollMode.Collect || old == MoneyRollMode.Interest
    val newReceive = new == MoneyRollMode.Lend || new == MoneyRollMode.Collect || new == MoneyRollMode.Interest
    return oldReceive != newReceive
}

private fun moneyRollPersonLabel(mode: MoneyRollMode): String = when (mode) {
    MoneyRollMode.Lend -> "Paid to"
    MoneyRollMode.Collect -> "Collected from"
    MoneyRollMode.Borrow -> "Borrowed from"
    MoneyRollMode.Repay -> "Repaid to"
    MoneyRollMode.Interest -> "Add interest for"
}

private fun moneyRollPersonPlaceholder(mode: MoneyRollMode): String = when (mode) {
    MoneyRollMode.Lend -> "Choose who received the money"
    MoneyRollMode.Collect -> "Choose who paid you back"
    MoneyRollMode.Borrow -> "Choose who gave you the money"
    MoneyRollMode.Repay -> "Choose the friend you repaid"
    MoneyRollMode.Interest -> "Choose the person whose due increases"
}

private fun moneyRollPersonHelper(mode: MoneyRollMode): String = when (mode) {
    MoneyRollMode.Lend -> "This person will appear under money to receive."
    MoneyRollMode.Collect -> "This reduces how much they still owe you."
    MoneyRollMode.Borrow -> "This person will appear under money to repay."
    MoneyRollMode.Repay -> "This reduces how much you still owe them."
    MoneyRollMode.Interest -> "Add extra interest under the same person's balance."
}

private fun moneyRollAccountLabel(mode: MoneyRollMode): String = when (mode) {
    MoneyRollMode.Lend -> "Paid from"
    MoneyRollMode.Collect -> "Received into"
    MoneyRollMode.Borrow -> "Received into"
    MoneyRollMode.Repay -> "Paid from"
    MoneyRollMode.Interest -> "Account"
}

private fun moneyRollAccountPlaceholder(mode: MoneyRollMode): String = when (mode) {
    MoneyRollMode.Lend, MoneyRollMode.Repay -> "Choose bank account or credit card"
    MoneyRollMode.Collect, MoneyRollMode.Borrow -> "Choose bank account"
    MoneyRollMode.Interest -> ""
}

private fun moneyRollAccountHelper(mode: MoneyRollMode): String = when (mode) {
    MoneyRollMode.Lend -> "The account or card from which you gave the money."
    MoneyRollMode.Collect -> "The bank account where the repayment was received."
    MoneyRollMode.Borrow -> "The bank account where the borrowed money came in."
    MoneyRollMode.Repay -> "The account or card you used to repay your friend."
    MoneyRollMode.Interest -> ""
}
