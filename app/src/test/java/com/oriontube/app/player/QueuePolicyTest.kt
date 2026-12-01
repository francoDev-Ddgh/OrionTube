package com.oriontube.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueuePolicyTest {
    @Test
    fun advancesAndStopsAtTheEndWithoutRepeat() {
        assertEquals(1, nextQueueIndex(3, 0, REPEAT_OFF, shuffle = false))
        assertEquals(2, nextQueueIndex(3, 1, REPEAT_OFF, shuffle = false))
        assertNull(nextQueueIndex(3, 2, REPEAT_OFF, shuffle = false))
    }

    @Test
    fun wrapsWithRepeatAll() {
        assertEquals(0, nextQueueIndex(3, 2, REPEAT_ALL, shuffle = false))
        assertEquals(2, previousQueueIndex(3, 0, REPEAT_ALL))
    }

    @Test
    fun repeatOneStaysOnTheSameItem() {
        assertEquals(2, nextQueueIndex(3, 2, REPEAT_ONE, shuffle = false))
    }

    @Test
    fun shuffleNeverRepeatsTheCurrentItemWhenSizeAllowsIt() {
        assertEquals(0, nextQueueIndex(3, 2, REPEAT_OFF, shuffle = true, randomIndex = 2))
        assertEquals(2, nextQueueIndex(3, 1, REPEAT_OFF, shuffle = true, randomIndex = 1))
    }

    @Test
    fun emptyQueueHasNoNeighbours() {
        assertNull(nextQueueIndex(0, 0, REPEAT_ALL, shuffle = true))
        assertNull(previousQueueIndex(0, 0, REPEAT_ALL))
    }
}
