package io.github.oungy.wordnest.data.remote.deepseek

import io.github.oungy.wordnest.domain.chat.Message
import io.github.oungy.wordnest.domain.chat.Prompt
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.URL
import java.security.cert.Certificate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

// No sockets or external accounts. Drive the same HTTP writer, decoder and cancellation
// code as production, replacing only the platform connection.
class DeepSeekClientTest {
    private val key = "synthetic-test-value"
    private val prompt = Prompt(listOf(Message("user", "Explain the verb book.")))

    private class Connection(url: URL, val status: Int, val response: () -> InputStream) : HttpsURLConnection(url) {
        val output = ByteArrayOutputStream()
        val closed = CountDownLatch(1)
        override fun connect() = Unit
        override fun disconnect() { closed.countDown() }
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getOutputStream() = output
        override fun getInputStream(): InputStream = response()
        override fun getErrorStream() = "sensitive service error".byteInputStream()
        override fun getCipherSuite() = "fixture"
        override fun getLocalCertificates() = emptyArray<Certificate>()
        override fun getServerCertificates() = emptyArray<Certificate>()
    }

    @Test fun getModelsAndOneByteAtATimeUtf8Completion() = runBlocking {
        val calls = mutableListOf<Connection>()
        val data = "data: {\"choices\":[{\"delta\":{\"content\":\"预订📖\"}}]}\r\n\r\n" +
            "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"
        val client = DeepSeekClient { url ->
            Connection(url, 200) {
                if (url.path == "/models") """{"data":[{"id":"example-flash"}]}""".byteInputStream()
                else object : FilterInputStream(data.byteInputStream()) {
                    override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(1, len))
                }
            }.also(calls::add)
        }
        val model = client.models(key).single()
        val text = StringBuilder()
        assertEquals("预订📖", client.complete(key, model, prompt) { text.append(it) })
        assertEquals("预订📖", text.toString())
        assertEquals(listOf("GET", "POST"), calls.map { it.requestMethod })
        assertEquals(listOf("/models", "/chat/completions"), calls.map { it.url.path })
        for (call in calls) {
            assertTrue(call.closed.await(2, TimeUnit.SECONDS))
            assertEquals("https", call.url.protocol)
            assertEquals("api.deepseek.com", call.url.host)
            assertEquals("Bearer $key", call.getRequestProperty("Authorization"))
            assertFalse(call.instanceFollowRedirects)
            assertFalse(call.useCaches)
            assertTrue(call.readTimeout > 0 && call.connectTimeout > 0)
        }
        val body = calls.last().output.toString("UTF-8")
        assertFalse(body.contains(key))
        assertEquals("example-flash", strictObject(body).text("model"))
        assertEquals("text/event-stream", calls.last().getRequestProperty("Accept"))
        assertTrue(calls.first().output.size() == 0)
    }

    @Test fun rejectsBadKeyBeforeOpeningAndDoesNotReplayFailures() = runBlocking {
        var calls = 0
        for ((status, expected) in listOf(301 to AiIssue.Request, 401 to AiIssue.Auth,
            402 to AiIssue.Balance, 429 to AiIssue.RateLimit, 503 to AiIssue.Busy, 200 to AiIssue.Timeout)) {
            val previous = calls
            val client = DeepSeekClient { url ->
                calls++
                Connection(url, status) { throw SocketTimeoutException() }
            }
            val invalid = runCatching { client.models("bad\ninput") }.exceptionOrNull() as AiFailure
            assertEquals(AiIssue.Auth, invalid.issue)
            assertEquals(previous, calls)
            val failure = runCatching { client.complete(key, "example", prompt) }.exceptionOrNull() as AiFailure
            assertEquals(expected, failure.issue)
            assertNull(failure.message)
            assertEquals(previous + 1, calls)
        }
    }

    @Test fun cancellationReleasesBlockedRequest() = runBlocking {
        val reading = CompletableDeferred<Connection>()
        val client = DeepSeekClient { url ->
            lateinit var call: Connection
            call = Connection(url, 200) {
                reading.complete(call)
                check(call.closed.await(3, TimeUnit.SECONDS))
                "".byteInputStream()
            }
            call
        }
        val request = launch { client.complete(key, "example", prompt) }
        val connection = withTimeout(3000) { reading.await() }
        request.cancelAndJoin()
        assertTrue(request.isCancelled)
        assertTrue(connection.closed.await(2, TimeUnit.SECONDS))
    }
}
