package com.syncspend.app.data

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

enum class EntryType(val title: String, val accent: Long, val addsMoney: Boolean) {
    Expense("Expense", 0xFFFF9500, false),
    Lent("Lent", 0xFF007AFF, false),
    Received("Received", 0xFF34C759, true),
    Income("Income", 0xFF34C759, true)
}

enum class AssetKind { Bank, CreditCard }
enum class PersonKind { Receive, Pay }
enum class PersonCategory { Reimbursable, MoneyRoll }
enum class ReportFilter { Weekly, Monthly, All }
enum class ExpenseSettlementMode { None, Person, Card }
enum class EntryBucket(val title: String) {
    Personal("Personal"),
    Reimbursable("Reimbursable"),
    MoneyRoll("Money Roll"),
    CreditCard("Credit Card"),
    Income("Income")
}

enum class ReimbursableMode(val title: String) {
    PaidOut("Paid Out"),
    Reimbursed("Reimbursed")
}

enum class MoneyRollMode(val title: String) {
    Lend("Lend"),
    Collect("Collect"),
    Borrow("Borrow"),
    Repay("Repay"),
    Interest("Interest")
}

enum class CreditCardMode(val title: String) {
    Spend("Card Spend"),
    PayBill("Bill Payment")
}

@Immutable
data class Account(
    val id: String,
    val name: String,
    val kind: AssetKind,
    val balance: Double = 0.0,
    val limit: Double? = null,
    val outstanding: Double = 0.0,
    val billCycleStartDay: Int? = null,
    val billCycleEndDay: Int? = null,
    val dueDay: Int? = null,
    val dueMonthOffset: Int = 0,
    val generatedBill: Double = 0.0
)

@Immutable
data class PersonBalance(
    val id: String,
    val name: String,
    val kind: PersonKind,
    val category: PersonCategory = PersonCategory.MoneyRoll,
    val principalAmount: Double,
    val interestAmount: Double = 0.0
) {
    val amount: Double
        get() = principalAmount + interestAmount
}

@Immutable
data class Entry(
    val id: String,
    val type: EntryType,
    val amount: Double,
    val title: String,
    val subtitle: String,
    val date: LocalDate,
    val accountId: String? = null,
    val personId: String? = null,
    val settlementPersonId: String? = null,
    val settlementCardId: String? = null,
    val gateway: String? = null,
    val incomeCategory: String? = null,
    val bucket: EntryBucket = defaultBucketFor(type),
    val reimbursementMode: ReimbursableMode? = null,
    val moneyRollMode: MoneyRollMode? = null,
    val creditCardMode: CreditCardMode? = null,
    val categoryLabel: String? = null,
    val interestAmount: Double = 0.0,
    val notionSynced: Boolean = false
)

data class AddEntryDraft(
    val type: EntryType = EntryType.Expense,
    val bucket: EntryBucket = EntryBucket.Personal,
    val amountText: String = "",
    val entryDate: String = LocalDate.now().toString(),
    val personId: String? = null,
    val accountId: String? = null,
    val settlementMode: ExpenseSettlementMode = ExpenseSettlementMode.None,
    val settlementPersonId: String? = null,
    val settlementCardId: String? = null,
    val gateway: String? = null,
    val incomeCategory: String? = null,
    val reimbursementMode: ReimbursableMode = ReimbursableMode.PaidOut,
    val moneyRollMode: MoneyRollMode = MoneyRollMode.Lend,
    val creditCardMode: CreditCardMode = CreditCardMode.Spend,
    val categoryLabel: String? = null,
    val interestAmountText: String = "",
    val note: String = ""
)

enum class SmsDirection { Debit, Credit, Unknown }

data class SmsImportCandidate(
    val id: String,
    val sender: String,
    val merchant: String?,
    val body: String,
    val amountText: String,
    val entryDate: String,
    val direction: SmsDirection,
    val classification: String,
    val accountHint: String? = null,
    val personHint: String? = null,
    val categoryHint: String? = null,
    val confidenceLabel: String = "review",
    val reviewReason: String,
    val pendingQuestion: String? = null
)

data class SettingsState(
    val biometricEnabled: Boolean = true,
    val billReminderEnabled: Boolean = true,
    val hideBalances: Boolean = false,
    val localStorageEnabled: Boolean = true,
    val notionConfigured: Boolean = false,
    val lastSyncedAt: Long? = null,
    val lastBackupAt: Long? = null
)

data class DashboardMetrics(
    val netWorth: Double,
    val toReceive: Double,
    val toPay: Double,
    val netWorthText: String = netWorth.asCurrency(),
    val toReceiveText: String = toReceive.asCurrency(),
    val toPayText: String = toPay.asCurrency()
)

