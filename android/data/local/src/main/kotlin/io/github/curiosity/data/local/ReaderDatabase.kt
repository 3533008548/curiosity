package io.github.curiosity.data.local

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "readings", primaryKeys = ["contentId", "revision"])
internal data class ReadingRow(
    val contentId: String,
    val revision: Int,
    val cardJson: String,
    val exampleId: String,
    val page: String,
    val bookmarked: Boolean,
    @ColumnInfo(defaultValue = "0") val step: Int = 0,
)

@Entity(tableName = "reading_events")
internal data class ReadingEvent(
    @PrimaryKey val eventId: String,
    val schemaVersion: Int,
    val timeMillis: Long,
    val zoneId: String,
    val batchId: String,
    val position: Int,
    val reason: String,
    val origin: String,
    val contentId: String,
    val revision: Int,
    val action: String,
    val exampleId: String,
    val page: String,
    @ColumnInfo(defaultValue = "0") val step: Int = 0,
)

@Entity(tableName = "reading_cursor")
internal data class CursorRow(
    val contentId: String,
    val revision: Int,
    @PrimaryKey val slot: Int = 1,
)

@Dao
internal interface ReaderDao {
    @Query("SELECT * FROM reading_cursor WHERE slot = 1")
    suspend fun cursor(): CursorRow?

    @Upsert
    suspend fun move(cursor: CursorRow)

    @Query("SELECT * FROM readings WHERE contentId = :id AND revision = :revision")
    suspend fun find(id: String, revision: Int): ReadingRow?

    @Insert
    suspend fun insert(row: ReadingRow)

    @Query(
        """UPDATE readings SET exampleId = :example, page = :page, bookmarked = :bookmarked, step = :step
            WHERE contentId = :id AND revision = :revision""",
    )
    suspend fun update(id: String, revision: Int, example: String, page: String, bookmarked: Boolean, step: Int): Int

    @Insert
    suspend fun append(event: ReadingEvent)
}

private val fromTrial = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE readings ADD COLUMN step INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE reading_events ADD COLUMN step INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """CREATE TABLE reading_cursor (contentId TEXT NOT NULL, revision INTEGER NOT NULL,
               slot INTEGER NOT NULL, PRIMARY KEY(slot))""",
        )
        // P0 shipped exactly one card. Keep its revision and never discard its progress or events.
        db.execSQL("INSERT INTO reading_cursor SELECT contentId, revision, 1 FROM readings LIMIT 1")
    }
}

@Entity(tableName = "conversations")
internal data class ConversationRow(@PrimaryKey val anchor: String, val transcript: String)

@Dao
internal interface ConversationDao {
    @Query("SELECT transcript FROM conversations WHERE anchor = :key")
    suspend fun get(key: String): String?

    @Upsert
    suspend fun save(row: ConversationRow)
}

private val fromIssue = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE conversations (anchor TEXT NOT NULL, transcript TEXT NOT NULL, PRIMARY KEY(anchor))")
    }
}

@Database(entities = [ReadingRow::class, ReadingEvent::class, CursorRow::class, ConversationRow::class],
    version = 3, exportSchema = true)
internal abstract class ReaderDatabase : RoomDatabase() {
    abstract fun reader(): ReaderDao
    abstract fun conversations(): ConversationDao

    companion object {
        fun open(context: Context): ReaderDatabase =
            Room.databaseBuilder(context, ReaderDatabase::class.java, "reader.db")
                .addMigrations(fromTrial, fromIssue).build()
    }
}
