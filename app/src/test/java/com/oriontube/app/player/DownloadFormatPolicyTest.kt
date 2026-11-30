package com.oriontube.app.player

import com.oriontube.app.download.isWebmMuxableVideoCodec
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFormatPolicyTest {
    @Test fun limitsWebmToSupportedCodecs() {
        assertTrue(isWebmMuxableVideoCodec("vp9"))
        assertTrue(isWebmMuxableVideoCodec("vp09.00.10.08"))
        assertTrue(isWebmMuxableVideoCodec("VP8"))
        assertFalse(isWebmMuxableVideoCodec("av01.0.08M.08"))
        assertFalse(isWebmMuxableVideoCodec(null))
    }
}
