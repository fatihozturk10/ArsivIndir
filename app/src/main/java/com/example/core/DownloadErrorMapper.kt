package com.example.core

import android.content.Context
import androidx.annotation.StringRes
import com.example.R
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

sealed class DownloadErrorType(@StringRes val messageRes: Int) {
    data object EmptyUrl : DownloadErrorType(R.string.error_empty_url)
    data object InvalidUrl : DownloadErrorType(R.string.error_invalid_url)
    data object NoInternet : DownloadErrorType(R.string.error_no_internet)
    data object UnsupportedSite : DownloadErrorType(R.string.error_unsupported_site)
    data object StorageFull : DownloadErrorType(R.string.error_storage_full)
    data object DrmOrProtected : DownloadErrorType(R.string.error_drm_or_protected)
    data object Cancelled : DownloadErrorType(R.string.error_cancelled)
    data object EngineNotReady : DownloadErrorType(R.string.engine_init_failed)
    data object Unknown : DownloadErrorType(R.string.error_unknown)
}

object DownloadErrorMapper {

    fun classify(throwable: Throwable?, context: Context? = null): DownloadErrorType {
        if (throwable == null) return DownloadErrorType.Unknown
        if (throwable is CancellationException) return DownloadErrorType.Cancelled
        if (throwable is UnknownHostException || throwable is SocketTimeoutException) {
            return DownloadErrorType.NoInternet
        }

        val rawMessage = buildString {
            append(throwable.message.orEmpty())
            throwable.cause?.message?.let {
                append(' ')
                append(it)
            }
        }.lowercase(Locale.ROOT)

        return when {
            rawMessage.contains("no space left") ||
                rawMessage.contains("enospc") ||
                rawMessage.contains("disk full") ||
                rawMessage.contains("storage full") -> DownloadErrorType.StorageFull

            rawMessage.contains("drm") ||
                rawMessage.contains("widevine") ||
                rawMessage.contains("fairplay") ||
                rawMessage.contains("sign in") ||
                rawMessage.contains("login required") ||
                rawMessage.contains("private video") ||
                rawMessage.contains("members-only") ||
                rawMessage.contains("paywall") ||
                rawMessage.contains("cookies") ||
                rawMessage.contains("authentication") ||
                rawMessage.contains("403 forbidden") ||
                rawMessage.contains("401 unauthorized") -> DownloadErrorType.DrmOrProtected

            rawMessage.contains("unsupported url") ||
                rawMessage.contains("no suitable extractor") ||
                rawMessage.contains("no video formats found") ||
                rawMessage.contains("is not a valid url") -> DownloadErrorType.UnsupportedSite

            rawMessage.contains("unable to resolve host") ||
                rawMessage.contains("failed to resolve") ||
                rawMessage.contains("network is unreachable") ||
                rawMessage.contains("temporary failure in name resolution") ||
                rawMessage.contains("connection reset") ||
                rawMessage.contains("timed out") -> DownloadErrorType.NoInternet

            rawMessage.contains("process destroyed") ||
                rawMessage.contains("interrupted") ||
                rawMessage.contains("cancelled") -> DownloadErrorType.Cancelled

            throwable is IOException && context != null && !SystemChecks.hasEnoughStorage(context) ->
                DownloadErrorType.StorageFull

            context != null && !SystemChecks.isNetworkAvailable(context) ->
                DownloadErrorType.NoInternet

            else -> DownloadErrorType.Unknown
        }
    }

    fun userMessage(context: Context, errorType: DownloadErrorType): String {
        return context.getString(errorType.messageRes)
    }

    fun userMessage(context: Context, throwable: Throwable?): String {
        return userMessage(context, classify(throwable, context))
    }
}
