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
import okhttp3.OkHttpClient
import okhttp3.Request

// *** STEP 6: UNCOMMENT THE LINE BELOW TO SEND REQUESTS THROUGH APPROOV ***
//import io.approov.service.okhttp.ApproovService

class MainActivity: Activity(), ShapesRequest.Receiver {
    private lateinit var screen: ShapesScreen

    // the one request in flight, kept outside the activity; while it runs, taps on both buttons are ignored
    private val requests = ShapesRequest.shared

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
        requests.attach(this)
        showProtection()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putSerializable(STATE_OUTCOME, lastOutcome)
        outState.putString(STATE_INSTALL_SIGNATURE, installSignature)
    }

    // handle the hello connection check
    private fun sayHello() {
        if (requests.busy) return
        val url = resources.getString(R.string.hello_url)
        val apiKey = resources.getString(R.string.shapes_api_key)
        val request = Request.Builder().addHeader("Api-Key", apiKey).addHeader(QUICKSTART_HEADER, QUICKSTART_ID).url(url).build()
        requests.start(OkHttpClient(), request, hello = true)
    }

    // handle getting shapes
    private fun getShape() {
        if (requests.busy) return

        // *** STEP 6: COMMENT OUT THE LINE BELOW ***
        val client = OkHttpClient()

        // *** STEP 9: UNCOMMENT THE LINE BELOW TO PROTECT THE API KEY ***
        //ApproovService.addSubstitutionHeader("Api-Key", null)

        // *** STEP 6: UNCOMMENT THE LINE BELOW TO SEND REQUESTS THROUGH APPROOV ***
        //val client = ApproovService.getOkHttpClient()

        // create a new request
        val url = resources.getString(R.string.shapes_url)
        val apiKey = resources.getString(R.string.shapes_api_key)
        val request = Request.Builder().addHeader("Api-Key", apiKey).addHeader(QUICKSTART_HEADER, QUICKSTART_ID).url(url).build()
        requests.start(client, request, hello = false)
    }

    override fun showLoading(hello: Boolean, path: String) {
        screen.showLoading(hello, path)
    }

    override fun showResult(path: String, outcome: Outcome) {
        lastOutcome = outcome
        // a shape response says whether the API checked a message signature; a rejection leaves the meter as it was
        if (outcome.isShape) installSignature = outcome.installSignature
        screen.showOutcome(outcome)
        showProtection()
    }

    override fun onDestroy() {
        requests.detach(this)
        super.onDestroy()
    }

    // The protection meter follows the path of the shapes URL in strings.xml
    private fun showProtection() {
        val path = Outcome.pathOf(resources.getString(R.string.shapes_url))
        screen.showProtection(path, Protection.of(path, installSignature))
    }

    companion object {
        private const val STATE_OUTCOME = "outcome"
        private const val STATE_INSTALL_SIGNATURE = "installSignature"

        // Tells the Shapes API which quickstart sent the request
        private const val QUICKSTART_HEADER = "X-Approov-Quickstart"
        private const val QUICKSTART_ID = "quickstart-android-kotlin-okhttp"
    }
}
