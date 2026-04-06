package com.syncspend.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.syncspend.app.integration.NotionService
import com.syncspend.app.widget.SyncSpendWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class FinanceRepository private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preferencesStore = PreferencesStore(context)
    private val encryptedSecrets = EncryptedSecrets(context)
    private val notionService = NotionService()
    private val pendingSync = mutableListOf<Entry>()
    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    private val localStateFile = context.filesDir.resolve("syncspend_local_state.json")

    private val _state = MutableStateFlow(seededFinanceState())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    val state: StateFlow<FinanceState> = _state.asStateFlow()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        loadPersistedState()
        scope.launch {
            preferencesStore.preferencesFlow.collectLatest { prefs ->
                _state.update { current ->
                    current.copy(
                        settings = current.settings.copy(
                            biometricEnabled = prefs.biometricEnabled,
                            billReminderEnabled = prefs.billReminderEnabled,
                            hideBalances = prefs.hideBalances,
                            localStorageEnabled = prefs.localStorageEnabled,
                            lastSyncedAt = prefs.lastSyncedAt,
                            lastBackupAt = prefs.lastBackupAt,
                            notionConfigured = encryptedSecrets.getToken().isNotBlank() && encryptedSecrets.getDbId().isNotBlank()
                        )
                    )
                }
                SyncSpendWidgetProvider.updateAll(context, _state.value)
            }
        }
        connectivityManager?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch(Dispatchers.IO) { flushPendingSync() }
            }
        })
    }

    private fun loadPersistedState() {
        runCatching {
            if (localStateFile.exists()) {
                val restored = importState(JSONObject(localStateFile.readText()))
                _state.value = restored.copy(settings = _state.value.settings)
            }
        }
    }

    private fun persistLocalStateIfEnabled() {
        if (!_state.value.settings.localStorageEnabled) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                localStateFile.writeText(exportState(_state.value).toString())
            }
        }
    }

    fun addEntry(draft: AddEntryDraft) {
        scope.launch {
            val amount = draft.amountText.toDoubleOrNull() ?: return@launch
            val interestAmount = draft.interestAmountText.toDoubleOrNull() ?: 0.0
            val entryDate = runCatching { LocalDate.parse(draft.entryDate) }.getOrDefault(LocalDate.now())
            val current = _state.value
            val account = current.accounts.firstOrNull { it.id == draft.accountId }
            val person = current.people.firstOrNull { it.id == draft.personId }
            val settlementPerson = current.people.firstOrNull { it.id == draft.settlementPersonId }
            val settlementCard = current.accounts.firstOrNull { it.id == draft.settlementCardId }
            val resolvedType = resolveEntryType(draft)
            val entry = Entry(
                id = UUID.randomUUID().toString(),
                type = resolvedType,
                amount = amount,
                title = draft.note.ifBlank { defaultEntryTitle(draft, person, settlementCard) },
                subtitle = entrySubtitle(draft, account, person, settlementPerson, settlementCard),
                date = entryDate,
                accountId = draft.accountId,
                personId = draft.personId,
                settlementPersonId = draft.settlementPersonId,
                settlementCardId = draft.settlementCardId,
                gateway = draft.gateway,
                incomeCategory = draft.incomeCategory
                ,
                bucket = draft.bucket,
                reimbursementMode = draft.reimbursementMode.takeIf { draft.bucket == EntryBucket.Reimbursable },
                moneyRollMode = draft.moneyRollMode.takeIf { draft.bucket == EntryBucket.MoneyRoll },
                creditCardMode = draft.creditCardMode.takeIf { draft.bucket == EntryBucket.CreditCard },
                categoryLabel = draft.categoryLabel,
                interestAmount = interestAmount
            )
            _state.update { state ->
                state.copy(
                    accounts = state.accounts.map { applyAccountMutation(it, draft, amount) },
                    people = state.people.map { applyPersonMutation(it, draft, amount, interestAmount) },
                    entries = listOf(entry) + state.entries
                )
            }
            SyncSpendWidgetProvider.updateAll(context, _state.value)
            persistLocalStateIfEnabled()
            scope.launch(Dispatchers.IO) { syncEntryToNotion(entry) }
        }
    }

    fun addTransaction(draft: AddEntryDraft) = addEntry(draft)

    suspend fun scanPaymentSms(): Result<List<SmsImportCandidate>> = withContext(Dispatchers.IO) {
        runCatching { SmsImportParser.scanRecentPaymentSms(context) }
    }

    fun updateBiometric(enabled: Boolean) {
        scope.launch { preferencesStore.updateBiometric(enabled) }
    }

    fun updateBillReminder(enabled: Boolean) {
        scope.launch { preferencesStore.updateBillReminder(enabled) }
    }

    fun updateHideBalances(enabled: Boolean) {
        scope.launch { preferencesStore.updateHideBalances(enabled) }
    }

    fun updateLocalStorage(enabled: Boolean) {
        scope.launch {
            preferencesStore.updateLocalStorage(enabled)
            _state.update { state -> state.copy(settings = state.settings.copy(localStorageEnabled = enabled)) }
            if (enabled) persistLocalStateIfEnabled()
        }
    }

    fun updateDueDay(accountId: String, day: Int) {
        _state.update { state ->
            state.copy(accounts = state.accounts.map { account -> if (account.id == accountId) account.copy(dueDay = day) else account })
        }
        persistLocalStateIfEnabled()
    }

    fun updateCycle(accountId: String, start: Int, end: Int) {
        _state.update { state ->
            state.copy(
                accounts = state.accounts.map { account ->
                    if (account.id == accountId) account.copy(billCycleStartDay = start, billCycleEndDay = end) else account
                }
            )
        }
        persistLocalStateIfEnabled()
    }

    fun addGateway(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        _state.update { state ->
            if (state.gateways.any { it.equals(trimmed, ignoreCase = true) }) state
            else state.copy(gateways = state.gateways + trimmed)
        }
        persistLocalStateIfEnabled()
    }

    fun addIncomeCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        _state.update { state ->
            if (state.incomeCategories.any { it.equals(trimmed, ignoreCase = true) }) state
            else state.copy(incomeCategories = state.incomeCategories + trimmed)
        }
        persistLocalStateIfEnabled()
    }

    fun addPerson(name: String, kind: PersonKind, category: PersonCategory) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        _state.update { state ->
            if (state.people.any { it.name.equals(trimmed, ignoreCase = true) }) state
            else state.copy(
                people = state.people + PersonBalance(
                    id = trimmed.lowercase().replace(" ", "_"),
                    name = trimmed,
                    kind = kind,
                    category = category,
                    principalAmount = 0.0
                )
            )
        }
        persistLocalStateIfEnabled()
    }

    fun addAccount(name: String, kind: AssetKind) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        _state.update { state ->
            if (state.accounts.any { it.name.equals(trimmed, ignoreCase = true) }) state
            else state.copy(
                accounts = state.accounts + Account(
                    id = trimmed.lowercase().replace(" ", "_"),
                    name = trimmed,
                    kind = kind
                )
            )
        }
        persistLocalStateIfEnabled()
    }

    fun updateAccount(accountId: String, name: String, balance: Double, limit: Double?, outstanding: Double?) {
        _state.update { state ->
            state.copy(
                accounts = state.accounts.map { account ->
                    if (account.id == accountId) {
                        account.copy(
                            name = name.trim().ifBlank { account.name },
                            balance = balance,
                            limit = if (account.kind == AssetKind.CreditCard) limit else account.limit,
                            outstanding = if (account.kind == AssetKind.CreditCard) outstanding ?: account.outstanding else account.outstanding
                        )
                    } else account
                }
            )
        }
        SyncSpendWidgetProvider.updateAll(context, _state.value)
        persistLocalStateIfEnabled()
    }

    fun updatePerson(personId: String, name: String, amount: Double) {
        _state.update { state ->
            state.copy(
                people = state.people.map { person ->
                    if (person.id == personId) {
                        person.copy(
                            name = name.trim().ifBlank { person.name },
                            principalAmount = (amount.coerceAtLeast(0.0) - person.interestAmount).coerceAtLeast(0.0)
                        )
                    } else {
                        person
                    }
                }
            )
        }
        SyncSpendWidgetProvider.updateAll(context, _state.value)
        persistLocalStateIfEnabled()
    }

    fun deleteAccount(accountId: String): Boolean {
        val current = _state.value
        val target = current.accounts.firstOrNull { it.id == accountId } ?: return false
        if (target.kind == AssetKind.Bank && current.bankAccounts.size <= 1) return false
        _state.update { state -> state.copy(accounts = state.accounts.filterNot { it.id == accountId }) }
        SyncSpendWidgetProvider.updateAll(context, _state.value)
        persistLocalStateIfEnabled()
        return true
    }

    fun markCreditCardPaid(accountId: String) {
        val account = _state.value.accounts.firstOrNull { it.id == accountId } ?: return
        val paidAmount = account.outstanding
        val paymentEntry = Entry(
            id = UUID.randomUUID().toString(),
            type = EntryType.Expense,
            amount = paidAmount,
            title = "${account.name} bill paid",
            subtitle = "Credit Card",
            date = LocalDate.now(),
            accountId = accountId
        )
        _state.update { state ->
            state.copy(
                accounts = state.accounts.map {
                    if (it.id == accountId) it.copy(outstanding = 0.0, generatedBill = 0.0) else it
                },
                entries = listOf(paymentEntry) + state.entries
            )
        }
        SyncSpendWidgetProvider.updateAll(context, _state.value)
        persistLocalStateIfEnabled()
        scope.launch(Dispatchers.IO) { syncEntryToNotion(paymentEntry) }
    }

    fun deleteEntry(entryId: String) {
        _state.update { state -> state.copy(entries = state.entries.filterNot { it.id == entryId }) }
        SyncSpendWidgetProvider.updateAll(context, _state.value)
        persistLocalStateIfEnabled()
    }

    fun clearAllData() {
        val currentSettings = _state.value.settings
        _state.value = seededFinanceState().copy(entries = emptyList(), settings = currentSettings)
        synchronized(pendingSync) { pendingSync.clear() }
        SyncSpendWidgetProvider.updateAll(context, _state.value)
        persistLocalStateIfEnabled()
    }

    suspend fun backupData(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = context.filesDir.resolve("syncspend_backup.json")
            file.writeText(exportState(_state.value).toString(2))
            val now = Instant.now().toEpochMilli()
            preferencesStore.updateLastBackupAt(now)
            _state.update { it.copy(settings = it.settings.copy(lastBackupAt = now)) }
            file.absolutePath
        }
    }

    suspend fun restoreData(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = context.filesDir.resolve("syncspend_backup.json")
            require(file.exists()) { "No backup file found yet." }
            val restored = importState(JSONObject(file.readText()))
            _state.value = restored.copy(settings = _state.value.settings.copy(lastBackupAt = _state.value.settings.lastBackupAt))
            SyncSpendWidgetProvider.updateAll(context, _state.value)
            persistLocalStateIfEnabled()
            "Backup restored"
        }
    }

    suspend fun saveAndValidateNotion(token: String, databaseId: String): Result<Unit> = withContext(Dispatchers.IO) {
        notionService.validateDatabase(token, databaseId).onSuccess {
            _state.update { state -> state.copy(settings = state.settings.copy(notionConfigured = true)) }
        }.onFailure {
            _state.update { state -> state.copy(settings = state.settings.copy(notionConfigured = false)) }
        }
    }

    suspend fun syncNow(): Result<Unit> = withContext(Dispatchers.IO) {
        val token = encryptedSecrets.getToken()
        val databaseId = encryptedSecrets.getDbId()
        if (token.isBlank() || databaseId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing Notion credentials"))
        }
        runCatching {
            _state.value.entries.filter { !it.notionSynced }.forEach { entry ->
                notionService.appendTransaction(
                    token = token,
                    databaseId = databaseId,
                    entry = entry,
                    accountName = _state.value.accounts.firstOrNull { account -> account.id == entry.accountId }?.name,
                    personName = _state.value.people.firstOrNull { person -> person.id == entry.personId }?.name
                ).getOrThrow()
                markEntrySynced(entry.id)
            }
            updateLastSynced()
            _messages.tryEmit("Synced to Notion ✓")
            Unit
        }
    }

    private suspend fun syncEntryToNotion(entry: Entry) {
        val token = encryptedSecrets.getToken()
        val databaseId = encryptedSecrets.getDbId()
        if (token.isBlank() || databaseId.isBlank()) return

        Log.d("NotionSync", "Syncing entry: ${entry.title}")
        val result = notionService.appendTransaction(
            token = token,
            databaseId = databaseId,
            entry = entry,
            accountName = _state.value.accounts.firstOrNull { it.id == entry.accountId }?.name,
            personName = _state.value.people.firstOrNull { it.id == entry.personId }?.name
        )
        result.onSuccess {
            markEntrySynced(entry.id)
            updateLastSynced()
            _messages.tryEmit("Synced to Notion ✓")
        }.onFailure { error ->
            if (error is UnknownHostException || error is SocketTimeoutException) {
                synchronized(pendingSync) {
                    if (pendingSync.none { it.id == entry.id }) pendingSync.add(entry)
                }
                _messages.tryEmit("Saved offline - will sync when connected")
            }
        }
    }

    private suspend fun flushPendingSync() {
        val pendingEntries = synchronized(pendingSync) { pendingSync.toList() }
        pendingEntries.forEach { entry ->
            val token = encryptedSecrets.getToken()
            val databaseId = encryptedSecrets.getDbId()
            val result = notionService.appendTransaction(
                token = token,
                databaseId = databaseId,
                entry = entry,
                accountName = _state.value.accounts.firstOrNull { it.id == entry.accountId }?.name,
                personName = _state.value.people.firstOrNull { it.id == entry.personId }?.name
            )
            result.onSuccess {
                markEntrySynced(entry.id)
                synchronized(pendingSync) { pendingSync.removeAll { it.id == entry.id } }
                updateLastSynced()
                _messages.tryEmit("Synced to Notion ✓")
            }
        }
    }

    private suspend fun updateLastSynced() {
        val now = Instant.now().toEpochMilli()
        preferencesStore.updateLastSyncedAt(now)
        _state.update { state -> state.copy(settings = state.settings.copy(lastSyncedAt = now)) }
    }

    private fun markEntrySynced(entryId: String) {
        _state.update { state ->
            state.copy(entries = state.entries.map { entry -> if (entry.id == entryId) entry.copy(notionSynced = true) else entry })
        }
    }

    companion object {
        @Volatile
        private var instance: FinanceRepository? = null

        fun get(context: Context): FinanceRepository {
            return instance ?: synchronized(this) {
                instance ?: FinanceRepository(context.applicationContext).also { instance = it }
            }
        }
    }

    private fun exportState(state: FinanceState): JSONObject = JSONObject().apply {
        put("accounts", JSONArray().apply {
            state.accounts.forEach { account ->
                put(JSONObject().apply {
                    put("id", account.id)
                    put("name", account.name)
                    put("kind", account.kind.name)
                    put("balance", account.balance)
                    put("limit", account.limit)
                    put("outstanding", account.outstanding)
                    put("billCycleStartDay", account.billCycleStartDay)
                    put("billCycleEndDay", account.billCycleEndDay)
                    put("dueDay", account.dueDay)
                    put("dueMonthOffset", account.dueMonthOffset)
                    put("generatedBill", account.generatedBill)
                })
            }
        })
        put("people", JSONArray().apply {
            state.people.forEach { person ->
                put(JSONObject().apply {
                    put("id", person.id)
                    put("name", person.name)
                    put("kind", person.kind.name)
                    put("category", person.category.name)
                    put("principalAmount", person.principalAmount)
                    put("interestAmount", person.interestAmount)
                })
            }
        })
        put("gateways", JSONArray(state.gateways))
        put("incomeCategories", JSONArray(state.incomeCategories))
        put("entries", JSONArray().apply {
            state.entries.forEach { entry ->
                put(JSONObject().apply {
                    put("id", entry.id)
                    put("type", entry.type.name)
                    put("amount", entry.amount)
                    put("title", entry.title)
                    put("subtitle", entry.subtitle)
                    put("date", entry.date.toString())
                    put("accountId", entry.accountId)
                    put("personId", entry.personId)
                    put("settlementPersonId", entry.settlementPersonId)
                    put("settlementCardId", entry.settlementCardId)
                    put("gateway", entry.gateway)
                    put("incomeCategory", entry.incomeCategory)
                    put("bucket", entry.bucket.name)
                    put("reimbursementMode", entry.reimbursementMode?.name)
                    put("moneyRollMode", entry.moneyRollMode?.name)
                    put("creditCardMode", entry.creditCardMode?.name)
                    put("categoryLabel", entry.categoryLabel)
                    put("interestAmount", entry.interestAmount)
                    put("notionSynced", entry.notionSynced)
                })
            }
        })
    }

    private fun importState(json: JSONObject): FinanceState {
        val accounts = json.getJSONArray("accounts").let { array ->
            List(array.length()) { index ->
                array.getJSONObject(index).let { obj ->
                    Account(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        kind = AssetKind.valueOf(obj.getString("kind")),
                        balance = obj.optDouble("balance", 0.0),
                        limit = obj.optDoubleOrNull("limit"),
                        outstanding = obj.optDouble("outstanding", 0.0),
                        billCycleStartDay = obj.optIntOrNull("billCycleStartDay"),
                        billCycleEndDay = obj.optIntOrNull("billCycleEndDay"),
                        dueDay = obj.optIntOrNull("dueDay"),
                        dueMonthOffset = obj.optInt("dueMonthOffset", 0),
                        generatedBill = obj.optDouble("generatedBill", 0.0)
                    )
                }
            }
        }
        val people = json.getJSONArray("people").let { array ->
            List(array.length()) { index ->
                array.getJSONObject(index).let { obj ->
                    PersonBalance(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        kind = PersonKind.valueOf(obj.getString("kind")),
                        category = obj.optString("category").takeIf { it.isNotBlank() }?.let(PersonCategory::valueOf) ?: PersonCategory.MoneyRoll,
                        principalAmount = if (obj.has("principalAmount")) obj.optDouble("principalAmount", 0.0) else obj.optDouble("amount", 0.0),
                        interestAmount = obj.optDouble("interestAmount", 0.0)
                    )
                }
            }
        }
        val gateways = json.getJSONArray("gateways").let { array -> List(array.length()) { array.getString(it) } }
        val incomeCategories = json.getJSONArray("incomeCategories").let { array -> List(array.length()) { array.getString(it) } }
        val entries = json.getJSONArray("entries").let { array ->
            List(array.length()) { index ->
                array.getJSONObject(index).let { obj ->
                    Entry(
                        id = obj.getString("id"),
                        type = EntryType.valueOf(obj.getString("type")),
                        amount = obj.optDouble("amount", 0.0),
                        title = obj.getString("title"),
                        subtitle = obj.optString("subtitle"),
                        date = LocalDate.parse(obj.getString("date")),
                        accountId = obj.optStringOrNull("accountId"),
                        personId = obj.optStringOrNull("personId"),
                        settlementPersonId = obj.optStringOrNull("settlementPersonId"),
                        settlementCardId = obj.optStringOrNull("settlementCardId"),
                        gateway = obj.optStringOrNull("gateway"),
                        incomeCategory = obj.optStringOrNull("incomeCategory"),
                        bucket = obj.optString("bucket").takeIf { it.isNotBlank() }?.let(EntryBucket::valueOf)
                            ?: defaultBucketFor(EntryType.valueOf(obj.getString("type"))),
                        reimbursementMode = obj.optString("reimbursementMode").takeIf { it.isNotBlank() && it != "null" }?.let(ReimbursableMode::valueOf),
                        moneyRollMode = obj.optString("moneyRollMode").takeIf { it.isNotBlank() && it != "null" }?.let(MoneyRollMode::valueOf),
                        creditCardMode = obj.optString("creditCardMode").takeIf { it.isNotBlank() && it != "null" }?.let(CreditCardMode::valueOf),
                        categoryLabel = obj.optStringOrNull("categoryLabel"),
                        interestAmount = obj.optDouble("interestAmount", 0.0),
                        notionSynced = obj.optBoolean("notionSynced", false)
                    )
                }
            }
        }
        return FinanceState(
            accounts = accounts,
            people = people,
            gateways = gateways,
            incomeCategories = incomeCategories,
            entries = entries,
            settings = _state.value.settings
        )
    }
}

