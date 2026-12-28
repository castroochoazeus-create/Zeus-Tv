package com.zeus.tv.repository

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Xtream panels do not agree on JSON types. The same field arrives as a number,
 * a string, null, false, or a one-item array depending on the provider.
 */
internal object XtreamJson {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    fun decodeLiveChannels(body: String): List<XtreamLiveChannel> = decode(body)

    fun decodeMovies(body: String): List<XtreamVodMovie> = decode(body)

    fun decodeSeries(body: String): List<XtreamSeries> = decode(body)

    fun decodeCategories(body: String): List<XtreamCategory> = decode(body)

    fun parseEpisodes(body: String): List<ParsedXtreamEpisode> {
        val payload = parseElement(body) as? JsonObject ?: return emptyList()
        return parseEpisodeElement(payload["episodes"])
    }

    fun parseVodInfo(body: String): XtreamVodDetails? {
        val payload = parseElement(body) as? JsonObject ?: return null
        val infoObject = when (val info = payload["info"]) {
            is JsonObject -> info
            is JsonArray -> info.firstOrNull() as? JsonObject
            else -> null
        } ?: return null
        val decoded = runCatching { json.decodeFromJsonElement<XtreamVodInfo>(infoObject) }.getOrNull()
            ?: return null
        return XtreamVodDetails(
            poster = decoded.movieImage.ifBlank { null } ?: decoded.coverBig.ifBlank { null },
            plot = decoded.plot.ifBlank { null } ?: decoded.description.ifBlank { null },
            genre = decoded.genre.ifBlank { null },
            releaseDate = decoded.releaseDate.ifBlank { null } ?: decoded.legacyReleaseDate.ifBlank { null },
            duration = (decoded.duration ?: decoded.episodeRunTime)?.contentOrNull?.takeIf { it.isNotBlank() },
            rating = decoded.rating?.contentOrNull?.takeIf { it.isNotBlank() },
            director = decoded.director.ifBlank { null },
            cast = decoded.cast.ifBlank { null } ?: decoded.actors.ifBlank { null }
        )
    }

    private inline fun <reified T> decode(body: String): List<T> {
        val element = parseElement(body)
        val objects = objectList(element)
            ?: throw SerializationException("Catalog section was not a list")
        val decoded = objects.mapNotNull { item ->
            runCatching { json.decodeFromJsonElement<T>(item) }.getOrNull()
        }
        if (objects.isNotEmpty() && decoded.isEmpty()) {
            throw SerializationException("Catalog items could not be read")
        }
        return decoded
    }

    private fun parseElement(body: String): JsonElement {
        val trimmed = body.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true) || trimmed.equals("false", ignoreCase = true)) {
            return JsonArray(emptyList())
        }
        var element = json.parseToJsonElement(extractFirstJsonValue(trimmed))
        if (element is JsonPrimitive && element.isString) {
            val inner = element.content.trim()
            if (inner.startsWith("[") || inner.startsWith("{")) {
                element = json.parseToJsonElement(extractFirstJsonValue(inner))
            }
        }
        return element
    }

    private fun objectList(element: JsonElement): List<JsonObject>? = when (element) {
        is JsonArray -> {
            val objects = element.mapNotNull { it as? JsonObject }
            when {
                element.isEmpty() || objects.isNotEmpty() -> objects
                element.all { it is JsonNull } -> emptyList()
                else -> null
            }
        }
        is JsonObject -> {
            val wrapped = XTREAM_WRAPPER_KEYS.firstNotNullOfOrNull { key -> element[key] as? JsonArray }
            when {
                wrapped != null -> wrapped.mapNotNull { it as? JsonObject }
                else -> element.values.mapNotNull { it as? JsonObject }.takeIf { it.isNotEmpty() }
            }
        }
        is JsonPrimitive -> when {
            element is JsonNull -> emptyList()
            element.booleanOrNull == false -> emptyList()
            element.isString && element.content.isBlank() -> emptyList()
            else -> null
        }
    }

    private fun parseEpisodeElement(element: JsonElement?): List<ParsedXtreamEpisode> {
        if (element == null || element is JsonNull || element is JsonPrimitive) return emptyList()
        val grouped = when (element) {
            is JsonArray -> element.mapNotNull { it as? JsonObject }.map { episode ->
                (episode.longValue("season")?.toInt() ?: 1) to episode
            }
            is JsonObject -> element.entries.flatMap { (seasonKey, value) ->
                val seasonFromKey = seasonKey.toIntOrNull()
                episodeObjects(value).map { episode ->
                    (episode.longValue("season")?.toInt() ?: seasonFromKey ?: 1) to episode
                }
            }
        }
        return grouped.mapNotNull { pair ->
            val season = pair.first
            val episode = pair.second
            val id = episode.longValue("id") ?: episode.longValue("stream_id") ?: return@mapNotNull null
            ParsedXtreamEpisode(
                id = id,
                title = episode.textValue("title") ?: episode.textValue("name"),
                containerExtension = episode.textValue("container_extension"),
                episodeNumber = episode.longValue("episode_num")?.toInt(),
                directSource = episode.urlValue("direct_source"),
                seasonNumber = season
            )
        }
    }

    private fun episodeObjects(element: JsonElement): List<JsonObject> = when (element) {
        is JsonArray -> element.mapNotNull { it as? JsonObject }
        is JsonObject -> {
            val nested = element.values.mapNotNull { it as? JsonObject }
            if (element.longValue("id") != null || element.longValue("stream_id") != null) {
                listOf(element)
            } else {
                nested
            }
        }
        else -> emptyList()
    }

}

