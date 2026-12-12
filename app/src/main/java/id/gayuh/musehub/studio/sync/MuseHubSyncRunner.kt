package id.gayuh.musehub.studio.sync

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import uniffi.musehub_core.SqliteWorker
import uniffi.musehub_core.SwarmEngine
import uniffi.musehub_shared.DomSelectorConfig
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

    fun syncPendingOutbox(
        sqliteWorker: SqliteWorker,
        swarmEngine: SwarmEngine,
        limit: UInt = 25u
    ): Result<Int> {
        return runCatching {
            val pending = sqliteWorker.fetchPendingMutations(limit)
            if (pending.isEmpty()) return@runCatching 0

            val payloadArr = JSONArray()
            pending.forEach { m ->
                payloadArr.put(JSONObject().apply {
                    put("op_id", m.opId)
                    put("entity_key", m.entityKey)
                    put("client_seq", m.clientSeq.toLong())
                    put("payload_gzip_b64", m.payloadGzipB64)
                    put("is_tombstone", m.isTombstone)
                    put("sha256_hex", m.sha256Hex)
                })
            }

            val respText = pushMutationsWithBackoff(payloadArr.toString()).getOrThrow()
            val respJson = if (respText.isNotBlank()) JSONObject(respText) else JSONObject()

            val ackIds = mutableListOf<String>()
            val accArr = respJson.optJSONArray("accepted_op_ids")
            if (accArr != null) {
                for (i in 0 until accArr.length()) {
                    val id = accArr.optString(i)
                    if (id.isNotBlank()) ackIds.add(id)
                }
            } else {
                pending.forEach { ackIds.add(it.opId) }
            }
            if (ackIds.isNotEmpty()) {
                sqliteWorker.ackMutations(ackIds)
            }

            val selObj = respJson.optJSONObject("selector_config")
            if (selObj != null) {
                val updatedCfg = DomSelectorConfig(
                    schemaVersion = selObj.optInt("schema_version", 1).toUInt(),
                    promptInputSelectors = jsonStringList(selObj.optJSONArray("prompt_input_selectors")),
                    sendButtonSelectors = jsonStringList(selObj.optJSONArray("send_button_selectors")),
                    stopButtonSelectors = jsonStringList(selObj.optJSONArray("stop_button_selectors")),
                    assistantBubbleSelectors = jsonStringList(selObj.optJSONArray("assistant_bubble_selectors")),
                    expandButtonTexts = jsonStringList(selObj.optJSONArray("expand_button_texts"))
                )
                if (updatedCfg.promptInputSelectors.isNotEmpty()) {
                    sqliteWorker.saveSelectorConfig(updatedCfg)
                    swarmEngine.updateSelectorConfig(updatedCfg)
                }
            }
            ackIds.size
        }
    }

    private fun jsonStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i)
            if (s.isNotBlank()) out.add(s)
        }
        return out
    }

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
