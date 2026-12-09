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

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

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
