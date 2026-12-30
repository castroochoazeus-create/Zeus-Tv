package com.zeus.tv.ui.catalog

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.zeus.tv.R
import com.zeus.tv.data.AppPreferences
import com.zeus.tv.models.Category
import com.zeus.tv.models.Profile
import com.zeus.tv.models.Stream
import com.zeus.tv.repository.MovieDetails
import com.zeus.tv.repository.ServerConnectionInfo
import com.zeus.tv.repository.SeriesEpisode
import com.zeus.tv.repository.XTREAM_SERIES_URL_PREFIX
import com.zeus.tv.repository.ZeusRepository
import com.zeus.tv.update.UpdateCheckResult
import com.zeus.tv.update.UpdateConfig
import com.zeus.tv.update.UpdateInfo
import com.zeus.tv.update.UpdateInstallResult
import com.zeus.tv.update.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

private enum class CatalogSection(val title: String) {
    TV("TV"),
    FEATURED("DESTACADOS"),
    MOVIES("PELICULA"),
    SERIES("SERIES"),
    KIDS("KIDS"),
    ANIME("ANIME"),
    EXPLORAR("EXPLORAR"),
    FAVORITES("FAVORITOS"),
    SEARCH("BUSCAR")
}

private val PreviewPlayerHeight = 360.dp
private val ChannelRowHeight = 48.dp
private val ChannelRowSpacing = 4.dp
private const val VisibleChannelRows = 6
private val ChannelListHeight =
    ChannelRowHeight * VisibleChannelRows.toFloat() +
        ChannelRowSpacing * (VisibleChannelRows - 1).toFloat()

