// Sending one request for Approov Shapes App Demo (using OkHttp)
//
// MIT License
//
// Copyright (c) 2016-present, Approov Ltd.
//
// Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files
// (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge,
// publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so,
// subject to the following conditions:
//
// The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
// MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR
// ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH
// THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

package io.approov.shapes.kotlin_okhttp

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The one request in flight. It lives outside the activity, so a dark mode switch or a rotation
 * neither loses the result nor lets a second request start. Use it on the main thread only.
 *
 * [post] runs the result on the main thread. [log] writes the log line.
 */
class ShapesRequest(private val post: (Runnable) -> Unit, private val log: (String) -> Unit) {
    /** The activity showing the requests. */
    interface Receiver {
        fun showLoading(hello: Boolean, path: String)
        fun showResult(path: String, outcome: Outcome)
    }

    private class Loading(val hello: Boolean, val path: String)

    private var loading: Loading? = null
    private var receiver: Receiver? = null

    // a result that came back while no activity was attached
    private var unread: Pair<String, Outcome>? = null

    /** True while a request is in flight. */
    val busy: Boolean get() = loading != null

    /** Shows the request in flight, or a result that came back while the activity was being recreated. */
    fun attach(r: Receiver) {
        receiver = r
        loading?.let { r.showLoading(it.hello, it.path) }
        unread?.let { (path, outcome) ->
            unread = null
            r.showResult(path, outcome)
        }
    }

    fun detach(r: Receiver) {
        if (receiver === r) receiver = null
    }

    /** Sends [request] with a 15 second timeout, unless a request is already in flight. It never retries. */
    fun start(client: OkHttpClient, request: Request, hello: Boolean) {
        if (busy) return
        val path = Outcome.pathOf(request.url.toString())
        loading = Loading(hello, path)
        receiver?.showLoading(hello, path)
        withTimeout(client).newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                finish(path, Outcome.fromFailure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                val outcome = try {
                    response.use { Outcome.fromResponse(hello, it.code, it.body?.string(), it.header("X-Request-ID")) }
                } catch (e: IOException) {
                    Outcome.fromFailure(e)
                }
                finish(path, outcome)
            }
        })
    }

    private fun finish(path: String, outcome: Outcome) {
        log(outcome.logLine(path))
        post(Runnable {
            loading = null
            val r = receiver
            if (r != null) r.showResult(path, outcome) else unread = path to outcome
        })
    }

    companion object {
        /** The app's only instance, created on first use. */
        val shared: ShapesRequest by lazy {
            val main = Handler(Looper.getMainLooper())
            ShapesRequest(post = { main.post(it) }, log = { Log.i("Shapes", it) })
        }
    }
}

/**
 * Returns [client] with [seconds] for connecting, reading, writing and the whole call.
 * OkHttp's own connect, read and write timeouts are 10 seconds, so without this a stalled server
 * would time out after 10 seconds, not 15. newBuilder keeps the client's interceptors and pinner,
 * so the client from ApproovService still adds the Approov token and pins the connection.
 */
fun withTimeout(client: OkHttpClient, seconds: Long = Outcome.TIMEOUT_SECONDS): OkHttpClient =
    client.newBuilder()
        .connectTimeout(seconds, TimeUnit.SECONDS)
        .readTimeout(seconds, TimeUnit.SECONDS)
        .writeTimeout(seconds, TimeUnit.SECONDS)
        .callTimeout(seconds, TimeUnit.SECONDS)
        .build()
