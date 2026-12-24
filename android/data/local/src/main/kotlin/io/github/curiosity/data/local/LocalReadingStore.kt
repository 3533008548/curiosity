package io.github.curiosity.data.local

import android.content.Context
import androidx.room.withTransaction
import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun localReadingStore(context: Context): ReadingStore {
    val app = context.applicationContext
    return LocalReadingStore(ReaderDatabase.open(app)) {
        app.assets.open("dict-get.json").bufferedReader().use { it.readText() }
    }
}

internal class LocalReadingStore(
    private val db: ReaderDatabase,
    private val bundledJson: () -> String,
) : ReadingStore {
    private val batchId = UUID.randomUUID().toString()

    override suspend fun open(): Reading = withContext(Dispatchers.IO) {
        val raw = bundledJson().replace("\r\n", "\n").trim()
        val card = decodeCard(raw)
        val ref = card.ref
        db.withTransaction {
            val dao = db.reader()
            val saved = dao.find(ref.id, ref.revision)
            val progress = if (saved == null) {
                val initial = Progress(card.examples.first().id)
                dao.insert(ReadingRow(ref.id, ref.revision, raw, initial.exampleId, initial.page.name, false))
                initial
            } else {
                // A saved favorite must never silently point to a rewritten card.
                check(saved.cardJson == raw) { "Changed card requires a new revision" }
                check(card.examples.any { it.id == saved.exampleId })
                Progress(saved.exampleId, Page.valueOf(saved.page), saved.bookmarked)
            }
            dao.append(event(ref, progress, null))
            Reading(card, progress)
        }
    }

    override suspend fun save(ref: CardRef, progress: Progress, action: Action) {
        db.withTransaction {
            val dao = db.reader()
            val updated = dao.update(ref.id, ref.revision, progress.exampleId, progress.page.name, progress.bookmarked)
            check(updated == 1)
            dao.append(event(ref, progress, action))
        }
    }

    private fun event(ref: CardRef, progress: Progress, action: Action?) = ReadingEvent(
        eventId = UUID.randomUUID().toString(),
        schemaVersion = 1,
        timeMillis = System.currentTimeMillis(),
        zoneId = ZoneId.systemDefault().id,
        batchId = batchId,
        position = 0,
        reason = "FIRST_ISSUE",
        origin = if (action == null) "CURATED" else "USER",
        contentId = ref.id,
        revision = ref.revision,
        action = action?.name ?: "EXPOSURE",
        exampleId = progress.exampleId,
        page = progress.page.name,
    )
}
