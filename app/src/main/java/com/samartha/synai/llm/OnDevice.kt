package com.samartha.synai.llm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** Runs a small language model fully offline using MediaPipe LLM Inference (.task files, e.g. Gemma). */
class OnDeviceEngine(private val ctx: Context) {
    private var llm: LlmInference? = null
    private var loadedPath: String? = null

    @Synchronized
    private fun ensure(path: String): LlmInference {
        llm?.let { if (loadedPath == path) return it }
        llm?.close(); llm = null
        val opts = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(path)
            .setMaxTokens(2048)
            .build()
        return LlmInference.createFromOptions(ctx, opts).also { llm = it; loadedPath = path }
    }

    @Synchronized
    fun release() { llm?.close(); llm = null; loadedPath = null }

    fun stream(path: String, turns: List<ChatTurn>): Flow<String> = callbackFlow {
        try {
            val engine = ensure(path)
            engine.generateResponseAsync(gemmaPrompt(turns)) { partial, done ->
                if (!partial.isNullOrEmpty()) trySend(partial)
                if (done) close()
            }
        } catch (t: Throwable) {
            close(t)
        }
        awaitClose { }
    }.flowOn(Dispatchers.Default)

    /** Gemma chat template; keeps only as much history as fits a small context window. */
    private fun gemmaPrompt(turns: List<ChatTurn>): String {
        val sys = turns.firstOrNull { it.role == "system" }?.content.orEmpty()
        val convo = turns.filter { it.role != "system" }
            .map { (if (it.role == "assistant") "model" else "user") to it.content }
        val kept = ArrayList<Pair<String, String>>()
        var budget = 5500
        for (t in convo.asReversed()) {
            if (kept.isNotEmpty() && budget - t.second.length < 0) break
            kept.add(0, t); budget -= t.second.length
        }
        val firstUser = kept.indexOfFirst { it.first == "user" }
        if (firstUser >= 0 && sys.isNotBlank())
            kept[firstUser] = "user" to (sys + "\n\n" + kept[firstUser].second)
        val sb = StringBuilder()
        kept.forEach { sb.append("<start_of_turn>").append(it.first).append('\n').append(it.second).append("<end_of_turn>\n") }
        sb.append("<start_of_turn>model\n")
        return sb.toString()
    }
}

object ModelFiles {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private fun dir(ctx: Context) = File(ctx.filesDir, "models").apply { mkdirs() }
    private fun safe(name: String) = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "model.task" }

    /** Copies a model the user picked with the file picker into private app storage. */
    suspend fun import(ctx: Context, uri: Uri, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        var name = "model.task"; var size = -1L
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        val out = File(dir(ctx), safe(name))
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open file")
        input.use { i -> out.outputStream().use { o -> copy(i, o, size, onProgress) } }
        out
    }

    /** Downloads a model from a direct link (optionally with a bearer token, e.g. Hugging Face). */
    suspend fun download(ctx: Context, url: String, token: String, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url)
            if (token.isNotBlank()) b.header("Authorization", "Bearer ${token.trim()}")
            http.newCall(b.build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} – check the link/token and licence acceptance")
                val body = resp.body ?: throw IOException("Empty response")
                val name = safe(url.substringBefore('?').substringAfterLast('/'))
                val part = File(dir(ctx), "$name.part")
                body.byteStream().use { i -> part.outputStream().use { o -> copy(i, o, body.contentLength(), onProgress) } }
                val out = File(dir(ctx), name)
                out.delete(); part.renameTo(out)
                out
            }
        }

    fun delete(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }

    private suspend fun copy(i: java.io.InputStream, o: java.io.OutputStream, total: Long, onProgress: (Float) -> Unit) {
        val buf = ByteArray(1 shl 20); var done = 0L; var n: Int
        while (i.read(buf).also { n = it } >= 0) {
            coroutineContext.ensureActive()
            o.write(buf, 0, n); done += n
            onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f)
        }
    }
}
