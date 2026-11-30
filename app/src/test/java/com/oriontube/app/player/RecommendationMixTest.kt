package com.oriontube.app.player

import com.oriontube.app.data.VideoItem
import com.oriontube.app.ui.player.mixRecommendations
import org.junit.Assert.assertEquals
import org.junit.Test

class RecommendationMixTest {
    private fun video(id: String) = VideoItem(id, id, "Canal", "", "", "", 0, 0, 0)
    @Test fun removesCurrentAndDislikesAndDeduplicates() {
        val results = mixRecommendations("https://www.youtube.com/watch?v=one", setOf("https://www.youtube.com/watch?v=two"),
            listOf(listOf(video("https://www.youtube.com/watch?v=one"), video("https://www.youtube.com/watch?v=two")),
                listOf(video("https://www.youtube.com/watch?v=three"), video("https://www.youtube.com/watch?v=three"))))
        assertEquals(listOf("https://www.youtube.com/watch?v=three"), results.map { it.id })
    }
}