private fun applyAccountMutation(account: Account, draft: AddEntryDraft, amount: Double): Account {
    return when (draft.bucket) {
        EntryBucket.Personal -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = false)
        EntryBucket.Reimbursable -> when (draft.reimbursementMode) {
            ReimbursableMode.PaidOut -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = false)
            ReimbursableMode.Reimbursed -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = true)
        }
        EntryBucket.MoneyRoll -> when (draft.moneyRollMode) {
            MoneyRollMode.Lend -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = false)
            MoneyRollMode.Collect -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = true)
            MoneyRollMode.Borrow -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = true)
            MoneyRollMode.Repay -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = false)
            MoneyRollMode.Interest -> account
        }
        EntryBucket.CreditCard -> when (draft.creditCardMode) {
            CreditCardMode.Spend ->
                if (account.id == draft.accountId && account.kind == AssetKind.CreditCard) {
                    account.copy(outstanding = account.outstanding + amount)
                } else {
                    account
                }
            CreditCardMode.PayBill -> when {
                account.id == draft.accountId && account.kind == AssetKind.Bank ->
                    account.copy(balance = account.balance - amount)
                account.id == draft.settlementCardId ->
                    account.copy(
                        outstanding = (account.outstanding - amount).coerceAtLeast(0.0),
                        generatedBill = (account.generatedBill - amount).coerceAtLeast(0.0)
                    )
                else -> account
            }
        }
        EntryBucket.Income -> mutateOutflowOrInflow(account, draft.accountId, amount, addsMoney = true)
    }
}

