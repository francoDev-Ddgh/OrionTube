package com.oriontube.app.player

import com.oriontube.app.download.rangeMatches
import org.junit.Assert.*
import org.junit.Test

class DownloadRangeTest {
    @Test fun onlyValidMatchingPartialResponseMayBeAppended() {
        assertTrue(rangeMatches(100, 206, "bytes 100-199/200"))
        assertFalse(rangeMatches(100, 200, "bytes 100-199/200"))
        assertFalse(rangeMatches(100, 206, "bytes 1000-1999/2000"))
        assertFalse(rangeMatches(100, 206, "bytes 100-250/200"))
        assertFalse(rangeMatches(100, 206, null))
    }
}
