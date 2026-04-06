package com.syncspend.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncspend.app.data.Account
import com.syncspend.app.data.AssetKind
import com.syncspend.app.data.Entry
import com.syncspend.app.data.EntryBucket
import com.syncspend.app.data.FinanceState
import com.syncspend.app.data.PersonBalance
import com.syncspend.app.data.PersonCategory
import com.syncspend.app.data.PersonKind
import com.syncspend.app.data.ReimbursableMode
import com.syncspend.app.data.asCurrency
import com.syncspend.app.data.cycleText
import com.syncspend.app.data.dueText
import com.syncspend.app.ui.theme.AppBlue
import com.syncspend.app.ui.theme.AppDivider
import com.syncspend.app.ui.theme.AppGreen
import com.syncspend.app.ui.theme.AppOrange
import com.syncspend.app.ui.theme.AppRed
import com.syncspend.app.ui.theme.AppSecondary
import java.time.LocalDate

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    state: FinanceState,
    onShowAdd: () -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    onToggleHideAmounts: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val personalMonth = state.entries
        .filter { it.bucket == EntryBucket.Personal && it.date.month == LocalDate.now().month && it.date.year == LocalDate.now().year }
        .sumOf { it.amount }
    val pendingReimbursements = state.people
        .filter { it.category == PersonCategory.Reimbursable && it.kind == PersonKind.Receive }
        .sumOf { it.amount }
    val moneyRollNet = state.people
        .filter { it.category == PersonCategory.MoneyRoll }
        .sumOf { if (it.kind == PersonKind.Receive) it.amount else -it.amount }
    val cardDues = state.creditCards.sumOf { it.generatedBill.takeIf { bill -> bill > 0 } ?: it.outstanding }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.statusBarsPadding()
    ) {
        item {
            V3DashboardHeader(
                metrics = state.metrics(),
                hideBalances = state.settings.hideBalances,
                onToggleHideAmounts = onToggleHideAmounts,
                onOpenSettings = onOpenSettings
            )
        }
        item {
            if (state.accounts.isNotEmpty()) {
                AccountsCarousel(accounts = state.accounts, hideBalances = state.settings.hideBalances)
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
        item { SectionHeaderRow(title = "Recent Transactions", subtitle = "Your latest financial footprint.", action = "Add New", onAction = onShowAdd) }
        items(state.entries.take(15), key = { "activity_${it.id}" }) { entry ->
            RecentActivityRow(
                entry = entry,
                displayTitle = entryDisplayTitle(entry),
                displaySubtitle = entryDisplaySubtitle(entry),
                hideBalances = state.settings.hideBalances,
                onLongPress = { onDeleteEntry(entry) }
            )
        }
    }
}

@Composable
private fun V3DashboardHeader(
    metrics: com.syncspend.app.data.DashboardMetrics,
    hideBalances: Boolean,
    onToggleHideAmounts: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Total Balance", color = Color(0xFF6B7280), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(if (hideBalances) "••••" else metrics.netWorthText, fontSize = 42.sp, fontWeight = FontWeight.Bold, color = Color.Black, letterSpacing = (-1).sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircleAction(icon = if (hideBalances) Icons.Default.VisibilityOff else Icons.Default.Visibility, tint = Color.Black, onClick = onToggleHideAmounts)
                CircleAction(icon = Icons.Default.Settings, tint = Color.Black, onClick = onOpenSettings)
            }
        }
    }
}

