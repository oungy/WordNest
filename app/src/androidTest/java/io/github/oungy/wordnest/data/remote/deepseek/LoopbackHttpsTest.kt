package io.github.oungy.wordnest.data.remote.deepseek

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.oungy.wordnest.domain.chat.Message
import io.github.oungy.wordnest.domain.chat.Prompt
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.InetAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

// Uses Android's real HTTPS stack, framing and SSE reader on a disconnected
// emulator. Only this test substitutes the destination. No network connection
// leaves loopback, no device-wide TLS settings change, and no account is used.
@RunWith(AndroidJUnit4::class)
class LoopbackHttpsTest {
    @Test fun authenticatedHeadersStreamingAndErrorsOverLocalTls() = runBlocking {
        val alias = "wordnest.test." + UUID.randomUUID()
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        try {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(256)
                    // Conscrypt can supply the handshake transcript hash to the signer.
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_NONE)
                    .build())
            }.generateKeyPair()
            val cert = checkNotNull(store.getCertificate(alias))
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            keys.init(store, null)
            val pinned = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null)
                setCertificateEntry(alias, cert)
            }
            val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            trust.init(pinned)
            val server = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
            val tls = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
            val host = "127.0.0.1"
            server.serverSocketFactory.createServerSocket(0, 2, InetAddress.getByName(host)).use { listener ->
                listener.soTimeout = 10_000
                val client = DeepSeekClient { endpoint ->
                    check(endpoint.protocol == "https" && endpoint.host == "api.deepseek.com")
                    val url = URL("https", host, listener.localPort, endpoint.file)
                    (url.openConnection(Proxy.NO_PROXY) as HttpsURLConnection).apply {
                        sslSocketFactory = tls.socketFactory
                        setHostnameVerifier { name, session ->
                            name == host && session.peerCertificates.first() == cert
                        }
                    }
                }
                val synthetic = UUID.randomUUID().toString()
                val first = CountDownLatch(1)
                val events = mutableListOf<String>()
                val peer = async(Dispatchers.IO) {
                    for (status in listOf(200, 200, 401, 402, 429, 503)) {
                        listener.accept().use { socket ->
                            socket.soTimeout = 10_000
                            val request = readRequest(socket, synthetic)
                            val out = socket.getOutputStream()
                            fun write(value: String) { out.write(value.toByteArray()); out.flush() }
                            if (status != 200) {
                                write("HTTP/1.1 $status Error\r\nConnection: close\r\nContent-Length: 0\r\n\r\n")
                            } else if (request.isEmpty()) {
                                write("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Type: application/json\r\n\r\n")
                                write("""{"data":[{"id":"test-only"}]}""")
                            } else {
                                val json = strictObject(request)
                                check(json["messages"].asJsonArray[0].asJsonObject.text("content") == "怎么用 book？")
                                check(json["stream"].asBoolean && !request.contains(synthetic))
                                write("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Type: text/event-stream\r\n\r\n")
                                write(": heartbeat\r\n\r\ndata: {\"choices\":[{\"delta\":{\"content\":\"预订\"}}]}\r\n\r\n")
                                check(first.await(5, TimeUnit.SECONDS)) // The UI can update before the answer ends.
                                write("data: {\"choices\":[{\"delta\":{\"content\":\"📖\"},\"finish_reason\":\"stop\"}]}\n\n")
                                write("data: [DONE]\n\n")
                            }
                        }
                    }
                }
                withTimeout(30_000) {
                    val model = client.models(synthetic).single()
                    assertEquals("test-only", model)
                    val prompt = Prompt(listOf(Message("user", "怎么用 book？")))
                    val result = client.complete(synthetic, model, prompt) { events.add(it); first.countDown() }
                    assertEquals("预订📖", result)
                    assertEquals(listOf("预订", "📖"), events)
                    for (expected in listOf(AiIssue.Auth, AiIssue.Balance, AiIssue.RateLimit, AiIssue.Busy)) {
                        val failure = runCatching { client.complete(synthetic, model, prompt) }.exceptionOrNull()
                        assertEquals(expected, (failure as AiFailure).issue)
                        assertNull(failure.message)
                    }
                    peer.await()
                }
            }
        } finally {
            store.deleteEntry(alias)
        }
    }

    private fun readRequest(socket: Socket, token: String): String {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        fun line(): String = buildString {
            while (length < 4096) {
                val ch = input.readUnsignedByte().toChar()
                if (ch == '\n') return@buildString
                if (ch != '\r') append(ch)
            }
            error("Unexpected HTTP header length")
        }
        val start = line()
        val headers = generateSequence { line().takeIf { it.isNotEmpty() } }
            .associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        check(headers["authorization"] == "Bearer $token")
        val length = headers["content-length"]?.toInt() ?: 0
        check(length in 0..16_384)
        check(start == if (length == 0) "GET /models HTTP/1.1" else "POST /chat/completions HTTP/1.1")
        return ByteArray(length).also(input::readFully).toString(Charsets.UTF_8)
    }
}
