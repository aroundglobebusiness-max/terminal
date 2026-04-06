package com.syncspend.app.data

import android.content.Context
import android.provider.Telephony
import java.time.Instant
import java.time.ZoneId

object SmsImportParser {
    private val amountPatterns = listOf(
        Regex("""(?:INR|Rs\.?|₹)\s*([0-9,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE),
        Regex("""([0-9,]+(?:\.\d{1,2})?)\s*(?:INR|Rs\.?|₹)""", RegexOption.IGNORE_CASE)
    )

    fun scanRecentPaymentSms(context: Context, maxItems: Int = 80): List<SmsImportCandidate> {
        val config = SooryaFinanceConfigStore.get(context)
        val seenKeys = mutableSetOf<String>()
        val results = mutableListOf<SmsImportCandidate>()
        val resolver = context.contentResolver
        val projection = arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        resolver.query(Telephony.Sms.Inbox.CONTENT_URI, projection, null, null, "${Telephony.Sms.DATE} DESC")?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addressIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (cursor.moveToNext() && results.size < maxItems) {
                val id = cursor.getString(idIndex)
                val sender = cursor.getString(addressIndex).orEmpty()
                val body = cursor.getString(bodyIndex).orEmpty()
                val dateMillis = cursor.getLong(dateIndex)
                val filtered = classifyMessage(config, sender, body, dateMillis) ?: continue
                val duplicateKey = "${filtered.classification}|${filtered.amountText}|${filtered.sender}|${filtered.entryDate}|${filtered.body.take(80)}"
                if (!seenKeys.add(duplicateKey)) continue
                results += filtered.copy(id = id)
            }
        }
        return results
    }

    private fun classifyMessage(
        config: SooryaFinanceConfig,
        sender: String,
        body: String,
        dateMillis: Long
    ): SmsImportCandidate? {
        val suffix = sender.substringAfterLast('-', "")
        if (suffix in config.excludeSenderSuffix) return null
        if (containsAny(body, config.spamPatterns)) return null
        if (isOtp(body, config.otpKeywords)) return null
        val amount = extractAmount(body) ?: return null
        val localDate = Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val account = detectAccount(config, sender, body)
        val person = detectPerson(config, body)
        val merchant = extractMerchant(body)
        val direction = detectDirection(body)

        if (isSelfTransfer(config, body)) {
            return SmsImportCandidate(
                id = "",
                sender = sender,
                merchant = merchant,
                body = body,
                amountText = amount,
                entryDate = localDate.toString(),
                direction = direction,
                classification = "self_transfer",
                accountHint = account?.id,
                confidenceLabel = "review",
                reviewReason = "Looks like a transfer to your own account.",
                pendingQuestion = "Which of your accounts received this self-transfer?"
            )
        }

        if (account?.type == "credit_card" && body.contains("otp", true)) return null

        if (account?.type == "credit_card" && account.transactionPattern != null && body.contains(account.transactionPattern, true)) {
            return SmsImportCandidate(
                id = "",
                sender = sender,
                merchant = merchant,
                body = body,
                amountText = amount,
                entryDate = localDate.toString(),
                direction = SmsDirection.Debit,
                classification = "cc_purchase",
                accountHint = account.id,
                categoryHint = detectMerchantCategory(config, merchant),
                confidenceLabel = "review",
                reviewReason = "Credit card purchase detected, but purpose should be confirmed manually.",
                pendingQuestion = "Was this card payment personal, home, or for someone else?"
            )
        }

        if (containsAny(body, config.ccBillRecipients)) {
            return SmsImportCandidate(
                id = "",
                sender = sender,
                merchant = merchant,
                body = body,
                amountText = amount,
                entryDate = localDate.toString(),
                direction = SmsDirection.Debit,
                classification = "cc_bill_payment",
                accountHint = account?.id,
                confidenceLabel = "review",
                reviewReason = "Looks like a credit card bill payment.",
                pendingQuestion = "Which credit card bill was this payment for?"
            )
        }

        if (direction == SmsDirection.Credit && person != null) {
            val family = person.type == "family"
            return SmsImportCandidate(
                id = "",
                sender = sender,
                merchant = merchant,
                body = body,
                amountText = amount,
                entryDate = localDate.toString(),
                direction = direction,
                classification = if (family) "family_transfer" else "repayment_received",
                accountHint = account?.id,
                personHint = person.name,
                confidenceLabel = if (family) "auto" else "auto",
                reviewReason = if (family) "Known family transfer." else "Known person alias matched this incoming payment.",
                pendingQuestion = null
            )
        }

        if (direction == SmsDirection.Debit && person != null) {
            val classification = if (person.balanceDirection == "owes_me") "paid_on_behalf" else "paid_to_person"
            return SmsImportCandidate(
                id = "",
                sender = sender,
                merchant = merchant,
                body = body,
                amountText = amount,
                entryDate = localDate.toString(),
                direction = direction,
                classification = classification,
                accountHint = account?.id,
                personHint = person.name,
                confidenceLabel = "auto",
                reviewReason = "Known person alias matched this outgoing payment.",
                pendingQuestion = null
            )
        }

        return SmsImportCandidate(
            id = "",
            sender = sender,
            merchant = merchant,
            body = body,
            amountText = amount,
            entryDate = localDate.toString(),
            direction = direction,
            classification = if (direction == SmsDirection.Credit) "incoming_unknown" else "outgoing_unknown",
            accountHint = account?.id,
            categoryHint = detectMerchantCategory(config, merchant),
            confidenceLabel = "review",
            reviewReason = "Financial SMS found, but the person or purpose is not fully certain.",
            pendingQuestion = if (direction == SmsDirection.Credit) "Who sent you this amount?" else "Was this personal, home, or for someone else?"
        )
    }

    private fun detectAccount(config: SooryaFinanceConfig, sender: String, body: String): SmsKnownAccount? {
        return config.accounts.firstOrNull { account ->
            account.senderPatterns.any { sender.contains(it, true) } &&
                listOfNotNull(account.creditPattern, account.debitPattern, account.transactionPattern, account.paymentPattern).any { body.contains(it, true) }
        } ?: config.accounts.firstOrNull { account ->
            account.senderPatterns.any { sender.contains(it, true) }
        }
    }

    private fun detectPerson(config: SooryaFinanceConfig, body: String): SmsKnownPerson? {
        val lower = body.lowercase()
        return config.people.firstOrNull { person ->
            person.aliases.any { alias -> lower.contains(alias.lowercase()) } || lower.contains(person.name.lowercase())
        }
    }

    private fun detectMerchantCategory(config: SooryaFinanceConfig, merchant: String?): String? {
        if (merchant.isNullOrBlank()) return null
        val lower = merchant.lowercase()
        return config.merchantCategories.entries.firstOrNull { (_, patterns) ->
            patterns.any { lower.contains(it.lowercase()) }
        }?.key
    }

    private fun extractAmount(body: String): String? {
        amountPatterns.forEach { regex ->
            regex.find(body)?.groupValues?.getOrNull(1)?.let { return it.replace(",", "") }
        }
        return null
    }

    private fun detectDirection(body: String): SmsDirection {
        val lower = body.lowercase()
        return when {
            listOf("credited", "received", "refund", "deposited").any { lower.contains(it) } -> SmsDirection.Credit
            listOf("debited", "spent", "paid", "sent", "purchase", "purchased").any { lower.contains(it) } -> SmsDirection.Debit
            else -> SmsDirection.Unknown
        }
    }

    private fun isOtp(body: String, otpKeywords: List<String>): Boolean {
        val lower = body.lowercase()
        val hasOtpWord = otpKeywords.any { lower.contains(it.lowercase()) }
        val hasOtpDigits = Regex("""\b\d{4,8}\b""").containsMatchIn(body)
        return hasOtpWord && hasOtpDigits
    }

    private fun isSelfTransfer(config: SooryaFinanceConfig, body: String): Boolean {
        val lower = body.lowercase()
        return config.myUpiIds.any { lower.contains(it.lowercase()) }
    }

    private fun containsAny(body: String, patterns: List<String>): Boolean {
        val lower = body.lowercase()
        return patterns.any { lower.contains(it.lowercase()) }
    }

    private fun extractMerchant(body: String): String? {
        val patterns = listOf(
            Regex("""\bto\s+([A-Za-z0-9 .&@/_-]{2,50})""", RegexOption.IGNORE_CASE),
            Regex("""\bat\s+([A-Za-z0-9 .&@/_-]{2,50})""", RegexOption.IGNORE_CASE),
            Regex("""\bfrom\s+([A-Za-z0-9 .&@/_-]{2,50})""", RegexOption.IGNORE_CASE)
        )
        return patterns.firstNotNullOfOrNull { regex ->
            regex.find(body)?.groupValues?.getOrNull(1)?.trim()?.trim('.', ',', ';', ':')
        }?.takeIf { it.isNotBlank() }?.take(50)
    }
}
