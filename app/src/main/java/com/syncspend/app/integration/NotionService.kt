package com.syncspend.app.integration

import android.content.Context
import android.util.Log
import com.syncspend.app.data.EncryptedSecrets
import com.syncspend.app.data.Entry
import com.syncspend.app.data.normalizeNotionDatabaseId
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class NotionService {

    fun sync(context: Context): String {
        val secrets = EncryptedSecrets(context)
        val token = secrets.getToken()
        val dbId = secrets.getDbId()

        if (token.isBlank() || dbId.isBlank()) {
            return "Error: Missing credentials"
        }

        return validateDatabase(token, dbId)
            .fold(
                onSuccess = { "Sync complete" },
                onFailure = { "Error: ${it.message ?: "Sync failed"}" }
            )
    }

    fun validateDatabase(token: String, databaseId: String): Result<Unit> = runCatching {
        val normalizedDatabaseId = normalizeNotionDatabaseId(databaseId)
        if (normalizedDatabaseId.length != 32) {
            error("Invalid database ID. Paste the database URL or the database ID, not the integration profile URL.")
        }

        val connection = createConnection(
            "https://api.notion.com/v1/databases/$normalizedDatabaseId",
            token,
            "GET"
        )
        connection.connect()
        val code = connection.responseCode
        if (code !in 200..299) {
            val err = readError(connection)
            Log.e("NotionSync", "Validate HTTP $code - $err")
            error(humanizeNotionError(code, err))
        }
    }

    fun appendTransaction(
        token: String,
        databaseId: String,
        entry: Entry,
        accountName: String?,
        personName: String?
    ): Result<Unit> = runCatching {
        val normalizedDatabaseId = normalizeNotionDatabaseId(databaseId)
        if (normalizedDatabaseId.length != 32) {
            error("Invalid database ID. Paste the database URL or the database ID, not the integration profile URL.")
        }

        val connection = createConnection(
            "https://api.notion.com/v1/pages",
            token,
            "POST"
        )
        val payload = JSONObject().apply {
            put("parent", JSONObject().put("database_id", normalizedDatabaseId))
            put("properties", JSONObject().apply {
                put("Name", titleProperty(entry.title.ifBlank { entry.type.title }))
                put("Date", JSONObject().put("date", JSONObject().put("start", entry.date.toString())))
                put("Type", richTextProperty(entry.type.title))
                put("Amount", numberProperty(entry.amount))
                put("Account", richTextProperty(accountName.orEmpty()))
                put("Person", richTextProperty(personName.orEmpty()))
                put("Note", richTextProperty(entry.subtitle.ifBlank { entry.title }))
            })
        }
        OutputStreamWriter(connection.outputStream).use { it.write(payload.toString()) }
        val code = connection.responseCode
        if (code !in 200..299) {
            val err = readError(connection)
            Log.e("NotionSync", "Append HTTP $code - $err")
            error(humanizeNotionError(code, err))
        }
    }

    private fun createConnection(url: String, token: String, method: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Notion-Version", "2022-06-28")
            setRequestProperty("Content-Type", "application/json")
            doInput = true
            if (method == "POST") doOutput = true
            connectTimeout = 10000
            readTimeout = 10000
        }
    }

    private fun richTextProperty(value: String): JSONObject {
        return JSONObject().put(
            "rich_text",
            JSONArray().put(
                JSONObject().put("text", JSONObject().put("content", value))
            )
        )
    }

    private fun titleProperty(value: String): JSONObject {
        return JSONObject().put(
            "title",
            JSONArray().put(
                JSONObject().put("text", JSONObject().put("content", value))
            )
        )
    }

    private fun numberProperty(value: Double): JSONObject =
        JSONObject().put("number", value)

    private fun readError(connection: HttpURLConnection): String {
        val stream = connection.errorStream ?: return ""
        return BufferedReader(stream.reader()).use { it.readText() }
    }

    private fun humanizeNotionError(code: Int, raw: String): String {
        val lower = raw.lowercase()
        return when {
            "object_not_found" in lower -> "Database not found or not shared with this integration. Paste the database URL/ID and share that database with SyncSpend."
            "unauthorized" in lower || code == 401 -> "Invalid integration token."
            "restricted_resource" in lower -> "This integration does not have access to that database."
            raw.isBlank() -> "Notion request failed with HTTP $code"
            else -> raw
        }
    }
}

fun formatSyncTimestamp(timestamp: Long?): String? {
    if (timestamp == null) return null
    return DateTimeFormatter.ofPattern("dd MMM, hh:mm a")
        .withZone(ZoneId.systemDefault())
        .format(java.time.Instant.ofEpochMilli(timestamp))
}
