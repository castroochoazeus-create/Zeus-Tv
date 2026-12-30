package com.zeus.tv.ui.catalog

import android.content.Context
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import coil.compose.AsyncImage
import com.zeus.tv.R
import com.zeus.tv.data.PlaybackBufferMode
import com.zeus.tv.models.Category
import com.zeus.tv.models.Stream
import com.zeus.tv.player.ZeusRenderersFactory
import com.zeus.tv.repository.MovieDetails
import com.zeus.tv.repository.SeriesEpisode
import com.zeus.tv.repository.XTREAM_SERIES_URL_PREFIX
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val PLAYBACK_START_TIMEOUT_MS = 15_000L
private const val LIVE_BUFFERING_TIMEOUT_MS = 25_000L
private const val LIVE_FREEZE_TIMEOUT_MS = 12_000L
private const val MAX_RECONNECT_DELAY_MS = 8_000L
private const val MAX_BACKOFF_STEP = 4

private fun reconnectDelayMs(retryCount: Int): Long {
    if (retryCount <= 0) return 0L
    val shift = (retryCount - 1).coerceAtMost(MAX_BACKOFF_STEP)
    return (1_000L shl shift).coerceAtMost(MAX_RECONNECT_DELAY_MS)
}

private suspend fun awaitStarted(lifecycle: Lifecycle) {
    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
    suspendCancellableCoroutine<Unit> { continuation ->
        val observer = object : LifecycleEventObserver {
            override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                when {
                    lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> {
                        lifecycle.removeObserver(this)
                        continuation.resumeWith(Result.success(Unit))
                    }
                    event == Lifecycle.Event.ON_DESTROY -> {
                        lifecycle.removeObserver(this)
                        continuation.cancel()
                    }
                }
            }
        }
        lifecycle.addObserver(observer)
        continuation.invokeOnCancellation { lifecycle.removeObserver(observer) }
    }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
private fun createPlaybackDataSourceFactory(
    context: Context,
    userAgent: String,
): DefaultDataSource.Factory = DefaultDataSource.Factory(
    context,
    DefaultHttpDataSource.Factory()
        .setUserAgent(userAgent)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)
        .setAllowCrossProtocolRedirects(true),
)

private fun formatPlaybackTime(positionMs: Long): String {
    val totalSeconds = positionMs.coerceAtLeast(0L) / 1_000L
    val seconds = (totalSeconds % 60L).toString().padStart(2, '0')
    val minutes = totalSeconds / 60L
    return if (minutes >= 60L) {
        "${minutes / 60L}:${(minutes % 60L).toString().padStart(2, '0')}:$seconds"
    } else {
        "$minutes:$seconds"
    }
}

private fun formatRating(rating: Float?): String? {
    if (rating == null || rating.isNaN() || rating.isInfinite() || rating <= 0f) return null
    return try { "%.1f".format(Locale.US, rating) } catch (_: Exception) { null }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
internal fun createMediaPlayer(
    context: Context,
    userAgent: String,
    bufferMode: PlaybackBufferMode,
    isLive: Boolean = false
): ExoPlayer {
    val dataSourceFactory = createPlaybackDataSourceFactory(context, userAgent)
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            bufferMode.minimumBufferMs.coerceAtLeast(15_000),
            bufferMode.maximumBufferMs.coerceAtLeast(50_000),
            if (isLive) bufferMode.bufferForPlaybackMs.coerceAtLeast(4_000) else bufferMode.bufferForPlaybackMs,
            if (isLive) bufferMode.bufferForPlaybackAfterRebufferMs.coerceAtLeast(8_000) else bufferMode.bufferForPlaybackAfterRebufferMs
        )
        .setPrioritizeTimeOverSizeThresholds(isLive)
        .build()
    return ExoPlayer.Builder(context)
        .setRenderersFactory(ZeusRenderersFactory(context))
        .setLoadControl(loadControl)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            volume = 1.0f
        }
}

