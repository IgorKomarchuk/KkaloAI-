package com.kkaloai.app.util

import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import okhttp3.ResponseBody
import java.net.UnknownHostException
import java.util.concurrent.CancellationException

class ScannerErrorTest {
    private fun http(code: Int) = HttpException(Response.error<Any>(code, ResponseBody.create(null, "{}")))
    @Test fun unpaidSubscriptionIsExplained() { assertEquals(ScannerError.SubscriptionRequired, ScannerError.fromException(http(402))) }
    @Test fun proxyUnavailableIsExplained() { assertEquals(ScannerError.ServiceConfiguration, ScannerError.fromException(http(503))) }
    @Test fun unauthorizedIsExplained() { assertEquals(ScannerError.Authentication, ScannerError.fromException(http(401))) }
    @Test fun removedModelIsExplained() { assertEquals(ScannerError.ServiceConfiguration, ScannerError.fromException(http(404))) }
    @Test fun rateLimitIsRetryable() { assertEquals(ScannerError.RateLimited, ScannerError.fromException(http(429))) }
    @Test fun offlineIsExplained() { assertEquals(ScannerError.Network, ScannerError.fromException(UnknownHostException())) }
    @Test fun cancellationPropagates() {
        assertThrows(CancellationException::class.java) { ScannerError.fromException(CancellationException()) }
    }
}
