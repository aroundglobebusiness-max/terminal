package com.syncspend.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.syncspend.app.data.AddEntryDraft
import com.syncspend.app.data.AssetKind
import com.syncspend.app.data.EntryBucket
import com.syncspend.app.data.EntryType
import com.syncspend.app.data.FinanceRepository
import com.syncspend.app.data.FinanceState
import com.syncspend.app.data.PersonCategory
import com.syncspend.app.data.PersonKind
import com.syncspend.app.data.SmsImportCandidate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SyncSpendViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FinanceRepository.get(application)

    val state: StateFlow<FinanceState> = repository.state
        .map { it.copy(entries = it.entries.sortedByDescending { entry -> entry.date }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.state.value)
    val messages = repository.messages

    fun addEntry(draft: AddEntryDraft) = repository.addEntry(draft)
    fun addTransaction(draft: AddEntryDraft) = repository.addTransaction(draft)
    fun updateBiometric(enabled: Boolean) = repository.updateBiometric(enabled)
    fun updateBillReminder(enabled: Boolean) = repository.updateBillReminder(enabled)
    fun updateHideBalances(enabled: Boolean) = repository.updateHideBalances(enabled)
    fun updateLocalStorage(enabled: Boolean) = repository.updateLocalStorage(enabled)
    fun updateDueDay(accountId: String, day: Int) = repository.updateDueDay(accountId, day)
    fun updateCycle(accountId: String, start: Int, end: Int) = repository.updateCycle(accountId, start, end)
    fun addGateway(name: String) = repository.addGateway(name)
    fun addIncomeCategory(name: String) = repository.addIncomeCategory(name)
    fun addPerson(name: String, kind: PersonKind, category: PersonCategory) = repository.addPerson(name, kind, category)
    fun addAccount(name: String, kind: AssetKind = AssetKind.Bank) = repository.addAccount(name, kind)
    fun updateAccount(accountId: String, name: String, balance: Double, limit: Double?, outstanding: Double?) =
        repository.updateAccount(accountId, name, balance, limit, outstanding)
    fun updatePerson(personId: String, name: String, amount: Double) = repository.updatePerson(personId, name, amount)
    fun deleteAccount(accountId: String) = repository.deleteAccount(accountId)
    fun markCreditCardPaid(accountId: String) = repository.markCreditCardPaid(accountId)
    fun deleteEntry(entryId: String) = repository.deleteEntry(entryId)
    fun clearAllData() = repository.clearAllData()

    suspend fun saveNotion(token: String, databaseId: String) =
        repository.saveAndValidateNotion(token, databaseId)

    suspend fun syncNow() = repository.syncNow()
    suspend fun backupData() = repository.backupData()
    suspend fun restoreData() = repository.restoreData()
    suspend fun scanPaymentSms(): Result<List<SmsImportCandidate>> = repository.scanPaymentSms()

    fun initialDraftFor(typeName: String?): AddEntryDraft {
        val type = typeName?.let { runCatching { EntryType.valueOf(it) }.getOrNull() } ?: EntryType.Expense
        return AddEntryDraft(
            type = type,
            bucket = when (type) {
                EntryType.Expense -> EntryBucket.Personal
                EntryType.Lent, EntryType.Received -> EntryBucket.MoneyRoll
                EntryType.Income -> EntryBucket.Income
            }
        )
    }
}
