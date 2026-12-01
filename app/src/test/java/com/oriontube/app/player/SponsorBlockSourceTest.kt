package com.oriontube.app.player

import com.oriontube.app.data.sponsor.SponsorBlockSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SponsorBlockSourceTest {
    @Test
    fun extractsTheVideoIdFromCommonYouTubeUrls() {
        assertEquals("dQw4w9WgXcQ", SponsorBlockSource.youtubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10"))
        assertEquals("dQw4w9WgXcQ", SponsorBlockSource.youtubeId("https://youtu.be/dQw4w9WgXcQ?t=10"))
        assertEquals("dQw4w9WgXcQ", SponsorBlockSource.youtubeId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
    }

    @Test
    fun rejectsNonYouTubeAndMalformedIds() {
        assertNull(SponsorBlockSource.youtubeId("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(SponsorBlockSource.youtubeId("https://www.youtube.com/watch?v=short"))
    }
}
