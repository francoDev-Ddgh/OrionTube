package com.oriontube.app.player

import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.nextRating
import com.oriontube.app.ui.home.mixFeed
import org.junit.Assert.*
import org.junit.Test

class FeedTest {
    private fun video(id: String, count: Long) = VideoItem(id, id, "canal", "", "", "", 0,
        0xFF000000, 0xFF000000, viewCount = count)

    @Test fun canonicalizesCommonYouTubeUrls() {
        val expected = "https://www.youtube.com/watch?v=abcdefghijk"
        assertEquals(expected, canonicalVideoUrl("https://youtu.be/abcdefghijk?t=9"))
        assertEquals(expected, canonicalVideoUrl("https://www.youtube.com/shorts/abcdefghijk"))
        assertEquals(expected, canonicalVideoUrl("https://m.youtube.com/watch?v=abcdefghijk&list=xyz"))
        assertEquals("https://notyoutube.com/watch?v=abcdefghijk", canonicalVideoUrl("https://notyoutube.com/watch?v=abcdefghijk"))
    }

    @Test fun feedMixesChannelsAndPopularAndDeduplicates() {
        val a = video("https://youtu.be/abcdefghijk", 100)
        val a2 = video("https://www.youtube.com/watch?v=abcdefghijk", 100)
        val b = video("b", 2)
        val c = video("c", 90)
        val result = mixFeed(listOf(listOf(b, a), listOf(c, a2)))
        assertEquals(3, result.size)
        assertEquals("b", result[0].id)
        assertEquals("c", result[1].id)
        assertEquals(1, result.count { canonicalVideoUrl(it.id) == canonicalVideoUrl(a.id) })
    }
    @Test fun dislikeRemainsBlockedUntilLike() {
        assertEquals(-1, nextRating(null, -1))
        assertEquals(-1, nextRating(-1, -1))
        assertEquals(1, nextRating(-1, 1))
        assertNull(nextRating(1, 1))
        assertEquals(-1, nextRating(1, -1))
    }
}
