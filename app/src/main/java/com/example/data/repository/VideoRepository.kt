package com.example.data.repository

import com.example.data.database.PlayableVideo
import com.example.data.database.VideoBookmark
import com.example.data.database.VideoDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class VideoRepository(private val videoDao: VideoDao) {

    val allVideos: Flow<List<PlayableVideo>> = videoDao.getAllVideos()

    suspend fun checkAndPrepopulateSamples() {
        val currentVideos = videoDao.getAllVideos().first()
        if (currentVideos.isEmpty()) {
            val sampleVideos = listOf(
                PlayableVideo(
                    title = "HLS: BipBop (Adaptive Streaming)",
                    url = "https://playertest.longtailvideo.com/adaptive/bipbop/bipbop.m3u8",
                    format = "HLS",
                    isCustom = false
                ),
                PlayableVideo(
                    title = "MP4: Big Buck Bunny (Comedy, Animated)",
                    url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                    format = "MP4",
                    isCustom = false
                ),
                PlayableVideo(
                    title = "MP4: Sintel (Fantasy, Action)",
                    url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                    format = "MP4",
                    isCustom = false
                ),
                PlayableVideo(
                    title = "WebM: Volcano Lava (Sci-fi/Nature Clip)",
                    url = "https://upload.wikimedia.org/wikipedia/commons/2/22/Volcano_Lava_Sample.webm",
                    format = "WebM",
                    isCustom = false
                ),
                PlayableVideo(
                    title = "MP4: Tears of Steel (Sci-Fi Trailer)",
                    url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                    format = "MP4",
                    isCustom = false
                )
            )
            for (video in sampleVideos) {
                videoDao.insertVideo(video)
            }
        }
    }

    suspend fun insertVideo(video: PlayableVideo): Long {
        return videoDao.insertVideo(video)
    }

    suspend fun updateVideo(video: PlayableVideo) {
        videoDao.updateVideo(video)
    }

    suspend fun deleteVideo(video: PlayableVideo) {
        videoDao.deleteVideo(video)
    }

    suspend fun deleteVideoById(id: Int) {
        videoDao.deleteVideoById(id)
    }

    suspend fun getVideoById(id: Int): PlayableVideo? {
        return videoDao.getVideoById(id)
    }

    fun getBookmarksForVideo(videoId: Int): Flow<List<VideoBookmark>> {
        return videoDao.getBookmarksForVideo(videoId)
    }

    suspend fun insertBookmark(bookmark: VideoBookmark): Long {
        return videoDao.insertBookmark(bookmark)
    }

    suspend fun deleteBookmarkById(id: Int) {
        videoDao.deleteBookmarkById(id)
    }
}
