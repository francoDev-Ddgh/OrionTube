package com.oriontube.app.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackBufferPolicyTest {
    @Test fun bufferTargetIsEightyMebibytes() {
        assertEquals(80 * 1024 * 1024, PLAYBACK_BUFFER_TARGET_BYTES)
    }
    @Test fun retriesTemporaryNetworkFailuresOnly() {
        assertTrue(shouldRetryPlayback(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, null))
        assertTrue(shouldRetryPlayback(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT, null))
        assertTrue(shouldRetryPlayback(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 503))
        assertFalse(shouldRetryPlayback(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 403))
        assertFalse(shouldRetryPlayback(PlaybackException.ERROR_CODE_DECODING_FAILED, null))
    }
    @Test fun retriesBackOffAndStayBounded() {
        assertEquals(1000L, retryDelayMs(0))
        assertEquals(15000L, retryDelayMs(100))
    }
}