@Composable
fun ProfileCatalogScreen(
    profile: Profile,
    repository: ZeusRepository,
    preferences: SharedPreferences,
    userAgent: String,
    onBack: () -> Unit,
    onUserAgentChanged: (String) -> Unit,
    onAppearanceChanged: (Boolean) -> Unit,
    onProfileUpdated: (Profile) -> Unit,
    availableUpdate: UpdateInfo? = null
) {
    val streams by repository.getStreamsByProfile(profile.id).collectAsState(initial = emptyList())
    val categories by repository.getCategoriesByProfile(profile.id).collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val networkStatus by produceState(
        initialValue = NetworkStatus(NetworkType.NONE, false),
        context
    ) {
        while (true) {
            value = readNetworkStatus(context)
            delay(10.seconds)
        }
    }
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    var currentTime by remember { mutableStateOf(timeFormatter.format(Date())) }
    var showSettingsScreen by rememberSaveable { mutableStateOf(false) }
    var showLiveLogos by remember(preferences) {
        mutableStateOf(AppPreferences.showLiveLogos(preferences))
    }
    var hiddenTvCategoryIds by remember(preferences, profile.id) {
        mutableStateOf(AppPreferences.hiddenTvCategoryIds(preferences, profile.id))
    }
    var bufferMode by remember(preferences) {
        mutableStateOf(AppPreferences.playbackBufferMode(preferences))
    }
    var showNotificationsDialog by rememberSaveable { mutableStateOf(false) }
    val updateManager = remember(context) {
        UpdateManager(
            context = context.applicationContext,
            repoOwner = UpdateConfig.REPO_OWNER,
            repoName = UpdateConfig.REPO_NAME
        )
    }
    val currentVersionName = remember(context) {
        try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
                .versionName
                ?.trim()
                ?.takeIf(String::isNotBlank)
                ?: "1.1"
        } catch (_: Exception) {
            "1.1"
        }
    }
    var serverAccountInfo by remember(profile.id) { mutableStateOf<ServerConnectionInfo?>(null) }
    var isLoadingServerNotifications by remember { mutableStateOf(false) }
    var notificationsServerError by remember { mutableStateOf<String?>(null) }
    var updateCheckResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isInstallingUpdate by remember { mutableStateOf(false) }
    var updateInstallMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(timeFormatter) {
        while (true) {
            currentTime = timeFormatter.format(Date())
            delay(15.seconds)
        }
    }

    val favoritesPreferences = remember(context) {
        context.getSharedPreferences("zeus_tv_favorites", Context.MODE_PRIVATE)
    }
    val favoritesKey = "profile_${profile.id}"
    var favoriteIds by remember(favoritesPreferences, favoritesKey) {
        mutableStateOf(
            favoritesPreferences.getStringSet(favoritesKey, emptySet()).orEmpty().toSet()
        )
    }

    val lastStatePreferences = remember(context) {
        context.getSharedPreferences("zeus_tv_last_state", Context.MODE_PRIVATE)
    }
    val lastStreamKey = "last_stream_profile_${profile.id}"
    val lastCategoryKey = "last_category_profile_${profile.id}"
    val lastSectionKey = "last_section_profile_${profile.id}"
    val lastLiveStreamKey = "last_live_stream_profile_${profile.id}"

    var selectedSectionName by rememberSaveable(profile.id) {
        val savedSection = lastStatePreferences.getString(lastSectionKey, null)
        val restoredSection = CatalogSection.entries.firstOrNull {
            it.name == savedSection && it != CatalogSection.SEARCH
        }?.name
        mutableStateOf(restoredSection ?: CatalogSection.TV.name)
    }
    var lastLiveStreamId by rememberSaveable(profile.id) {
        val saved = lastStatePreferences.getLong(lastLiveStreamKey, -1L)
        mutableStateOf<Long?>(if (saved != -1L) saved else null)
    }
    var selectedStreamId by rememberSaveable(profile.id) {
        val savedSection = lastStatePreferences.getString(lastSectionKey, null)
        val saved = if (savedSection == CatalogSection.TV.name) {
            lastStatePreferences.getLong(lastLiveStreamKey, -1L)
                .takeIf { it != -1L }
                ?: lastStatePreferences.getLong(lastStreamKey, -1L)
        } else {
            lastStatePreferences.getLong(lastStreamKey, -1L)
        }
        mutableStateOf<Long?>(if (saved != -1L) saved else null)
    }
    var selectedCategoryId by rememberSaveable(profile.id) {
        val saved = lastStatePreferences.getLong(lastCategoryKey, -1L)
        mutableStateOf<Long?>(if (saved != -1L) saved else null)
    }
    var playingStream by remember { mutableStateOf<Stream?>(null) }
    var selectedDetails by remember { mutableStateOf<Stream?>(null) }
    var seriesEpisodes by remember { mutableStateOf<List<SeriesEpisode>>(emptyList()) }
    var isLoadingEpisodes by remember { mutableStateOf(false) }
    var seriesError by remember { mutableStateOf<String?>(null) }
    var movieDetails by remember { mutableStateOf<MovieDetails?>(null) }
    var isLoadingMovieDetails by remember { mutableStateOf(false) }
    var movieDetailsError by remember { mutableStateOf<String?>(null) }
    var movieDetailsRetry by remember { mutableStateOf(0) }
    var isLoading by remember(profile.id) { mutableStateOf(true) }
    var errorMessage by remember(profile.id) { mutableStateOf<String?>(null) }

    fun saveLastState(
        streamId: Long?,
        categoryId: Long?,
        sectionName: String,
        liveStreamId: Long?,
        commit: Boolean = false
    ) {
        val persistedSectionName = if (sectionName == CatalogSection.SEARCH.name) {
            CatalogSection.TV.name
        } else {
            sectionName
        }
        lastStatePreferences.edit(commit = commit) {
            if (streamId != null) putLong(lastStreamKey, streamId) else remove(lastStreamKey)
            if (categoryId != null && categoryId != 0L) {
                putLong(lastCategoryKey, categoryId)
            } else {
                remove(lastCategoryKey)
            }
            putString(lastSectionKey, persistedSectionName)
            if (liveStreamId != null) {
                putLong(lastLiveStreamKey, liveStreamId)
            } else {
                remove(lastLiveStreamKey)
            }
        }
    }

    fun saveCurrentLastState(commit: Boolean = false) {
        saveLastState(
            streamId = selectedStreamId,
            categoryId = selectedCategoryId,
            sectionName = selectedSectionName,
            liveStreamId = lastLiveStreamId,
            commit = commit
        )
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchMode by rememberSaveable { mutableStateOf(false) }

    val selectedSection = CatalogSection.entries.firstOrNull { it.name == selectedSectionName } ?: CatalogSection.TV

    val saveLastStateOnStop by rememberUpdatedState(newValue = {
        saveCurrentLastState(commit = true)
    })
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                saveLastStateOnStop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    suspend fun refreshCatalog() {
        isLoading = true
        errorMessage = null
        try {
            repository.refreshCatalog(profile)
        } catch (_: IOException) {
            errorMessage = "No se pudo conectar con el proveedor. Revisa la conexión y los datos del perfil."
        } catch (_: SerializationException) {
            errorMessage = "El proveedor devolvió un catálogo con un formato no válido."
        } catch (_: IllegalArgumentException) {
            errorMessage = "Revisa la URL y las credenciales de este perfil."
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            errorMessage = "No se pudo actualizar el catálogo. Inténtalo de nuevo."
        } finally {
            isLoading = false
        }
    }

    suspend fun loadNotifications() {
        notificationsServerError = null
        updateInstallMessage = null
        if (!profile.isM3U) {
            isLoadingServerNotifications = true
            try {
                serverAccountInfo = repository.getServerConnectionInfo(profile)
            } catch (_: IOException) {
                notificationsServerError = "No se pudo consultar el servidor."
            } catch (_: SerializationException) {
                notificationsServerError = "El servidor devolvió una respuesta no válida."
            } catch (_: IllegalArgumentException) {
                notificationsServerError = "Revisa la URL y los datos del perfil."
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                notificationsServerError = "No se pudo consultar el servidor."
            } finally {
                isLoadingServerNotifications = false
            }
        } else {
            serverAccountInfo = null
        }
        isCheckingUpdate = true
        try {
            updateCheckResult = updateManager.checkForUpdate()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            updateCheckResult = UpdateCheckResult.Failed
        } finally {
            isCheckingUpdate = false
        }
    }

    suspend fun loadSeriesEpisodes(series: Stream) {
        isLoadingEpisodes = true
        seriesError = null
        seriesEpisodes = emptyList()
        try {
            seriesEpisodes = repository.getSeriesEpisodes(profile, series)
        } catch (_: IOException) {
            seriesError = "No se pudieron cargar los episodios. Revisa la conexión con el proveedor."
        } catch (_: SerializationException) {
            seriesError = "El proveedor devolvió episodios con un formato no válido."
        } catch (_: IllegalArgumentException) {
            seriesError = "No se pudo identificar esta serie en el proveedor."
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            seriesError = "No se pudieron cargar los episodios."
        } finally {
            isLoadingEpisodes = false
        }
    }

    LaunchedEffect(selectedDetails?.streamId, movieDetailsRetry) {
        try {
            val movie = selectedDetails?.takeIf(Stream::isMovie)
            if (movie == null) {
                movieDetails = null
                movieDetailsError = null
                isLoadingMovieDetails = false
                return@LaunchedEffect
            }
            isLoadingMovieDetails = true
            movieDetailsError = null
            movieDetails = repository.getMovieDetails(profile, movie)
        } catch (_: Throwable) {
            movieDetailsError = "No se pudo cargar la información de la película."
        } finally {
            isLoadingMovieDetails = false
        }
    }

    val liveStreams = remember(streams) { streams.filter(Stream::isLive) }
    val liveCategories = remember(categories, liveStreams, profile.id) {
        val liveCategoryIds = liveStreams.map(Stream::categoryId).toSet()
        val matchingCategories = categories.filter { it.categoryId in liveCategoryIds }
        if (matchingCategories.isNotEmpty()) {
            matchingCategories
        } else {
            liveStreams.map(Stream::categoryId).distinct().mapIndexed { index, categoryId ->
                Category(
                    categoryId = categoryId,
                    profileId = profile.id,
                    name = if (categoryId == 0L) "General" else "Categoría ${index + 1}",
                    order = index
                )
            }
        }
    }
    val visibleStreams = remember(streams, hiddenTvCategoryIds) {
        if (hiddenTvCategoryIds.isEmpty()) {
            streams
        } else {
            streams.filter { stream ->
                val isTvStream = stream.isLive || (!stream.isMovie && !stream.isSeries)
                !isTvStream || stream.categoryId !in hiddenTvCategoryIds
            }
        }
    }

    val baseSectionStreams = when (selectedSection) {
        CatalogSection.TV -> visibleStreams.filter { it.isLive || (!it.isMovie && !it.isSeries) }
        CatalogSection.FEATURED -> visibleStreams
            .filter { it.isMovie || it.isSeries || it.rating != null || it.lastWatched > 0 }
            .sortedWith(compareByDescending<Stream> { it.rating ?: 0f }.thenByDescending { it.lastWatched })
            .ifEmpty { visibleStreams }
        CatalogSection.MOVIES -> visibleStreams.filter { it.isMovie && !it.isSeries }
        CatalogSection.SERIES -> visibleStreams.filter { it.isSeries }
        CatalogSection.KIDS -> visibleStreams.filter { stream ->
            KIDS_KEYWORDS.any { keyword -> stream.title.contains(keyword, ignoreCase = true) }
        }
        CatalogSection.ANIME -> visibleStreams.filter { stream ->
            ANIME_KEYWORDS.any { keyword -> stream.title.contains(keyword, ignoreCase = true) }
        }
        CatalogSection.FAVORITES -> visibleStreams.filter { it.streamId.toString() in favoriteIds }
        CatalogSection.EXPLORAR -> visibleStreams
        CatalogSection.SEARCH -> visibleStreams
    }

    val sectionStreams = remember(baseSectionStreams, searchQuery) {
        if (searchQuery.isBlank()) {
            baseSectionStreams
        } else {
            baseSectionStreams.filter { it.title.contains(searchQuery, ignoreCase = true) }
        }
    }

    LaunchedEffect(selectedSection, selectedCategoryId, sectionStreams) {
        val categoryId = selectedCategoryId
        if (categoryId != null && sectionStreams.isNotEmpty() &&
            sectionStreams.none { it.categoryId == categoryId }
        ) {
            selectedCategoryId = null
            saveCurrentLastState()
        }
    }

    val isMediaLibrarySection = selectedSection == CatalogSection.MOVIES ||
        selectedSection == CatalogSection.SERIES ||
        selectedSection == CatalogSection.EXPLORAR

    val activePreviewStream = remember(
        sectionStreams,
        selectedSection,
        selectedStreamId,
        lastLiveStreamId,
        isLoading,
        isMediaLibrarySection
    ) {
        if (selectedSection == CatalogSection.FEATURED || isMediaLibrarySection) {
            null
        } else {
            val preferredStreamId = if (selectedSection == CatalogSection.TV) {
                lastLiveStreamId ?: selectedStreamId
            } else {
                selectedStreamId
            }
            val selectedStream = preferredStreamId?.let { id ->
                sectionStreams.firstOrNull { it.streamId == id }
            }
            when {
                selectedStream != null -> selectedStream
                preferredStreamId != null && isLoading -> null
                else -> sectionStreams.firstOrNull()
            }
        }
    }

    LaunchedEffect(selectedSection, activePreviewStream?.streamId) {
        val previewStream = activePreviewStream
        if (selectedSection == CatalogSection.TV && previewStream != null && previewStream.isLive) {
            var changed = false
            if (lastLiveStreamId != previewStream.streamId) {
                lastLiveStreamId = previewStream.streamId
                changed = true
            }
            if (selectedStreamId != previewStream.streamId) {
                selectedStreamId = previewStream.streamId
                changed = true
            }
            if (changed) {
                saveCurrentLastState()
            }
        }
    }

    val isPreviewPlayerEnabled = playingStream == null && selectedDetails == null &&
        !showSettingsScreen && selectedSection != CatalogSection.FEATURED && !isMediaLibrarySection
    val previewPlayer = remember(profile.id, userAgent, bufferMode, isPreviewPlayerEnabled) {
        if (isPreviewPlayerEnabled) createMediaPlayer(context, userAgent, bufferMode) else null
    }
    PausePlayerInBackground(previewPlayer)

    DisposableEffect(previewPlayer) {
        onDispose {
            previewPlayer?.release()
        }
    }
    var previewPreparedStreamId by remember(previewPlayer) { mutableStateOf<Long?>(null) }

    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }

    BackHandler(
        enabled = playingStream == null && selectedDetails == null &&
            !showSettingsScreen && !showNotificationsDialog
    ) {
        if (isSearchMode) {
            isSearchMode = false
            searchQuery = ""
        } else if (selectedSection != CatalogSection.TV) {
            selectedSectionName = CatalogSection.TV.name
            selectedCategoryId = null
            if (lastLiveStreamId != null) {
                selectedStreamId = lastLiveStreamId
            }
            saveCurrentLastState()
        } else {
            showExitConfirmation = true
        }
    }

    if (showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showExitConfirmation = false },
            title = { Text("Salir de Zeus TV") },
            text = { Text("¿Estás seguro de que deseas salir de la aplicación?") },
            confirmButton = {
                TextButton(onClick = {
                    (context as? android.app.Activity)?.finish()
                }) {
                    Text("Salir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmation = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    LaunchedEffect(
        profile.id,
        profile.serverUrl,
        profile.username,
        profile.password,
        profile.providerId
    ) {
        refreshCatalog()
    }

    LaunchedEffect(showNotificationsDialog) {
        if (showNotificationsDialog) {
            loadNotifications()
        }
    }

    fun selectStream(stream: Stream) {
        selectedStreamId = stream.streamId
        if (stream.isLive) {
            lastLiveStreamId = stream.streamId
        }
        if (stream.categoryId != 0L) {
            selectedCategoryId = stream.categoryId
        }
        saveCurrentLastState()
        if (stream.isMovie || stream.isSeries) {
            selectedDetails = stream
            movieDetails = null
            movieDetailsError = null
            isLoadingMovieDetails = false
            seriesEpisodes = emptyList()
            seriesError = null
            if (stream.isSeries && stream.streamUrl.startsWith(XTREAM_SERIES_URL_PREFIX)) {
                coroutineScope.launch { loadSeriesEpisodes(stream) }
            }
        } else {
            playingStream = stream
        }
    }

    fun toggleFavorite(stream: Stream) {
        val streamId = stream.streamId.toString()
        val updated = if (streamId in favoriteIds) favoriteIds - streamId else favoriteIds + streamId
        favoriteIds = updated
        favoritesPreferences.edit { putStringSet(favoritesKey, updated) }
    }

    val activePlayback = playingStream
    val activeDetails = selectedDetails

    LaunchedEffect(
        previewPlayer,
        activePreviewStream?.streamId,
        activePreviewStream?.streamUrl,
        activePlayback,
        activeDetails,
        showSettingsScreen,
        showNotificationsDialog,
        selectedSection,
        isMediaLibrarySection
    ) {
        val player = previewPlayer ?: return@LaunchedEffect
        val streamToPlay = activePreviewStream
        val previewBlocked = activePlayback != null || activeDetails != null ||
            showSettingsScreen || showNotificationsDialog
        val previewAllowed = !previewBlocked &&
            selectedSection != CatalogSection.FEATURED && !isMediaLibrarySection
        when {
            streamToPlay != null && previewAllowed -> {
                if (previewPreparedStreamId != streamToPlay.streamId) {
                    player.stop()
                    player.clearMediaItems()
                    player.setMediaItem(MediaItem.fromUri(streamToPlay.streamUrl))
                    player.prepare()
                    previewPreparedStreamId = streamToPlay.streamId
                }
                player.playWhenReady = true
            }
            previewBlocked -> {
                player.pause()
            }
            else -> {
                player.stop()
                player.clearMediaItems()
                previewPreparedStreamId = null
            }
        }
    }

    if (activePlayback != null) {
        StreamPlaybackScreen(
            stream = activePlayback,
            streams = visibleStreams.filter(Stream::isLive),
            categories = liveCategories,
            userAgent = userAgent,
            bufferMode = bufferMode,
            onBack = { playingStream = null },
            onStreamSelected = { newStream ->
                selectedStreamId = newStream.streamId
                if (newStream.isLive) {
                    lastLiveStreamId = newStream.streamId
                }
                if (newStream.categoryId != 0L) {
                    selectedCategoryId = newStream.categoryId
                }
                saveCurrentLastState()
                playingStream = newStream
            }
        )
    } else if (activeDetails != null) {
        MediaDetailsScreen(
            stream = activeDetails,
            episodes = seriesEpisodes,
            isLoadingEpisodes = isLoadingEpisodes,
            episodeError = seriesError,
            movieDetails = movieDetails,
            isLoadingMovieDetails = isLoadingMovieDetails,
            movieDetailsError = movieDetailsError,
            relatedStreams = streams.asSequence()
                .filter { it.streamId != activeDetails.streamId }
                .filter { if (activeDetails.isMovie) it.isMovie else it.isSeries }
                .distinctBy { it.streamId }
                .sortedBy { if (it.categoryId == activeDetails.categoryId) 0 else 1 }
                .take(12)
                .toList(),
            isFavorite = activeDetails.streamId.toString() in favoriteIds,
            userAgent = userAgent,
            bufferMode = bufferMode,
            onBack = {
                selectedDetails = null
                movieDetails = null
                movieDetailsError = null
                isLoadingMovieDetails = false
                seriesEpisodes = emptyList()
                seriesError = null
            },
            onRetryEpisodes = { coroutineScope.launch { loadSeriesEpisodes(activeDetails) } },
            onRetryMovieDetails = { movieDetailsRetry += 1 },
            onFavoriteToggle = { toggleFavorite(activeDetails) },
            onRelatedSelected = { selectStream(it) }
        )
    } else if (showSettingsScreen) {
        com.zeus.tv.ui.settings.SettingsScreen(
            profile = profile,
            repository = repository,
            preferences = preferences,
            userAgent = userAgent,
            showLiveLogos = showLiveLogos,
            tvStreams = liveStreams,
            tvCategories = liveCategories,
            hiddenTvCategoryIds = hiddenTvCategoryIds,
            bufferMode = bufferMode,
            onBack = { showSettingsScreen = false },
            onUserAgentChanged = onUserAgentChanged,
            onAppearanceChanged = onAppearanceChanged,
            onLiveLogosChanged = { enabled ->
                showLiveLogos = enabled
                preferences.edit { putBoolean(AppPreferences.KEY_SHOW_LIVE_LOGOS, enabled) }
            },
            onHiddenTvCategoriesChanged = { hiddenIds ->
                hiddenTvCategoryIds = hiddenIds
                AppPreferences.saveHiddenTvCategoryIds(preferences, profile.id, hiddenIds)
            },
            onBufferModeChanged = { selectedMode ->
                bufferMode = selectedMode
                preferences.edit {
                    putString(AppPreferences.KEY_PLAYBACK_BUFFER_MODE, selectedMode.preferenceValue)
                }
            },
            onProfileUpdated = onProfileUpdated,
            onProfileDeleted = onBack
        )
    } else if (selectedSection == CatalogSection.FEATURED) {
        FeaturedContentScreen(
            streams = sectionStreams,
            onSelectStream = { selectStream(it) },
            onRefresh = { coroutineScope.launch { refreshCatalog() } }
        )
    } else if (isMediaLibrarySection) {
        val contentCategories = sectionStreams
            .map(Stream::categoryId)
            .distinct()
            .mapIndexed { index, categoryId ->
                categories.firstOrNull { it.categoryId == categoryId } ?: Category(
                    categoryId = categoryId,
                    profileId = profile.id,
                    name = if (categoryId == 0L) "Sin categoría" else "Categoría ${index + 1}",
                    order = index
                )
            }
            .sortedBy(Category::order)

        MediaLibraryScreen(
            section = selectedSection,
            streams = sectionStreams,
            categories = contentCategories,
            selectedCategoryId = selectedCategoryId,
            isLoading = isLoading,
            errorMessage = errorMessage,
            onCategorySelected = { newCategoryId ->
                selectedCategoryId = newCategoryId
                saveCurrentLastState()
            },
            onSelectStream = { selectStream(it) },
            onRefresh = { coroutineScope.launch { refreshCatalog() } }
        )
    } else {
        AnimatedBackground {
            var isPlayerFocused by remember { mutableStateOf(false) }

            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = 95.dp,
                            end = 20.dp,
                            top = 14.dp,
                            bottom = 14.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TopHeaderBar(
                        isSearchMode = isSearchMode,
                        searchQuery = searchQuery,
                        onSearchQueryChanged = { searchQuery = it },
                        onToggleSearch = {
                            isSearchMode = !isSearchMode
                            if (isSearchMode) {
                                selectedSectionName = CatalogSection.SEARCH.name
                            } else {
                                searchQuery = ""
                            }
                        },
                        networkStatus = networkStatus,
                        currentTime = currentTime,
                        onProfileClick = onBack,
                        onNotificationsClick = { showNotificationsDialog = true },
                        onSettingsClick = { showSettingsScreen = true },
                        hasUpdate = availableUpdate != null ||
                            updateCheckResult is UpdateCheckResult.UpdateAvailable
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        CenterPlayerPreviewBox(
                            modifier = Modifier
                                .weight(1f)
                                .height(PreviewPlayerHeight)
                                .onFocusChanged { isPlayerFocused = it.hasFocus || it.isFocused },
                            activeStream = activePreviewStream,
                            player = previewPlayer,
                            showLiveLogo = showLiveLogos,
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            onPlayStream = { stream ->
                                selectStream(stream)
                            },
                            onRefresh = { coroutineScope.launch { refreshCatalog() } }
                        )

                        RightChannelListSidebar(
                            modifier = Modifier
                                .width(250.dp)
                                .height(PreviewPlayerHeight),
                            sectionTitle = selectedSection.title,
                            streams = sectionStreams,
                            selectedStreamId = activePreviewStream?.streamId,
                            favoriteIds = favoriteIds,
                            showLiveLogos = showLiveLogos,
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            onStreamFocused = { stream ->
                                if (selectedStreamId != stream.streamId) {
                                    selectedStreamId = stream.streamId
                                    if (stream.isLive) {
                                        lastLiveStreamId = stream.streamId
                                    }
                                    if (stream.categoryId != 0L) {
                                        selectedCategoryId = stream.categoryId
                                    }
                                    saveCurrentLastState()
                                }
                            },
                            onStreamSelected = { stream ->
                                selectStream(stream)
                            },
                            onFavoriteToggle = { stream ->
                                toggleFavorite(stream)
                            },
                            onRefresh = { coroutineScope.launch { refreshCatalog() } }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .zIndex(1f)
                ) {
                    LeftNavSidebar(
                        selectedSection = selectedSection,
                        onSectionSelected = { section ->
                            if (section != selectedSection) {
                                selectedSectionName = section.name
                                selectedCategoryId = null
                                if (section == CatalogSection.TV && lastLiveStreamId != null) {
                                    selectedStreamId = lastLiveStreamId
                                }
                                saveCurrentLastState()
                            }
                            if (section != CatalogSection.SEARCH) {
                                isSearchMode = false
                                searchQuery = ""
                            }
                        },
                        isCollapsed = isPlayerFocused
                    )
                }
            }
        }

        if (showNotificationsDialog) {
            val serverNotifications = remember(serverAccountInfo) {
                serverAccountInfo?.let { info -> buildServerNotifications(info) }.orEmpty()
            }
            AppNotificationsDialog(
                currentVersionName = currentVersionName,
                isM3uProfile = profile.isM3U,
                serverNotifications = serverNotifications,
                isLoadingServer = isLoadingServerNotifications,
                serverError = notificationsServerError,
                updateCheckResult = updateCheckResult,
                isCheckingUpdate = isCheckingUpdate,
                isInstallingUpdate = isInstallingUpdate,
                updateInstallMessage = updateInstallMessage,
                onDismiss = { showNotificationsDialog = false },
                onRetry = { coroutineScope.launch { loadNotifications() } },
                onInstallUpdate = { info ->
                    coroutineScope.launch {
                        isInstallingUpdate = true
                        updateInstallMessage = null
                        try {
                            when (updateManager.downloadAndInstall(info)) {
                                UpdateInstallResult.INSTALL_STARTED -> {
                                    updateInstallMessage = "Abriendo el instalador del sistema…"
                                }
                                UpdateInstallResult.PERMISSION_REQUIRED -> {
                                    updateInstallMessage = "Activa \"Instalar apps desconocidas\" para Zeus TV y vuelve a intentarlo."
                                }
                                UpdateInstallResult.DOWNLOAD_FAILED -> {
                                    updateInstallMessage = "No se pudo descargar la actualización."
                                }
                                UpdateInstallResult.INSTALL_FAILED -> {
                                    updateInstallMessage = "No se pudo iniciar la instalación."
                                }
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            updateInstallMessage = "No se pudo iniciar la actualización."
                        } finally {
                            isInstallingUpdate = false
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun LeftNavSidebar(
    selectedSection: CatalogSection,
    onSectionSelected: (CatalogSection) -> Unit,
    isCollapsed: Boolean = false
) {
    Surface(
        modifier = Modifier
            .width(if (isCollapsed) 78.dp else 190.dp)
            .fillMaxHeight(),
        color = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 18.dp, horizontal = if (isCollapsed) 6.dp else 12.dp),
            verticalArrangement = Arrangement.Top
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (isCollapsed) 0.dp else 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.Start
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_header),
                    contentDescription = stringResource(id = R.string.app_name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(if (isCollapsed) 28.dp else 36.dp)
                        .width(if (isCollapsed) 58.dp else 124.dp)
                )
            }

            val mainSections = listOf(
                CatalogSection.TV to NavIconType.TV,
                CatalogSection.FEATURED to NavIconType.DESTACADOS,
                CatalogSection.MOVIES to NavIconType.PELICULA,
                CatalogSection.SERIES to NavIconType.SERIES,
                CatalogSection.KIDS to NavIconType.KIDS,
                CatalogSection.ANIME to NavIconType.ANIME,
                CatalogSection.EXPLORAR to NavIconType.EXPLORAR
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                mainSections.forEach { item ->
                    NavDrawerItem(
                        title = item.first.title,
                        iconType = item.second,
                        isSelected = selectedSection == item.first,
                        onClick = { onSectionSelected(item.first) },
                        isCollapsed = isCollapsed
                    )
                }
            }
        }
    }
}

@Composable
private fun NavDrawerItem(
    title: String,
    iconType: NavIconType,
    isSelected: Boolean,
    onClick: () -> Unit,
    isCollapsed: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }

    val backgroundColor = if (isFocused) Color(0xFF1E6AFF) else Color.Transparent

    val textColor = when {
        isSelected -> Color.White
        isFocused -> Color.White
        else -> Color(0xFF94A3B8)
    }

    val iconTint = when {
        isSelected -> Color.White
        isFocused -> Color(0xFF38BDF8)
        else -> Color(0xFF94A3B8)
    }

    val borderModifier = if (isFocused) {
        Modifier.border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(12.dp))
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .then(borderModifier)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = if (isCollapsed) 0.dp else 12.dp),
        contentAlignment = if (isCollapsed) Alignment.Center else Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NavIconView(icon = iconType, tint = iconTint, sizeDp = 18)
            if (!isCollapsed) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NavIconButton(
    iconType: NavIconType,
    contentDescription: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    sizeDp: Int = 36
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = when {
        isSelected -> Color(0xFF1E6AFF)
        isFocused -> Color(0x661E6AFF)
        else -> Color.Transparent
    }

    val border = if (isFocused && !isSelected) {
        Modifier.border(1.5.dp, Color(0xFF38BDF8), CircleShape)
    } else Modifier

    val iconTint = when {
        isSelected || isFocused -> Color.White
        else -> Color(0xFFE2E8F0)
    }

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bg)
            .then(border)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        NavIconView(
            icon = iconType,
            tint = iconTint,
            sizeDp = 22
        )
    }
}

@Composable
private fun TopHeaderBar(
    isSearchMode: Boolean,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    onToggleSearch: () -> Unit,
    networkStatus: NetworkStatus,
    currentTime: String,
    onProfileClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    hasUpdate: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSearchMode) {
            Spacer(modifier = Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .width(280.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF161C27))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavIconView(icon = NavIconType.SEARCH, tint = Color(0xFF94A3B8), sizeDp = 16)
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChanged,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    singleLine = true,
                    cursorBrush = SolidColor(Color(0xFF1E6AFF)),
                    modifier = Modifier.weight(1f)
                ) { innerTextField ->
                    if (searchQuery.isEmpty()) {
                        Text("Buscar canal o película…", color = Color(0xFF64748B), fontSize = 13.sp)
                    }
                    innerTextField()
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HeaderIconButton(
                icon = HeaderIcon.SEARCH,
                contentDescription = "Buscar",
                onClick = onToggleSearch
            )
            HeaderIconButton(
                icon = HeaderIcon.FILTER,
                contentDescription = "Filtro de señal",
                onClick = {}
            )
            HeaderIconButton(
                icon = HeaderIcon.PROFILE,
                contentDescription = "Perfil",
                onClick = onProfileClick
            )
            HeaderIconButton(
                icon = HeaderIcon.NOTIFICATIONS,
                contentDescription = if (hasUpdate) {
                    "Notificaciones, actualización disponible"
                } else {
                    "Notificaciones"
                },
                onClick = onNotificationsClick,
                showBadge = hasUpdate
            )
            NetworkIndicator(status = networkStatus)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 4.dp)
            ) {
                HeaderIconView(
                    icon = HeaderIcon.CLOCK,
                    tint = Color(0xFFCBD5E1)
                )
                Text(
                    text = currentTime,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    color = Color.White
                )
            }
            HeaderIconButton(
                icon = HeaderIcon.SETTINGS,
                contentDescription = "Ajustes",
                onClick = onSettingsClick
            )
        }
    }
}

