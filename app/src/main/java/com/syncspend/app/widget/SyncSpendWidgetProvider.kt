package com.syncspend.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.syncspend.app.MainActivity
import com.syncspend.app.R
import com.syncspend.app.data.FinanceState

class SyncSpendWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val snapshot = SyncSpendWidgetStore.read(context)
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context, snapshot, appWidgetManager.getAppWidgetOptions(id)))
        }
    }

    companion object {
        fun updateAll(context: Context, state: FinanceState) {
            SyncSpendWidgetStore.write(context, state)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SyncSpendWidgetProvider::class.java))
            ids.forEach { id ->
                manager.updateAppWidget(id, buildViews(context, SyncSpendWidgetStore.read(context), manager.getAppWidgetOptions(id)))
            }
        }

        private fun buildViews(context: Context, snapshot: WidgetSnapshot, options: Bundle): RemoteViews {
            val layout = if ((options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) / 70) >= 4) {
                R.layout.widget_sync_spend_wide
            } else {
                R.layout.widget_sync_spend
            }
            return RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.widgetTitle, "SyncSpend")
                setTextViewText(R.id.widgetNetWorth, snapshot.net)
                setTextViewText(R.id.widgetReceive, "Receive ${snapshot.receive}")
                setTextViewText(R.id.widgetPay, "Pay ${snapshot.pay}")
                if (layout == R.layout.widget_sync_spend_wide) {
                    setTextViewText(R.id.widgetBankOne, "${snapshot.banks[0].first}\n${snapshot.banks[0].second}")
                    setTextViewText(R.id.widgetBankTwo, "${snapshot.banks[1].first}\n${snapshot.banks[1].second}")
                    setTextViewText(R.id.widgetBankThree, "${snapshot.banks[2].first}\n${snapshot.banks[2].second}")
                }
                setOnClickPendingIntent(R.id.widgetExpenseButton, createLaunchIntent(context, "Expense"))
                setOnClickPendingIntent(R.id.widgetIncomeButton, createLaunchIntent(context, "Income"))
            }
        }

        private fun createLaunchIntent(context: Context, type: String): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_ENTRY_TYPE, type)
            }
            return PendingIntent.getActivity(
                context,
                type.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
