package io.approov.shapes.kotlin_okhttp

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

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
