package com.pichirichi.feedbackkit

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A rejected submission. [upgradeRequired] means the backend no longer accepts this FeedbackKit version. */
internal class FeedbackSubmitException(
    val status: Int,
    val code: String?,
) : Exception("Server error $status${code?.let { ", $it" } ?: ""}") {
    val upgradeRequired: Boolean get() = status == 426 || code == "upgrade_required"
}

internal class FeedbackService(
    private val cloudFunctionUrl: String,
    private val appCheckTokenProvider: (suspend () -> String?)? = null,
) {

    suspend fun submit(payload: JSONObject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            // Fetched before opening the connection so a slow token doesn't count against its timeouts.
            val appCheckToken = appCheckTokenProvider?.invoke()?.takeIf { it.isNotBlank() }

            val conn = URL(cloudFunctionUrl).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            appCheckToken?.let { conn.setRequestProperty(APP_CHECK_HEADER, it) }
            conn.connectTimeout = 30_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            try {
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val status = conn.responseCode
                if (status != 200) {
                    val body = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                    throw FeedbackSubmitException(status, errorCode(body))
                }
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.e(TAG, "FeedbackService submit failed", it) }
    }

    companion object {
        private const val TAG = "FeedbackKit"
        const val APP_CHECK_HEADER = "X-Firebase-AppCheck"

        /** Reads `code` from the backend's `{ "error": "...", "code": "..." }` body. */
        fun errorCode(body: String?): String? =
            runCatching { JSONObject(body ?: return null).optString("code").ifEmpty { null } }.getOrNull()
    }
}
