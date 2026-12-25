package com.mcosta.mybooks.data.lookup

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class FailureReasonTest {
    @Test fun quota() = assertEquals("the limit for today is used up", failureReason(HttpStatusException(429)))

    @Test fun badKey400() = assertEquals("the service isn't working right now", failureReason(HttpStatusException(400)))

    @Test fun badKey403() = assertEquals("the service isn't working right now", failureReason(HttpStatusException(403)))

    @Test fun serverError() = assertEquals("the service isn't working right now", failureReason(HttpStatusException(503)))

    @Test fun offline() = assertEquals("no internet connection", failureReason(UnknownHostException("openlibrary.org")))

    @Test fun timeout() = assertEquals("no answer in time", failureReason(SocketTimeoutException()))

    @Test fun ktorTimeout() =
        assertEquals("no answer in time", failureReason(io.ktor.client.plugins.HttpRequestTimeoutException("https://x", 15_000)))

    @Test fun otherIo() = assertEquals("the connection failed", failureReason(IOException("reset")))

    @Test fun badResponse() = assertEquals("the service isn't working right now", failureReason(SerializationException("x")))
}
