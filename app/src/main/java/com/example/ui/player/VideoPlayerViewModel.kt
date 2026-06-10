package com.example.ui.player

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.PlayableVideo
import com.example.data.database.VideoBookmark
import com.example.data.database.VideoDatabase
import com.example.data.repository.VideoRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class VideoPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: VideoRepository

    val allVideos: StateFlow<List<PlayableVideo>>
    
    private val _selectedVideo = MutableStateFlow<PlayableVideo?>(null)
    val selectedVideo: StateFlow<PlayableVideo?> = _selectedVideo.asStateFlow()

    // Flow of bookmarks for the currently selected video
    val bookmarksForSelectedVideo: StateFlow<List<VideoBookmark>> = _selectedVideo
        .flatMapLatest { video ->
            if (video != null) {
                repository.getBookmarksForVideo(video.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    // 0 = FIT, 1 = ZOOM/CROP, 2 = STRETCH, 3 = ORIGINAL
    private val _resizeModeValue = MutableStateFlow(0)
    val resizeModeValue: StateFlow<Int> = _resizeModeValue.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    init {
        val database = VideoDatabase.getDatabase(application)
        repository = VideoRepository(database.videoDao())

        // Fetch videos and auto-prepopulate if database is empty
        viewModelScope.launch {
            repository.checkAndPrepopulateSamples()
        }

        allVideos = repository.allVideos
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

        // Select the first video automatically once list is available
        viewModelScope.launch {
            allVideos.collect { videos ->
                if (videos.isNotEmpty() && _selectedVideo.value == null) {
                    _selectedVideo.value = videos.first()
                }
            }
        }
    }

    fun selectVideo(video: PlayableVideo?) {
        viewModelScope.launch {
            _selectedVideo.value = video
        }
    }

    fun updatePlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
    }

    fun toggleResizeMode() {
        _resizeModeValue.value = (_resizeModeValue.value + 1) % 3
    }

    fun toggleLockedState() {
        _isLocked.value = !_isLocked.value
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun saveLastPosition(positionMs: Long) {
        val currentVideo = _selectedVideo.value ?: return
        viewModelScope.launch {
            val updatedVideo = currentVideo.copy(lastPlayedPositionMs = positionMs)
            repository.updateVideo(updatedVideo)
            // Synchronize active selection
            _selectedVideo.value = updatedVideo
        }
    }

    fun insertCustomVideo(title: String, url: String, format: String) {
        viewModelScope.launch {
            val newVideo = PlayableVideo(
                title = title,
                url = url,
                format = format,
                isCustom = true
            )
            val id = repository.insertVideo(newVideo)
            val savedVideo = newVideo.copy(id = id.toInt())
            // Play newly added video immediately
            selectVideo(savedVideo)
        }
    }

    fun deleteVideo(video: PlayableVideo) {
        viewModelScope.launch {
            repository.deleteVideo(video)
            // If we deleted the active video, pick another one
            if (_selectedVideo.value?.id == video.id) {
                _selectedVideo.value = null
                val remaining = repository.allVideos.first()
                if (remaining.isNotEmpty()) {
                    _selectedVideo.value = remaining.first()
                }
            }
        }
    }

    fun addBookmark(timestampMs: Long, note: String) {
        val currentVideo = _selectedVideo.value ?: return
        viewModelScope.launch {
            val bookmark = VideoBookmark(
                videoId = currentVideo.id,
                timestampMs = timestampMs,
                label = note.ifBlank { "Bookmark @ ${timestampMs / 1000}s" }
            )
            repository.insertBookmark(bookmark)
        }
    }

    fun deleteBookmark(bookmarkId: Int) {
        viewModelScope.launch {
            repository.deleteBookmarkById(bookmarkId)
        }
    }

    // Factory companion inside for simple composition
    companion object {
        fun provideFactory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return VideoPlayerViewModel(application) as T
                }
            }
    }
}
