package com.zeus.tv.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamJsonTest {

    @Test
    fun liveChannels_acceptNumericIdsAndStringIds() {
        val channels = XtreamJson.decodeLiveChannels(
            """
            [
              {
                "num": 1,
                "name": "CNN",
                "stream_id": 100,
                "stream_icon": "http://icon",
                "category_id": "5",
                "direct_source": ""
              },
              {
                "name": null,
                "stream_id": "15",
                "stream_icon": null,
                "category_id": 3,
                "direct_source": false,
                "container_extension": null
              }
            ]
            """.trimIndent()
        )

        assertEquals(2, channels.size)
        assertEquals(100L, channels[0].streamId)
        assertEquals("CNN", channels[0].name)
        assertEquals("5", channels[0].categoryId)
        assertEquals(15L, channels[1].streamId)
        assertEquals("", channels[1].name)
        assertEquals("3", channels[1].categoryId)
        assertEquals("", channels[1].directSource)
    }

    @Test
    fun liveChannels_acceptPhpNoiseAndWrappedLists() {
        val prefixed = XtreamJson.decodeLiveChannels(
            """
            <br />
            <b>Notice</b>: undefined index
            [{"stream_id":1,"name":"CNN","category_id":"4"}]
            """.trimIndent()
        )
        assertEquals(1L, prefixed.single().streamId)

        val wrapped = XtreamJson.decodeLiveChannels(
            """{"js":[{"stream_id":"2","name":"HBO","category_id":1}]}"""
        )
        assertEquals(2L, wrapped.single().streamId)
        assertEquals("1", wrapped.single().categoryId)
    }

    @Test
    fun emptySections_doNotThrow() {
        assertTrue(XtreamJson.decodeSeries("false").isEmpty())
        assertTrue(XtreamJson.decodeMovies("").isEmpty())
        assertTrue(XtreamJson.decodeCategories("null").isEmpty())
    }

    @Test
    fun categoriesAndSeries_acceptMixedIdTypes() {
        val categories = XtreamJson.decodeCategories(
            """[{"category_id":7,"category_name":"Deportes","parent_id":0}]"""
        )
        assertEquals("7", categories.single().categoryId)
        assertEquals("Deportes", categories.single().name)

        val series = XtreamJson.decodeSeries(
            """[{"series_id":"42","name":"Show","cover":null,"category_id":"9"}]"""
        )
        assertEquals(42L, series.single().resolvedId)
        assertEquals("9", series.single().categoryId)
        assertEquals("", series.single().cover)
    }

    @Test
    fun episodes_acceptMapArrayAndObjectSeasons() {
        val episodes = XtreamJson.parseEpisodes(
            """
            {
              "episodes": {
                "1": [{"id":"10","episode_num":1,"title":"Pilot","container_extension":"mkv","direct_source":""}],
                "2": {"0": {"id":11,"episode_num":"2","title":"Next","season":2}}
              }
            }
            """.trimIndent()
        )
        assertEquals(listOf(10L, 11L), episodes.map { it.id })
        assertEquals(listOf(1, 2), episodes.map { it.seasonNumber })
        assertEquals("mkv", episodes[0].containerExtension)
        assertNull(episodes[0].directSource)

        assertTrue(XtreamJson.parseEpisodes("""{"episodes":[]}""").isEmpty())
    }

    @Test
    fun vodInfo_acceptsLooseFields() {
        val info = XtreamJson.parseVodInfo(
            """
            {
              "info": {
                "movie_image": "http://poster",
                "genre": ["Acción", "Drama"],
                "rating": 7.5,
                "duration": 120,
                "plot": "Una historia"
              }
            }
            """.trimIndent()
        )

        assertEquals("http://poster", info?.poster)
        assertEquals("Acción", info?.genre)
        assertEquals("7.5", info?.rating)
        assertEquals("120", info?.duration)
        assertEquals("Una historia", info?.plot)
    }

    @Test
    fun liveChannels_acceptLegacyIdTitleLogoAndCategoryIds() {
        val channels = XtreamJson.decodeLiveChannels(
            """
            {
              "status": 1,
              "0": {
                "id": "88",
                "title": "Noticias 24",
                "logo": "http://logo.png",
                "category_id": "",
                "category_ids": [12, 14]
              }
            }
            """.trimIndent()
        )

        assertEquals(1, channels.size)
        assertEquals(88L, channels[0].resolvedId)
        assertEquals("Noticias 24", channels[0].resolvedName)
        assertEquals("http://logo.png", channels[0].resolvedIcon)
        assertEquals("12", channels[0].resolvedCategoryId)
    }
}
