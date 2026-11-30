package com.oriontube.app.player

import com.oriontube.app.download.downloadPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadProgressTest {
    @Test fun computesAndClampsPercent() {
        assertEquals(0, downloadPercent(0, 500))
        assertEquals(20, downloadPercent(100, 500))
        assertEquals(100, downloadPercent(600, 500))
        assertEquals(100, downloadPercent(0, 0, completed = true))
    }
    @Test fun unknownSizeDoesNotInventPercent() { assertNull(downloadPercent(512, 0)) }
}
