package com.samartha.synai.llm

import com.samartha.synai.data.Connection
import com.samartha.synai.data.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ChatTurn(val role: String, val content: String) // "system" | "user" | "assistant"

/** Talks to any OpenAI-compatible endpoint or Anthropic's Messages API, with streaming. */
class LlmClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonType = "application/json".toMediaType()

    fun stream(conn: Connection, turns: List<ChatTurn>): Flow<String> = flow {
        val request = when (conn.type) {
            ProviderType.ANTHROPIC -> anthropicRequest(conn, turns)
            else -> openAiRequest(conn, turns)
        }
        val call = http.newCall(request)
        val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}: ${resp.body?.string().orEmpty().take(400)}")
                }
                val source = resp.body?.source() ?: throw IOException("Empty response")
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty()) continue
                    if (payload == "[DONE]") break
                    val chunk = if (conn.type == ProviderType.ANTHROPIC) parseAnthropic(payload) else parseOpenAi(payload)
                    if (!chunk.isNullOrEmpty()) emit(chunk)
                }
            }
        } finally {
            handle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    /** Fetches the model list ({base}/models) so users can pick instead of typing. */
    suspend fun listModels(conn: Connection): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = conn.baseUrl.trim().trimEnd('/')
            val url = if (conn.type == ProviderType.ANTHROPIC) "$base/v1/models?limit=100" else "$base/models"
            val b = Request.Builder().url(url).get()
            applyAuth(b, conn)
            http.newCall(b.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: ${body.take(300)}")
                val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray
                    ?: json.parseToJsonElement(body).jsonObject["models"]?.jsonArray
                    ?: throw IOException("Unexpected response")
                data.mapNotNull {
                    (it.jsonObject["id"]?.jsonPrimitive?.contentOrNull ?: it.jsonObject["name"]?.jsonPrimitive?.contentOrNull)
                        ?.removePrefix("models/")
                }.sorted()
            }
        }
    }

    suspend fun test(conn: Connection): Result<String> = runCatching {
        val sb = StringBuilder()
        stream(conn, listOf(ChatTurn("user", "Reply with the single word: OK")))
            .collect { sb.append(it) }
        sb.toString().trim().take(60).ifEmpty { "(empty reply)" }
    }

    private fun applyAuth(b: Request.Builder, conn: Connection) {
        if (conn.type == ProviderType.ANTHROPIC) {
            b.header("x-api-key", conn.apiKey)
            b.header("anthropic-version", "2023-06-01")
        } else if (conn.apiKey.isNotBlank()) {
            b.header("Authorization", "Bearer ${conn.apiKey}")
        }
    }

    private fun merge(turns: List<ChatTurn>): List<ChatTurn> {
        val out = ArrayList<ChatTurn>()
        for (t in turns) {
            if (out.isNotEmpty() && out.last().role == t.role && t.role != "system")
                out[out.lastIndex] = ChatTurn(t.role, out.last().content + "\n\n" + t.content)
            else out += t
        }
        return out
    }

    private fun openAiRequest(conn: Connection, turns: List<ChatTurn>): Request {
        val base = conn.baseUrl.trim().trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val body = buildJsonObject {
            put("model", conn.model)
            put("stream", true)
            put("temperature", conn.temperature)
            putJsonArray("messages") {
                merge(turns).forEach { add(buildJsonObject { put("role", it.role); put("content", it.content) }) }
            }
        }
        val b = Request.Builder().url(url).post(body.toString().toRequestBody(jsonType))
        applyAuth(b, conn)
        return b.build()
    }

    private fun anthropicRequest(conn: Connection, turns: List<ChatTurn>): Request {
        val base = conn.baseUrl.trim().trimEnd('/')
        val url = if (base.endsWith("/messages")) base else "$base/v1/messages"
        val system = turns.filter { it.role == "system" }.joinToString("\n\n") { it.content }
        val body = buildJsonObject {
            put("model", conn.model)
            put("max_tokens", 4096)
            put("stream", true)
            put("temperature", conn.temperature.coerceAtMost(1f))
            if (system.isNotBlank()) put("system", system)
            putJsonArray("messages") {
                merge(turns.filter { it.role != "system" }).forEach {
                    add(buildJsonObject { put("role", it.role); put("content", it.content) })
                }
            }
        }
        val b = Request.Builder().url(url).post(body.toString().toRequestBody(jsonType))
        applyAuth(b, conn)
        return b.build()
    }

    private fun parseOpenAi(payload: String): String? = runCatching {
        json.parseToJsonElement(payload).jsonObject["choices"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    private fun parseAnthropic(payload: String): String? = runCatching {
        val o = json.parseToJsonElement(payload).jsonObject
        when (o["type"]?.jsonPrimitive?.contentOrNull) {
            "content_block_delta" -> o["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            "error" -> throw IOException(o["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull ?: "API error")
            else -> null
        }
    }.getOrElse { if (it is IOException) throw it else null }
}
