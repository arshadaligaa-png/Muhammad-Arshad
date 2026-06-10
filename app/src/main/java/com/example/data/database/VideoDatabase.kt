package com.example.data.database

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playable_videos")
data class PlayableVideo(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val url: String,
    val format: String, // MP4, HLS, WebM, etc.
    val lastPlayedPositionMs: Long = 0,
    val addedTimestamp: Long = System.currentTimeMillis(),
    val isCustom: Boolean = true
)

@Entity(
    tableName = "video_bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = PlayableVideo::class,
            parentColumns = ["id"],
            childColumns = ["videoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["videoId"])]
)
data class VideoBookmark(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val videoId: Int, // foreign key pointing to PlayableVideo.id
    val timestampMs: Long,
    val label: String,
    val createdTimestamp: Long = System.currentTimeMillis()
)

@Dao
interface VideoDao {
    @Query("SELECT * FROM playable_videos ORDER BY addedTimestamp DESC")
    fun getAllVideos(): Flow<List<PlayableVideo>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: PlayableVideo): Long

    @Update
    suspend fun updateVideo(video: PlayableVideo)

    @Delete
    suspend fun deleteVideo(video: PlayableVideo)

    @Query("DELETE FROM playable_videos WHERE id = :id")
    suspend fun deleteVideoById(id: Int)

    @Query("SELECT * FROM playable_videos WHERE id = :id LIMIT 1")
    suspend fun getVideoById(id: Int): PlayableVideo?

    // Bookmarks queries
    @Query("SELECT * FROM video_bookmarks WHERE videoId = :videoId ORDER BY timestampMs ASC")
    fun getBookmarksForVideo(videoId: Int): Flow<List<VideoBookmark>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: VideoBookmark): Long

    @Query("DELETE FROM video_bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Int)
}

@Database(entities = [PlayableVideo::class, VideoBookmark::class], version = 1, exportSchema = false)
abstract class VideoDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao

    companion object {
        @Volatile
        private var INSTANCE: VideoDatabase? = null

        fun getDatabase(context: Context): VideoDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VideoDatabase::class.java,
                    "video_player_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
