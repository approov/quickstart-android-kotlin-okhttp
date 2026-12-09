package io.approov.shapes.kotlin_okhttp

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ShapesRequestTest {
    @Test
    fun everyTimeoutIs15Seconds() {
        val client = withTimeout(OkHttpClient())
        assertEquals(15_000, client.connectTimeoutMillis)
        assertEquals(15_000, client.readTimeoutMillis)
        assertEquals(15_000, client.writeTimeoutMillis)
        assertEquals(15_000, client.callTimeoutMillis)
    }

    @Test
    fun keepsInterceptors() {
        val interceptor = Interceptor { it.proceed(it.request()) }
        val client = withTimeout(OkHttpClient.Builder().addInterceptor(interceptor).build())
        assertSame(interceptor, client.interceptors.single())
    }

    // A server that accepts the connection and never answers: the read timeout fires, and the app shows "No response".
    @Test
    fun stalledServerIsNoResponse() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val accepter = Thread { runCatching { server.accept() } }.apply { isDaemon = true; start() }
            val request = Request.Builder().url("http://127.0.0.1:${server.localPort}/v1/shapes").build()
            val started = System.nanoTime()
            try {
                withTimeout(OkHttpClient(), seconds = 1).newCall(request).execute().close()
                fail("expected a timeout")
            } catch (e: IOException) {
                val waited = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                assertTrue(e is InterruptedIOException)
                assertTrue("waited $waited ms", waited in 900..5_000)
                val o = Outcome.fromFailure(e)
                assertEquals("No response", o.pill)
                assertEquals("The request timed out after 15 seconds.", o.body)
            }
            accepter.join(1_000)
        }
    }
}

class ShapesRequestHolderTest {
    // runs on the test thread what the app runs on the main thread
    private val mainThread = LinkedBlockingQueue<Runnable>()
    private val logs = mutableListOf<String>()
    private val requests = ShapesRequest(post = { mainThread.put(it) }, log = { synchronized(logs) { logs.add(it) } })

    private class Screen : ShapesRequest.Receiver {
        val shown = mutableListOf<String>()
        override fun showLoading(hello: Boolean, path: String) { shown.add("loading $path") }
        override fun showResult(path: String, outcome: Outcome) { shown.add("${outcome.pill} ${outcome.title}") }
    }

    // answers every connection with a circle, and counts them
    private class Server : AutoCloseable {
        val socket = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val count = AtomicInteger()
        private val thread = Thread {
            while (true) {
                val s = runCatching { socket.accept() }.getOrNull() ?: break
                count.incrementAndGet()
                s.use {
                    val reader = it.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { /* request headers */ }
                    val body = """{"shape":"Circle","status":"Circle (api key protected)"}"""
                    it.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n" +
                        "Content-Length: ${body.length}\r\nConnection: close\r\n\r\n$body").toByteArray())
                }
            }
        }.apply { isDaemon = true; start() }
        val request get() = Request.Builder().url("http://127.0.0.1:${socket.localPort}/v1/shapes").build()
        override fun close() = socket.close()
    }

    private fun runResult() = mainThread.poll(5, TimeUnit.SECONDS)!!.run()

    @Test
    fun oneRequestAtATime() = Server().use { server ->
        val screen = Screen()
        requests.attach(screen)
        requests.start(OkHttpClient(), server.request, hello = false)
        requests.start(OkHttpClient(), server.request, hello = false)
        assertTrue(requests.busy)
        runResult()
        assertFalse(requests.busy)
        assertEquals(listOf("loading /v1/shapes", "200 Circle"), screen.shown)
        assertEquals(1, server.count.get())
        assertEquals(listOf("Shapes GET /v1/shapes 200 - -"), logs)
    }

    // A dark mode switch while the request is in flight: the new activity shows the loading state, then the result.
    @Test
    fun resultReachesTheNewActivity() = Server().use { server ->
        val old = Screen()
        requests.attach(old)
        requests.start(OkHttpClient(), server.request, hello = false)
        requests.detach(old)
        val new = Screen()
        requests.attach(new)
        assertTrue(requests.busy)
        runResult()
        assertEquals(listOf("loading /v1/shapes"), old.shown)
        assertEquals(listOf("loading /v1/shapes", "200 Circle"), new.shown)
    }

    // The result comes back between onDestroy of the old activity and onCreate of the new one.
    @Test
    fun resultWaitsForTheNewActivity() = Server().use { server ->
        val old = Screen()
        requests.attach(old)
        requests.start(OkHttpClient(), server.request, hello = false)
        requests.detach(old)
        runResult()
        assertFalse(requests.busy)
        val new = Screen()
        requests.attach(new)
        assertEquals(listOf("200 Circle"), new.shown)
        val later = Screen()
        requests.attach(later)
        assertEquals(emptyList<String>(), later.shown)
    }
}
