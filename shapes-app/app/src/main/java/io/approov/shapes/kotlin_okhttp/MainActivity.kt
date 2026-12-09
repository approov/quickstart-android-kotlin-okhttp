// Main activity for Approov Shapes App Demo (using OkHttp)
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

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.util.Log
import okhttp3.*
import java.io.IOException
import java.util.concurrent.TimeUnit

// *** UNCOMMENT THE LINE BELOW FOR APPROOV ***
//import io.approov.service.okhttp.ApproovService

class MainActivity: Activity() {
    private lateinit var screen: ShapesScreen

    // true while a request is in flight, so taps on both buttons are ignored
    private var busy = false

    // the last result, and message_signature.install from the last shape response, for the protection meter
    private var lastOutcome: Outcome? = null
    private var installSignature: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // phones are portrait only; tablets turn freely
        if (resources.configuration.smallestScreenWidthDp < 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        setContentView(R.layout.activity_main)
        screen = ShapesScreen(this, onHello = { sayHello() }, onShape = { getShape() })

        // after a rotation or a switch to dark mode, show the last result again
        @Suppress("DEPRECATION")
        lastOutcome = savedInstanceState?.getSerializable(STATE_OUTCOME) as? Outcome
        installSignature = savedInstanceState?.getString(STATE_INSTALL_SIGNATURE)
        lastOutcome?.let { screen.showOutcome(it, animate = false) }
        showProtection()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putSerializable(STATE_OUTCOME, lastOutcome)
        outState.putString(STATE_INSTALL_SIGNATURE, installSignature)
    }

    // handle the hello connection check
    private fun sayHello() {
        if (busy) return
        val url = resources.getString(R.string.hello_url)
        val apiKey = resources.getString(R.string.shapes_api_key)
        val request = Request.Builder().addHeader("Api-Key", apiKey).addHeader(QUICKSTART_HEADER, QUICKSTART_ID).url(url).build()
        send(OkHttpClient(), request, hello = true)
    }

    // handle getting shapes
    private fun getShape() {
        if (busy) return

        // *** COMMENT THE LINE BELOW FOR APPROOV ***
        val client = OkHttpClient()

        // *** UNCOMMENT THE LINE BELOW FOR APPROOV USING SECRETS PROTECTION ***
        //ApproovService.addSubstitutionHeader("Api-Key", null)

        // *** UNCOMMENT THE LINE BELOW FOR APPROOV ***
        //val client = ApproovService.getOkHttpClient()

        // create a new request
        val url = resources.getString(R.string.shapes_url)
        val apiKey = resources.getString(R.string.shapes_api_key)
        val request = Request.Builder().addHeader("Api-Key", apiKey).addHeader(QUICKSTART_HEADER, QUICKSTART_ID).url(url).build()
        send(client, request, hello = false)
    }

    // Sends one request, with a 15 second timeout, and shows what came back. It never retries.
    private fun send(client: OkHttpClient, request: Request, hello: Boolean) {
        busy = true
        val path = Outcome.pathOf(request.url.toString())
        screen.showLoading(hello, path)
        val call = client.newCall(request)
        call.timeout().timeout(Outcome.TIMEOUT_SECONDS, TimeUnit.SECONDS)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                showOutcome(path, Outcome.fromFailure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                val outcome = try {
                    response.use { Outcome.fromResponse(hello, it.code, it.body?.string(), it.header("X-Request-ID")) }
                } catch (e: IOException) {
                    Outcome.fromFailure(e)
                }
                showOutcome(path, outcome)
            }
        })
    }

    private fun showOutcome(path: String, outcome: Outcome) {
        Log.i(TAG, outcome.logLine(path))
        runOnUiThread {
            busy = false
            lastOutcome = outcome
            // a shape response says whether the API checked a message signature; a rejection leaves the meter as it was
            if (outcome.isShape) installSignature = outcome.installSignature
            screen.showOutcome(outcome)
            showProtection()
        }
    }

    // The protection meter follows the path of the shapes URL in strings.xml
    private fun showProtection() {
        val path = Outcome.pathOf(resources.getString(R.string.shapes_url))
        screen.showProtection(path, Protection.of(path, installSignature))
    }

    companion object {
        private const val TAG = "Shapes"
        private const val STATE_OUTCOME = "outcome"
        private const val STATE_INSTALL_SIGNATURE = "installSignature"

        // Tells the Shapes API which quickstart sent the request
        private const val QUICKSTART_HEADER = "X-Approov-Quickstart"
        private const val QUICKSTART_ID = "quickstart-android-kotlin-okhttp"
    }
}
