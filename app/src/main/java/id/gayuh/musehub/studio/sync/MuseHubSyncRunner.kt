package id.gayuh.musehub.studio.sync

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Transport jaringan tipis (OkHttp) untuk mendorong outbox SQLite Rust ke Cloudflare Edge DO.
 */
class MuseHubSyncRunner(
    private val endpointUrl: String,
    private val userId: String,
    private val authTokenProvider: () -> String
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun pushMutationsWithBackoff(
        mutationsJsonArray: String,
        maxAttempts: Int = 3
    ): Result<String> {
        var backoffMs = 800L
        var lastErr: Throwable? = null

        repeat(maxAttempts) { attempt ->
            try {
                val body = mutationsJsonArray.toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder()
                    .url(endpointUrl)
                    .header("X-User-Id", userId)
                    .header("Authorization", "Bearer ${authTokenProvider()}")
                    .post(body)
                    .build()

                client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        return Result.success(text)
                    }
                    lastErr = IOException("HTTP ${resp.code}: $text")
                }
            } catch (e: Throwable) {
                lastErr = e
            }

            if (attempt < maxAttempts - 1) {
                Thread.sleep(backoffMs)
                backoffMs = min(backoffMs * 2, 8000L)
            }
        }
        return Result.failure(lastErr ?: IOException("Sync failed"))
    }
}