@Composable
internal fun PausePlayerInBackground(player: ExoPlayer?) {
    if (player == null) return
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        var resumeOnStart = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    resumeOnStart = player.playWhenReady || player.isPlaying
                    player.pause()
                }
                Lifecycle.Event.ON_START -> {
                    if (resumeOnStart) {
                        resumeOnStart = false
                        player.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
fun StreamPlaybackScreen(
    stream: Stream,
    streams: List<Stream>,
    categories: List<Category> = emptyList(),
    userAgent: String,
    bufferMode: PlaybackBufferMode,
    onBack: () -> Unit,
    onStreamSelected: (Stream) -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var retryCount by remember(stream.streamId) { mutableIntStateOf(0) }
    var playbackAttempt by remember(stream.streamId) { mutableIntStateOf(0) }
    var reconnectPending by remember(stream.streamId) { mutableStateOf(false) }
    var isBuffering by remember(stream.streamId) { mutableStateOf(true) }
    var hasSignal by remember(stream.streamId) { mutableStateOf(false) }
    var showNoSignal by remember(stream.streamId) { mutableStateOf(false) }
    var showChannelList by remember(stream.streamId) { mutableStateOf(false) }
    var showCategoryList by remember(stream.streamId) { mutableStateOf(false) }
    var selectedCategoryId by remember(stream.streamId) { mutableStateOf<Long?>(stream.categoryId.takeIf { it != 0L }) }
    var lastInteractionTime by remember(stream.streamId) { mutableLongStateOf(System.currentTimeMillis()) }

    fun resetInactivityTimer() {
        lastInteractionTime = System.currentTimeMillis()
    }

    val channelListState = rememberLazyListState()
    val categoryListState = rememberLazyListState()

    val rootFocusRequester = remember { FocusRequester() }
    val firstChannelFocusRequester = remember { FocusRequester() }
    val firstCategoryFocusRequester = remember { FocusRequester() }

    val liveCategoryIds = remember(streams) {
        streams.map(Stream::categoryId).toSet()
    }

    val displayCategories = remember(categories, streams, liveCategoryIds) {
        val matchingCategories = categories.filter { it.categoryId in liveCategoryIds }
        if (matchingCategories.isNotEmpty()) {
            matchingCategories
        } else {
            val presentCategoryIds = streams.map(Stream::categoryId).distinct()
            presentCategoryIds.mapIndexed { idx, catId ->
                Category(
                    categoryId = catId,
                    profileId = stream.profileId,
                    name = if (catId == 0L) "General" else "Categoría ${idx + 1}",
                    order = idx
                )
            }
        }
    }

    val activeCategoryStreams = remember(streams, selectedCategoryId) {
        if (selectedCategoryId != null) {
            streams.filter { it.categoryId == selectedCategoryId }
        } else {
            streams
        }
    }

    val currentChannelIndex = remember(activeCategoryStreams, stream.streamId) {
        activeCategoryStreams.indexOfFirst { it.streamId == stream.streamId }.coerceAtLeast(0)
    }

    val currentCategoryIndex = remember(displayCategories, selectedCategoryId) {
        displayCategories.indexOfFirst { it.categoryId == selectedCategoryId }.coerceAtLeast(0)
    }

    val player = remember(context, stream.streamUrl, userAgent, bufferMode) {
        createMediaPlayer(context, userAgent, bufferMode, isLive = true)
    }
    PausePlayerInBackground(player)

    BackHandler(enabled = showChannelList) {
        if (showCategoryList) {
            showCategoryList = false
            firstChannelFocusRequester.requestFocus()
        } else {
            showChannelList = false
        }
    }
    BackHandler(enabled = !showChannelList) {
        onBack()
    }

    fun retryPlayback() {
        retryCount = 0
        reconnectPending = false
        hasSignal = false
        isBuffering = true
        showNoSignal = false
        playbackAttempt++
    }

    fun scheduleReconnect() {
        if (reconnectPending) return
        reconnectPending = true
        retryCount = (retryCount + 1).coerceAtMost(6)
        hasSignal = false
        isBuffering = true
        if (retryCount >= 2) {
            showNoSignal = true
        }
        playbackAttempt++
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (!showNoSignal) isBuffering = true
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        scheduleReconnect()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    retryCount = 0
                    hasSignal = true
                    isBuffering = false
                    showNoSignal = false
                }
            }

            override fun onRenderedFirstFrame() {
                retryCount = 0
                hasSignal = true
                isBuffering = false
                showNoSignal = false
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                scheduleReconnect()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, stream.streamUrl, playbackAttempt) {
        val url = stream.streamUrl
        if (url.isBlank() || url.startsWith(XTREAM_SERIES_URL_PREFIX)) {
            reconnectPending = false
            hasSignal = false
            isBuffering = false
            showNoSignal = true
            return@LaunchedEffect
        }
        if (playbackAttempt > 0) {
            delay(reconnectDelayMs(retryCount))
        }
        awaitStarted(lifecycle)
        try {
            player.stop()
            player.clearMediaItems()
            val mediaItem = MediaItem.Builder()
                .setUri(url)
                .apply {
                    if (stream.isLive) {
                        setLiveConfiguration(
                            MediaItem.LiveConfiguration.Builder()
                                .setTargetOffsetMs(3_000L)
                                .setMinPlaybackSpeed(0.95f)
                                .setMaxPlaybackSpeed(1.05f)
                                .build()
                        )
                    }
                }
                .build()
            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = true
            player.play()
            reconnectPending = false
        } catch (_: Exception) {
            reconnectPending = false
            scheduleReconnect()
        }
    }

    LaunchedEffect(player, stream.streamUrl, playbackAttempt) {
        val url = stream.streamUrl
        if (url.isBlank() || url.startsWith(XTREAM_SERIES_URL_PREFIX)) return@LaunchedEffect
        if (playbackAttempt > 0) {
            delay(reconnectDelayMs(retryCount))
        }
        delay(PLAYBACK_START_TIMEOUT_MS)
        if (!hasSignal && !reconnectPending) {
            isBuffering = false
            showNoSignal = true
        }
    }

    LaunchedEffect(player, stream.streamUrl) {
        val url = stream.streamUrl
        if (url.isBlank() || url.startsWith(XTREAM_SERIES_URL_PREFIX)) return@LaunchedEffect
        var previousState = player.playbackState
        var lastPosition = player.currentPosition
        var lastProgressAt = SystemClock.elapsedRealtime()
        var bufferingSince = if (previousState == Player.STATE_BUFFERING) lastProgressAt else null
        while (true) {
            delay(2.seconds)
            val now = SystemClock.elapsedRealtime()
            if (!player.playWhenReady || reconnectPending) {
                previousState = player.playbackState
                lastPosition = player.currentPosition
                lastProgressAt = now
                bufferingSince = null
                continue
            }
            if (player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                lastPosition = player.currentPosition
                lastProgressAt = now
                bufferingSince = null
                previousState = player.playbackState
                continue
            }
            val state = player.playbackState
            val position = player.currentPosition
            when (state) {
                Player.STATE_BUFFERING -> {
                    val startedAt = bufferingSince
                    if (previousState != Player.STATE_BUFFERING || startedAt == null) {
                        bufferingSince = now
                    } else if (now - startedAt >= LIVE_BUFFERING_TIMEOUT_MS) {
                        bufferingSince = null
                        scheduleReconnect()
                    }
                }
                Player.STATE_READY -> {
                    bufferingSince = null
                    if (previousState != Player.STATE_READY) {
                        lastPosition = position
                        lastProgressAt = now
                    } else if (position != lastPosition) {
                        lastPosition = position
                        lastProgressAt = now
                    } else if (now - lastProgressAt >= LIVE_FREEZE_TIMEOUT_MS) {
                        lastProgressAt = now
                        scheduleReconnect()
                    }
                }
                else -> {
                    bufferingSince = null
                    lastPosition = position
                    lastProgressAt = now
                }
            }
            previousState = state
        }
    }

    LaunchedEffect(showChannelList) {
        if (showChannelList) {
            if (currentChannelIndex >= 0 && currentChannelIndex < activeCategoryStreams.size) {
                channelListState.scrollToItem(currentChannelIndex)
            }
            delay(100)
            firstChannelFocusRequester.requestFocus()
        } else {
            rootFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(showCategoryList) {
        if (showCategoryList) {
            if (currentCategoryIndex >= 0 && currentCategoryIndex < displayCategories.size) {
                categoryListState.scrollToItem(currentCategoryIndex)
            }
            delay(100)
            firstCategoryFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(showChannelList, showCategoryList, lastInteractionTime) {
        if (showChannelList) {
            delay(6.seconds)
            showChannelList = false
            showCategoryList = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    resetInactivityTimer()
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter -> {
                            when {
                                showNoSignal && !showChannelList -> {
                                    retryPlayback()
                                    true
                                }
                                !showChannelList -> {
                                    showChannelList = true
                                    true
                                }
                                else -> false
                            }
                        }
                        Key.DirectionLeft -> {
                            when {
                                showNoSignal && !showChannelList -> {
                                    showChannelList = true
                                    true
                                }
                                showChannelList && !showCategoryList -> {
                                    showCategoryList = true
                                    true
                                }
                                else -> false
                            }
                        }
                        Key.Back, Key.Escape -> {
                            if (showCategoryList) {
                                showCategoryList = false
                                firstChannelFocusRequester.requestFocus()
                                true
                            } else if (showChannelList) {
                                showChannelList = false
                                true
                            } else {
                                onBack()
                                true
                            }
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                createPlayerView(viewContext, player, showControls = false)
            },
            update = {
                it.player = player
                it.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            },
            onRelease = {
                it.player = null
            }
        )

        if ((!hasSignal || isBuffering) && !showNoSignal) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(44.dp),
                        color = Color(0xFF38BDF8),
                        strokeWidth = 3.dp
                    )
                    if (!hasSignal) {
                        Text(
                            text = stream.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                        Text(
                            text = "Cargando canal…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }

        if (showNoSignal) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0B0E14), Color(0xFF111827))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_tv),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(Color(0xFF475569)),
                        modifier = Modifier.size(72.dp)
                    )
                    Text(
                        text = "Sin señal",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = stream.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFCBD5E1),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "El canal no responde o no tiene señal en este momento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF161C27))
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OK  Reintentar",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF38BDF8)
                        )
                        Text(
                            text = "◄  Canales",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }

        if (showChannelList) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .align(Alignment.CenterStart)
            ) {
                if (showCategoryList) {
                    Surface(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(220.dp),
                        color = Color(0xAA080B10),
                        shadowElevation = 10.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 16.dp, horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Categorías",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = "${displayCategories.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            LazyColumn(
                                state = categoryListState,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                itemsIndexed(displayCategories, key = { _, cat -> cat.categoryId }) { idx, category ->
                                    val isCatSelected = category.categoryId == selectedCategoryId
                                    val isFocusTarget = idx == currentCategoryIndex
                                    CategoryDrawerItem(
                                        modifier = if (isFocusTarget) Modifier.focusRequester(firstCategoryFocusRequester) else Modifier,
                                        category = category,
                                        isSelected = isCatSelected,
                                        onFocused = {
                                            resetInactivityTimer()
                                            selectedCategoryId = category.categoryId
                                        },
                                        onRightPress = {
                                            resetInactivityTimer()
                                            firstChannelFocusRequester.requestFocus()
                                        },
                                        onClick = {
                                            resetInactivityTimer()
                                            selectedCategoryId = category.categoryId
                                            firstChannelFocusRequester.requestFocus()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(280.dp),
                    color = Color(0x990D121D),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val headerTitle = displayCategories.firstOrNull { it.categoryId == selectedCategoryId }?.name ?: "Canales"

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${activeCategoryStreams.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF64748B)
                            )
                        }

                        LazyColumn(
                            state = channelListState,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            itemsIndexed(activeCategoryStreams, key = { _, s -> s.streamId }) { index, channel ->
                                val isChannelPlaying = channel.streamId == stream.streamId
                                val isFocusTarget = index == currentChannelIndex
                                FloatingChannelCard(
                                    modifier = if (isFocusTarget) Modifier.focusRequester(firstChannelFocusRequester) else Modifier,
                                    channel = channel,
                                    indexNumber = index + 1,
                                    isCurrent = isChannelPlaying,
                                    onFocused = {
                                        resetInactivityTimer()
                                    },
                                    onLeftPress = {
                                        resetInactivityTimer()
                                        if (!showCategoryList) {
                                            showCategoryList = true
                                        }
                                        firstCategoryFocusRequester.requestFocus()
                                    },
                                    onClick = {
                                        showChannelList = false
                                        showCategoryList = false
                                        onStreamSelected(channel)
                                    }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF161C27))
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showCategoryList) "◄ Flecha der. a canales" else "◄ Flecha izq. a categorías",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = Color(0xFF94A3B8),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDrawerItem(
    modifier: Modifier = Modifier,
    category: Category,
    isSelected: Boolean,
    onFocused: () -> Unit,
    onRightPress: () -> Unit,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = when {
        isFocused -> Color(0xFF1E6AFF)
        isSelected -> Color(0x441E6AFF)
        else -> Color.Transparent
    }

    val border = if (isFocused) {
        Modifier.border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(8.dp))
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .then(border)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) {
                    onFocused()
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    onRightPress()
                    true
                } else {
                    false
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = category.name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Normal,
                fontSize = 13.sp
            ),
            color = if (isSelected || isFocused) Color.White else Color(0xFF94A3B8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FloatingChannelCard(
    modifier: Modifier = Modifier,
    channel: Stream,
    indexNumber: Int,
    isCurrent: Boolean,
    onFocused: () -> Unit,
    onLeftPress: () -> Unit,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = when {
        isFocused -> Color(0xFF1E6AFF)
        isCurrent -> Color(0x331E6AFF)
        else -> Color.Transparent
    }

    val border = if (isFocused) {
        Modifier.border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(8.dp))
    } else if (isCurrent) {
        Modifier.border(1.dp, Color(0xFF1E6AFF), RoundedCornerShape(8.dp))
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .then(border)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) {
                    onFocused()
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onLeftPress()
                    true
                } else {
                    false
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!channel.logo.isNullOrBlank() || !channel.thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logo ?: channel.thumbnail,
                    contentDescription = null,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    contentScale = ContentScale.Fit
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$indexNumber",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = "$indexNumber  ${channel.title}",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isCurrent || isFocused) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
fun MediaDetailsScreen(
    stream: Stream,
    episodes: List<SeriesEpisode>,
    isLoadingEpisodes: Boolean,
    episodeError: String?,
    movieDetails: MovieDetails?,
    isLoadingMovieDetails: Boolean,
    movieDetailsError: String?,
    relatedStreams: List<Stream>,
    isFavorite: Boolean,
    userAgent: String,
    bufferMode: PlaybackBufferMode,
    onBack: () -> Unit,
    onRetryEpisodes: () -> Unit,
    onRetryMovieDetails: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onRelatedSelected: (Stream) -> Unit
) {
    val context = LocalContext.current
    val playbackProgressPreferences = remember(context.applicationContext) {
        context.applicationContext.getSharedPreferences("zeus_tv_playback_progress", Context.MODE_PRIVATE)
    }
    val progressKey = "profile_${stream.profileId}_stream_${stream.streamId}"
    val lastPlaybackKey = "${progressKey}_last_playback"
    fun positionKey(playbackId: Long) = "${progressKey}_position_$playbackId"

    val isXtreamSeries = stream.isSeries && (episodes.isNotEmpty() || isLoadingEpisodes || episodeError != null || stream.streamUrl.startsWith(XTREAM_SERIES_URL_PREFIX))
    var selectedEpisode by remember(stream.streamId) { mutableStateOf<SeriesEpisode?>(null) }
    var selectedSeason by rememberSaveable(stream.streamId) { mutableStateOf<Int?>(null) }
    var isFullscreen by rememberSaveable(stream.streamId) { mutableStateOf(false) }
    var isPlaying by remember(stream.streamId) { mutableStateOf(false) }
    var isPlayRequested by remember(stream.streamId) { mutableStateOf(false) }
    var isBuffering by remember(stream.streamId) { mutableStateOf(false) }
    var hasUserStartedPlayback by remember(stream.streamId) { mutableStateOf(false) }
    var shouldAutoPlaySelectedEpisode by remember(stream.streamId) { mutableStateOf(false) }
    var hasRenderedMiniFrame by remember(stream.streamId) { mutableStateOf(false) }
    var hasRenderedFullscreenFrame by remember(stream.streamId) { mutableStateOf(false) }
    var playbackError by remember(stream.streamId) { mutableStateOf<String?>(null) }
    var retryCount by remember(stream.streamId, selectedEpisode?.stream?.streamId) { mutableIntStateOf(0) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showSeasonMenu by remember { mutableStateOf(false) }
    var fullscreenControlsVisible by remember(stream.streamId) { mutableStateOf(false) }
    var fullscreenControlsActivity by remember(stream.streamId) { mutableStateOf(0) }
    var fullscreenSeekBarVisible by remember(stream.streamId) { mutableStateOf(false) }
    var fullscreenSeekBarActivity by remember(stream.streamId) { mutableIntStateOf(0) }
    var playbackPositionMs by remember(stream.streamId) { mutableLongStateOf(0L) }
    var playbackDurationMs by remember(stream.streamId) { mutableLongStateOf(0L) }
    var isFullscreenActionFocused by remember(stream.streamId) { mutableStateOf(false) }
    var fullscreenResizeMode by remember(stream.streamId) {
        mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    }
    val fullscreenFocusRequester = remember(stream.streamId) { FocusRequester() }
    val fullscreenOptionsFocusRequester = remember(stream.streamId) { FocusRequester() }
    val fullscreenEpisodeFocusRequester = remember(stream.streamId) { FocusRequester() }

    val seasons = remember(episodes) { episodes.map(SeriesEpisode::seasonNumber).distinct().sorted() }
    val player = remember(context, stream.streamId, userAgent, bufferMode) {
        createMediaPlayer(context, userAgent, bufferMode)
    }
    PausePlayerInBackground(player)
    val miniPlayerViewHolder = remember { PlayerViewHolder() }
    val fullscreenPlayerViewHolder = remember { PlayerViewHolder() }

    val currentPlayback = if (stream.isSeries) selectedEpisode?.stream ?: episodes.firstOrNull()?.stream else stream
    val streamPosterUrl = stream.thumbnail ?: stream.logo
    val detailPosterUrl = if (stream.isSeries) null else movieDetails?.poster
    val fullscreenPosterUrl = detailPosterUrl ?: streamPosterUrl
    val fullscreenTitle = currentPlayback?.title?.takeIf(String::isNotBlank) ?: stream.title
    val visibleEpisodes = remember(episodes, selectedSeason) {
        episodes.filter { it.seasonNumber == selectedSeason }
            .distinctBy { it.stream.streamId }
    }
    val safeRelatedStreams = remember(relatedStreams) {
        relatedStreams.distinctBy { it.streamId }
    }
    val latestCurrentPlayback by rememberUpdatedState(currentPlayback)

    fun savePlaybackProgress(commit: Boolean = false) {
        val playback = latestCurrentPlayback ?: return
        if (!hasUserStartedPlayback || player.playbackState == Player.STATE_IDLE) return

        val position = player.currentPosition
        playbackProgressPreferences.edit(commit = commit) {
            putLong(lastPlaybackKey, playback.streamId)
            if (position > 0L) putLong(positionKey(playback.streamId), position)
        }
    }

    val savePlaybackProgressOnStop by rememberUpdatedState(newValue = {
        savePlaybackProgress(commit = true)
    })
    val playbackLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(playbackLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                savePlaybackProgressOnStop()
            }
        }
        playbackLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            playbackLifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun revealFullscreenControls() {
        fullscreenSeekBarVisible = false
        fullscreenControlsVisible = true
        fullscreenControlsActivity += 1
    }

    fun seekBy(offsetMs: Long) {
        fullscreenControlsVisible = false
        fullscreenSeekBarVisible = true
        fullscreenSeekBarActivity += 1
        if (!hasUserStartedPlayback || player.playbackState == Player.STATE_IDLE) return

        val targetPosition = (player.currentPosition.coerceAtLeast(0L) + offsetMs).coerceAtLeast(0L)
        val duration = player.duration
        val seekPosition = if (duration > 0L) targetPosition.coerceAtMost(duration) else targetPosition
        player.seekTo(seekPosition)
        playbackPositionMs = seekPosition
    }

    LaunchedEffect(episodes, seasons) {
        val savedEpisodeId = playbackProgressPreferences.getLong(lastPlaybackKey, Long.MIN_VALUE)
        val savedEpisode = episodes.firstOrNull { it.stream.streamId == savedEpisodeId }
        val defaultSeason = savedEpisode?.seasonNumber ?: selectedSeason ?: seasons.firstOrNull()
        if (defaultSeason != null && selectedSeason != defaultSeason) {
            selectedSeason = defaultSeason
        }
        if (episodes.isNotEmpty() && selectedEpisode == null) {
            selectedEpisode = savedEpisode
                ?: episodes.firstOrNull { it.seasonNumber == defaultSeason }
                ?: episodes.firstOrNull()
        }
    }

    LaunchedEffect(player, currentPlayback?.streamId) {
        if (currentPlayback != null) {
            while (true) {
                delay(5.seconds)
                savePlaybackProgress()
            }
        }
    }

    LaunchedEffect(isFullscreen, fullscreenControlsVisible) {
        if (isFullscreen) {
            if (fullscreenControlsVisible) {
                if (stream.isSeries && visibleEpisodes.isNotEmpty()) {
                    fullscreenEpisodeFocusRequester.requestFocus()
                } else {
                    fullscreenOptionsFocusRequester.requestFocus()
                }
            } else {
                fullscreenFocusRequester.requestFocus()
            }
        }
    }

    LaunchedEffect(
        isFullscreen,
        fullscreenControlsVisible,
        fullscreenControlsActivity
    ) {
        if (isFullscreen && fullscreenControlsVisible) {
            delay(5.seconds)
            fullscreenControlsVisible = false
        }
    }

    LaunchedEffect(player, isFullscreen, currentPlayback?.streamId) {
        if (isFullscreen) {
            while (true) {
                playbackPositionMs = player.currentPosition.coerceAtLeast(0L)
                playbackDurationMs = player.duration.takeIf { it > 0L } ?: 0L
                delay(500.milliseconds)
            }
        } else {
            fullscreenSeekBarVisible = false
        }
    }

    LaunchedEffect(isFullscreen, fullscreenSeekBarVisible, fullscreenSeekBarActivity) {
        if (isFullscreen && fullscreenSeekBarVisible) {
            delay(5.seconds)
            fullscreenSeekBarVisible = false
        }
    }

    fun preparePlayback(playback: Stream) {
        player.setMediaItem(MediaItem.fromUri(playback.streamUrl))
        player.prepare()
        val savedPosition = playbackProgressPreferences.getLong(positionKey(playback.streamId), 0L)
        if (savedPosition > 0L) player.seekTo(savedPosition)
        hasRenderedMiniFrame = false
        hasRenderedFullscreenFrame = false
    }

    LaunchedEffect(isFullscreen, currentPlayback?.streamId) {
        if (!isFullscreen && currentPlayback != null) {
            val url = currentPlayback.streamUrl
            if (url.isNotBlank() && !url.startsWith(XTREAM_SERIES_URL_PREFIX)) {
                try {
                    val hasPrepared = player.mediaItemCount > 0 && player.playbackState != Player.STATE_IDLE
                    if (!hasPrepared) {
                        preparePlayback(currentPlayback)
                    }
                    if (!player.isPlaying) {
                        hasUserStartedPlayback = true
                        player.playWhenReady = true
                        player.play()
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun startPlayback() {
        val playback = if (stream.isSeries) selectedEpisode?.stream ?: episodes.firstOrNull()?.stream else stream
        if (playback == null) return
        val url = playback.streamUrl
        if (url.isBlank() || url.startsWith(XTREAM_SERIES_URL_PREFIX)) {
            val firstEp = episodes.firstOrNull()
            if (firstEp != null && selectedEpisode == null) {
                selectedEpisode = firstEp
                startPlayback()
            }
            return
        }
        playbackError = null
        try {
            val hasPreparedMedia =
                player.mediaItemCount > 0 && player.playbackState != Player.STATE_IDLE
            if (!hasPreparedMedia) {
                preparePlayback(playback)
            } else if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0)
                playbackProgressPreferences.edit {
                    putLong(positionKey(playback.streamId), 0L)
                }
                hasRenderedMiniFrame = false
                hasRenderedFullscreenFrame = false
            }
            hasUserStartedPlayback = true
            isBuffering =
                !hasPreparedMedia ||
                    player.playbackState == Player.STATE_BUFFERING ||
                    player.playbackState == Player.STATE_ENDED
            isPlayRequested = true
            player.playWhenReady = true
            player.play()
        } catch (_: Exception) {
            isPlayRequested = false
            isBuffering = false
            playbackError = "No se pudo reproducir este contenido."
        }
    }

    LaunchedEffect(player, currentPlayback?.streamId) {
        playbackError = null
        isPlaying = false
        isPlayRequested = false
        isBuffering = false
        hasUserStartedPlayback = false
        hasRenderedMiniFrame = false
        hasRenderedFullscreenFrame = false
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        val playback = currentPlayback
        val url = playback?.streamUrl.orEmpty()
        if (playback != null && url.isNotBlank() && !url.startsWith(XTREAM_SERIES_URL_PREFIX)) {
            try {
                preparePlayback(playback)
            } catch (_: Exception) {
                playbackError = "No se pudo reproducir este contenido."
            }
        }
        if (shouldAutoPlaySelectedEpisode || isFullscreen) {
            shouldAutoPlaySelectedEpisode = false
            startPlayback()
        }
    }

    fun togglePlayback() {
        if (player.playWhenReady || player.isPlaying) {
            isPlayRequested = false
            isBuffering = false
            player.pause()
            return
        }

        if (
            hasUserStartedPlayback &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        ) {
            playbackError = null
            isPlayRequested = true
            isBuffering = player.playbackState == Player.STATE_BUFFERING
            player.playWhenReady = true
            player.play()
        } else {
            startPlayback()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                isPlayRequested = playWhenReady
                if (!playWhenReady) isBuffering = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING && player.playWhenReady
                if (playbackState == Player.STATE_ENDED) {
                    isPlayRequested = false
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) isBuffering = false
            }

            override fun onRenderedFirstFrame() {
                val renderedInFullscreen = isFullscreen
                val viewHolder = if (renderedInFullscreen) fullscreenPlayerViewHolder else miniPlayerViewHolder
                val playerView = viewHolder.view ?: return
                playerView.post {
                    if (isFullscreen != renderedInFullscreen || viewHolder.view !== playerView) return@post
                    val shutter = playerView.findViewById<View>(androidx.media3.ui.R.id.exo_shutter)
                    val hasRenderedFrame = shutter == null || shutter.visibility != View.VISIBLE
                    if (renderedInFullscreen) {
                        hasRenderedFullscreenFrame = hasRenderedFrame
                    } else {
                        hasRenderedMiniFrame = hasRenderedFrame
                    }
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (!hasUserStartedPlayback) {
                    isBuffering = false
                    return
                }
                if (retryCount < 2) {
                    retryCount++
                    player.prepare()
                    player.play()
                } else {
                    playbackError = error.message ?: "No se pudo reproducir este contenido."
                    isPlaying = false
                    isPlayRequested = false
                    isBuffering = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            savePlaybackProgress(commit = true)
            player.removeListener(listener)
            player.release()
        }
    }

    BackHandler {
        if (isFullscreen) {
            hasRenderedMiniFrame = false
            isFullscreen = false
        } else {
            onBack()
        }
    }

    if (isFullscreen) {
        Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .focusRequester(fullscreenFocusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionDown -> {
                                if (fullscreenControlsVisible && isFullscreenActionFocused) {
                                    false
                                } else {
                                    revealFullscreenControls()
                                    true
                                }
                            }
                            Key.DirectionCenter, Key.Enter -> {
                                if (isFullscreenActionFocused) {
                                    revealFullscreenControls()
                                    false
                                } else {
                                    togglePlayback()
                                    true
                                }
                            }
                            Key.DirectionLeft -> {
                                if (fullscreenControlsVisible && isFullscreenActionFocused) {
                                    revealFullscreenControls()
                                    false
                                } else {
                                    seekBy(-10_000L)
                                    true
                                }
                            }
                            Key.DirectionRight -> {
                                if (fullscreenControlsVisible && isFullscreenActionFocused) {
                                    revealFullscreenControls()
                                    false
                                } else {
                                    seekBy(10_000L)
                                    true
                                }
                            }
                            Key.DirectionUp -> {
                                if (fullscreenControlsVisible) revealFullscreenControls()
                                false
                            }
                            else -> false
                        }
                    }
                    .focusable()
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        createPlayerView(viewContext, player, showControls = false).also {
                            fullscreenPlayerViewHolder.view = it
                        }
                    },
                    update = {
                        it.player = player
                        it.resizeMode = fullscreenResizeMode
                    },
                    onRelease = {
                        if (fullscreenPlayerViewHolder.view === it) {
                            fullscreenPlayerViewHolder.view = null
                        }
                        it.player = null
                    }
                )

                if (currentPlayback != null && !hasRenderedFullscreenFrame) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0B0E14)),
                        contentAlignment = Alignment.Center
                    ) {
                        LayeredPosterImage(
                            baseUrl = streamPosterUrl,
                            preferredUrl = detailPosterUrl,
                            contentDescription = fullscreenTitle,
                            modifier = Modifier.fillMaxSize(),
                            alpha = 0.75f,
                            showFallbackBanner = true
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f))
                        )
                        if (playbackError == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(42.dp),
                                color = Color.White,
                                strokeWidth = 3.dp
                            )
                        } else {
                            Text(
                                text = playbackError.orEmpty(),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(32.dp)
                            )
                        }
                    }
                } else if (currentPlayback != null && isBuffering) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(42.dp),
                            color = Color.White,
                            strokeWidth = 3.dp
                        )
                    }
                }

                if (fullscreenSeekBarVisible) {
                    val progress = if (playbackDurationMs > 0L) {
                        (playbackPositionMs.toFloat() / playbackDurationMs).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 76.dp, height = 112.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF232834)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!fullscreenPosterUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = fullscreenPosterUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = fullscreenTitle.take(1),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = fullscreenTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatPlaybackTime(playbackPositionMs),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.35f)),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(progress)
                                            .background(Color(0xFF3D8AF7))
                                    )
                                }
                                Text(
                                    text = formatPlaybackTime(playbackDurationMs),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                if (currentPlayback != null && hasRenderedFullscreenFrame && !isPlaying && !isBuffering) {
                    var isPlayButtonFocused by remember(stream.streamId) { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC0F172A))
                            .border(
                                width = if (isPlayButtonFocused) 2.dp else 1.dp,
                                color = if (isPlayButtonFocused) Color.White else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .onFocusChanged { isPlayButtonFocused = it.isFocused }
                            .semantics { role = Role.Button }
                            .clickable {
                                togglePlayback()
                                revealFullscreenControls()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("▶", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    }
                }

                if (fullscreenControlsVisible) {
                    val resizeLabel = when (fullscreenResizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Llenar"
                        else -> "Ajustar"
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(if (stream.isSeries && visibleEpisodes.isNotEmpty()) 160.dp else 104.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (stream.isSeries && visibleEpisodes.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Episodios",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth().height(40.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    items(visibleEpisodes, key = { it.stream.streamId }) { episode ->
                                        TvEpisodeButton(
                                            episodeNumber = episode.episodeNumber,
                                            isSelected = selectedEpisode?.stream?.streamId == episode.stream.streamId,
                                            modifier = if (episode.stream.streamId == visibleEpisodes.firstOrNull()?.stream?.streamId) {
                                                Modifier.focusRequester(fullscreenEpisodeFocusRequester)
                                            } else {
                                                Modifier
                                            },
                                            onFocusChange = { isFullscreenActionFocused = it },
                                            onClick = {
                                                revealFullscreenControls()
                                                if (selectedEpisode?.stream?.streamId == episode.stream.streamId) {
                                                    togglePlayback()
                                                } else {
                                                    savePlaybackProgress()
                                                    shouldAutoPlaySelectedEpisode = true
                                                    selectedEpisode = episode
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvActionButton(
                                text = "Formato: $resizeLabel",
                                iconText = "⛶",
                                modifier = Modifier.focusRequester(fullscreenOptionsFocusRequester),
                                onFocusChange = { isFullscreenActionFocused = it },
                                onClick = {
                                    fullscreenResizeMode = when (fullscreenResizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    revealFullscreenControls()
                                }
                            )
                            TvActionButton(
                                text = "Resolución",
                                iconText = "⚙️",
                                onFocusChange = { isFullscreenActionFocused = it },
                                onClick = {
                                    showTrackSelection(context, player, "Resolución", C.TRACK_TYPE_VIDEO)
                                    revealFullscreenControls()
                                }
                            )
                            TvActionButton(
                                text = "Idioma",
                                iconText = "💬",
                                onFocusChange = { isFullscreenActionFocused = it },
                                onClick = {
                                    showTrackSelection(context, player, "Idioma", C.TRACK_TYPE_AUDIO)
                                    revealFullscreenControls()
                                }
                            )
                            TvActionButton(
                                text = "Subtítulos",
                                iconText = "CC",
                                onFocusChange = { isFullscreenActionFocused = it },
                                onClick = {
                                    showTrackSelection(context, player, "Subtítulos", C.TRACK_TYPE_TEXT, true)
                                    revealFullscreenControls()
                                }
                            )
                        }
                    }
                }
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0E14))) {
            val isCompactHeight = maxHeight < 480.dp
            val outerModifier = if (isCompactHeight) {
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 12.dp)
            }

            LayeredPosterImage(
                baseUrl = streamPosterUrl,
                preferredUrl = detailPosterUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.70f,
                showFallbackBanner = true
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF0B0E14).copy(alpha = 0.94f),
                                Color(0xFF0B0E14).copy(alpha = 0.45f)
                            )
                        )
                    )
            )

            Column(
                modifier = outerModifier,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Row: Details Info (Left) + Consistent 16:9 Mini Player (Right)
                val topRowModifier = Modifier
                    .fillMaxWidth()
                    .height(
                        if (isCompactHeight) 170.dp else 200.dp
                    )
                Row(
                    modifier = topRowModifier,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Left Column: Title, Rating, Metadata, Genres, Director, Actors, Synopsis
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(top = 12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Title + Rating
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stream.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    lineHeight = 24.sp
                                ),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            val ratingText = movieDetails?.rating?.takeIf { it.isNotBlank() }
                                ?: formatRating(stream.rating)
                                ?: "7.2"
                            Text(
                                text = ratingText,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFFFC107)
                            )
                        }

                        // Metadata + Season/Episode badge on one compact line
                        val metaItems = buildList {
                            movieDetails?.releaseDate?.takeIf { it.isNotBlank() }?.let(::add)
                            stream.duration?.takeIf { it > 0 }?.let { add("$it min") }
                        }
                        if (metaItems.isNotEmpty() || isXtreamSeries) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (metaItems.isNotEmpty()) {
                                    Text(
                                        text = metaItems.joinToString(" | "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                                if (isXtreamSeries) {
                                    val currentSeasonNum = selectedSeason ?: 1
                                    val currentEpisodeNum = selectedEpisode?.episodeNumber ?: 1
                                    Text(
                                        text = "T$currentSeasonNum - E$currentEpisodeNum",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFFFFC107)
                                    )
                                }
                            }
                        }

                        // Genre Pills
                        val genres = movieDetails?.genre
                            ?.split(',', '/', '|')
                            ?.map { it.trim() }
                            ?.filter { it.isNotBlank() }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Género:",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            if (!genres.isNullOrEmpty()) {
                                genres.take(4).forEach { genre ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = genre,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = if (stream.isMovie) "Película" else "Serie",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (isXtreamSeries && episodes.isNotEmpty()) {
                            Text(
                                text = "${seasons.size} temporadas · ${episodes.size} episodios",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            selectedEpisode?.let { episode ->
                                Text(
                                    text = "Episodio: ${episode.stream.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Director
                        if (!stream.isSeries) {
                            val directorText = movieDetails?.director?.takeIf { it.isNotBlank() } ?: "No data"
                            Row {
                                Text("Director: ", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                Text(
                                    text = directorText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Actors
                        movieDetails?.cast?.takeIf { it.isNotBlank() }?.let { cast ->
                            Row {
                                Text("Actores: ", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                Text(
                                    text = cast,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Sinopsis
                        val plot = movieDetails?.plot?.takeIf { it.isNotBlank() }
                        if (plot != null) {
                            Text(
                                text = "Sinopsis: $plot",
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = if (isXtreamSeries) 3 else 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (isLoadingMovieDetails) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else if (movieDetailsError != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(movieDetailsError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                Button(onClick = onRetryMovieDetails) { Text("Reintentar") }
                            }
                        }
                    }

                    // Right Column: Consistent 16:9 Mini Player
                    MiniPlayerBox(
                        player = player,
                        playerViewHolder = miniPlayerViewHolder,
                        currentPlayback = currentPlayback,
                        posterUrl = streamPosterUrl,
                        detailPosterUrl = detailPosterUrl,
                        isPlaying = isPlayRequested,
                        isBuffering = isBuffering,
                        hasStartedPlayback = hasUserStartedPlayback,
                        hasRenderedFirstFrame = hasRenderedMiniFrame,
                        isLoadingContent = isXtreamSeries && isLoadingEpisodes,
                        onTogglePlay = { togglePlayback() },
                        onEnterFullscreen = {
                            hasRenderedFullscreenFrame = false
                            startPlayback()
                            isFullscreen = true
                        },
                        modifier = Modifier.width(288.dp)
                    )
                }

                // Horizontal Action Buttons Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvActionButton(
                        text = "Pantalla completa",
                        iconText = "⛶",
                        enabled = currentPlayback != null,
                        onClick = {
                            hasRenderedFullscreenFrame = false
                            startPlayback()
                            isFullscreen = true
                        }
                    )
                    TvActionButton(
                        text = "Idioma",
                        iconText = "💬",
                        enabled = currentPlayback != null,
                        onClick = { showTrackSelection(context, player, "Idioma", C.TRACK_TYPE_AUDIO) }
                    )
                    TvActionButton(
                        text = "Subtítulos",
                        iconText = "CC",
                        enabled = currentPlayback != null,
                        onClick = { showTrackSelection(context, player, "Subtítulos", C.TRACK_TYPE_TEXT, true) }
                    )
                    TvActionButton(
                        text = "Resolución",
                        iconText = "⚙️",
                        enabled = currentPlayback != null,
                        onClick = { showTrackSelection(context, player, "Resolución", C.TRACK_TYPE_VIDEO) }
                    )
                    TvActionButton(
                        text = if (isFavorite) "En favoritos" else "Favorito",
                        iconText = if (isFavorite) "★" else "☆",
                        isSelected = isFavorite,
                        onClick = onFavoriteToggle
                    )
                    TvActionButton(
                        text = "Notificaciones",
                        iconText = "🔔",
                        onClick = { showNotificationsDialog = true }
                    )
                }

                if (playbackError != null) {
                    Text(
                        playbackError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // Series Seasons Selector & Numbered Episode Buttons Row
                if (isXtreamSeries) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (isLoadingEpisodes) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (episodeError != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(episodeError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                Button(onClick = onRetryEpisodes) { Text("Reintentar") }
                            }
                        } else if (episodes.isEmpty()) {
                            Text("No hay episodios disponibles.", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                TvSeasonDropdownButton(
                                    selectedSeason = selectedSeason ?: 1,
                                    onClick = { showSeasonMenu = true }
                                )
                                if (visibleEpisodes.isNotEmpty()) {
                                    val firstEp = visibleEpisodes.first().episodeNumber
                                    val lastEp = visibleEpisodes.last().episodeNumber
                                    Text(
                                        text = "$firstEp-$lastEp",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF29B6F6)
                                    )
                                }
                            }

                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(visibleEpisodes, key = { it.stream.streamId }) { episode ->
                                    TvEpisodeButton(
                                        episodeNumber = episode.episodeNumber,
                                        isSelected = selectedEpisode?.stream?.streamId == episode.stream.streamId,
                                        onClick = {
                                            savePlaybackProgress()
                                            selectedEpisode = episode
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // "Quizás te guste" Recommendations Section
                if (safeRelatedStreams.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Quizás te guste",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(safeRelatedStreams, key = Stream::streamId) { related ->
                                TvPosterCard(stream = related, onClick = { onRelatedSelected(related) })
                            }
                        }
                    }
                }
            }
        }

        // Season Selection Dialog
        if (showSeasonMenu) {
            AlertDialog(
                onDismissRequest = { showSeasonMenu = false },
                title = { Text("Seleccionar Temporada") },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        seasons.forEach { season ->
                            TvSeasonChip(
                                seasonNumber = season,
                                isSelected = selectedSeason == season,
                                onClick = {
                                    savePlaybackProgress()
                                    selectedSeason = season
                                    selectedEpisode = episodes.firstOrNull { it.seasonNumber == season }
                                    showSeasonMenu = false
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSeasonMenu = false }) {
                        Text("Cerrar")
                    }
                }
            )
        }

        // Notifications Dialog
        if (showNotificationsDialog) {
            AlertDialog(
                onDismissRequest = { showNotificationsDialog = false },
                title = { Text("Notificaciones") },
                text = { Text("Las notificaciones para esta serie o canal están activas. Recibirás avisos cuando haya nuevos episodios disponibles.") },
                confirmButton = {
                    TextButton(onClick = { showNotificationsDialog = false }) {
                        Text("Aceptar")
                    }
                }
            )
        }
    }
}

private class PlayerViewHolder {
    var view: PlayerView? = null
}

@Composable
private fun MiniPlayerBox(
    player: ExoPlayer,
    playerViewHolder: PlayerViewHolder,
    currentPlayback: Stream?,
    posterUrl: String?,
    detailPosterUrl: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasStartedPlayback: Boolean,
    hasRenderedFirstFrame: Boolean,
    isLoadingContent: Boolean,
    onTogglePlay: () -> Unit,
    onEnterFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor = if (isFocused) Color(0xFF3D8AF7) else Color.White.copy(alpha = 0.25f)
    val borderWidth = if (isFocused) 3.dp else 1.dp

    Card(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                enabled = currentPlayback != null,
                role = Role.Button,
                onClick = onEnterFullscreen
            ),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF10141C),
            disabledContainerColor = Color(0xFF10141C)
        ),
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    createPlayerView(viewContext, player, showControls = false).also {
                        playerViewHolder.view = it
                    }
                },
                update = { it.player = player },
                onRelease = {
                    if (playerViewHolder.view === it) {
                        playerViewHolder.view = null
                    }
                    it.player = null
                }
            )

            if (currentPlayback != null) {
                if (!hasStartedPlayback || !hasRenderedFirstFrame) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LayeredPosterImage(
                            baseUrl = posterUrl,
                            preferredUrl = detailPosterUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            showFallbackBanner = true
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f))
                        )
                    }
                }

                if (isBuffering) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = Color.White,
                            strokeWidth = 3.dp
                        )
                    }
                } else if (!isPlaying || isFocused) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (isFocused && isPlaying) Color.Black.copy(alpha = 0.25f)
                                else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isFocused) Color(0xFF3D8AF7).copy(alpha = 0.95f) else Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isPlaying) "⏸" else "▶",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    LayeredPosterImage(
                        baseUrl = posterUrl,
                        preferredUrl = detailPosterUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        showFallbackBanner = true
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.62f))
                    )
                    Text(
                        text = if (isLoadingContent) "Cargando episodios…" else "Selecciona un episodio",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun LayeredPosterImage(
    baseUrl: String?,
    preferredUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    showFallbackBanner: Boolean = false
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF07090E))
        )
        if (showFallbackBanner) {
            Image(
                painter = painterResource(id = R.drawable.banner),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alpha = 0.12f,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            )
        }
        if (!baseUrl.isNullOrBlank()) {
            AsyncImage(
                model = baseUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alpha = alpha,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (!preferredUrl.isNullOrBlank() && preferredUrl != baseUrl) {
            AsyncImage(
                model = preferredUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alpha = alpha,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
        )
    }
}

@Composable
private fun TvActionButton(
    text: String,
    iconText: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isSelected: Boolean = false,
    onFocusChange: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    val backgroundColor = when {
        !enabled -> Color(0xFF1E222D).copy(alpha = 0.45f)
        isFocused -> Color(0xFF3D8AF7)
        isSelected -> Color(0xFF263238)
        else -> Color(0xFF232834)
    }
    val contentColor = if (!enabled) Color.White.copy(alpha = 0.35f) else Color.White
    val borderColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.15f)

    Box(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(if (isFocused) 2.dp else 1.dp, borderColor, shape)
            .onFocusChanged {
                isFocused = it.isFocused
                onFocusChange(it.isFocused)
            }
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(iconText, style = MaterialTheme.typography.bodyMedium, color = contentColor)
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = contentColor
            )
        }
    }
}