private fun mutateOutflowOrInflow(account: Account, accountId: String?, amount: Double, addsMoney: Boolean): Account {
    if (account.id != accountId) return account
    return if (addsMoney) {
        if (account.kind == AssetKind.CreditCard) account else account.copy(balance = account.balance + amount)
    } else {
        if (account.kind == AssetKind.CreditCard) {
            account.copy(outstanding = account.outstanding + amount)
        } else {
            account.copy(balance = account.balance - amount)
        }
    }
}

private fun applyPersonMutation(person: PersonBalance, draft: AddEntryDraft, amount: Double, interestAmount: Double): PersonBalance {
    if (person.id != draft.personId && person.id != draft.settlementPersonId) return person
    return when (draft.bucket) {
        EntryBucket.Reimbursable -> if (person.id == draft.personId) {
            when (draft.reimbursementMode) {
                ReimbursableMode.PaidOut -> person.copy(principalAmount = person.principalAmount + amount)
                ReimbursableMode.Reimbursed -> person.copy(principalAmount = (person.principalAmount - amount).coerceAtLeast(0.0))
            }
        } else person
        EntryBucket.MoneyRoll -> if (person.id == draft.personId) {
            when (draft.moneyRollMode) {
                MoneyRollMode.Lend -> person.copy(
                    principalAmount = person.principalAmount + amount,
                    interestAmount = person.interestAmount + interestAmount
                )
                MoneyRollMode.Collect -> reducePersonBalance(person, amount)
                MoneyRollMode.Borrow -> person.copy(principalAmount = person.principalAmount + amount)
                MoneyRollMode.Repay -> reducePersonBalance(person, amount)
                MoneyRollMode.Interest -> person.copy(interestAmount = person.interestAmount + amount)
            }
        } else person
        EntryBucket.Personal, EntryBucket.CreditCard, EntryBucket.Income -> person
    }
}