@Composable
private fun CenterPlayerPreviewBox(
    modifier: Modifier = Modifier,
    activeStream: Stream?,
    player: ExoPlayer?,
    showLiveLogo: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onPlayStream: (Stream) -> Unit,
    onRefresh: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }

    val borderModifier = if (isFocused) {
        Modifier.border(3.5.dp, Color(0xFF38BDF8), RoundedCornerShape(16.dp))
    } else {
        Modifier.border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
    }

    val containerColor = if (isFocused) Color(0xFF1A2234) else Color(0xFF111622)

    DisposableEffect(player, activeStream?.streamId) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = (playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_READY) {
                    hasError = false
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                hasError = true
                isBuffering = false
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
        }
    }

    Card(
        onClick = {
            if (activeStream != null) {
                onPlayStream(activeStream)
            } else if (!isLoading) {
                onRefresh()
            }
        },
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .then(borderModifier),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (activeStream != null && player != null && !hasError) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        createPlayerView(viewContext, player, showControls = false)
                    },
                    update = { playerView ->
                        playerView.player = player
                    },
                    onRelease = { playerView ->
                        playerView.player = null
                    }
                )
            } else {
                val poster = activeStream?.thumbnail ?: activeStream?.logo
                if (!poster.isNullOrBlank()) {
                    AsyncImage(
                        model = poster,
                        contentDescription = activeStream?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xBB0A0D14))
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.banner),
                        contentDescription = stringResource(id = R.string.app_name),
                        contentScale = ContentScale.Fit,
                        alpha = 0.22f,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA0A0D14))
                    )
                }
            }

            if (isBuffering && activeStream != null && !hasError) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                }
            }

            if (activeStream != null && showLiveLogo && !activeStream.logo.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .background(Color(0xAA000000), CircleShape)
                        .padding(6.dp)
                ) {
                    AsyncImage(
                        model = activeStream.logo,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp).clip(CircleShape)
                    )
                }
            }

            if (activeStream == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when {
                            isLoading -> {
                                CircularProgressIndicator(color = Color(0xFF1E6AFF))
                                Text(
                                    text = "Cargando canales...",
                                    color = Color(0xFFCBD5E1),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            errorMessage != null -> {
                                NavIconView(icon = NavIconType.TV, tint = Color(0xFF64748B), sizeDp = 44)
                                Text(
                                    text = errorMessage,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                TextButton(onClick = onRefresh) {
                                    Text("Reintentar")
                                }
                            }
                            else -> {
                                NavIconView(icon = NavIconType.TV, tint = Color(0xFF64748B), sizeDp = 48)
                                Text(
                                    text = "Selecciona un canal para comenzar",
                                    color = Color(0xFF94A3B8),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            if (activeStream != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xDD0A0D14))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (activeStream.isLive) "#EN VIVO" else "#CONTENIDO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = activeStream.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        FullscreenPlayButton(onClick = { onPlayStream(activeStream) })
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenPlayButton(onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = if (isFocused) Color(0xFF1E6AFF) else Color(0xCC0F172A)
    val border = if (isFocused) Modifier.border(2.dp, Color.White, RoundedCornerShape(20.dp)) else Modifier

    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .then(border)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NavIconView(icon = NavIconType.EXPAND, tint = Color.White, sizeDp = 15)
            Text(
                text = "Reproducir",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                ),
                color = Color.White
            )
        }
    }
}

@Composable
private fun RightChannelListSidebar(
    modifier: Modifier = Modifier,
    sectionTitle: String,
    streams: List<Stream>,
    selectedStreamId: Long?,
    favoriteIds: Set<String>,
    showLiveLogos: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onStreamFocused: (Stream) -> Unit,
    onStreamSelected: (Stream) -> Unit,
    onFavoriteToggle: (Stream) -> Unit,
    onRefresh: () -> Unit
) {
    val listState = rememberLazyListState()
    var didScrollToInitialSelection by remember { mutableStateOf(false) }

    LaunchedEffect(streams, selectedStreamId) {
        if (!didScrollToInitialSelection && streams.isNotEmpty()) {
            val initialIndex = streams
                .indexOfFirst { it.streamId == selectedStreamId }
                .takeIf { it >= 0 }
                ?: 0
            listState.scrollToItem(initialIndex)
            didScrollToInitialSelection = true
        }
    }

    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp, horizontal = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = "${streams.size} elementos",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when {
                isLoading && streams.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ChannelListHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Color(0xFF1E6AFF))
                    }
                }
                errorMessage != null && streams.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ChannelListHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                            TextButton(onClick = onRefresh) { Text("Reintentar") }
                        }
                    }
                }
                streams.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ChannelListHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No hay elementos disponibles", color = Color(0xFF94A3B8), fontSize = 13.sp)
                            TextButton(onClick = onRefresh) { Text("Actualizar") }
                        }
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ChannelListHeight)
                    ) {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(ChannelRowSpacing),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(streams, key = Stream::streamId) { stream ->
                                TvChannelCard(
                                    stream = stream,
                                    isSelected = stream.streamId == selectedStreamId,
                                    isFavorite = stream.streamId.toString() in favoriteIds,
                                    showLogo = showLiveLogos,
                                    onFocused = { onStreamFocused(stream) },
                                    onSelected = { onStreamSelected(stream) },
                                    onFavoriteToggle = { onFavoriteToggle(stream) }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 2.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xAA0F141E)),
                            contentAlignment = Alignment.Center
                        ) {
                            NavIconView(icon = NavIconType.DOWN_ARROW, tint = Color(0xFF94A3B8), sizeDp = 12)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvChannelCard(
    stream: Stream,
    isSelected: Boolean,
    isFavorite: Boolean,
    showLogo: Boolean,
    onFocused: () -> Unit,
    onSelected: () -> Unit,
    onFavoriteToggle: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = if (isFocused) Color(0xFF1E6AFF) else Color.Transparent
    val border = if (isFocused) {
        Modifier.border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(10.dp))
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ChannelRowHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .then(border)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused && !isSelected) {
                    onFocused()
                }
            }
            .clickable(onClick = onSelected)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showLogo && (!stream.logo.isNullOrBlank() || !stream.thumbnail.isNullOrBlank())) {
                    AsyncImage(
                        model = stream.logo ?: stream.thumbnail,
                        contentDescription = null,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1E293B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stream.title.take(2).uppercase(),
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = stream.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onFavoriteToggle),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isFavorite) "★" else "☆",
                    color = if (isFavorite) Color(0xFFF59E0B) else Color(0xFF64748B),
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun MediaLibraryScreen(
    section: CatalogSection,
    streams: List<Stream>,
    categories: List<Category>,
    selectedCategoryId: Long?,
    isLoading: Boolean,
    errorMessage: String?,
    onCategorySelected: (Long?) -> Unit,
    onSelectStream: (Stream) -> Unit,
    onRefresh: () -> Unit
) {
    val filteredStreams = selectedCategoryId?.let { categoryId ->
        streams.filter { it.categoryId == categoryId }
    } ?: streams
    var focusedStream by remember(section, selectedCategoryId) { mutableStateOf<Stream?>(null) }
    val backdropSources = remember(focusedStream?.streamId, focusedStream?.thumbnail, focusedStream?.logo) {
        listOfNotNull(focusedStream?.thumbnail, focusedStream?.logo)
            .map { it.trim() }
            .filter(String::isNotEmpty)
            .distinct()
    }
    var failedBackdropSources by remember(backdropSources) { mutableStateOf(emptySet<String>()) }
    val backdropSource = backdropSources.firstOrNull { it !in failedBackdropSources }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0A0D14)) {
        Box(modifier = Modifier.fillMaxSize()) {
            backdropSource?.let { source ->
                AsyncImage(
                    model = source,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onError = { failedBackdropSources = failedBackdropSources + source }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB80A0D14))
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                    if (streams.isEmpty()) Button(onClick = onRefresh) { Text("Reintentar") }
                }

                when {
                    isLoading && streams.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF1E6AFF))
                        }
                    }
                    streams.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No hay contenidos en esta sección.", color = Color(0xFF94A3B8))
                        }
                    }
                    else -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "all_categories") {
                                ContentCategoryCard(
                                    name = "Todas",
                                    count = streams.size,
                                    selected = selectedCategoryId == null,
                                    onClick = { onCategorySelected(null) }
                                )
                            }
                            items(categories, key = Category::categoryId) { category ->
                                ContentCategoryCard(
                                    name = category.name,
                                    count = streams.count { it.categoryId == category.categoryId },
                                    selected = selectedCategoryId == category.categoryId,
                                    onClick = { onCategorySelected(category.categoryId) }
                                )
                            }
                        }
                        Text(
                            text = "${filteredStreams.size} títulos",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF94A3B8)
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 120.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            gridItems(filteredStreams, key = Stream::streamId) { stream ->
                                TvPosterCard(
                                    stream = stream,
                                    onClick = { onSelectStream(stream) },
                                    onCardFocusChanged = { focused, hasFocus ->
                                        if (hasFocus) {
                                            focusedStream = focused
                                        } else if (focusedStream?.streamId == focused.streamId) {
                                            focusedStream = null
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContentCategoryCard(
    name: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .width(135.dp)
            .height(54.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .then(
                if (isFocused) Modifier.border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(12.dp))
                else Modifier
            ),
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (isFocused) Color(0xFF1E6AFF) else Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "$count títulos",
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) Color.White.copy(alpha = 0.8f) else Color(0xFF64748B)
            )
        }
    }
}


