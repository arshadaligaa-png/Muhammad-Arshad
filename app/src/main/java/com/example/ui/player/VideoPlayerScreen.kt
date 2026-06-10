package com.example.ui.player

import android.app.Application
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.database.PlayableVideo
import com.example.data.database.VideoBookmark
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    application: Application,
    viewModel: VideoPlayerViewModel = viewModel(factory = VideoPlayerViewModel.provideFactory(application))
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // ViewModel States
    val videos by viewModel.allVideos.collectAsStateWithLifecycle()
    val selectedVideo by viewModel.selectedVideo.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarksForSelectedVideo.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val resizeModeValue by viewModel.resizeModeValue.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    // Dialog / Input States
    var showAddDialog by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkLabel by remember { mutableStateOf("") }
    var customVideoTitle by remember { mutableStateOf("") }
    var customVideoUrl by remember { mutableStateOf("") }
    var customVideoFormat by remember { mutableStateOf("MP4") }

    // local Player States (synchronized from ExoPlayer natively via interval)
    var currentPosition by remember { mutableStateOf(0L) }
    var videoDuration by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }

    // Instantiate ExoPlayer with context safety
    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    // Release player safely on Dispose
    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    // Sync ExoPlayer state with selected video
    LaunchedEffect(selectedVideo) {
        if (selectedVideo != null) {
            val mediaItem = MediaItem.fromUri(selectedVideo!!.url)
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            if (selectedVideo!!.lastPlayedPositionMs > 0L) {
                exoPlayer.seekTo(selectedVideo!!.lastPlayedPositionMs)
            }
            exoPlayer.playWhenReady = true
        } else {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
    }

    // Sync speed reactive changes
    LaunchedEffect(playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
    }

    // Poll current playback progress, buffering, and duration from Player
    LaunchedEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                videoDuration = exoPlayer.duration.coerceAtLeast(0L)
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)

        while (true) {
            if (exoPlayer.isPlaying) {
                currentPosition = exoPlayer.currentPosition
                videoDuration = exoPlayer.duration.coerceAtLeast(0L)
                // Periodically save the position to DB for persistence bookmarks
                if (currentPosition % 10_000 < 500) { // roughly every 10 seconds
                    viewModel.saveLastPosition(currentPosition)
                }
            }
            delay(150)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        floatingActionButton = {
            if (!isLocked) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = NeonCyan,                     // Sophisticated active purple
                    contentColor = DeepPurpleBtnText,             // Contrast dark violet
                    icon = { Icon(Icons.Default.Add, contentDescription = "Add custom URL", tint = DeepPurpleBtnText) },
                    text = { Text("Add Video", fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .testTag("add_video_fab")
                        .padding(bottom = 8.dp)
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MidnightBg)
        ) {
            // Screen Header title (Sophisticated Dark layout)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (selectedVideo != null) {
                        // Back Icon Button to clear selected video and return to library
                        IconButton(
                            onClick = { viewModel.selectVideo(null) },
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(40.dp)
                                .background(MidnightSurfaceVariant.copy(alpha = 0.4f), shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back to library",
                                tint = SmoothTextPrimary
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(40.dp)
                                .background(MidnightSurfaceVariant.copy(alpha = 0.15f), shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hd,
                                contentDescription = "Core system active icon",
                                tint = NeonCyan
                            )
                        }
                    }

                    Column {
                        Text(
                            text = selectedVideo?.title ?: "VIVID PLAYER",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = SmoothTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedVideo?.let { "${it.format} • Video Decoder • Active" } ?: "Multi-Format Core Player",
                            fontSize = 11.sp,
                            color = SmoothTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Header Right Actions
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedVideo == null) {
                        FormatIndicatorBadge("HLS")
                        FormatIndicatorBadge("MP4")
                        FormatIndicatorBadge("WebM")
                    } else {
                        IconButton(
                            onClick = { /* Could toggle detailed metadata or format options */ },
                            modifier = Modifier
                                .size(40.dp)
                                .background(MidnightSurfaceVariant.copy(alpha = 0.4f), shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                tint = SmoothTextPrimary
                            )
                        }
                    }
                }
            }

            // Top Section - Interactive Player Surface with overlay controllers (aspect ratio 16:9 box)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
                    .clip(UnderlinedRoundedShape)
            ) {
                // Real Android ExoPlayer render block
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = exoPlayer
                            this.useController = false // Disable default overlay so we use custom Compose overlays
                            this.resizeMode = getResizeModeEnum(resizeModeValue)
                        }
                    },
                    update = { playerView ->
                        playerView.resizeMode = getResizeModeEnum(resizeModeValue)
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Buffering visual spinner
                if (isBuffering) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = NeonCyan, strokeWidth = 4.dp)
                    }
                }

                // Custom High-Fidelity Controller Overlay
                PlayerControllerOverlay(
                    selectedVideo = selectedVideo,
                    isPlaying = isPlaying,
                    currentPosition = currentPosition,
                    duration = videoDuration,
                    playbackSpeed = playbackSpeed,
                    resizeModeValue = resizeModeValue,
                    isLocked = isLocked,
                    onPlayPauseToggle = {
                        if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
                    onSeek = { percentage ->
                        val targetMs = (percentage * videoDuration).toLong()
                        exoPlayer.seekTo(targetMs)
                        currentPosition = targetMs
                    },
                    onSkipBack = {
                        val newPos = (exoPlayer.currentPosition - 10000).coerceAtLeast(0)
                        exoPlayer.seekTo(newPos)
                        currentPosition = newPos
                    },
                    onSkipForward = {
                        val newPos = (exoPlayer.currentPosition + 10000).coerceAtMost(videoDuration)
                        exoPlayer.seekTo(newPos)
                        currentPosition = newPos
                    },
                    onSpeedChange = { viewModel.updatePlaybackSpeed(it) },
                    onToggleResize = { viewModel.toggleResizeMode() },
                    onToggleLock = { viewModel.toggleLockedState() },
                    onBookmarkClick = {
                        bookmarkLabel = ""
                        showBookmarkDialog = true
                    }
                )
            }

            // Active Track metadata strip
            selectedVideo?.let { active ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MidnightSurfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = active.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = SmoothTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Format: ${active.format}",
                                fontSize = 11.sp,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = " • ",
                                fontSize = 11.sp,
                                color = SmoothTextSecondary
                            )
                            Text(
                                text = active.url,
                                fontSize = 11.sp,
                                color = SmoothTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (active.lastPlayedPositionMs > 0 && !isLocked) {
                        Button(
                            onClick = {
                                exoPlayer.seekTo(active.lastPlayedPositionMs)
                                currentPosition = active.lastPlayedPositionMs
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentGreen.copy(alpha = 0.2f),
                                contentColor = AccentGreen
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Resume @ ${formatTime(active.lastPlayedPositionMs)}", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Lower Section Tabs: Media Library / Search & Custom Bookmarks
            if (!isLocked) {
                var selectedTabState by remember { mutableStateOf(0) }
                val m3Tabs = listOf("Videos Library", "Timeline Bookmarks")

                TabRow(
                    selectedTabIndex = selectedTabState,
                    containerColor = MidnightSurface, // Matches #2B2930 navigation style
                    contentColor = NeonCyan,          // #D0BCFF active text color
                    indicator = {},                   // Hide baseline indicator to use premium custom bubble indicators
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                ) {
                    m3Tabs.forEachIndexed { idx, title ->
                        val isSelected = selectedTabState == idx
                        Tab(
                            selected = isSelected,
                            onClick = { selectedTabState = idx },
                            text = {
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (isSelected) Color(0xFF4A4458) else Color.Transparent, // Active pill capsule bg-[#4A4458]
                                            shape = RoundedCornerShape(20.dp)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (idx == 0) Icons.Default.VideoLibrary else Icons.Default.Bookmark,
                                            contentDescription = null,
                                            tint = if (isSelected) AccentGreen else SmoothTextSecondary, // text-[#E8DEF8] for active or default muted text
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = title,
                                            color = if (isSelected) AccentGreen else SmoothTextSecondary,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        )
                    }
                }

                when (selectedTabState) {
                    0 -> {
                        // VIDEOS LIBRARY TAB
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            // Search Box
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { viewModel.updateSearchQuery(it) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("video_search_input"),
                                placeholder = { Text("Search player database...", color = SmoothTextSecondary) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search icon", tint = SmoothTextSecondary) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeonCyan,
                                    unfocusedBorderColor = MidnightSurfaceVariant,
                                    focusedContainerColor = MidnightSurface,
                                    unfocusedContainerColor = MidnightSurface
                                ),
                                shape = RoundedCornerShape(8.dp),
                                singleLine = true
                            )

                            // Videos List
                            val filteredVideos = videos.filter {
                                it.title.contains(searchQuery, ignoreCase = true) ||
                                        it.format.contains(searchQuery, ignoreCase = true)
                            }

                            if (filteredVideos.isEmpty()) {
                                EmptyLibraryState()
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp)
                                ) {
                                    items(filteredVideos, key = { it.id }) { video ->
                                        VideoItemRow(
                                            video = video,
                                            isSelected = selectedVideo?.id == video.id,
                                            onSelect = { viewModel.selectVideo(video) },
                                            onDelete = { viewModel.deleteVideo(video) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        // TIMELINE BOOKMARKS
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Timeline Landmarks",
                                    fontSize = 15.sp,
                                    color = SmoothTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )

                                Button(
                                    onClick = {
                                        bookmarkLabel = ""
                                        showBookmarkDialog = true
                                    },
                                    enabled = selectedVideo != null,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentGreen,
                                        contentColor = MidnightBg
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.BookmarkBorder, contentDescription = "Bookmark present timestamp", modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add @ ${formatTime(currentPosition)}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (selectedVideo == null) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Please select or play a video first to view landmarks.", color = SmoothTextSecondary, fontSize = 13.sp)
                                }
                            } else if (bookmarks.isEmpty()) {
                                EmptyBookmarksState()
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 80.dp)
                                ) {
                                    items(bookmarks, key = { it.id }) { bookmark ->
                                        BookmarkRowItem(
                                            bookmark = bookmark,
                                            onSeekToBookmark = {
                                                exoPlayer.seekTo(bookmark.timestampMs)
                                                currentPosition = bookmark.timestampMs
                                            },
                                            onDeleteBookmark = { viewModel.deleteBookmark(bookmark.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // CONTROLS LOCKED IMMERSIVE STATE SPLASH
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Locked layout visual",
                                tint = NeonCyan,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("Immersive Player Mode Active", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SmoothTextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "All outer navigation tabs, lists, and editing tools have been locked. Double-tap the lock icon on the video pane overlay to restore settings.",
                                fontSize = 12.sp,
                                color = SmoothTextSecondary,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Builder Dialog - Add Custom Video
    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    "Insert Custom Media Stream",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = NeonCyan
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customVideoTitle,
                        onValueChange = { customVideoTitle = it },
                        label = { Text("Display Title") },
                        placeholder = { Text("e.g. Nature Wild HLS stream") },
                        modifier = Modifier.fillMaxWidth().testTag("add_video_title_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RoyalBlue,
                            unfocusedBorderColor = MidnightSurfaceVariant
                        )
                    )

                    OutlinedTextField(
                        value = customVideoUrl,
                        onValueChange = { customVideoUrl = it },
                        label = { Text("Absolute Stream / File URL") },
                        placeholder = { Text("https://example.com/stream.m3u8") },
                        modifier = Modifier.fillMaxWidth().testTag("add_video_url_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RoyalBlue,
                            unfocusedBorderColor = MidnightSurfaceVariant
                        )
                    )

                    // Format Picker Row
                    Text("Select Media Format Engine", fontSize = 12.sp, color = SmoothTextSecondary, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("MP4", "HLS", "WebM").forEach { format ->
                            val isSelected = customVideoFormat == format
                            Button(
                                onClick = { customVideoFormat = format },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) RoyalBlue else MidnightSurface,
                                    contentColor = if (isSelected) SmoothTextPrimary else SmoothTextSecondary
                                ),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(format, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (customVideoTitle.isNotBlank() && customVideoUrl.isNotBlank()) {
                            viewModel.insertCustomVideo(
                                customVideoTitle.trim(),
                                customVideoUrl.trim(),
                                customVideoFormat.trim()
                            )
                            showAddDialog = false
                            customVideoTitle = ""
                            customVideoUrl = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                    enabled = customVideoTitle.isNotBlank() && customVideoUrl.isNotBlank(),
                    modifier = Modifier.testTag("add_video_submit_btn")
                ) {
                    Text("Add & Play", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = SmoothTextSecondary)
                }
            },
            containerColor = MidnightSurface,
            textContentColor = SmoothTextPrimary
        )
    }

    // Modal Builder Dialog - Add Bookmark Landmark
    if (showBookmarkDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarkDialog = false },
            title = {
                Text(
                    "Set Landmark Flag",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = AccentGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Mark current time: ${formatTime(currentPosition)}",
                        fontSize = 14.sp,
                        color = SmoothTextPrimary
                    )

                    OutlinedTextField(
                        value = bookmarkLabel,
                        onValueChange = { bookmarkLabel = it },
                        label = { Text("Note / Description") },
                        placeholder = { Text("e.g. Amazing soundtrack starts here") },
                        modifier = Modifier.fillMaxWidth().testTag("add_bookmark_note_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentGreen,
                            unfocusedBorderColor = MidnightSurfaceVariant
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addBookmark(currentPosition, bookmarkLabel.trim())
                        showBookmarkDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = MidnightBg),
                    modifier = Modifier.testTag("add_bookmark_submit_btn")
                ) {
                    Text("Add Landmark", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarkDialog = false }) {
                    Text("Cancel", color = SmoothTextSecondary)
                }
            },
            containerColor = MidnightSurface,
            textContentColor = SmoothTextPrimary
        )
    }
}

// Format indicator badge
@Composable
fun FormatIndicatorBadge(format: String) {
    val color = when (format) {
        "HLS" -> AccentGreen
        "MP4" -> NeonCyan
        "WebM" -> Color(0xFFC084FC) // orchid purple
        else -> SmoothTextSecondary
    }
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), shape = RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = format,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
    }
}

// Empty state placeholders
@Composable
fun EmptyLibraryState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.VideoLibrary, contentDescription = "Camera symbol", tint = MidnightSurfaceVariant, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(8.dp))
        Text("No videos found matching filters.", color = SmoothTextSecondary, fontSize = 13.sp)
    }
}

@Composable
fun EmptyBookmarksState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.BookmarkBorder, contentDescription = "Bookmark logo", tint = MidnightSurfaceVariant, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(8.dp))
        Text("No landmarks bookmarked yet for this video.", color = SmoothTextSecondary, fontSize = 13.sp)
        Text("Save cool timestamps to jump back later!", color = SmoothTextSecondary.copy(alpha = 0.8f), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

// Media Item layout row
@Composable
fun VideoItemRow(
    video: PlayableVideo,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("video_item_${video.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MidnightSurfaceVariant else MidnightSurface
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Custom active visual flag
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            if (isSelected) RoyalBlue.copy(alpha = 0.2f) else MidnightSurfaceVariant,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.PlayArrow else Icons.Default.VideoFile,
                        contentDescription = "Active asset marker icon",
                        tint = if (isSelected) NeonCyan else SmoothTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = video.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) NeonCyan else SmoothTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        FormatIndicatorBadge(video.format)
                    }
                    Text(
                        text = if (video.isCustom) "User Stream • ${video.url}" else "Prepopulated Demo stream",
                        fontSize = 11.sp,
                        color = SmoothTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            if (video.isCustom) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("delete_video_${video.id}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Clean file from DB", tint = CrimsonError.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

// Bookmark Row layout
@Composable
fun BookmarkRowItem(
    bookmark: VideoBookmark,
    onSeekToBookmark: () -> Unit,
    onDeleteBookmark: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSeekToBookmark() }
            .testTag("bookmark_item_${bookmark.id}"),
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(AccentGreen.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = formatTime(bookmark.timestampMs),
                        color = AccentGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = bookmark.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = SmoothTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onDeleteBookmark,
                modifier = Modifier
                    .size(28.dp)
                    .testTag("delete_bookmark_${bookmark.id}")
            ) {
                Icon(Icons.Default.Clear, contentDescription = "Erase landmark", tint = CrimsonError.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
            }
        }
    }
}

// Overlay Panel containing high visual controls
@Composable
fun PlayerControllerOverlay(
    selectedVideo: PlayableVideo?,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    playbackSpeed: Float,
    resizeModeValue: Int,
    isLocked: Boolean,
    onPlayPauseToggle: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onToggleResize: () -> Unit,
    onToggleLock: () -> Unit,
    onBookmarkClick: () -> Unit
) {
    var isVisible by remember { mutableStateOf(true) }
    var speedSliderExpanded by remember { mutableStateOf(false) }

    // Auto fade overlay controls after seconds of stillness
    LaunchedEffect(isVisible, isPlaying) {
        if (isVisible && isPlaying) {
            delay(4000)
            isVisible = false
        }
    }

    // Toggle overlay visibility with gesture
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable { isVisible = !isVisible }
    ) {
        if (isVisible) {
            // Dark vignette backdrop for high contrast controls readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.7f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
            ) {
                if (isLocked) {
                    // LOCKED PANEL SPECIAL OVERLAY
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onToggleLock,
                                modifier = Modifier
                                    .size(54.dp)
                                    .background(Color.Black.copy(alpha = 0.6f), shape = CircleShape)
                                    .testTag("unlock_overlay_btn")
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = "Locked layout touch tag", tint = NeonCyan, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Touch controls locked", color = SmoothTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    // MAIN CONTROLLER OVERLAYS
                    // 1. Top Panel Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedVideo?.title ?: "No Media Selected",
                            color = SmoothTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Bookmark trigger
                            IconButton(
                                onClick = onBookmarkClick,
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), shape = CircleShape)
                                    .testTag("bookmark_overlay_btn")
                            ) {
                                Icon(Icons.Default.BookmarkBorder, contentDescription = "Add landmark flag", tint = AccentGreen, modifier = Modifier.size(18.dp))
                            }

                            // Aspect Ratio switcher
                            IconButton(
                                onClick = onToggleResize,
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), shape = CircleShape)
                                    .testTag("aspect_ratio_btn")
                            ) {
                                Icon(
                                    imageVector = when (resizeModeValue) {
                                        0 -> Icons.Default.AspectRatio
                                        1 -> Icons.Default.Crop32
                                        else -> Icons.Default.Fullscreen
                                    },
                                    contentDescription = "Aspect ratio mode selector icon",
                                    tint = NeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Speed Drawer Expander
                            IconButton(
                                onClick = { speedSliderExpanded = !speedSliderExpanded },
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(
                                        if (speedSliderExpanded) RoyalBlue else Color.Black.copy(alpha = 0.45f),
                                        shape = CircleShape
                                    )
                                    .testTag("speed_panel_btn")
                            ) {
                                Icon(Icons.Default.Speed, contentDescription = "Toggle speed widget dashboard", tint = Color.White, modifier = Modifier.size(18.dp))
                            }

                            // Lock screen option
                            IconButton(
                                onClick = onToggleLock,
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), shape = CircleShape)
                                    .testTag("lock_overlay_btn")
                            ) {
                                Icon(Icons.Default.LockOpen, contentDescription = "Lock controls dashboard", tint = SmoothTextPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Dynamic Slid-out Speed Controller widget
                    AnimatedVisibility(
                        visible = speedSliderExpanded,
                        enter = fadeIn() + slideInVertically { -20 },
                        exit = fadeOut() + slideOutVertically { -20 },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 58.dp, end = 14.dp)
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MidnightSurface.copy(alpha = 0.95f)),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.width(280.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Playback Speed", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = NeonCyan)
                                    Text(
                                        text = String.format("%.2fx", playbackSpeed),
                                        color = SmoothTextPrimary,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                // Preset Speed pill widgets (Sophisticated Dark custom selection grid)
                                val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    presets.forEach { s ->
                                        val active = playbackSpeed == s
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(
                                                    if (active) NeonCyan else Color.Transparent, // Active uses NeonCyan (D0BCFF)
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .then(
                                                    if (!active) {
                                                        Modifier.border(
                                                            width = 1.dp,
                                                            color = MidnightSurfaceVariant, // #49454F border
                                                            shape = RoundedCornerShape(8.dp)
                                                        )
                                                    } else Modifier
                                                )
                                                .clickable { onSpeedChange(s) }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${s}x",
                                                color = if (active) DeepPurpleBtnText else SmoothTextPrimary, // Active uses #381E72, default Off-white
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // Continuous custom Speed Slider (0.25x to 3.00x)
                                Slider(
                                    value = playbackSpeed,
                                    onValueChange = { scale ->
                                        // Round scale to two decimal points
                                        val rounded = (scale * 20).toInt() / 20f
                                        onSpeedChange(rounded.coerceIn(0.25f, 3.0f))
                                    },
                                    valueRange = 0.25f..3.0f,
                                    modifier = Modifier.fillMaxWidth().testTag("speed_slider_input"),
                                    colors = SliderDefaults.colors(
                                        activeTrackColor = NeonCyan,
                                        inactiveTrackColor = MidnightSurfaceVariant,
                                        thumbColor = NeonCyan
                                    )
                                )
                                Text("Fine grain dial: 0.25x - 3.0x", fontSize = 9.sp, color = SmoothTextSecondary, modifier = Modifier.align(Alignment.CenterHorizontally))
                            }
                        }
                    }

                    // 2. Playback Action Hub (Center)
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        // Skip Backward 10 (Sophisticated Dark custom glassmorphic styling)
                        IconButton(
                            onClick = onSkipBack,
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.12f), shape = CircleShape)
                                .testTag("skip_back_btn")
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "Step backward 10s", tint = Color.White, modifier = Modifier.size(24.dp))
                        }

                        // Play/Pause master (Sophisticated Dark custom highlight styling)
                        IconButton(
                            onClick = onPlayPauseToggle,
                            modifier = Modifier
                                .size(72.dp)
                                .background(NeonCyan, shape = CircleShape) // bg-[#D0BCFF]
                                .testTag("play_pause_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause flow" else "Play flow",
                                tint = DeepPurpleBtnText, // text-[#381E72]
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        // Skip Forward 10 (Sophisticated Dark custom glassmorphic styling)
                        IconButton(
                            onClick = onSkipForward,
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.12f), shape = CircleShape)
                                .testTag("skip_forward_btn")
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "Step forward 10s", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }

                    // 3. Slider seeker & timing strip (Bottom)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatTime(currentPosition),
                                color = SmoothTextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )

                            // Display speed info when custom speed is applied
                            if (playbackSpeed != 1.0f) {
                                Text(
                                    text = String.format("Speed: %.2fx", playbackSpeed),
                                    color = NeonCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }

                            Text(
                                text = formatTime(duration),
                                color = SmoothTextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        // Seeker slider track
                        Slider(
                            value = if (duration > 0) currentPosition.toFloat() / duration.toFloat() else 0f,
                            onValueChange = { onSeek(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .testTag("timeline_seeker_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = NeonCyan,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
            }
        }
    }
}

// Utility formatting time String
fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val sec = totalSeconds % 60
    val min = (totalSeconds / 60) % 60
    val hrs = totalSeconds / 3600
    return if (hrs > 0) {
        String.format("%d:%02d:%02d", hrs, min, sec)
    } else {
        String.format("%02d:%02d", min, sec)
    }
}

// Map resize mode enum index correctly
private fun getResizeModeEnum(index: Int): Int {
    return when (index) {
        0 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
}

// Custom shapes
val UnderlinedRoundedShape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
