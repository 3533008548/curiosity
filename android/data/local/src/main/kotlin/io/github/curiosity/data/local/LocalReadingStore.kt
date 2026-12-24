package io.github.curiosity.data.local

import android.content.Context
import androidx.room.withTransaction
import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Issue
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun localReadingStore(context: Context): ReadingStore {
    val app = context.applicationContext
    return LocalReadingStore(ReaderDatabase.open(app)) { bundledIssue(app) }
}

internal class LocalReadingStore(
    private val db: ReaderDatabase,
    bundledJson: () -> List<String>,
) : ReadingStore {
    private val batchId = UUID.randomUUID().toString()
    private val bundle by lazy {
        bundledJson().map {
            val raw = it.replace("\r\n", "\n").trim()
            decodeCard(raw) to raw
        }
    }

    override suspend fun open(): Issue = withContext(Dispatchers.IO) {
        val cards = bundle
        db.withTransaction {
            val dao = db.reader()
            val cursor = dao.cursor()
            val readings = cards.map { (card, raw) ->
                val ref = card.ref
                val saved = dao.find(ref.id, ref.revision)
                if (saved == null) {
                    val initial = card.initial
                    dao.insert(ReadingRow(ref.id, ref.revision, raw, initial.exampleId, initial.page.name, false))
                    Reading(card)
                } else {
                    check(saved.cardJson == raw) { "Changed card requires a new revision" }
                    Reading(card, Progress(saved.exampleId, Page.valueOf(saved.page), saved.bookmarked, saved.step))
                }
            }
            val index = readings.indexOfFirst {
                it.card.ref.id == cursor?.contentId && it.card.ref.revision == cursor.revision
            }.coerceAtLeast(0)
            val issue = Issue(readings, index)
            record(index, issue.current.progress, Action.EXPOSURE)
            issue
        }
    }

    override suspend fun save(ref: CardRef, progress: Progress, action: Action) {
        db.withTransaction {
            val index = bundle.indexOfFirst { it.first.ref == ref }
            require(index >= 0 && bundle[index].first.accepts(progress))
            val updated = db.reader().update(
                ref.id, ref.revision, progress.exampleId, progress.page.name, progress.bookmarked, progress.step,
            )
            check(updated == 1)
            record(index, progress, action)
        }
    }

    private suspend fun record(index: Int, progress: Progress, action: Action) {
        val dao = db.reader()
        val ref = bundle[index].first.ref
        dao.move(CursorRow(ref.id, ref.revision))
        fun event(kind: Action) = ReadingEvent(
            eventId = UUID.randomUUID().toString(), schemaVersion = 2,
            timeMillis = System.currentTimeMillis(), zoneId = ZoneId.systemDefault().id,
            batchId = batchId, position = index, reason = "FIRST_ISSUE",
            origin = if (kind == Action.EXPOSURE) "CURATED" else "USER",
            contentId = ref.id, revision = ref.revision, action = kind.name,
            exampleId = progress.exampleId, page = progress.page.name, step = progress.step,
        )
        dao.append(event(action))
        if (action == Action.OPEN_BOOKMARK || action == Action.OPEN_INDEX) {
            dao.append(event(Action.EXPOSURE))
        }
    }
}