@Composable
private fun TvSeasonDropdownButton(
    selectedSeason: Int,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    val backgroundColor = if (isFocused) Color(0xFF3D8AF7) else Color(0xFF232834)
    val borderColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.2f)

    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(if (isFocused) 2.dp else 1.dp, borderColor, shape)
            .onFocusChanged { isFocused = it.isFocused }
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Temporada $selectedSeason",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            Text(
                text = "▼",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun TvSeasonChip(
    seasonNumber: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val backgroundColor = when {
        isFocused -> Color(0xFF3D8AF7)
        isSelected -> Color(0xFF1E3A5F)
        else -> Color(0xFF232834)
    }
    val contentColor = Color.White
    val borderColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.2f)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = backgroundColor,
        contentColor = contentColor,
        border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor),
        modifier = Modifier.onFocusChanged { isFocused = it.isFocused }
    ) {
        Text(
            text = "Temporada $seasonNumber",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
        )
    }
}

@Composable
private fun TvEpisodeButton(
    episodeNumber: Int,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onFocusChange: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    val backgroundColor = when {
        isFocused -> Color(0xFF3D8AF7)
        isSelected -> Color(0xFF1E88E5)
        else -> Color(0xFF232834)
    }
    val borderColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.2f)

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 32.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(if (isFocused) 2.dp else 1.dp, borderColor, shape)
            .onFocusChanged {
                isFocused = it.isFocused
                onFocusChange(it.isFocused)
            }
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (isSelected) "▶ $episodeNumber" else episodeNumber.toString(),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
    }
}