data class FinanceState(
    val accounts: List<Account>,
    val people: List<PersonBalance>,
    val gateways: List<String>,
    val incomeCategories: List<String>,
    val entries: List<Entry>,
    val settings: SettingsState = SettingsState()
) {
    val bankAccounts: List<Account> = accounts.filter { it.kind == AssetKind.Bank }
    val creditCards: List<Account> = accounts.filter { it.kind == AssetKind.CreditCard }

    fun metrics(): DashboardMetrics {
        val liquid = bankAccounts.sumOf { it.balance }
        val receive = people.filter { it.kind == PersonKind.Receive }.sumOf { it.amount }
        val pay = people.filter { it.kind == PersonKind.Pay }.sumOf { it.amount }
        val outstanding = creditCards.sumOf { it.outstanding }
        val generated = creditCards.sumOf { it.generatedBill }
        return DashboardMetrics(
            netWorth = liquid + receive - pay - outstanding,
            toReceive = receive,
            toPay = pay + outstanding + generated
        )
    }

    fun spendingForPastWeek(): List<Double> {
        val today = LocalDate.now()
        return (6 downTo 0).map { offset ->
            val targetDate = today.minusDays(offset.toLong())
            entries.filter { it.date == targetDate && it.type == EntryType.Expense }.sumOf { it.amount }
        }
    }
}

fun seededFinanceState(): FinanceState {
    val fedBankId = "federal_bank"
    val sliceSavId = "slice_savings"
    val sbiId = "sbi"
    val sliceCcId = "slice_cc"
    val sbmNovioId = "sbm_novio"
    val superCardId = "super_card"

    val anandhuId = "anandhu"
    val abijithId = "abijith_r"
    val sreelakshmiPayId = "sreelakshmi_pay"
    val sreelakshmiReceiveId = "sreelakshmi_receive"

    return FinanceState(
        accounts = listOf(
            Account(fedBankId, "Federal Bank (FI)", AssetKind.Bank, balance = 43500.0),
            Account(sliceSavId, "Slice savings account", AssetKind.Bank, balance = 603.0),
            Account(sbiId, "SBI", AssetKind.Bank, balance = 10.0),
            Account(sliceCcId, "Slice Credit Card", AssetKind.CreditCard, limit = 15000.0, outstanding = 5331.0),
            Account(sbmNovioId, "SBM Novio credit card", AssetKind.CreditCard, limit = 4500.0, outstanding = 0.0),
            Account(superCardId, "Super card", AssetKind.CreditCard, limit = 4500.0, outstanding = 2007.0)
        ),
        people = listOf(
            PersonBalance(abijithId, "Abijith R", PersonKind.Pay, PersonCategory.MoneyRoll, principalAmount = 43500.0),
            PersonBalance(sreelakshmiPayId, "Sreelakshmi", PersonKind.Pay, PersonCategory.MoneyRoll, principalAmount = 2750.0),
            PersonBalance(sreelakshmiReceiveId, "Sreelakshmi (Card payment)", PersonKind.Receive, PersonCategory.MoneyRoll, principalAmount = 210.0),
            PersonBalance(anandhuId, "Anandhu (T YOO)", PersonKind.Receive, PersonCategory.MoneyRoll, principalAmount = 68000.0)
        ),
        gateways = listOf("PhonePe", "Google Pay", "Paytm", "Cash", "Bank Transfer", "Credit Card App"),
        incomeCategories = listOf("Salary", "Work Payment", "Bank Interest", "Cashback", "Other"),
        entries = listOf(
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Received,
                amount = 13000.0,
                title = "Payment from Anandhu",
                subtitle = "Repayment log",
                date = LocalDate.now(),
                accountId = fedBankId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Collect
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 210.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 220.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 110.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 220.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 560.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 583.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 100.0,
                title = "Transferred for Anandhu",
                subtitle = "Slice savings account",
                date = LocalDate.now(),
                accountId = sliceSavId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 20.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 19.0,
                title = "Paid for Anandhu",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = anandhuId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            ),
            Entry(
                id = java.util.UUID.randomUUID().toString(),
                type = EntryType.Lent,
                amount = 210.0,
                title = "Paid for Sreelakshmi",
                subtitle = "Slice credit card",
                date = LocalDate.now(),
                accountId = sliceCcId,
                personId = sreelakshmiReceiveId,
                bucket = EntryBucket.MoneyRoll,
                moneyRollMode = MoneyRollMode.Lend
            )
        )
    )
}

fun Double.asCurrency(): String {
    val whole = roundToInt()
    return "\u20B9" + "%,d".format(whole)
}

fun Account.utilization(): Float {
    val cardLimit = limit ?: return 0f
    return (outstanding / cardLimit).toFloat().coerceIn(0f, 1f)
}

fun Account.dueText(today: LocalDate = LocalDate.now()): String {
    val due = dueDay ?: return "No due date"
    val dueDate = if (dueMonthOffset == 1) {
        today.plusMonths(1).withDayOfMonth(due)
    } else {
        today.withDayOfMonth(due)
    }
    return "Due ${dueDate.format(DateTimeFormatter.ofPattern("d MMM"))}"
}

fun Account.cycleText(): String {
    if (billCycleStartDay == null || billCycleEndDay == null) return "Billing cycle editable"
    return "Cycle $billCycleStartDay to $billCycleEndDay"
}

fun defaultBucketFor(type: EntryType): EntryBucket = when (type) {
    EntryType.Expense -> EntryBucket.Personal
    EntryType.Lent, EntryType.Received -> EntryBucket.MoneyRoll
    EntryType.Income -> EntryBucket.Income
}

val personalCategories = listOf("Food", "Travel", "Utilities", "Entertainment", "Shopping", "Health", "Recharge", "Others")
val reimbursableCategories = listOf("Home Expenses", "Fuel", "Stationery", "Utilities", "Office Supplies", "Bakery", "Others")