private val XTREAM_WRAPPER_KEYS = listOf(
    "data", "content", "js", "streams", "movies", "series", "categories", "result"
)

internal data class ParsedXtreamEpisode(
    val id: Long,
    val title: String?,
    val containerExtension: String?,
    val episodeNumber: Int?,
    val directSource: String?,
    val seasonNumber: Int
)

internal data class XtreamVodDetails(
    val poster: String?,
    val plot: String?,
    val genre: String?,
    val releaseDate: String?,
    val duration: String?,
    val rating: String?,
    val director: String?,
    val cast: String?
)

@Serializable
internal data class XtreamLiveChannel(
    @Serializable(FlexibleLongSerializer::class)
    @SerialName("stream_id") val streamId: Long = 0,
    @Serializable(FlexibleLongSerializer::class)
    @SerialName("id") val legacyId: Long = 0,
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("name") val name: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("title") val legacyTitle: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("stream_icon") val streamIcon: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("logo") val legacyIcon: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("container_extension") val containerExtension: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("category_id") val categoryId: String = "",
    @SerialName("category_ids") val categoryIds: JsonElement? = null,
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("direct_source") val directSource: String = ""
) {
    val resolvedId: Long get() = streamId.takeIf { it != 0L } ?: legacyId
    val resolvedName: String get() = name.ifBlank { legacyTitle }
    val resolvedIcon: String get() = streamIcon.ifBlank { legacyIcon }
    val resolvedCategoryId: String
        get() = categoryId.ifBlank { categoryIds?.textValueOrNull().orEmpty() }
}

@Serializable
internal data class XtreamVodMovie(
    @Serializable(FlexibleLongSerializer::class)
    @SerialName("stream_id") val streamId: Long = 0,
    @Serializable(FlexibleLongSerializer::class)
    @SerialName("id") val legacyId: Long = 0,
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("name") val name: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("title") val legacyTitle: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("stream_icon") val streamIcon: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("container_extension") val containerExtension: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("category_id") val categoryId: String = "",
    @SerialName("category_ids") val categoryIds: JsonElement? = null,
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("direct_source") val directSource: String = ""
) {
    val resolvedId: Long get() = streamId.takeIf { it != 0L } ?: legacyId
    val resolvedName: String get() = name.ifBlank { legacyTitle }
    val resolvedCategoryId: String
        get() = categoryId.ifBlank { categoryIds?.textValueOrNull().orEmpty() }
}

@Serializable
internal data class XtreamCategory(
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("category_id") val categoryId: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("category_name") val name: String = ""
)

@Serializable
internal data class XtreamSeries(
    @Serializable(FlexibleLongSerializer::class)
    @SerialName("series_id") val seriesId: Long = 0,
    @Serializable(FlexibleLongSerializer::class)
    @SerialName("id") val legacyId: Long = 0,
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("name") val name: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("cover") val cover: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("category_id") val categoryId: String = ""
) {
    val resolvedId: Long get() = seriesId.takeIf { it != 0L } ?: legacyId
}

@Serializable
private data class XtreamVodInfo(
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("movie_image") val movieImage: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("cover_big") val coverBig: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("plot") val plot: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("description") val description: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("genre") val genre: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("releasedate") val releaseDate: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("releaseDate") val legacyReleaseDate: String = "",
    @SerialName("duration") val duration: JsonPrimitive? = null,
    @SerialName("episode_run_time") val episodeRunTime: JsonPrimitive? = null,
    @SerialName("rating") val rating: JsonPrimitive? = null,
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("director") val director: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("cast") val cast: String = "",
    @Serializable(FlexibleStringSerializer::class)
    @SerialName("actors") val actors: String = ""
)

private object FlexibleLongSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleLong", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeLong()
        return jsonDecoder.decodeJsonElement().longValueOrNull() ?: 0L
    }

    override fun serialize(encoder: Encoder, value: Long) {
        encoder.encodeLong(value)
    }
}

private object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        return jsonDecoder.decodeJsonElement().textValueOrNull().orEmpty()
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

private fun extractFirstJsonValue(text: String): String {
    val start = text.indexOfFirst { it == '[' || it == '{' }
    if (start < 0) throw SerializationException("Catalog response did not contain JSON")
    var depth = 0
    var inString = false
    var escaped = false
    for (index in start until text.length) {
        val char = text[index]
        if (inString) {
            when {
                escaped -> escaped = false
                char == '\\' -> escaped = true
                char == '"' -> inString = false
            }
        } else {
            when (char) {
                '"' -> inString = true
                '{', '[' -> depth++
                '}', ']' -> {
                    depth--
                    if (depth == 0) return text.substring(start, index + 1)
                }
            }
        }
    }
    throw SerializationException("Catalog JSON was truncated")
}

private fun JsonElement.textValueOrNull(): String? = when (this) {
    is JsonNull -> null
    is JsonArray -> firstNotNullOfOrNull { it.textValueOrNull() }
    is JsonPrimitive -> when {
        booleanOrNull != null -> null
        else -> content.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }
    else -> null
}

private fun JsonElement.longValueOrNull(): Long? =
    textValueOrNull()?.let { text -> text.toLongOrNull() ?: text.toDoubleOrNull()?.toLong() }

private fun JsonObject.textValue(key: String): String? = this[key]?.textValueOrNull()

private fun JsonObject.longValue(key: String): Long? = this[key]?.longValueOrNull()

private fun JsonObject.urlValue(key: String): String? {
    val value = textValue(key) ?: return null
    return value.takeIf { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("/") }
}
