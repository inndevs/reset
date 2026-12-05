package com.inndevs.reset.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "trackers")
internal data class TrackerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val icon: String,
    val color: String,
    val createdAt: Long,
    val targetAt: Long?,
    val dailyConsumption: Double?,
    val consumptionUnit: String?,
    val dailyCost: String?,
    val currency: String?,
    val sortOrder: Int,
    val archivedAt: Long?,
    val dailyLostTimeNanos: Long?,
)

@Entity(
    tableName = "sessions",
    foreignKeys = [ForeignKey(
        entity = TrackerEntity::class,
        parentColumns = ["id"],
        childColumns = ["trackerId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("trackerId")],
)
internal data class SessionEntity(
    @PrimaryKey val id: String,
    val trackerId: String,
    val startedAt: Long,
    val endedAt: Long?,
    val note: String?,
)

@Entity(
    tableName = "milestones",
    foreignKeys = [ForeignKey(
        entity = TrackerEntity::class,
        parentColumns = ["id"],
        childColumns = ["trackerId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["trackerId", "durationSeconds"], unique = true)],
)
internal data class MilestoneEntity(
    @PrimaryKey val id: String,
    val trackerId: String,
    val durationSeconds: Long,
    val title: String,
)

@Entity(
    tableName = "journal",
    foreignKeys = [ForeignKey(
        entity = TrackerEntity::class,
        parentColumns = ["id"],
        childColumns = ["trackerId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("trackerId")],
)
internal data class JournalEntity(
    @PrimaryKey val id: String,
    val trackerId: String,
    val createdAt: Long,
    val content: String,
)

internal data class TrackerRelations(
    @Embedded val tracker: TrackerEntity,
    @Relation(parentColumn = "id", entityColumn = "trackerId")
    val sessions: List<SessionEntity>,
    @Relation(parentColumn = "id", entityColumn = "trackerId")
    val milestones: List<MilestoneEntity>,
    @Relation(parentColumn = "id", entityColumn = "trackerId")
    val journalEntries: List<JournalEntity>,
)

@Dao
internal interface ResetDao {
    @Transaction
    @Query("SELECT * FROM trackers ORDER BY sortOrder, id")
    fun observeRecords(): Flow<List<TrackerRelations>>

    @Transaction
    @Query("SELECT * FROM trackers ORDER BY sortOrder, id")
    suspend fun records(): List<TrackerRelations>

    @Transaction
    @Query("SELECT * FROM trackers WHERE id = :id")
    suspend fun record(id: String): TrackerRelations?

    @Query("SELECT id FROM trackers ORDER BY sortOrder, id")
    suspend fun orderedIds(): List<String>

    @Query("SELECT id FROM trackers WHERE archivedAt IS NULL")
    suspend fun activeIds(): List<String>

    @Query("SELECT MAX(sortOrder) FROM trackers")
    suspend fun maxSortOrder(): Int?

    @Insert
    suspend fun insertTracker(tracker: TrackerEntity)

    @Insert
    suspend fun insertTrackers(trackers: List<TrackerEntity>)

    @Update
    suspend fun updateTracker(tracker: TrackerEntity)

    @Query("UPDATE trackers SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    @Query("DELETE FROM trackers WHERE id = :id")
    suspend fun deleteTracker(id: String)

    @Query("DELETE FROM trackers")
    suspend fun deleteTrackers()

    @Insert
    suspend fun insertSession(session: SessionEntity)

    @Insert
    suspend fun insertSessions(sessions: List<SessionEntity>)

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Insert
    suspend fun insertMilestones(milestones: List<MilestoneEntity>)

    @Query("DELETE FROM milestones WHERE trackerId = :trackerId")
    suspend fun deleteMilestones(trackerId: String)

    @Insert
    suspend fun insertJournalEntry(entry: JournalEntity)

    @Insert
    suspend fun insertJournal(entries: List<JournalEntity>)

    @Query("DELETE FROM journal WHERE id = :id")
    suspend fun deleteJournalEntry(id: String)
}

@Database(
    entities = [TrackerEntity::class, SessionEntity::class, MilestoneEntity::class, JournalEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class ResetDatabase : RoomDatabase() {
    internal abstract fun dao(): ResetDao

    companion object {
        @Volatile
        private var instance: ResetDatabase? = null

        fun get(context: Context): ResetDatabase = instance ?: synchronized(this) {
            instance ?: open(context, "reset.db").also { instance = it }
        }

        internal fun open(context: Context, databaseName: String): ResetDatabase = Room.databaseBuilder(
            context.applicationContext,
            ResetDatabase::class.java,
            databaseName,
        ).addCallback(object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                // SQLite stores personal notes and tracker names in ordinary tables.
                // Enable zeroing of deleted cells on the write connection.
                if (db.isExecPerConnectionSQLSupported) {
                    db.execPerConnectionSQL("PRAGMA secure_delete = ON", null)
                } else {
                    db.beginTransaction()
                    try {
                        db.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                }
            }
        }).build()
    }
}