internal enum class NavIconType {
    TV,
    DESTACADOS,
    PELICULA,
    SERIES,
    KIDS,
    ANIME,
    EXPLORAR,
    GRID,
    STAR,
    SEARCH,
    FILTER,
    EXPAND,
    DOWN_ARROW
}

@Composable
internal fun NavIconView(
    icon: NavIconType,
    tint: Color,
    sizeDp: Int = 18
) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 2f, cap = StrokeCap.Round)
            when (icon) {
                NavIconType.TV -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(2f, 4f),
                        size = Size(20f, 13f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f),
                        style = stroke
                    )
                    drawLine(tint, Offset(8f, 20f), Offset(16f, 20f), strokeWidth = 2f, cap = StrokeCap.Round)
                    drawLine(tint, Offset(12f, 17f), Offset(12f, 20f), strokeWidth = 2f, cap = StrokeCap.Round)
                }
                NavIconType.DESTACADOS -> {
                    val star = Path().apply {
                        moveTo(12f, 2f)
                        lineTo(15f, 9f)
                        lineTo(22f, 9f)
                        lineTo(16.5f, 13.5f)
                        lineTo(18.5f, 21f)
                        lineTo(12f, 16.5f)
                        lineTo(5.5f, 21f)
                        lineTo(7.5f, 13.5f)
                        lineTo(2f, 9f)
                        lineTo(9f, 9f)
                        close()
                    }
                    drawPath(star, color = tint, style = stroke)
                }
                NavIconType.PELICULA -> {
                    drawRect(color = tint, topLeft = Offset(3f, 4f), size = Size(18f, 16f), style = stroke)
                    drawLine(tint, Offset(3f, 9f), Offset(21f, 9f), strokeWidth = 1.8f)
                    drawLine(tint, Offset(8f, 4f), Offset(8f, 9f), strokeWidth = 1.8f)
                    drawLine(tint, Offset(14f, 4f), Offset(14f, 9f), strokeWidth = 1.8f)
                }
                NavIconType.SERIES -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(4f, 7f),
                        size = Size(16f, 13f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f),
                        style = stroke
                    )
                    drawLine(tint, Offset(6f, 4f), Offset(18f, 4f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                }
                NavIconType.KIDS -> {
                    drawCircle(color = tint, radius = 9f, center = Offset(12f, 12f), style = stroke)
                    drawCircle(color = tint, radius = 1.2f, center = Offset(9f, 10f))
                    drawCircle(color = tint, radius = 1.2f, center = Offset(15f, 10f))
                    drawArc(
                        color = tint,
                        startAngle = 20f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(8f, 11f),
                        size = Size(8f, 6f),
                        style = stroke
                    )
                }
                NavIconType.ANIME -> {
                    val sparkles = Path().apply {
                        moveTo(12f, 3f)
                        lineTo(14f, 9f)
                        lineTo(20f, 11f)
                        lineTo(14f, 13f)
                        lineTo(12f, 19f)
                        lineTo(10f, 13f)
                        lineTo(4f, 11f)
                        lineTo(10f, 9f)
                        close()
                    }
                    drawPath(sparkles, color = tint, style = stroke)
                }
                NavIconType.EXPLORAR -> {
                    drawCircle(color = tint, radius = 9f, center = Offset(12f, 12f), style = stroke)
                    val needle = Path().apply {
                        moveTo(12f, 7f)
                        lineTo(14.5f, 14.5f)
                        lineTo(7f, 12f)
                        lineTo(9.5f, 9.5f)
                        close()
                    }
                    drawPath(needle, color = tint, style = stroke)
                }
                NavIconType.GRID -> {
                    drawRoundRect(color = tint, topLeft = Offset(3f, 3f), size = Size(7f, 7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f, 1.5f), style = stroke)
                    drawRoundRect(color = tint, topLeft = Offset(14f, 3f), size = Size(7f, 7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f, 1.5f), style = stroke)
                    drawRoundRect(color = tint, topLeft = Offset(3f, 14f), size = Size(7f, 7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f, 1.5f), style = stroke)
                    drawRoundRect(color = tint, topLeft = Offset(14f, 14f), size = Size(7f, 7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f, 1.5f), style = stroke)
                }
                NavIconType.STAR -> {
                    val star = Path().apply {
                        moveTo(12f, 3f)
                        lineTo(14.8f, 9.2f)
                        lineTo(21f, 9.5f)
                        lineTo(16f, 13.8f)
                        lineTo(17.8f, 20f)
                        lineTo(12f, 16.5f)
                        lineTo(6.2f, 20f)
                        lineTo(8f, 13.8f)
                        lineTo(3f, 9.5f)
                        lineTo(9.2f, 9.2f)
                        close()
                    }
                    drawPath(star, color = tint, style = stroke)
                }
                NavIconType.SEARCH -> {
                    drawCircle(color = tint, radius = 6.5f, center = Offset(10f, 10f), style = stroke)
                    drawLine(tint, Offset(15f, 15f), Offset(20f, 20f), strokeWidth = 2.2f, cap = StrokeCap.Round)
                }
                NavIconType.FILTER -> {
                    drawLine(tint, Offset(4f, 7f), Offset(20f, 7f), strokeWidth = 2f, cap = StrokeCap.Round)
                    drawLine(tint, Offset(7f, 12f), Offset(17f, 12f), strokeWidth = 2f, cap = StrokeCap.Round)
                    drawLine(tint, Offset(10f, 17f), Offset(14f, 17f), strokeWidth = 2f, cap = StrokeCap.Round)
                }
                NavIconType.EXPAND -> {
                    drawLine(tint, Offset(4f, 9f), Offset(4f, 4f), strokeWidth = 2f)
                    drawLine(tint, Offset(4f, 4f), Offset(9f, 4f), strokeWidth = 2f)

                    drawLine(tint, Offset(20f, 9f), Offset(20f, 4f), strokeWidth = 2f)
                    drawLine(tint, Offset(20f, 4f), Offset(15f, 4f), strokeWidth = 2f)

                    drawLine(tint, Offset(4f, 15f), Offset(4f, 20f), strokeWidth = 2f)
                    drawLine(tint, Offset(4f, 20f), Offset(9f, 20f), strokeWidth = 2f)

                    drawLine(tint, Offset(20f, 15f), Offset(20f, 20f), strokeWidth = 2f)
                    drawLine(tint, Offset(20f, 20f), Offset(15f, 20f), strokeWidth = 2f)
                }
                NavIconType.DOWN_ARROW -> {
                    val arrow = Path().apply {
                        moveTo(6f, 9f)
                        lineTo(12f, 15f)
                        lineTo(18f, 9f)
                    }
                    drawPath(arrow, color = tint, style = stroke)
                }
            }
        }
    }
}

