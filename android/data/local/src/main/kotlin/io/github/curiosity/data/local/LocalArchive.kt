package io.github.curiosity.data.local

import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.curiosity.core.contracts.Archive
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Bug
import io.github.curiosity.core.model.Code
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading
import io.github.curiosity.core.model.Story
import io.github.curiosity.core.model.selectLine
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A versioned logical snapshot. Identifiers, SQL and card bodies always come from this APK. */
internal class LocalArchive(private val db: ReaderDatabase, private val bundled: () -> List<String>) : Archive {
    private val tables = mapOf(
        "readings" to "contentId,revision,exampleId,page,bookmarked,step",
        "reading_cursor" to "contentId,revision,slot",
        "reading_events" to "contentId,revision,exampleId,page,step,eventId,schemaVersion,timeMillis,zoneId,batchId,position,reason,origin,action",
        "conversations" to "anchor,transcript",
    )
    private val cards by lazy { bundled().map { it.replace("\r\n", "\n").trim() }.associateBy(::decodeCard) }
    private val anchors by lazy {
        buildSet {
            for (card in cards.keys) for (id in card.body.options) {
                val body = card.body
                val lines = when (body) {
                    is Code -> body.lines(body.example(id)).size
                    is Bug -> body.trace(id).code.lines().size
                    is Story -> 0
                }
                for (step in 0..(if (body is Bug) body.trace(id).steps.size else 0)) {
                    val reading = Reading(card, Progress(id, step = step))
                    for (line in 1..lines) add(reading.selectLine(line).key)
                }
            }
        }
    }

    private fun digest(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private fun snapshot(sql: SupportSQLiteDatabase): JSONObject {
        val payload = JSONObject()
        for ((name, columns) in tables) {
            val rows = JSONArray()
            sql.query("SELECT $columns FROM $name ORDER BY rowid").use { cursor ->
                while (cursor.moveToNext()) {
                    rows.put(JSONArray(List(cursor.columnCount) { cursor.getString(it) }))
                }
            }
            payload.put(name, rows)
        }
        return payload
    }

    private fun verify(payload: JSONObject) {
        require(payload.keys().asSequence().toSet() == tables.keys)
        require(payload.getJSONArray("readings").length() == cards.size)
        require(payload.getJSONArray("reading_cursor").length() == 1)
        for ((name, columns) in tables) {
            val rows = payload.getJSONArray(name)
            repeat(rows.length()) { i ->
                val row = rows.getJSONArray(i)
                require(row.length() == columns.split(",").size)
                if (name == "conversations") {
                    require(row.getString(0) in anchors)
                    decode(row.getString(1))
                } else {
                    val card = cards.keys.single { it.ref.id == row.getString(0) && it.ref.revision == row.getString(1).toInt() }
                    if (name == "reading_cursor") {
                        require(row.getString(2) == "1")
                    } else {
                        val event = name == "reading_events"
                        require(card.accepts(Progress(row.getString(2), Page.valueOf(row.getString(3)),
                            step = row.getString(if (event) 4 else 5).toInt())))
                        if (event) {
                            require(row.getString(6).toInt() in 1..2 && row.getString(7).toLong() >= 0)
                            require(row.getString(10).toInt() in cards.keys.indices)
                            Action.valueOf(row.getString(13))
                        } else require(row.getString(4) in listOf("0", "1"))
                    }
                }
            }
        }
    }

    override suspend fun export() = withContext(Dispatchers.IO) {
        val payload = db.withTransaction { snapshot(db.openHelper.readableDatabase) }
        verify(payload)
        val text = payload.toString()
        JSONObject().put("schema", 1).put("data", text).put("sha256", digest(text))
            .toString().toByteArray().also { require(it.size <= 8 * 1024 * 1024) }
    }

    override suspend fun restore(bytes: ByteArray) = withContext(Dispatchers.IO) {
        require(bytes.size <= 8 * 1024 * 1024)
        val envelope = JSONObject(bytes.decodeToString(throwOnInvalidSequence = true))
        val text = envelope.getString("data")
        require(envelope.getInt("schema") == 1 && digest(text) == envelope.getString("sha256"))
        val payload = JSONObject(text)
        verify(payload)
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            for ((name, columns) in tables) {
                sql.execSQL("DELETE FROM $name")
                val rows = payload.getJSONArray(name)
                repeat(rows.length()) { i ->
                    val row = rows.getJSONArray(i)
                    val values = MutableList(row.length()) { row.getString(it) }
                    var fields = columns
                    if (name == "readings") {
                        fields += ",cardJson"
                        values += cards.entries.single {
                            it.key.ref.id == values[0] && it.key.ref.revision == values[1].toInt()
                        }.value
                    }
                    val marks = values.joinToString(",") { "?" }
                    sql.execSQL("INSERT INTO $name ($fields) VALUES ($marks)", values.toTypedArray())
                }
            }
            verify(snapshot(sql))
        }
    }

    override suspend fun check() = withContext(Dispatchers.IO) {
        db.withTransaction {
            val sql = db.openHelper.readableDatabase
            sql.query("PRAGMA quick_check").use { check(it.moveToFirst() && it.getString(0) == "ok") }
            verify(snapshot(sql))
            true
        }
    }
}
