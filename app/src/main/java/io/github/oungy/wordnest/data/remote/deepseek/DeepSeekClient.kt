package io.github.oungy.wordnest.data.remote.deepseek

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import io.github.oungy.wordnest.domain.chat.Prompt
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine

internal enum class AiIssue {
    NoKey, Auth, Balance, RateLimit, Timeout, Network, Busy, Request, Invalid, Interrupted, Storage, Sensitive,
}
internal class AiFailure(val issue: AiIssue) : Exception()

internal fun httpIssue(code: Int): AiIssue = when (code) {
    401, 403 -> AiIssue.Auth
    402 -> AiIssue.Balance
    429 -> AiIssue.RateLimit
    408, 504 -> AiIssue.Timeout
    in 500..599 -> AiIssue.Busy
    else -> AiIssue.Request
}

internal fun strictObject(value: String): JsonObject {
    try {
        JsonReader(StringReader(value)).use { reader ->
            reader.strictness = Strictness.STRICT
            val obj = JsonParser.parseReader(reader).asJsonObject
            require(reader.peek() == JsonToken.END_DOCUMENT)
            return obj
        }
    } catch (_: Exception) {
        throw AiFailure(AiIssue.Invalid)
    }
}

internal fun JsonObject.text(key: String): String? = get(key)?.takeIf {
    it.isJsonPrimitive && it.asJsonPrimitive.isString
}?.asString

internal fun parseModels(raw: String): List<String> {
    val ids = strictObject(raw)["data"]?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { element ->
        val item = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        item.text("id")?.takeIf { it.matches(Regex("[a-zA-Z0-9._-]{1,100}")) }
    }?.distinct().orEmpty()
    if (ids.isEmpty()) throw AiFailure(AiIssue.Invalid)
    return ids
}

internal fun requestBody(model: String, prompt: Prompt, reading: Boolean) = JsonObject().apply {
    addProperty("model", model)
    addProperty("stream", true)
    addProperty("max_tokens", if (reading) 1800 else 1024)
    add("thinking", JsonObject().apply { addProperty("type", "disabled") })
    if (reading) add("response_format", JsonObject().apply { addProperty("type", "json_object") })
    add("messages", JsonArray().apply {
        for (message in prompt.messages) add(JsonObject().apply {
            addProperty("role", message.role)
            addProperty("content", message.text)
        })
    })
}.toString()

// Handles UTF-8 fragments, heartbeat comments, usage-only chunks and multi-line SSE
// data. A truncated socket must never look like a complete reply, even for valid JSON.
internal fun consumeStream(reader: BufferedReader, emit: (String) -> Unit): String {
    val content = StringBuilder()
    val event = StringBuilder()
    var stopped = false
    while (true) {
        val line = reader.readLine()
        if (line != null && line.isNotEmpty()) {
            if (line.startsWith("data:")) {
                if (event.isNotEmpty()) event.append('\n')
                event.append(line.substring(5).trimStart())
                if (event.length > 131_072) throw AiFailure(AiIssue.Invalid)
            }
            continue
        }
        if (event.isEmpty()) {
            if (line == null) throw AiFailure(AiIssue.Interrupted)
            continue
        }
        val raw = event.toString().trim()
        event.setLength(0)
        if (raw == "[DONE]") {
            if (!stopped) throw AiFailure(AiIssue.Interrupted)
            if (content.isBlank()) throw AiFailure(AiIssue.Invalid)
            return content.toString()
        }
        val obj = strictObject(raw)
        if (obj.has("error")) throw AiFailure(AiIssue.Request)
        val choices = obj["choices"]?.takeIf { it.isJsonArray }?.asJsonArray ?: throw AiFailure(AiIssue.Invalid)
        if (choices.size() == 0) continue
        if (stopped || !choices[0].isJsonObject) throw AiFailure(AiIssue.Invalid)
        val choice = choices[0].asJsonObject
        val delta = choice["delta"]?.takeIf { it.isJsonObject }?.asJsonObject
        val part = delta?.text("content").orEmpty()
        if (part.isNotEmpty()) {
            content.append(part)
            if (content.length > 32_000) throw AiFailure(AiIssue.Invalid)
            emit(part)
        }
        when (choice.text("finish_reason")) {
            null -> Unit
            "stop" -> stopped = true
            else -> throw AiFailure(AiIssue.Interrupted)
        }
    }
}

internal interface TutorService {
    suspend fun models(key: String): List<String>
    suspend fun complete(
        key: String, model: String, prompt: Prompt, reading: Boolean = false, onPart: (String) -> Unit = {},
    ): String
}

internal class DeepSeekClient(
    private val open: (URL) -> HttpsURLConnection = { it.openConnection() as HttpsURLConnection },
) : TutorService {
    override suspend fun models(key: String) = request("models", key, null) { stream ->
        parseModels(stream.bufferedReader().readText())
    }

    override suspend fun complete(
        key: String, model: String, prompt: Prompt, reading: Boolean, onPart: (String) -> Unit,
    ) = request("chat/completions", key, requestBody(model, prompt, reading)) {
        consumeStream(it.bufferedReader(), onPart)
    }

    private suspend fun <T> request(
        path: String, key: String, payload: String?, read: (InputStream) -> T,
    ): T = suspendCancellableCoroutine { continuation ->
        val worker = Dispatchers.IO.asExecutor()
        val live = AtomicReference<HttpsURLConnection?>()
        continuation.invokeOnCancellation {
            // disconnect() can block on a socket. Never perform it on the UI thread.
            live.getAndSet(null)?.let { connection -> worker.execute { connection.disconnect() } }
        }
        worker.execute {
            if (!continuation.isActive) return@execute
            try {
                if (key.length !in 8..512 || key.any { it.code !in 33..126 }) throw AiFailure(AiIssue.Auth)
                val conn = open(URL("https://api.deepseek.com/$path"))
                live.set(conn)
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.connectTimeout = 12_000
                conn.readTimeout = 45_000
                conn.setRequestProperty("Authorization", "Bearer $key")
                conn.setRequestProperty("Accept", if (payload == null) "application/json" else "text/event-stream")
                if (!continuation.isActive) return@execute
                if (payload != null) {
                    val body = payload.toByteArray()
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.setFixedLengthStreamingMode(body.size)
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body) }
                }
                val status = conn.responseCode
                if (status !in 200..299) {
                    conn.errorStream?.close()
                    throw AiFailure(httpIssue(status))
                }
                val value = conn.inputStream.use { stream ->
                    val limited = object : java.io.FilterInputStream(stream) {
                        var size = 0
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            if (!continuation.isActive) throw AiFailure(AiIssue.Interrupted)
                            val n = super.read(b, off, len)
                            if (n > 0) size += n
                            if (size > 4_000_000) throw AiFailure(AiIssue.Invalid)
                            return n
                        }
                    }
                    read(limited)
                }
                if (continuation.isActive) continuation.resume(value)
            } catch (failure: Exception) {
                val error = when (failure) {
                    is AiFailure -> failure
                    is SocketTimeoutException -> AiFailure(AiIssue.Timeout)
                    is IOException -> AiFailure(AiIssue.Network)
                    else -> AiFailure(AiIssue.Invalid)
                }
                if (continuation.isActive) continuation.resumeWithException(error)
            } finally {
                live.getAndSet(null)?.disconnect()
            }
        }
    }
}
