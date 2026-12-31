package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "dubbing_sessions")
data class DubbingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceType: String,
    val primaryLanguageCode: String,
    val primaryLanguageName: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val segmentCount: Int = 0
)

@Entity(
    tableName = "transcript_segments",
    foreignKeys = [
        ForeignKey(
            entity = DubbingSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class TranscriptSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestampMs: Long,
    val timestampLabel: String,
    val detectedLanguageCode: String,
    val detectedLanguageName: String,
    val originalText: String,
    val hindiText: String
)

data class SessionWithSegments(
    @Embedded val session: DubbingSessionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val segments: List<TranscriptSegmentEntity>
)

@Dao
interface DubbingDao {
    @Query("SELECT * FROM dubbing_sessions ORDER BY createdAtMs DESC")
    fun observeSessions(): Flow<List<DubbingSessionEntity>>

    @Transaction
    @Query("SELECT * FROM dubbing_sessions ORDER BY createdAtMs DESC")
    fun observeSessionsWithSegments(): Flow<List<SessionWithSegments>>

    @Query("SELECT * FROM transcript_segments WHERE sessionId = :sessionId ORDER BY timestampMs ASC, id ASC")
    fun observeSegments(sessionId: Long): Flow<List<TranscriptSegmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: DubbingSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegment(segment: TranscriptSegmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<TranscriptSegmentEntity>)

    @Query(
        """
        UPDATE dubbing_sessions
        SET durationMs = :durationMs,
            segmentCount = :segmentCount,
            primaryLanguageCode = :langCode,
            primaryLanguageName = :langName
        WHERE id = :sessionId
        """
    )
    suspend fun updateSessionSummary(
        sessionId: Long,
        durationMs: Long,
        segmentCount: Int,
        langCode: String,
        langName: String
    )

    @Query("DELETE FROM dubbing_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM dubbing_sessions")
    suspend fun clearAllSessions()
}

@Database(
    entities = [DubbingSessionEntity::class, TranscriptSegmentEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DubbingDatabase : RoomDatabase() {
    abstract fun dubbingDao(): DubbingDao

    companion object {
        @Volatile
        private var instance: DubbingDatabase? = null

        fun getInstance(context: Context): DubbingDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DubbingDatabase::class.java,
                    "live_hindi_dubbing.db"
                ).build().also { instance = it }
            }
        }
    }
}
