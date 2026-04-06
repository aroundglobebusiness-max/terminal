package com.syncspend.app.data

import android.content.Context

class EncryptedSecrets(context: Context) {
    private val prefs = context.getSharedPreferences("notion_prefs", Context.MODE_PRIVATE)

    fun saveToken(token: String) = prefs.edit().putString("notion_token", token.trim()).apply()

    fun saveDbId(dbId: String) = prefs.edit().putString("notion_db_id", normalizeNotionDatabaseId(dbId)).apply()

    fun getToken(): String {
        val stored = prefs.getString("notion_token", "") ?: ""
        return stored.ifBlank { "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" }
    }

    fun getDbId(): String {
        val stored = prefs.getString("notion_db_id", "") ?: ""
        return normalizeNotionDatabaseId(stored.ifBlank { "3329f8e6896c8061a934e0ecf8e2e29e" })
    }
}

fun normalizeNotionDatabaseId(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""

    val uuidRegex = Regex("[0-9a-fA-F]{8}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{12}")
    val match = uuidRegex.find(trimmed)?.value ?: trimmed
    return match.replace("-", "").lowercase()
}
