package tube.three06.innertube.internal

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tube.three06.innertube.model.ChannelRef
import tube.three06.innertube.model.Video

class VideoCreatorsTest {
    @Test fun parsesOnlyLinkedCreatorRunsAndKeepsPrimaryCreator() {
        val video =
            parseItem(
                Json.parseToJsonElement(
                    """
                    {"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"Title"}]},"ownerText":{"runs":[
                      {"text":"Alpha","navigationEndpoint":{"browseEndpoint":{"browseId":"UCa","canonicalBaseUrl":"/@alpha"}}},
                      {"text":" & "},
                      {"text":"Beta","navigationEndpoint":{"browseEndpoint":{"browseId":"UCb"}}},
                      {"text":" · "},
                      {"text":"Unlinked"},
                      {"text":"Beta again","navigationEndpoint":{"browseEndpoint":{"browseId":"UCb"}}}
                    ]}}}
                    """.trimIndent(),
                ),
            ) as Video
        assertEquals("UCa", video.channel?.id)
        assertEquals(listOf("UCb"), video.additionalCreators.mapNotNull { it.id })
        assertEquals("Beta", video.additionalCreators.single().name)
    }

    @Test fun absentAdditionalCreatorsAreEmptyAndOldSerializedVideosDecode() {
        val video = Video("v", "Title")
        assertEquals(emptyList<ChannelRef>(), video.additionalCreators)
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString(Video.serializer(), """{"id":"v","title":"Title"}""")
        assertEquals(emptyList<ChannelRef>(), decoded.additionalCreators)
        assertNull(decoded.channel)
    }
}