@Composable
private fun AccountsCarousel(accounts: List<Account>, hideBalances: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your Accounts", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(end = 16.dp)
        ) {
            items(accounts, key = { it.id }) { account ->
                val isCredit = account.kind == AssetKind.CreditCard
                val balance = if (isCredit) account.outstanding else account.balance
                Surface(
                    color = if (isCredit) Color.Black else Color(0xFFF3F4F6),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.width(140.dp).height(140.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(if (isCredit) Color(0xFF333333) else Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(if (isCredit) Icons.Default.CreditCard else Icons.Default.AccountBalanceWallet, contentDescription = null, tint = if (isCredit) Color.White else Color.Black, modifier = Modifier.size(18.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(account.name, fontSize = 12.sp, color = if (isCredit) Color(0xFFAAAAAA) else Color(0xFF6B7280), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (hideBalances) "•••" else balance.asCurrency(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (isCredit) Color.White else Color.Black)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReimbursableScreen(
    state: FinanceState,
    onShowAdd: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.statusBarsPadding()
    ) {
        item {
            SectionHeaderRow(
                title = "Expenses",
                subtitle = "Your personal and home expenses in one clean place.",
                action = "New",
                onAction = onShowAdd
            )
        }
        item { SectionRow(title = "Personal") }
        items(state.entries.filter { it.bucket == EntryBucket.Personal }.take(12), key = { "personal_${it.id}" }) { entry ->
            RecentActivityRow(
                entry = entry,
                displayTitle = entryDisplayTitle(entry),
                displaySubtitle = entryDisplaySubtitle(entry),
                hideBalances = state.settings.hideBalances
            )
        }
        item { SectionRow(title = "Home") }
        items(state.people.filter { it.category == PersonCategory.Reimbursable }, key = { it.id }) { person ->
            val contactEntries = state.entries.filter { it.bucket == EntryBucket.Reimbursable && it.personId == person.id }
            ReimbursableContactCard(
                name = person.name,
                paidOut = contactEntries.filter { it.reimbursementMode == ReimbursableMode.PaidOut }.sumOf { it.amount },
                reimbursed = contactEntries.filter { it.reimbursementMode == ReimbursableMode.Reimbursed }.sumOf { it.amount },
                pending = person.amount,
                entries = contactEntries.take(4),
                hideBalances = state.settings.hideBalances
            )
        }
    }
}

@Composable
fun PeopleScreen(
    state: FinanceState,
    selectedPersonId: String?,
    onPersonSelected: (String) -> Unit,
    onMarkCardPaid: (String) -> Unit = {},
    onShowAdd: () -> Unit = {}
) {
    val receivePeople = state.people.filter { it.category == PersonCategory.MoneyRoll && it.kind == PersonKind.Receive }
    val payPeople = state.people.filter { it.category == PersonCategory.MoneyRoll && it.kind == PersonKind.Pay }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.statusBarsPadding()
    ) {
        item {
            SectionHeaderRow(
                title = "Money Roll",
                subtitle = "Simple view of money to receive and money to repay.",
                action = "New",
                onAction = onShowAdd
            )
        }
        item { SectionRow(title = "Need to Receive") }
        items(receivePeople, key = { it.id }) { person ->
            MoneyRollSimpleRow(person = person, hideBalances = state.settings.hideBalances)
        }
        item { SectionRow(title = "Need to Pay") }
        items(payPeople, key = { it.id }) { person ->
            MoneyRollSimpleRow(person = person, hideBalances = state.settings.hideBalances)
        }
        item { SectionRow(title = "Recent Money Roll Activity") }
        items(state.entries.filter { it.bucket == EntryBucket.MoneyRoll }.take(12), key = { it.id }) { entry ->
            RecentActivityRow(
                entry = entry,
                displayTitle = entryDisplayTitle(entry),
                displaySubtitle = entryDisplaySubtitle(entry),
                hideBalances = state.settings.hideBalances
            )
        }
    }
}

@Composable
fun CreditCardsScreen(
    state: FinanceState,
    onMarkCardPaid: (String) -> Unit,
    onShowAdd: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.statusBarsPadding()
    ) {
        item {
            SectionHeaderRow(
                title = "Credit Cards",
                subtitle = "Outstanding, next bill, due date, and quick payment actions.",
                action = "New",
                onAction = onShowAdd
            )
        }
        items(state.creditCards, key = { it.id }) { card ->
            PremiumCardBalanceCard(
                card = card,
                hideBalances = state.settings.hideBalances,
                accent = if (card.name.contains("Slice", true)) Color(0xFF6D28D9) else Color(0xFF2563EB),
                onMarkPaid = { onMarkCardPaid(card.id) }
            )
        }
    }
}

@Composable
private fun HomeHero(
    subtitle: String,
    hideBalances: Boolean,
    onToggleHideAmounts: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("SyncSpend", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                Text("APRIL 2026", color = Color(0xFF6B7280), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                // Keep the eye icon to stick to logic per request
                CircleAction(
                    icon = if (hideBalances) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    tint = Color(0xFF6B7280),
                    onClick = onToggleHideAmounts
                )
                Box {
                    CircleAction(
                        icon = Icons.Default.Settings,
                        tint = Color(0xFF4B5563),
                        onClick = onOpenSettings
                    )
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF374151)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        
        Surface(
            color = Color(0xFFE8F0FE),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("MONTHLY INSIGHT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AppBlue, letterSpacing = 1.sp)
                Text("Financial\nOverview", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.Black, lineHeight = 32.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Real-time Tracking", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF4B5563))
                }
            }
        }
    }
}

@Composable
private fun CircleAction(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.White)
            .noRippleClickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun OverviewGrid(personal: String, reimburse: String, moneyRoll: String, cardDues: String) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            MetricCard("PERSONAL (MTD)", personal, AppGreen, AppGreen.copy(alpha = 0.12f), Icons.Default.Person, Modifier.weight(1f))
            MetricCard("PENDING", reimburse, AppRed, AppRed.copy(alpha = 0.12f), Icons.Default.Schedule, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            MetricCard("MONEY ROLL (NET)", moneyRoll, AppBlue, AppBlue.copy(alpha = 0.12f), Icons.Default.AccountBalanceWallet, Modifier.weight(1f))
            MetricCard("CC DUES", cardDues, AppRed, AppRed.copy(alpha = 0.12f), Icons.Default.CreditCard, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    accentColor: Color,
    bgColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    SolidCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                }
                Text(title, color = AppSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
            }
            Text(value, color = accentColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ReimbursableContactCard(
    name: String,
    paidOut: Double,
    reimbursed: Double,
    pending: Double,
    entries: List<Entry>,
    hideBalances: Boolean
) {
    val percent = if (paidOut <= 0.0) 0f else (reimbursed / paidOut).toFloat().coerceIn(0f, 1f)
    val statusText = when {
        pending <= 0.0 && paidOut > 0.0 -> "Fully Paid"
        reimbursed > 0.0 -> "Partial"
        else -> "Pending"
    }
    val statusColor = when (statusText) {
        "Fully Paid" -> AppGreen
        "Partial" -> AppOrange
        else -> AppRed
    }
    SolidCard {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = AppSecondary, modifier = Modifier.size(18.dp))
                    Text(name, fontWeight = FontWeight.Bold)
                }
                StatusPill(text = statusText, color = statusColor)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Progress", color = AppSecondary, fontSize = 12.sp)
                Text("${reimbursed.masked(hideBalances)} / ${paidOut.masked(hideBalances)}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFF1F3F5))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(percent)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(statusColor)
                )
            }
            Text("Pending ${pending.masked(hideBalances)}", color = statusColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            entries.forEach { entry ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${entry.categoryLabel ?: "General"} • ${entry.date}", color = AppSecondary, fontSize = 11.sp)
                    }
                    Text(entry.amount.masked(hideBalances), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlineButton("Log Payment", modifier = Modifier.weight(1f), onClick = {})
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFF1F3F5)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null, tint = Color.Black, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
private fun MoneyRollCard(person: PersonBalance, hideBalances: Boolean, selected: Boolean, onClick: () -> Unit) {
    val accent = if (person.kind == PersonKind.Receive) AppBlue else AppRed
    SolidCard(
        modifier = Modifier
            .noRippleClickable(onClick)
            .background(if (selected) accent.copy(alpha = 0.05f) else Color.Transparent, RoundedCornerShape(16.dp))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(person.name, fontWeight = FontWeight.Bold)
                        Text(if (person.kind == PersonKind.Receive) "I Lent" else "I Borrowed", color = AppSecondary, fontSize = 12.sp)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(person.amount.masked(hideBalances), color = accent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(if (person.kind == PersonKind.Receive) "To Receive" else "To Pay", color = AppSecondary, fontSize = 11.sp)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF8F9FA), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Principal", color = AppSecondary, fontSize = 12.sp)
                        Text(person.principalAmount.masked(hideBalances), fontWeight = FontWeight.Medium, fontSize = 12.sp)
                    }
                    if (person.interestAmount > 0.0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Interest Added", color = AppSecondary, fontSize = 12.sp)
                            Text(person.interestAmount.masked(hideBalances), fontWeight = FontWeight.Medium, fontSize = 12.sp)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                PrimaryButton(
                    text = if (person.kind == PersonKind.Receive) "Log Repayment" else "Mark as Repaid",
                    modifier = Modifier.weight(1f),
                    onClick = {}
                )
                Surface(
                    modifier = Modifier.weight(0.5f).height(56.dp),
                    color = Color(0xFFF2F4F7),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("History", color = Color(0xFF5F6368), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MoneyRollSimpleRow(person: PersonBalance, hideBalances: Boolean) {
    val accent = if (person.kind == PersonKind.Receive) AppBlue else AppRed
    SolidCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(person.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.Black)
                val subtitle = if (person.kind == PersonKind.Receive) {
                    if (person.interestAmount > 0.0) "Principal ${person.principalAmount.masked(hideBalances)} + Interest ${person.interestAmount.masked(hideBalances)}" else "They need to pay you"
                } else {
                    "You need to repay this person"
                }
                Text(subtitle, fontSize = 12.sp, color = AppSecondary)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(person.amount.masked(hideBalances), color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(if (person.kind == PersonKind.Receive) "To Receive" else "To Pay", color = AppSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun PremiumCardBalanceCard(card: Account, hideBalances: Boolean, accent: Color, onMarkPaid: () -> Unit) {
    Surface(color = accent, shape = RoundedCornerShape(24.dp), shadowElevation = 10.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Text(card.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(card.cycleText(), color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
                }
                Icon(Icons.Default.CreditCard, contentDescription = null, tint = Color.White.copy(alpha = 0.8f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Total Outstanding", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                Text(card.outstanding.masked(hideBalances), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Next Bill Due (${card.dueText().removePrefix("Due ")})", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    Text(card.generatedBill.masked(hideBalances), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Surface(color = Color.White, shape = RoundedCornerShape(12.dp), modifier = Modifier.noRippleClickable(onMarkPaid)) {
                    Text(
                        "Pay Now",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentActivityRow(
    entry: Entry,
    displayTitle: String,
    displaySubtitle: String,
    hideBalances: Boolean,
    onLongPress: () -> Unit = {}
) {
    val isExpense = !entry.type.addsMoney
    Row(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = onLongPress).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(46.dp).clip(CircleShape).background(Color(0xFFF3F4F6)),
            contentAlignment = Alignment.Center
        ) {
            Text(if (isExpense) "↓" else "↑", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (isExpense) Color.Black else AppGreen)
        }
        Spacer(Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(displayTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.Black)
            Text(displaySubtitle, fontSize = 13.sp, color = AppSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text((if (isExpense) "-" else "+") + entry.amount.masked(hideBalances), color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) AppBlue else Color(0xFFF5F7FA))
            .noRippleClickable(onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(text, color = if (selected) Color.White else Color.Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FilterRow(filters: List<String>, selected: String, onSelected: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        filters.forEach { filter ->
            FilterPill(filter, selected == filter) { onSelected(filter) }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SectionHeaderRow(title: String, subtitle: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            if (!action.isNullOrBlank() && onAction != null) {
                Text(action, color = AppBlue, fontWeight = FontWeight.SemiBold, modifier = Modifier.noRippleClickable(onAction))
            }
        }
        Text(subtitle, color = AppSecondary, fontSize = 14.sp)
    }
}

@Composable
private fun SectionRow(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        if (onAction != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppBlue)
                    .noRippleClickable(onAction),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onValueChange: (String) -> Unit, placeholder: String) {
    OutlinedValueField(label = placeholder, value = query, onValueChange = onValueChange)
}

private fun entryDisplayTitle(entry: Entry): String {
    return when (entry.bucket) {
        EntryBucket.Personal -> entry.title
        EntryBucket.Reimbursable -> entry.title
        EntryBucket.MoneyRoll -> entry.title
        EntryBucket.CreditCard -> entry.title
        EntryBucket.Income -> entry.title
    }
}

private fun entryDisplaySubtitle(entry: Entry): String {
    return when {
        entry.subtitle.isNotBlank() -> entry.subtitle
        entry.categoryLabel != null -> entry.categoryLabel
        else -> entry.date.toString()
    }
}

private fun Double.masked(hidden: Boolean): String = if (hidden) "••••" else asCurrency()
