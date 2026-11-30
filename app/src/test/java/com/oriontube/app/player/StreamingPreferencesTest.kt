package com.oriontube.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamingPreferencesTest {
    @Test fun choosesHighestAtOrBelowLimit() {
        assertEquals(480, bestHeight(listOf(1080, 480, 360), 720))
        assertEquals(720, bestHeight(listOf(720, 360), 720))
    }
    @Test fun neverChoosesHigherOrUnknown() {
        assertNull(bestHeight(listOf(1080, 720, 0, -1), 480))
    }
}
