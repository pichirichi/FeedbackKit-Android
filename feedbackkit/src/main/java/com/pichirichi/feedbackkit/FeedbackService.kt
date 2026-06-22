package com.pichirichi.feedbackkit

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal class FeedbackService(
    private val cloudFunctionUrl: String,
) {

    suspend fun submit(payload: JSONObject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(cloudFunctionUrl).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = 30_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            try {
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val status = conn.responseCode
                if (status != 200) {
                    throw IllegalStateException("Server error $status")
                }
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.e(TAG, "FeedbackService submit failed", it) }
    }

    companion object {
        private const val TAG = "FeedbackKit"
    }
}
