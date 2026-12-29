package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.core.common.userMessage
import com.quikoseva.quikosevapartner.data.remote.apiCall
import com.quikoseva.quikosevapartner.data.remote.toAppException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class NetworkFeedbackTest {
    @Test fun failuresDoNotClaimTheDeviceIsOffline() {
        listOf(IOException(), UnknownHostException(), SocketTimeoutException(), SSLHandshakeException("private")).forEach {
            val message = it.toAppException().userMessage()
            assertEquals(it.userMessage(), message)
            assertFalse(message.contains("no internet", ignoreCase = true))
            assertFalse(message.contains("private"))
        }
        assertTrue(SocketTimeoutException().userMessage().contains("timed out"))
        assertTrue(SSLHandshakeException("test").userMessage().contains("secure connection"))
    }

    @Test fun transientReadRecoversButWritesAndTlsFailuresAreNotRepeated() = runTest {
        var reads = 0
        val result = apiCall(retries = 1) {
            if (++reads == 1) throw SocketTimeoutException()
            "ok"
        }
        assertEquals("ok", result.getOrThrow())
        assertEquals(2, reads)
        var writes = 0
        assertTrue(apiCall<Unit> { writes++; throw IOException() }.isFailure)
        assertEquals(1, writes)
        var handshakes = 0
        assertTrue(apiCall<Unit>(retries = 1) { handshakes++; throw SSLHandshakeException("test") }.isFailure)
        assertEquals(1, handshakes)
    }

    @Test fun cancellationIsPropagatedWithoutRetry() = runTest {
        var calls = 0
        try {
            apiCall<Unit>(retries = 1) { calls++; throw CancellationException() }
            fail("Cancellation must propagate")
        } catch (cancelled: CancellationException) {
            assertEquals(1, calls)
        }
    }
}