@Composable
internal fun TvPosterCard(
    stream: Stream,
    onClick: () -> Unit,
    onCardFocusChanged: (Stream, Boolean) -> Unit = { _, _ -> }
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor = if (isFocused) Color(0xFF3D8AF7) else Color.Transparent
    val posterSources = remember(stream.thumbnail, stream.logo) {
        listOfNotNull(stream.thumbnail, stream.logo)
            .map { it.trim() }
            .filter(String::isNotEmpty)
            .distinct()
    }
    var failedPosterSources by remember(stream.streamId, posterSources) {
        mutableStateOf(emptySet<String>())
    }
    val posterSource = posterSources.firstOrNull { it !in failedPosterSources }

    Column(
        modifier = Modifier.width(120.dp)
    ) {
        Card(
            onClick = onClick,
            modifier = Modifier
                .width(120.dp)
                .height(168.dp)
                .onFocusChanged {
                    isFocused = it.isFocused
                    onCardFocusChanged(stream, it.isFocused)
                },
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E222D)),
            border = BorderStroke(if (isFocused) 3.dp else 0.dp, borderColor),
            elevation = CardDefaults.cardElevation(0.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val poster = posterSource
                if (poster == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF2A2E3D)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stream.title.take(2).uppercase(),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                } else {
                    AsyncImage(
                        model = poster,
                        contentDescription = stream.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onError = {
                            failedPosterSources = failedPosterSources + poster
                        }
                    )
                }

                // Rating Badge at bottom-left corner of poster
                val ratingText = formatRating(stream.rating) ?: "6.5"
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp),
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = ratingText,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = Color(0xFF29B6F6)
                    )
                }

                // CC badge at bottom-right
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = "CC",
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stream.title,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
internal fun createPlayerView(
    context: Context,
    player: ExoPlayer,
    showControls: Boolean = true
): PlayerView =
    (LayoutInflater.from(context).inflate(R.layout.view_player, null) as PlayerView).apply {
        this.player = player
        useController = showControls
        keepScreenOn = true
        isFocusable = showControls
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        setShutterBackgroundColor(android.graphics.Color.BLACK)
        setKeepContentOnPlayerReset(false)
        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
    }

private fun findActivity(context: Context): android.app.Activity? {
    var ctx = context
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
private fun showTrackSelection(
    context: Context,
    player: Player,
    title: String,
    trackType: Int,
    showDisableOption: Boolean = false
) {
    try {
        val activity = findActivity(context) ?: context
        TrackSelectionDialogBuilder(activity, title, player, trackType)
            .setAllowAdaptiveSelections(trackType == C.TRACK_TYPE_VIDEO)
            .setShowDisableOption(showDisableOption)
            .build()
            .show()
    } catch (_: Exception) {
        Toast.makeText(context, "No hay pistas de $title disponibles.", Toast.LENGTH_SHORT).show()
    }
}
