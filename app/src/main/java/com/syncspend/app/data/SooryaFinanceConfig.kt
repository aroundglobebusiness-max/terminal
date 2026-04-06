package com.syncspend.app.data

import android.content.Context
import org.json.JSONObject

data class SmsKnownAccount(
    val id: String,
    val name: String,
    val type: String,
    val senderPatterns: List<String>,
    val creditPattern: String? = null,
    val debitPattern: String? = null,
    val transactionPattern: String? = null,
    val paymentPattern: String? = null
)

data class SmsKnownPerson(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val type: String,
    val balanceDirection: String? = null
)

data class SooryaFinanceConfig(
    val myUpiIds: List<String>,
    val includeSenderSuffix: List<String>,
    val excludeSenderSuffix: List<String>,
    val otpKeywords: List<String>,
    val spamPatterns: List<String>,
    val merchantCategories: Map<String, List<String>>,
    val ccBillRecipients: List<String>,
    val accounts: List<SmsKnownAccount>,
    val people: List<SmsKnownPerson>
)

object SooryaFinanceConfigStore {
    @Volatile private var cached: SooryaFinanceConfig? = null

    fun get(context: Context): SooryaFinanceConfig {
        return cached ?: synchronized(this) {
            cached ?: load(context).also { cached = it }
        }
    }

    private fun load(context: Context): SooryaFinanceConfig {
        val json = context.assets.open("soorya-finance-config.json").bufferedReader().use { it.readText() }
        val root = JSONObject(json)
        val filter = root.getJSONObject("sms_filter_rules")
        val merchantCategoriesJson = root.getJSONObject("merchant_categories")
        val merchantCategories = merchantCategoriesJson.keys().asSequence().associateWith { key ->
            merchantCategoriesJson.getJSONArray(key).let { array -> List(array.length()) { array.getString(it) } }
        }
        val ccBillRecipients = root.getJSONObject("cc_bill_auto_match").getJSONArray("cc_bill_recipients").let { array ->
            List(array.length()) { array.getString(it) }
        }
        val accounts = root.getJSONArray("accounts").let { array ->
            List(array.length()) { index ->
                val obj = array.getJSONObject(index)
                SmsKnownAccount(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    type = obj.getString("type"),
                    senderPatterns = obj.getJSONArray("sender_patterns").let { senders -> List(senders.length()) { senders.getString(it) } },
                    creditPattern = obj.optString("credit_pattern").takeIf { it.isNotBlank() },
                    debitPattern = obj.optString("debit_pattern").takeIf { it.isNotBlank() },
                    transactionPattern = obj.optString("transaction_pattern").takeIf { it.isNotBlank() },
                    paymentPattern = obj.optString("payment_pattern").takeIf { it.isNotBlank() }
                )
            }
        }
        val people = root.getJSONArray("people").let { array ->
            List(array.length()) { index ->
                val obj = array.getJSONObject(index)
                SmsKnownPerson(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    aliases = obj.getJSONArray("aliases").let { aliases -> List(aliases.length()) { aliases.getString(it) } },
                    type = obj.getString("type"),
                    balanceDirection = obj.optString("balance_direction").takeIf { it.isNotBlank() }
                )
            }
        }
        return SooryaFinanceConfig(
            myUpiIds = root.getJSONArray("my_upi_ids").let { array -> List(array.length()) { array.getString(it) } },
            includeSenderSuffix = filter.getJSONArray("include_sender_suffix").let { array -> List(array.length()) { array.getString(it) } },
            excludeSenderSuffix = filter.getJSONArray("exclude_sender_suffix").let { array -> List(array.length()) { array.getString(it) } },
            otpKeywords = filter.getJSONArray("otp_keywords").let { array -> List(array.length()) { array.getString(it) } },
            spamPatterns = filter.getJSONArray("spam_patterns").let { array -> List(array.length()) { array.getString(it) } },
            merchantCategories = merchantCategories,
            ccBillRecipients = ccBillRecipients,
            accounts = accounts,
            people = people
        )
    }
}
