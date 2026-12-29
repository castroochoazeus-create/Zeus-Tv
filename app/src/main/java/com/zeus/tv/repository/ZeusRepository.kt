package com.zeus.tv.repository

import androidx.room.withTransaction
import com.zeus.tv.data.AppPreferences
import com.zeus.tv.data.ZeusDatabase
import com.zeus.tv.models.Category
import com.zeus.tv.models.Stream
import com.zeus.tv.models.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Main repository for Zeus TV application.
 * Handles all data operations and Xtream Codes API communication.
 */
const val XTREAM_SERIES_URL_PREFIX = "xtream-series://"

data class ServerConnectionInfo(
    val expirationTimestampSeconds: Long?,
    val activeConnections: Int?,
    val maximumConnections: Int?,
    val status: String? = null,
    val message: String? = null,
    val serverTimestampSeconds: Long? = null
)

data class SeriesEpisode(
    val stream: Stream,
    val seasonNumber: Int,
    val episodeNumber: Int
)

data class MovieDetails(
    val poster: String?,
    val plot: String?,
    val genre: String?,
    val releaseDate: String?,
    val duration: String?,
    val rating: String?,
    val director: String?,
    val cast: String?
)

class ZeusRepository(
    private val database: ZeusDatabase,
    private val userAgentProvider: () -> String = { AppPreferences.DEFAULT_USER_AGENT }
) {

    private val profileDao = database.profileDao()
    private val streamDao = database.streamDao()
    private val categoryDao = database.categoryDao()
    private val providerMovieIds = ConcurrentHashMap<Long, Long>()

    /**
     * Get all profiles as a Flow
     */
    fun getAllProfiles(): Flow<List<Profile>> = profileDao.getAllProfiles()

    /**
     * Get a specific profile by ID
     */
    suspend fun getProfileById(id: Long): Profile? = profileDao.getProfileById(id)

    /**
     * Get the active profile
     */
    suspend fun getActiveProfile(): Profile? = profileDao.getActiveProfile()

    /**
     * Create or update a profile
     */
    suspend fun saveProfile(profile: Profile): Long {
        return profileDao.insertProfile(profile)
    }

    /**
     * Update an existing profile
     */
    suspend fun updateProfile(profile: Profile) {
        profileDao.updateProfile(profile)
    }

    /**
     * Delete a profile and all associated data
     */
    suspend fun deleteProfile(profileId: Long) {
        val profile = profileDao.getProfileById(profileId) ?: return
        database.withTransaction {
            categoryDao.deleteCategoriesByProfile(profileId)
            streamDao.deleteStreamsByProfile(profileId)
            profileDao.deleteProfile(profile)
        }
    }

    /**
     * Get streams for a specific profile
     */
    fun getStreamsByProfile(profileId: Long): Flow<List<Stream>> =
        streamDao.getStreamsByProfile(profileId)

    suspend fun getServerConnectionInfo(profile: Profile): ServerConnectionInfo? =
        withContext(Dispatchers.IO) {
            if (profile.isM3U) return@withContext null
            val baseUrl = normalizeXtreamBaseUrl(profile.serverUrl)
            if (profile.username.isBlank() || profile.password.isBlank()) {
                throw IllegalArgumentException("Xtream username and password are required")
            }
            val response = XtreamJson.json.decodeFromString<XtreamAccountResponse>(
                fetchBody(buildXtreamAccountInfoUrl(baseUrl, profile))
            )
            val userInfo = response.userInfo
                ?: throw IOException("Account response did not contain user information")
            ServerConnectionInfo(
                expirationTimestampSeconds = (userInfo.expiration ?: userInfo.legacyExpiration)
                    .asLongOrNull(),
                activeConnections = (userInfo.activeConnections ?: userInfo.legacyActiveConnections)
                    .asIntOrNull(),
                maximumConnections = userInfo.maximumConnections.asIntOrNull(),
                status = userInfo.status?.contentOrNull?.trim()?.takeIf(String::isNotBlank),
                message = userInfo.message?.contentOrNull?.trim()?.takeIf(String::isNotBlank),
                serverTimestampSeconds = response.serverInfo?.timestampNow?.asLongOrNull()
            )
        }

    /**
     * Search streams by query
     */
    fun searchStreams(profileId: Long, query: String): Flow<List<Stream>> =
        streamDao.searchStreams(profileId, query)

    /**
     * Save streams for a profile (replaces existing)
     */
    suspend fun saveStreams(profileId: Long, streams: List<Stream>) {
        database.withTransaction {
            streamDao.deleteStreamsByProfile(profileId)
            streamDao.insertStreams(streams)
        }
    }

    suspend fun refreshCatalog(profile: Profile): List<Stream> = withContext(Dispatchers.IO) {
        val catalog = if (profile.isM3U) {
            loadM3uCatalog(profile)
        } else {
            loadXtreamCatalog(profile) { liveStreams, liveCategories ->
                if (liveStreams.isNotEmpty()) {
                    database.withTransaction {
                        streamDao.deleteLiveStreamsByProfile(profile.id)
                        if (liveCategories.isNotEmpty()) {
                            categoryDao.insertCategories(liveCategories)
                        }
                    }
                    liveStreams.chunked(500).forEach { chunk ->
                        streamDao.insertStreams(chunk)
                    }
                }
            }
        }
        val preservedStreams = if (catalog.failedSections.isEmpty()) {
            emptyList()
        } else {
            val existingStreams = streamDao.getStreamsSnapshot(profile.id)
            existingStreams.filter { stream ->
                (CatalogStreamType.LIVE in catalog.failedSections && stream.isLive) ||
                    (CatalogStreamType.MOVIES in catalog.failedSections && stream.isMovie && !stream.isSeries) ||
                    (CatalogStreamType.SERIES in catalog.failedSections && stream.isSeries)
            }
        }
        val preservedCategories = if (preservedStreams.isEmpty()) {
            emptyList()
        } else {
            val preservedCategoryIds = preservedStreams.map(Stream::categoryId).filter { it != 0L }.toSet()
            categoryDao.getCategoriesSnapshot(profile.id).filter { it.categoryId in preservedCategoryIds }
        }
        val allStreams = catalog.streams + preservedStreams
        val allCategories = (catalog.categories + preservedCategories).distinctBy(Category::categoryId)
        database.withTransaction {
            streamDao.deleteStreamsByProfile(profile.id)
            categoryDao.deleteCategoriesByProfile(profile.id)
            if (allCategories.isNotEmpty()) categoryDao.insertCategories(allCategories)
        }
        if (allStreams.isNotEmpty()) {
            allStreams.chunked(500).forEach { chunk ->
                streamDao.insertStreams(chunk)
            }
        }
        allStreams
    }

    suspend fun getMovieDetails(profile: Profile, movie: Stream): MovieDetails =
        withContext(Dispatchers.IO) {
            if (!movie.isMovie) throw IllegalArgumentException("The selected stream is not a movie")
            if (profile.isM3U) {
                return@withContext MovieDetails(
                    poster = movie.thumbnail ?: movie.logo,
                    plot = null,
                    genre = null,
                    releaseDate = null,
                    duration = null,
                    rating = movie.rating?.toString(),
                    director = null,
                    cast = null
                )
            }
            try {
                val baseUrl = normalizeXtreamBaseUrl(profile.serverUrl)
                if (profile.username.isBlank() || profile.password.isBlank()) {
                    throw IllegalArgumentException("Xtream username and password are required")
                }
                val movieId = providerMovieIds[movie.streamId]
                    ?: extractXtreamVodId(movie.streamUrl)
                if (movieId != null) {
                    val requestUrl = buildXtreamActionUrl(baseUrl, profile, "get_vod_info")
                        .newBuilder()
                        .addQueryParameter("vod_id", movieId.toString())
                        .build()
                    val info = XtreamJson.parseVodInfo(fetchBody(requestUrl))
                    if (info != null) {
                        return@withContext MovieDetails(
                            poster = info.poster ?: movie.thumbnail ?: movie.logo,
                            plot = info.plot,
                            genre = info.genre,
                            releaseDate = info.releaseDate,
                            duration = info.duration,
                            rating = info.rating,
                            director = info.director,
                            cast = info.cast
                        )
                    }
                }
            } catch (_: Exception) {
                // Fallback gracefully on any error
            }
            MovieDetails(
                poster = movie.thumbnail ?: movie.logo,
                plot = "Información detallada no disponible temporalmente.",
                genre = null,
                releaseDate = null,
                duration = null,
                rating = movie.rating?.toString(),
                director = null,
                cast = null
            )
        }

    suspend fun getSeriesEpisodes(profile: Profile, series: Stream): List<SeriesEpisode> =
        withContext(Dispatchers.IO) {
            val seriesId = series.streamUrl.removePrefix(XTREAM_SERIES_URL_PREFIX).toLongOrNull()
                ?: extractXtreamSeriesId(series.streamUrl)

            if (seriesId == null || profile.isM3U) {
                return@withContext listOf(
                    SeriesEpisode(
                        stream = series,
                        seasonNumber = 1,
                        episodeNumber = 1
                    )
                )
            }

            try {
                val baseUrl = normalizeXtreamBaseUrl(profile.serverUrl)
                if (profile.username.isBlank() || profile.password.isBlank()) {
                    throw IllegalArgumentException("Xtream username and password are required")
                }
                val requestUrl = buildXtreamActionUrl(baseUrl, profile, "get_series_info")
                    .newBuilder()
                    .addQueryParameter("series_id", seriesId.toString())
                    .build()
                val episodes = XtreamJson.parseEpisodes(fetchBody(requestUrl))
                    .groupBy { it.seasonNumber }
                    .toSortedMap()
                    .flatMap { entry ->
                        val seasonNumber = entry.key
                        entry.value
                            .sortedBy { it.episodeNumber ?: Int.MAX_VALUE }
                            .mapIndexed { index, episode ->
                                val extension = episode.containerExtension
                                    ?.takeIf { it.matches(Regex("[A-Za-z0-9]+")) }
                                    ?: "ts"
                                val streamUrl = episode.directSource?.takeIf(String::isNotBlank)
                                    ?: baseUrl.newBuilder()
                                        .addPathSegment("series")
                                        .addPathSegment(profile.username)
                                        .addPathSegment(profile.password)
                                        .addPathSegment("${episode.id}.$extension")
                                        .build()
                                        .toString()
                                val episodeNumber = episode.episodeNumber ?: (index + 1)
                                SeriesEpisode(
                                    stream = Stream(
                                        streamId = stableId(profile.id, "xtream:series:$seriesId:episode:${episode.id}"),
                                        profileId = profile.id,
                                        categoryId = series.categoryId,
                                        title = episode.title?.takeIf(String::isNotBlank) ?: "Episodio $episodeNumber",
                                        thumbnail = series.thumbnail,
                                        logo = series.logo,
                                        streamUrl = streamUrl,
                                        isSeries = true
                                    ),
                                    seasonNumber = seasonNumber,
                                    episodeNumber = episodeNumber
                                )
                            }
                    }
                if (episodes.isNotEmpty()) {
                    return@withContext episodes
                }
            } catch (_: Exception) {
                // Fallback gracefully on any error
            }

            listOf(
                SeriesEpisode(
                    stream = series,
                    seasonNumber = 1,
                    episodeNumber = 1
                )
            )
        }

    private fun loadM3uCatalog(profile: Profile): CatalogData {
        val playlistUrl = profile.serverUrl.trim().toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid playlist URL")
        val body = fetchBody(playlistUrl).removePrefix("\uFEFF")
        val streams = mutableListOf<Stream>()
        val categories = linkedMapOf<Long, Category>()
        var entry: M3uEntryMetadata? = null

        body.lineSequence().map(String::trim).forEach { line ->
            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val attributes = M3U_ATTRIBUTE_REGEX.findAll(line)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    entry = M3uEntryMetadata(
                        title = line.substringAfter(',', "").trim(),
                        name = attributes["tvg-name"],
                        logo = attributes["tvg-logo"],
                        group = attributes["group-title"],
                    )
                }
                line.isNotBlank() && !line.startsWith('#') -> {
                    val metadata = entry
                    if (metadata != null) {
                        val streamUrl = playlistUrl.resolve(line)?.toString() ?: line
                        val title = metadata.name?.takeIf(String::isNotBlank)
                            ?: metadata.title.takeIf(String::isNotBlank)
                            ?: streamUrl
                        val contentDescription = listOfNotNull(metadata.group, metadata.title, streamUrl)
                            .joinToString(" ")
                        val categoryName = metadata.group?.trim()?.takeIf(String::isNotBlank)
                        val categoryId = categoryName?.let { stableId(profile.id, "category:$it") } ?: 0L
                        if (categoryName != null && categoryId !in categories) {
                            categories[categoryId] = Category(
                                categoryId = categoryId,
                                profileId = profile.id,
                                name = categoryName,
                                order = categories.size
                            )
                        }
                        val isMovie = listOf("movie", "pelicula", "película", "vod")
                            .any { contentDescription.contains(it, ignoreCase = true) }
                        val isSeries = listOf("series", "serie", "episodio", "episode")
                            .any { contentDescription.contains(it, ignoreCase = true) }
                        streams += Stream(
                            streamId = stableId(profile.id, streamUrl),
                            profileId = profile.id,
                            categoryId = categoryId,
                            title = title,
                            thumbnail = metadata.logo,
                            logo = metadata.logo,
                            streamUrl = streamUrl,
                            isLive = !isMovie && !isSeries,
                            isMovie = isMovie,
                            isSeries = isSeries
                        )
                    }
                    entry = null
                }
            }
        }
        return CatalogData(streams, categories.values.toList())
    }

    private suspend fun loadXtreamCatalog(
        profile: Profile,
        onLiveReady: suspend (List<Stream>, List<Category>) -> Unit = { _, _ -> }
    ): CatalogData {
        val baseUrl = normalizeXtreamBaseUrl(profile.serverUrl)
        if (profile.username.isBlank() || profile.password.isBlank()) {
            throw IllegalArgumentException("Xtream username and password are required")
        }

        val failedSections = mutableSetOf<CatalogStreamType>()
        fun <T> loadSection(
            type: CatalogStreamType,
            action: String,
            parser: (String) -> List<T>
        ): List<T> {
            var lastError: Throwable? = null
            repeat(CATALOG_SECTION_ATTEMPTS) { attempt ->
                try {
                    return parser(fetchBody(buildXtreamActionUrl(baseUrl, profile, action)))
                } catch (error: SerializationException) {
                    lastError = error
                } catch (error: IOException) {
                    lastError = error
                }
                if (attempt < CATALOG_SECTION_ATTEMPTS - 1) {
                    Thread.sleep(CATALOG_SECTION_RETRY_DELAY_MS * (attempt + 1))
                }
            }
            failedSections += type
            if (failedSections.size == CatalogStreamType.entries.size) {
                throw lastError ?: SerializationException("Catalog response could not be read")
            }
            return emptyList()
        }

        val liveChannels = loadSection(CatalogStreamType.LIVE, "get_live_streams", XtreamJson::decodeLiveChannels)
        val liveCategories = runCatching {
            XtreamJson.decodeCategories(fetchBody(buildXtreamActionUrl(baseUrl, profile, "get_live_categories")))
        }.getOrDefault(emptyList()).filter { it.categoryId.isNotBlank() }
        val liveCategoryIds = liveCategories.associate {
            it.categoryId to stableId(profile.id, "category:${it.categoryId}")
        }
        val liveCategoryEntities = liveCategories.mapIndexed { index, category ->
            Category(
                categoryId = liveCategoryIds.getValue(category.categoryId),
                profileId = profile.id,
                name = category.name.ifBlank { "Categoría ${category.categoryId}" },
                order = index
            )
        }
        val liveStreams = liveChannels.mapNotNull { channel ->
            val channelId = channel.resolvedId
            if (channelId == 0L) return@mapNotNull null
            val extension = channel.containerExtension
                .takeIf { it.matches(Regex("[A-Za-z0-9]+")) }
                ?: "ts"
            val streamUrl = playableSource(channel.directSource) ?: baseUrl.newBuilder()
                .addPathSegment("live")
                .addPathSegment(profile.username)
                .addPathSegment(profile.password)
                .addPathSegment("$channelId.$extension")
                .build()
                .toString()
            Stream(
                streamId = stableId(profile.id, "xtream:$channelId"),
                profileId = profile.id,
                categoryId = channel.resolvedCategoryId.takeIf(String::isNotBlank)?.let {
                    liveCategoryIds[it] ?: stableId(profile.id, "category:$it")
                } ?: 0L,
                title = channel.resolvedName.ifBlank { "Canal $channelId" },
                thumbnail = channel.resolvedIcon.takeIf(String::isNotBlank),
                logo = channel.resolvedIcon.takeIf(String::isNotBlank),
                streamUrl = streamUrl,
                isLive = true
            )
        }

        if (CatalogStreamType.LIVE !in failedSections &&
            (liveStreams.isNotEmpty() || liveCategoryEntities.isNotEmpty())
        ) {
            onLiveReady(liveStreams, liveCategoryEntities)
        }

        val movies = loadSection(CatalogStreamType.MOVIES, "get_vod_streams", XtreamJson::decodeMovies)
        val series = loadSection(CatalogStreamType.SERIES, "get_series", XtreamJson::decodeSeries)

        val movieCategories = runCatching {
            XtreamJson.decodeCategories(fetchBody(buildXtreamActionUrl(baseUrl, profile, "get_vod_categories")))
        }.getOrDefault(emptyList()).filter { it.categoryId.isNotBlank() }
        val seriesCategories = runCatching {
            XtreamJson.decodeCategories(fetchBody(buildXtreamActionUrl(baseUrl, profile, "get_series_categories")))
        }.getOrDefault(emptyList()).filter { it.categoryId.isNotBlank() }
        val movieCategoryIds = movieCategories.associate {
            it.categoryId to stableId(profile.id, "movie-category:${it.categoryId}")
        }
        val seriesCategoryIds = seriesCategories.associate {
            it.categoryId to stableId(profile.id, "series-category:${it.categoryId}")
        }
        val categories = buildList {
            addAll(liveCategoryEntities)
            val movieOrder = size
            movieCategories.forEachIndexed { index, category ->
                add(
                    Category(
                        categoryId = movieCategoryIds.getValue(category.categoryId),
                        profileId = profile.id,
                        name = category.name.ifBlank { "Categoría ${category.categoryId}" },
                        order = movieOrder + index
                    )
                )
            }
            val seriesOrder = size
            seriesCategories.forEachIndexed { index, category ->
                add(
                    Category(
                        categoryId = seriesCategoryIds.getValue(category.categoryId),
                        profileId = profile.id,
                        name = category.name.ifBlank { "Categoría ${category.categoryId}" },
                        order = seriesOrder + index
                    )
                )
            }
        }

        val streams = buildList {
            addAll(liveStreams)
            movies.forEach { movie ->
                val movieId = movie.resolvedId
                if (movieId == 0L) return@forEach
                val zeusStreamId = stableId(profile.id, "xtream:movie:$movieId")
                providerMovieIds[zeusStreamId] = movieId
                val extension = movie.containerExtension
                    .takeIf { it.matches(Regex("[A-Za-z0-9]+")) }
                    ?: "mp4"
                val streamUrl = playableSource(movie.directSource) ?: baseUrl.newBuilder()
                    .addPathSegment("movie")
                    .addPathSegment(profile.username)
                    .addPathSegment(profile.password)
                    .addPathSegment("$movieId.$extension")
                    .build()
                    .toString()
                add(
                    Stream(
                        streamId = zeusStreamId,
                        profileId = profile.id,
                        categoryId = movie.resolvedCategoryId.takeIf(String::isNotBlank)?.let {
                            movieCategoryIds[it] ?: stableId(profile.id, "movie-category:$it")
                        } ?: 0L,
                        title = movie.resolvedName.ifBlank { "Película $movieId" },
                        thumbnail = movie.streamIcon.takeIf(String::isNotBlank),
                        logo = movie.streamIcon.takeIf(String::isNotBlank),
                        streamUrl = streamUrl,
                        isLive = false,
                        isMovie = true
                    )
                )
            }
            series.forEach { item ->
                val seriesId = item.resolvedId
                if (seriesId == 0L) return@forEach
                add(
                    Stream(
                        streamId = stableId(profile.id, "xtream:series:$seriesId"),
                        profileId = profile.id,
                        categoryId = item.categoryId.takeIf(String::isNotBlank)?.let {
                            seriesCategoryIds[it] ?: stableId(profile.id, "series-category:$it")
                        } ?: 0L,
                        title = item.name.ifBlank { "Serie $seriesId" },
                        thumbnail = item.cover.takeIf(String::isNotBlank),
                        logo = item.cover.takeIf(String::isNotBlank),
                        streamUrl = "$XTREAM_SERIES_URL_PREFIX$seriesId",
                        isLive = false,
                        isSeries = true
                    )
                )
            }
        }
        return CatalogData(streams, categories, failedSections)
    }

    private fun normalizeXtreamBaseUrl(rawUrl: String): HttpUrl {
        val parsed = rawUrl.trim().trimEnd('/').toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid Xtream server URL")
        val builder = parsed.newBuilder()
            .query(null)
            .fragment(null)
        val segments = parsed.pathSegments
        val lastSegment = segments.lastOrNull()?.lowercase()
        if (lastSegment in XTREAM_ENDPOINT_SEGMENTS) {
            builder.removePathSegment(segments.lastIndex)
        }
        return builder.build()
    }

    private fun playableSource(value: String): String? =
        value.takeIf {
            it.startsWith("http://") || it.startsWith("https://") || it.startsWith("/")
        }

    private fun extractXtreamVodId(streamUrl: String): Long? {
        val lastSegment = streamUrl.substringBefore('?').substringAfterLast('/')
        return lastSegment.substringBeforeLast('.', lastSegment).toLongOrNull()
    }

    private fun extractXtreamSeriesId(streamUrl: String): Long? {
        val lastSegment = streamUrl.substringBefore('?').substringAfterLast('/')
        return lastSegment.substringBeforeLast('.', lastSegment).toLongOrNull()
    }

    private fun buildXtreamAccountInfoUrl(baseUrl: HttpUrl, profile: Profile): HttpUrl =
        baseUrl.newBuilder()
            .query(null)
            .addPathSegment("player_api.php")
            .addQueryParameter("username", profile.username)
            .addQueryParameter("password", profile.password)
            .build()

    private fun buildXtreamActionUrl(baseUrl: HttpUrl, profile: Profile, action: String): HttpUrl =
        baseUrl.newBuilder()
            .query(null)
            .addPathSegment("player_api.php")
            .addQueryParameter("username", profile.username)
            .addQueryParameter("password", profile.password)
            .addQueryParameter("action", action)
            .build()

    private fun fetchBody(url: HttpUrl): String {
        val userAgent = userAgentProvider()
            .replace("\r", "")
            .replace("\n", "")
            .trim()
            .ifBlank { AppPreferences.DEFAULT_USER_AGENT }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        return httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Catalog request failed with HTTP ${response.code}")
            }
            response.body?.string() ?: throw IOException("Catalog response was empty")
        }
    }

    private fun stableId(profileId: Long, value: String): Long =
        UUID.nameUUIDFromBytes("$profileId:$value".toByteArray(Charsets.UTF_8)).mostSignificantBits and Long.MAX_VALUE

    private enum class CatalogStreamType {
        LIVE,
        MOVIES,
        SERIES
    }

    private data class CatalogData(
        val streams: List<Stream>,
        val categories: List<Category>,
        val failedSections: Set<CatalogStreamType> = emptySet()
    )

    private data class M3uEntryMetadata(
        val title: String,
        val name: String?,
        val logo: String?,
        val group: String?
    )

    @Serializable
    private data class XtreamAccountResponse(
        @SerialName("user_info") val userInfo: XtreamAccountUserInfo? = null,
        @SerialName("server_info") val serverInfo: XtreamAccountServerInfo? = null
    )

    @Serializable
    private data class XtreamAccountServerInfo(
        @SerialName("timestamp_now") val timestampNow: JsonPrimitive? = null
    )

    @Serializable
    private data class XtreamAccountUserInfo(
        @SerialName("exp_date") val expiration: JsonPrimitive? = null,
        @SerialName("expiration_date") val legacyExpiration: JsonPrimitive? = null,
        @SerialName("active_cons") val activeConnections: JsonPrimitive? = null,
        @SerialName("active_connections") val legacyActiveConnections: JsonPrimitive? = null,
        @SerialName("max_connections") val maximumConnections: JsonPrimitive? = null,
        @SerialName("status") val status: JsonPrimitive? = null,
        @SerialName("message") val message: JsonPrimitive? = null
    )

    private fun JsonPrimitive?.asLongOrNull(): Long? = this?.contentOrNull?.toLongOrNull()

    private fun JsonPrimitive?.asIntOrNull(): Int? = this?.contentOrNull?.toIntOrNull()

    private companion object {
        val httpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        const val CATALOG_SECTION_ATTEMPTS = 3
        const val CATALOG_SECTION_RETRY_DELAY_MS = 350L
        val M3U_ATTRIBUTE_REGEX = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")
        val XTREAM_ENDPOINT_SEGMENTS = setOf("player_api.php", "get.php", "xmltv.php", "panel_api.php")
    }

    /**
     * Get categories for a specific profile
     */
    fun getCategoriesByProfile(profileId: Long): Flow<List<Category>> =
        categoryDao.getCategoriesByProfile(profileId)

    /**
     * Save categories for a profile (replaces existing)
     */
    suspend fun saveCategories(profileId: Long, categories: List<Category>) {
        categoryDao.deleteCategoriesByProfile(profileId)
        categoryDao.insertCategories(categories)
    }

    /**
     * Mark profile as active
     */
    suspend fun setActiveProfile(profileId: Long) {
        profileDao.markProfileAsActive(profileId)
    }

    /**
     * Update watch position for a stream
     */
    suspend fun updateWatchPosition(streamId: Long, position: Long = 0) {
        streamDao.updateWatchPosition(streamId, System.currentTimeMillis(), position)
    }
}