package com.kkaloai.app.util

import androidx.annotation.StringRes
import com.kkaloai.app.R
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import retrofit2.HttpException

sealed class ScannerError(@StringRes val messageRes: Int) {
    data object RateLimited : ScannerError(R.string.err_rate_limited)
    data object Network : ScannerError(R.string.err_network)
    data object Quota : ScannerError(R.string.err_quota)
    data object ParseFailure : ScannerError(R.string.err_parse_failure)
    data object Timeout : ScannerError(R.string.err_timeout)
    data object NotFound : ScannerError(R.string.err_not_found)
    data object Authentication : ScannerError(R.string.err_authentication)
    data object ServiceConfiguration : ScannerError(R.string.err_service_configuration)
    data object SubscriptionRequired : ScannerError(R.string.err_subscription_required)
    data object Unknown : ScannerError(R.string.err_unknown)

    companion object {
        fun fromException(e: Throwable): ScannerError {
            if (e is CancellationException) throw e

            val msg = (e.message ?: "").lowercase()
            return when {
                e is UnknownHostException -> Network
                e is IOException && msg.contains("timeout") -> Timeout
                e is IOException -> Network
                e is HttpException && e.code() == 402 -> SubscriptionRequired
                e is HttpException && e.code() == 429 -> RateLimited
                e is HttpException && e.code() == 503 -> ServiceConfiguration
                e is HttpException && e.code() in listOf(401, 403) -> Authentication
                e is HttpException && e.code() in 400..499 -> ServiceConfiguration
                e is HttpException -> Network
                msg.contains("quota") && msg.contains("free_tier") -> Quota
                msg.contains("quota") -> Quota
                msg.contains("rate") && msg.contains("limit") -> RateLimited
                msg.contains("429") -> RateLimited
                msg.contains("resource_exhausted") -> RateLimited
                msg.contains("503") || msg.contains("unavailable") -> RateLimited
                msg.contains("json") || msg.contains("parse") -> ParseFailure
                else -> Unknown
            }
        }
    }
}