private val KIDS_KEYWORDS = listOf(
    "infantil", "infantiles", "kids", "cartoon", "dibujos", "disney junior",
    "nick jr", "nickelodeon", "baby tv", "toonavision"
)

private val ANIME_KEYWORDS = listOf(
    "anime", "otaku", "crunchyroll", "dragon ball", "naruto", "one piece",
    "pokemon", "animax", "japon"
)

private enum class NetworkType {
    NONE,
    WIFI,
    ETHERNET
}

private data class NetworkStatus(
    val type: NetworkType,
    val connected: Boolean,
    val signalLevel: Int? = null // Only for WiFi
)

private enum class HeaderIcon {
    NETWORK, // Dynamic: WiFi/Ethernet/Offline
    CLOCK,
    PROFILE,
    SETTINGS,
    NOTIFICATIONS,
    SEARCH,
    FILTER
}

@Composable
private fun HeaderIconButton(
    icon: HeaderIcon,
    contentDescription: String,
    onClick: () -> Unit,
    showBadge: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = if (isFocused) Color(0xFF1E6AFF) else Color(0xFF141A26)
    val focusBorder = if (isFocused) {
        Modifier.border(1.5.dp, Color(0xFF38BDF8), CircleShape)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .onFocusChanged { isFocused = it.isFocused }
            .then(focusBorder)
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        HeaderIconView(icon = icon, tint = Color.White)
        if (showBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                    .border(1.dp, Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun NetworkIndicator(status: NetworkStatus) {
    val description = when (status.type) {
        NetworkType.ETHERNET -> if (status.connected) "Conectado por cable (Ethernet)" else "Sin conexión"
        NetworkType.WIFI -> when {
            !status.connected -> "Wi-Fi desconectado"
            status.signalLevel == null -> "Wi-Fi conectado"
            else -> "Wi-Fi, señal ${status.signalLevel + 1} de 5"
        }
        NetworkType.NONE -> "Sin conexión a internet"
    }
    val tint = if (status.connected) Color(0xFF38BDF8) else Color(0xFF64748B)
    Box(
        modifier = Modifier
            .size(38.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        HeaderIconView(icon = HeaderIcon.NETWORK, tint = tint, networkStatus = status)
    }
}

@Composable
private fun HeaderIconView(
    icon: HeaderIcon,
    tint: Color,
    networkStatus: NetworkStatus? = null
) {
    Canvas(modifier = Modifier.size(18.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 2f, cap = StrokeCap.Round)
            when (icon) {
                HeaderIcon.NETWORK -> {
                    val status = networkStatus ?: NetworkStatus(NetworkType.NONE, false)
                    when (status.type) {
                        NetworkType.ETHERNET -> {
                            // Ethernet/cable icon - RJ45 connector
                            val connected = status.connected
                            val alpha = if (connected) 1f else 0.3f
                            // Cable body
                            drawRect(
                                color = tint.copy(alpha = alpha),
                                topLeft = Offset(6f, 10f),
                                size = Size(12f, 3f),
                                style = Fill
                            )
                            // Left connector
                            drawRect(
                                color = tint.copy(alpha = alpha),
                                topLeft = Offset(4f, 9f),
                                size = Size(3f, 5f),
                                style = Fill
                            )
                            drawRect(
                                color = tint.copy(alpha = alpha),
                                topLeft = Offset(3f, 10f),
                                size = Size(2f, 3f),
                                style = Fill
                            )
                            // Right connector
                            drawRect(
                                color = tint.copy(alpha = alpha),
                                topLeft = Offset(19f, 9f),
                                size = Size(3f, 5f),
                                style = Fill
                            )
                            drawRect(
                                color = tint.copy(alpha = alpha),
                                topLeft = Offset(20f, 10f),
                                size = Size(2f, 3f),
                                style = Fill
                            )
                            // Gold contacts on connectors
                            if (connected) {
                                drawRect(
                                    color = Color(0xFFFFD700).copy(alpha = alpha),
                                    topLeft = Offset(4.5f, 10.5f),
                                    size = Size(1.5f, 1.5f),
                                    style = Fill
                                )
                                drawRect(
                                    color = Color(0xFFFFD700).copy(alpha = alpha),
                                    topLeft = Offset(19.5f, 10.5f),
                                    size = Size(1.5f, 1.5f),
                                    style = Fill
                                )
                            }
                        }
                        NetworkType.WIFI -> {
                            val signalLevel = status.signalLevel ?: -1
                            val connected = status.connected
                            val arcSizes = listOf(20f, 15f, 10f, 5f)
                            arcSizes.forEachIndexed { index, arcSize ->
                                val offset = (24f - arcSize) / 2f
                                drawArc(
                                    color = tint.copy(
                                        alpha = if (
                                            connected && signalLevel >= 4 - index
                                        ) 1f else 0.3f
                                    ),
                                    startAngle = 220f,
                                    sweepAngle = 100f,
                                    useCenter = false,
                                    topLeft = Offset(offset, offset),
                                    size = Size(arcSize, arcSize),
                                    style = stroke
                                )
                            }
                            drawCircle(
                                color = tint,
                                radius = 1.5f,
                                center = Offset(12f, 20f),
                                alpha = if (connected) 1f else 0.3f
                            )
                        }
                        NetworkType.NONE -> {
                            // Disconnected/crossed out icon
                            val arcSizes = listOf(20f, 15f, 10f, 5f)
                            arcSizes.forEachIndexed { index, arcSize ->
                                val offset = (24f - arcSize) / 2f
                                drawArc(
                                    color = tint.copy(alpha = 0.3f),
                                    startAngle = 220f,
                                    sweepAngle = 100f,
                                    useCenter = false,
                                    topLeft = Offset(offset, offset),
                                    size = Size(arcSize, arcSize),
                                    style = stroke
                                )
                            }
                            drawCircle(
                                color = tint.copy(alpha = 0.3f),
                                radius = 1.5f,
                                center = Offset(12f, 20f)
                            )
                            // Cross line
                            drawLine(
                                color = tint.copy(alpha = 0.6f),
                                Offset(4f, 22f),
                                Offset(20f, 6f),
                                strokeWidth = 2f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
                HeaderIcon.CLOCK -> {
                    drawCircle(color = tint, radius = 9f, center = Offset(12f, 12f), style = stroke)
                    drawLine(tint, Offset(12f, 6f), Offset(12f, 12f), strokeWidth = 2f, cap = StrokeCap.Round)
                    drawLine(tint, Offset(12f, 12f), Offset(16f, 14f), strokeWidth = 2f, cap = StrokeCap.Round)
                }
                HeaderIcon.PROFILE -> {
                    drawCircle(color = tint, radius = 3.5f, center = Offset(12f, 8f), style = stroke)
                    drawArc(
                        color = tint,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(4f, 12f),
                        size = Size(16f, 12f),
                        style = stroke
                    )
                }
                HeaderIcon.SETTINGS -> {
                    listOf(6f, 12f, 18f).forEachIndexed { index, y ->
                        drawLine(tint, Offset(4f, y), Offset(20f, y), strokeWidth = 2f, cap = StrokeCap.Round)
                        drawCircle(
                            color = tint,
                            radius = 2f,
                            center = Offset(listOf(9f, 15f, 11f)[index], y)
                        )
                    }
                }
                HeaderIcon.NOTIFICATIONS -> {
                    val bell = Path().apply {
                        moveTo(18f, 16f)
                        lineTo(6f, 16f)
                        quadraticTo(8f, 14f, 8f, 10f)
                        quadraticTo(8f, 5f, 12f, 5f)
                        quadraticTo(16f, 5f, 16f, 10f)
                        quadraticTo(16f, 14f, 18f, 16f)
                        close()
                    }
                    drawPath(path = bell, color = tint, style = stroke)
                    drawArc(
                        color = tint,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(9f, 16f),
                        size = Size(6f, 5f),
                        style = stroke
                    )
                }
                HeaderIcon.SEARCH -> {
                    drawCircle(color = tint, radius = 6.5f, center = Offset(10f, 10f), style = stroke)
                    drawLine(tint, Offset(15f, 15f), Offset(20f, 20f), strokeWidth = 2.2f, cap = StrokeCap.Round)
                }
                HeaderIcon.FILTER -> {
                    drawLine(tint, Offset(4f, 7f), Offset(20f, 7f), strokeWidth = 2f, cap = StrokeCap.Round)
                    drawLine(tint, Offset(7f, 12f), Offset(17f, 12f), strokeWidth = 2f, cap = StrokeCap.Round)
                    drawLine(tint, Offset(10f, 17f), Offset(14f, 17f), strokeWidth = 2f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun readNetworkStatus(context: Context): NetworkStatus {
    return try {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatus(NetworkType.NONE, false)
        val network = connectivityManager.activeNetwork
            ?: return NetworkStatus(NetworkType.NONE, false)
        val capabilities = connectivityManager.getNetworkCapabilities(network)
            ?: return NetworkStatus(NetworkType.NONE, false)

        // Check for Ethernet first
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            return NetworkStatus(NetworkType.ETHERNET, true)
        }

        // Check for WiFi
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val wifiInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    capabilities.transportInfo as? WifiInfo
                } catch (_: Throwable) {
                    wifiManager?.connectionInfo
                }
            } else {
                wifiManager?.connectionInfo
            }
            val rssi = wifiInfo?.rssi ?: -127
            if (rssi <= -127) {
                return NetworkStatus(NetworkType.WIFI, true, null)
            }

            val level = when {
                rssi >= -55 -> 4
                rssi >= -65 -> 3
                rssi >= -75 -> 2
                rssi >= -85 -> 1
                else -> 0
            }
            return NetworkStatus(NetworkType.WIFI, true, level)
        }

        // Other transport (VPN, cellular, etc.) - treat as connected but unknown type
        return NetworkStatus(NetworkType.NONE, true)
    } catch (_: Throwable) {
        NetworkStatus(NetworkType.NONE, false)
    }
}

@Composable
private fun AnimatedBackground(content: @Composable () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "christmas_anim")
    val snowProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_progress"
    )

    val snowflakes = remember {
        List(45) { index ->
            Snowflake(
                x = (index * 37) % 1000 / 1000f,
                speed = 0.4f + ((index * 11) % 10) / 10f,
                size = 1.5f + (index % 4).toFloat(),
                alpha = 0.25f + ((index * 7) % 7) / 10f,
                driftFactor = ((index % 5) - 2).toFloat() * 12f
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF060B14)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF0F172A),
                                Color(0xFF060B14),
                                Color(0xFF030508)
                            ),
                            radius = 1500f
                        )
                    )
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height

                snowflakes.forEach { flake ->
                    val yPos = ((flake.x * height + (snowProgress * height * flake.speed)) % height)
                    val xPos = (width * flake.x + kotlin.math.sin((snowProgress * 2 * Math.PI) + flake.x * 10) * flake.driftFactor).toFloat()
                        .coerceIn(0f, width)

                    drawCircle(
                        color = Color.White.copy(alpha = flake.alpha),
                        radius = flake.size,
                        center = androidx.compose.ui.geometry.Offset(xPos, yPos)
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

private data class Snowflake(
    val x: Float,
    val speed: Float,
    val size: Float,
    val alpha: Float,
    val driftFactor: Float
)

@Composable
private fun FeaturedContentScreen(
    streams: List<Stream>,
    onSelectStream: (Stream) -> Unit,
    onRefresh: () -> Unit
) {
    val movies = remember(streams) { streams.filter { it.isMovie || (!it.isLive && !it.isSeries) } }
    val series = remember(streams) { streams.filter { it.isSeries } }

    var focusedStream by remember { mutableStateOf<Stream?>(null) }
    val backdropSources = remember(focusedStream?.streamId, focusedStream?.thumbnail, focusedStream?.logo) {
        listOfNotNull(focusedStream?.thumbnail, focusedStream?.logo)
            .map { it.trim() }
            .filter(String::isNotEmpty)
            .distinct()
    }
    var failedBackdropSources by remember(backdropSources) { mutableStateOf(emptySet<String>()) }
    val backdropSource = backdropSources.firstOrNull { it !in failedBackdropSources }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0A0D14)) {
        Box(modifier = Modifier.fillMaxSize()) {
            backdropSource?.let { source ->
                AsyncImage(
                    model = source,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onError = { failedBackdropSources = failedBackdropSources + source }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB80A0D14))
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (streams.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No hay contenidos destacados disponibles.", color = Color(0xFF94A3B8))
                            Button(onClick = onRefresh) { Text("Actualizar") }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        if (movies.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Películas destacadas",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(movies, key = Stream::streamId) { movie ->
                                        TvPosterCard(
                                            stream = movie,
                                            onClick = { onSelectStream(movie) },
                                            onCardFocusChanged = { focused, hasFocus ->
                                                if (hasFocus) {
                                                    focusedStream = focused
                                                } else if (focusedStream?.streamId == focused.streamId) {
                                                    focusedStream = null
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (series.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Series destacadas",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(series, key = Stream::streamId) { serie ->
                                        TvPosterCard(
                                            stream = serie,
                                            onClick = { onSelectStream(serie) },
                                            onCardFocusChanged = { focused, hasFocus ->
                                                if (hasFocus) {
                                                    focusedStream = focused
                                                } else if (focusedStream?.streamId == focused.streamId) {
                                                    focusedStream = null
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
