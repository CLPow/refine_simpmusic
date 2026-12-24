package com.maxrave.data.repository

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConnectionFailureTest {
    @Test
    fun lostConnectionsAreRecognisedThroughTheirCauses() {
        assertTrue(UnknownHostException("music.youtube.com").isConnectionFailure())
        assertTrue(RuntimeException("wrapped", SocketTimeoutException()).isConnectionFailure())
    }

    @Test
    fun anUnplayableSongIsNotAConnectionFailure() {
        assertFalse(RuntimeException("No URL found").isConnectionFailure())
        assertFalse(IllegalStateException("403").isConnectionFailure())
    }
}
