// Result of one request for Approov Shapes App Demo (using OkHttp)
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

import org.json.JSONException
import org.json.JSONObject
import java.io.InterruptedIOException
import java.io.Serializable
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale
import javax.net.ssl.SSLPeerUnverifiedException

/** The colour of the status pill: 2xx, 4xx and 5xx, or no response. */
enum class Tone { OK, ERROR, NETWORK }

/** The graphic on the stage. */
enum class Graphic { IDLE, HELLO, CIRCLE, SQUARE, TRIANGLE, RECTANGLE, REJECTED, OFFLINE }

/**
 * What the app shows after one request: the stage graphic and the result card.
 *
 * [logStatus] is the HTTP status, or "no-response" or "not-sent", for the log line.
 * [installSignature] is message_signature.install from a shape response, if it had one.
 */
data class Outcome(
    val graphic: Graphic,
    val pill: String,
    val tone: Tone,
    val title: String,
    val code: String? = null,
    val body: String? = null,
    val hint: String? = null,
    val requestId: String? = null,
    val logStatus: String,
    val isShape: Boolean = false,
    val installSignature: String? = null,
) : Serializable {
    /** The log line developers paste into support tickets, for example "Shapes GET /v3/shapes 400 token_missing 6e91b433-...". */
    fun logLine(path: String): String = "Shapes GET $path $logStatus ${code ?: "-"} ${requestId ?: "-"}"

    companion object {
        /** Each request gives up after this many seconds. */
        const val TIMEOUT_SECONDS = 15L

        private const val HINT_NO_ERROR = "Check that the URL is https://shapes.approov.io and nothing between the app and the API blocks the request."
        private const val HINT_SERVER = "Try again. If it keeps failing, send the request ID to Approov support."
        private const val HINT_NO_RESPONSE = "Check that the device is online and the URL is https://shapes.approov.io. A proxy can also cause this."
        private const val HINT_APPROOV_NETWORK = "Check that the device is online, then try again."
        private const val HINT_PINNING = "A proxy such as Charles or mitmproxy is intercepting the traffic, or the API's certificate changed. Turn the proxy off and try again."
        private const val HINT_SETUP = "Check the Approov setup steps in this quickstart's README: the config string, and that the SDK starts before the first request."

        /** The path of a URL without a trailing slash, for example "/v3/shapes". */
        fun pathOf(url: String): String {
            val path = try { URI(url).path ?: "" } catch (e: URISyntaxException) { "" }
            return path.trimEnd('/').ifEmpty { "/" }
        }

        /**
         * Turns a response from the Shapes API into an outcome. The body is read whatever the status:
         * shape, status and message_signature on success, and the error object on a rejection.
         */
        fun fromResponse(hello: Boolean, status: Int, body: String?, requestIdHeader: String?): Outcome {
            val json = parseObject(body)
            val error = json?.optJSONObject("error")
            val requestId = error.string("request_id") ?: requestIdHeader?.takeIf { it.isNotBlank() }
            val pill = status.toString()

            if (status in 200..299) {
                if (hello) {
                    return Outcome(Graphic.HELLO, pill, Tone.OK, "Connected", body = "The app reached shapes.approov.io.",
                        requestId = requestId, logStatus = pill)
                }
                val shape = json.string("shape")
                val graphic = when (shape?.lowercase(Locale.ROOT)) {
                    "circle" -> Graphic.CIRCLE
                    "square" -> Graphic.SQUARE
                    "triangle" -> Graphic.TRIANGLE
                    "rectangle" -> Graphic.RECTANGLE
                    else -> null
                }
                val install = json?.optJSONObject("message_signature").string("install")
                return if (graphic != null) {
                    Outcome(graphic, pill, Tone.OK, shape!!, body = json.string("status"), requestId = requestId,
                        logStatus = pill, isShape = true, installSignature = install)
                } else {
                    Outcome(Graphic.IDLE, pill, Tone.OK, shape ?: "Unknown shape", body = if (shape != null) "Unknown shape" else null,
                        requestId = requestId, logStatus = pill, isShape = true, installSignature = install)
                }
            }

            if (status >= 500) {
                return Outcome(Graphic.REJECTED, pill, Tone.ERROR, "The server failed", code = error.string("code"),
                    hint = HINT_SERVER, requestId = requestId, logStatus = pill)
            }

            if (error != null) {
                val reason = error.string("reason")?.replaceFirstChar { it.titlecase(Locale.ROOT) } ?: "Request rejected"
                return Outcome(Graphic.REJECTED, pill, Tone.ERROR, reason, code = error.string("code"),
                    hint = error.string("hint"), requestId = requestId, logStatus = pill)
            }
            return Outcome(Graphic.REJECTED, pill, Tone.ERROR, json.string("status") ?: "Request rejected",
                hint = HINT_NO_ERROR, requestId = requestId, logStatus = pill)
        }

        /**
         * Turns a request that got no response into an outcome. Approov errors are matched by class name, so this
         * file builds before the Approov service layer is added to the app.
         */
        fun fromFailure(e: Throwable): Outcome {
            val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            if (causes(e).any { it is SSLPeerUnverifiedException }) {
                return notSent(Graphic.REJECTED, Tone.ERROR, "The connection failed Approov's pinning check", message, HINT_PINNING)
            }
            val approov = causes(e).mapNotNull { t -> approovKind(t)?.let { it to t } }.minByOrNull { it.first.ordinal }
            return when (approov?.first) {
                ApproovKind.REJECTION -> {
                    val t = approov.second
                    val arc = call(t, "getARC")
                    val reasons = call(t, "getRejectionReasons")
                    val hint = buildString {
                        append("ARC: ").append(arc ?: "-").append(". ")
                        if (reasons != null) append("Rejection reasons: ").append(reasons).append(". ")
                        append("Send the ARC to Approov support to find out why.")
                    }
                    notSent(Graphic.REJECTED, Tone.ERROR, "The device failed Approov's checks", t.message ?: message, hint)
                }
                ApproovKind.NETWORK ->
                    notSent(Graphic.OFFLINE, Tone.NETWORK, "Approov couldn't reach its service", message, HINT_APPROOV_NETWORK)
                ApproovKind.OTHER ->
                    notSent(Graphic.REJECTED, Tone.ERROR, "Approov isn't set up correctly", message, HINT_SETUP)
                null -> {
                    val body = if (e is InterruptedIOException) "The request timed out after $TIMEOUT_SECONDS seconds." else message
                    Outcome(Graphic.OFFLINE, "No response", Tone.NETWORK, "Couldn't reach the server", body = body,
                        hint = HINT_NO_RESPONSE, logStatus = "no-response")
                }
            }
        }

        private fun notSent(graphic: Graphic, tone: Tone, title: String, body: String, hint: String) =
            Outcome(graphic, "Not sent", tone, title, body = body, hint = hint, logStatus = "not-sent")

        // The Approov service layer exceptions, most specific first
        private enum class ApproovKind { REJECTION, NETWORK, OTHER }

        private fun approovKind(t: Throwable): ApproovKind? {
            var c: Class<*>? = t.javaClass
            while (c != null) {
                when (c.name) {
                    "io.approov.service.okhttp.ApproovRejectionException" -> return ApproovKind.REJECTION
                    "io.approov.service.okhttp.ApproovNetworkException" -> return ApproovKind.NETWORK
                    "io.approov.service.okhttp.ApproovException" -> return ApproovKind.OTHER
                }
                c = c.superclass
            }
            return null
        }

        private fun causes(e: Throwable): List<Throwable> = generateSequence(e) { it.cause }.take(8).toList()

        private fun call(t: Throwable, getter: String): String? = try {
            (t.javaClass.getMethod(getter).invoke(t) as? String)?.takeIf { it.isNotBlank() }
        } catch (e: ReflectiveOperationException) {
            null
        }

        // A body that is not a JSON object counts as having no error object
        private fun parseObject(body: String?): JSONObject? = try {
            if (body.isNullOrBlank()) null else JSONObject(body)
        } catch (e: JSONException) {
            null
        }

        private fun JSONObject?.string(name: String): String? = (this?.opt(name) as? String)?.takeIf { it.isNotEmpty() }
    }
}
