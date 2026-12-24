package io.github.curiosity.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "readings", primaryKeys = ["contentId", "revision"])
internal data class ReadingRow(
    val contentId: String,
    val revision: Int,
    val cardJson: String,
    val exampleId: String,
    val page: String,
    val bookmarked: Boolean,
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
)

@Dao
internal interface ReaderDao {
    @Query("SELECT * FROM readings WHERE contentId = :id AND revision = :revision")
    suspend fun find(id: String, revision: Int): ReadingRow?

    @Insert
    suspend fun insert(row: ReadingRow)

    @Query(
        """UPDATE readings SET exampleId = :example, page = :page, bookmarked = :bookmarked
            WHERE contentId = :id AND revision = :revision""",
    )
    suspend fun update(id: String, revision: Int, example: String, page: String, bookmarked: Boolean): Int

    @Insert
    suspend fun append(event: ReadingEvent)
}

@Database(entities = [ReadingRow::class, ReadingEvent::class], version = 1, exportSchema = true)
internal abstract class ReaderDatabase : RoomDatabase() {
    abstract fun reader(): ReaderDao

    companion object {
        fun open(context: Context): ReaderDatabase =
            Room.databaseBuilder(context, ReaderDatabase::class.java, "reader.db").build()
    }
}