private fun reducePersonBalance(person: PersonBalance, amount: Double): PersonBalance {
    val remainingAgainstInterest = (person.interestAmount - amount).coerceAtLeast(0.0)
    val usedForInterest = person.interestAmount - remainingAgainstInterest
    val remainingAgainstPrincipal = (person.principalAmount - (amount - usedForInterest)).coerceAtLeast(0.0)
    return person.copy(principalAmount = remainingAgainstPrincipal, interestAmount = remainingAgainstInterest)
}

private fun resolveEntryType(draft: AddEntryDraft): EntryType = when (draft.bucket) {
    EntryBucket.Personal -> EntryType.Expense
    EntryBucket.Reimbursable -> if (draft.reimbursementMode == ReimbursableMode.Reimbursed) EntryType.Received else EntryType.Expense
    EntryBucket.MoneyRoll -> when (draft.moneyRollMode) {
        MoneyRollMode.Lend, MoneyRollMode.Interest -> EntryType.Lent
        MoneyRollMode.Collect, MoneyRollMode.Borrow -> EntryType.Received
        MoneyRollMode.Repay -> EntryType.Expense
    }
    EntryBucket.CreditCard -> EntryType.Expense
    EntryBucket.Income -> EntryType.Income
}

private fun defaultEntryTitle(
    draft: AddEntryDraft,
    person: PersonBalance?,
    settlementCard: Account?
): String = when (draft.bucket) {
    EntryBucket.Personal -> draft.categoryLabel ?: "Personal expense"
    EntryBucket.Reimbursable -> when (draft.reimbursementMode) {
        ReimbursableMode.PaidOut -> "Paid for ${person?.name ?: "reimbursement"}"
        ReimbursableMode.Reimbursed -> "${person?.name ?: "Contact"} reimbursed"
    }
    EntryBucket.MoneyRoll -> when (draft.moneyRollMode) {
        MoneyRollMode.Lend -> "Lent to ${person?.name ?: "contact"}"
        MoneyRollMode.Collect -> "Collected from ${person?.name ?: "contact"}"
        MoneyRollMode.Borrow -> "Borrowed from ${person?.name ?: "contact"}"
        MoneyRollMode.Repay -> "Repaid ${person?.name ?: "contact"}"
        MoneyRollMode.Interest -> "Interest added for ${person?.name ?: "contact"}"
    }
    EntryBucket.CreditCard -> when (draft.creditCardMode) {
        CreditCardMode.Spend -> draft.categoryLabel ?: "Card purchase"
        CreditCardMode.PayBill -> "${settlementCard?.name ?: "Card"} bill paid"
    }
    EntryBucket.Income -> draft.incomeCategory ?: "Income"
}

private fun entrySubtitle(
    draft: AddEntryDraft,
    account: Account?,
    person: PersonBalance?,
    settlementPerson: PersonBalance?,
    settlementCard: Account?
): String = listOfNotNull(
    account?.name,
    person?.name,
    settlementPerson?.name?.let { "Paid to $it" },
    settlementCard?.name?.let { "Bill for $it" },
    draft.categoryLabel,
    draft.gateway,
    draft.incomeCategory,
    draft.interestAmountText.takeIf { it.isNotBlank() }?.let { "Interest $it" }
).joinToString(" / ")

private fun JSONObject.optStringOrNull(key: String): String? = optString(key).takeIf { it.isNotBlank() && it != "null" }
private fun JSONObject.optIntOrNull(key: String): Int? = if (isNull(key)) null else optInt(key)
private fun JSONObject.optDoubleOrNull(key: String): Double? = if (isNull(key)) null else optDouble(key)
