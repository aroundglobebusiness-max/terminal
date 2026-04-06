package com.syncspend.app.widget

import android.content.Context
import com.syncspend.app.data.FinanceState
import com.syncspend.app.data.asCurrency

data class WidgetSnapshot(
    val net: String,
    val receive: String,
    val pay: String,
    val banks: List<Pair<String, String>>
)

object SyncSpendWidgetStore {
    fun write(context: Context, state: FinanceState) {
        val metrics = state.metrics()
        val prefs = context.getSharedPreferences("syncspend_widget", Context.MODE_PRIVATE).edit()
        prefs.putString("net", metrics.netWorthText)
        prefs.putString("receive", metrics.toReceiveText)
        prefs.putString("pay", metrics.toPayText)
        state.bankAccounts.take(3).forEachIndexed { index, account ->
            prefs.putString("bank_name_$index", account.name)
            prefs.putString("bank_balance_$index", account.balance.asCurrency())
        }
        prefs.apply()
    }

    fun read(context: Context): WidgetSnapshot {
        val prefs = context.getSharedPreferences("syncspend_widget", Context.MODE_PRIVATE)
        return WidgetSnapshot(
            net = prefs.getString("net", "\u20B90") ?: "\u20B90",
            receive = prefs.getString("receive", "\u20B90") ?: "\u20B90",
            pay = prefs.getString("pay", "\u20B90") ?: "\u20B90",
            banks = (0..2).map { index ->
                (prefs.getString(
                    "bank_name_$index",
                    listOf("Fi", "SBI", "Slice").getOrElse(index) { "Bank" }
                ) ?: "Bank") to
                        (prefs.getString("bank_balance_$index", "\u20B90") ?: "\u20B90")
            }
        )
    }
}