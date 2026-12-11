package io.approov.shapes.kotlin_okhttp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import javax.net.ssl.SSLPeerUnverifiedException

class OutcomeTest {
    private val id = "6e91b433-a320-444d-99fb-31a61410ed39"

    @Test
    fun pathIgnoresTrailingSlash() {
        assertEquals("/v1/shapes", Outcome.pathOf("https://shapes.approov.io/v1/shapes/"))
        assertEquals("/v3/shapes", Outcome.pathOf("https://shapes.approov.io/v3/shapes"))
        assertEquals("/hello", Outcome.pathOf("https://shapes.approov.io/hello"))
    }

    @Test
    fun helloIsConnected() {
        val o = Outcome.fromResponse(true, 200, "Hello, World!", id)
        assertEquals(Graphic.HELLO, o.graphic)
        assertEquals("200", o.pill)
        assertEquals("Connected", o.title)
        assertEquals("The app reached shapes.approov.io.", o.body)
        assertEquals(id, o.requestId)
    }

    @Test
    fun shapeShowsNameAndStatus() {
        val o = Outcome.fromResponse(false, 200,
            """{"shape":"Circle","status":"Circle (approoved and api key valid)","message_signature":{"install":"valid"}}""", id)
        assertEquals(Graphic.CIRCLE, o.graphic)
        assertEquals(Tone.OK, o.tone)
        assertEquals("Circle", o.title)
        assertEquals("Circle (approoved and api key valid)", o.body)
        assertEquals("valid", o.installSignature)
        assertEquals("Shapes GET /v5/shapes 200 - $id", o.logLine("/v5/shapes"))
    }

    @Test
    fun unknownShapeShowsValueAsSent() {
        val o = Outcome.fromResponse(false, 200, """{"shape":"Hexagon","status":"Hexagon"}""", null)
        assertEquals(Graphic.IDLE, o.graphic)
        assertEquals("Hexagon", o.title)
        assertEquals("Unknown shape", o.body)
    }

    @Test
    fun rejectionUsesErrorObject() {
        val body = """{"status":"missing approov token","error":{"stage":"approov_token","code":"token_missing",""" +
            """"reason":"the request has no Approov-Token header","hint":"Add the token.","request_id":"$id"}}"""
        val o = Outcome.fromResponse(false, 400, body, "other")
        assertEquals(Graphic.REJECTED, o.graphic)
        assertEquals(Tone.ERROR, o.tone)
        assertEquals("400", o.pill)
        assertEquals("token_missing", o.code)
        assertEquals("The request has no Approov-Token header", o.title)
        assertEquals("Add the token.", o.hint)
        assertEquals(id, o.requestId)
        assertEquals("Shapes GET /v3/shapes 400 token_missing $id", o.logLine("/v3/shapes"))
    }

    @Test
    fun rejectionWithoutErrorUsesStatus() {
        val o = Outcome.fromResponse(false, 400, """{"status":"invalid api key"}""", id)
        assertEquals("invalid api key", o.title)
        assertNull(o.code)
        assertEquals(id, o.requestId)
        assertEquals("Check that the URL is https://shapes.approov.io and nothing between the app and the API blocks the request.", o.hint)
    }

    @Test
    fun rejectionThatIsNotJson() {
        val o = Outcome.fromResponse(false, 404, "Not Found", null)
        assertEquals("Request rejected", o.title)
        assertEquals("Shapes GET /v9/shapes 404 - -", o.logLine("/v9/shapes"))
    }

    @Test
    fun serverError() {
        val o = Outcome.fromResponse(false, 502, "<html>", id)
        assertEquals("The server failed", o.title)
        assertEquals("Try again. If it keeps failing, send the request ID to Approov support.", o.hint)
    }

    @Test
    fun noResponse() {
        val o = Outcome.fromFailure(UnknownHostException("Unable to resolve host \"shapes.approov.io\""))
        assertEquals(Graphic.OFFLINE, o.graphic)
        assertEquals(Tone.NETWORK, o.tone)
        assertEquals("No response", o.pill)
        assertEquals("Couldn't reach the server", o.title)
        assertEquals("Unable to resolve host \"shapes.approov.io\"", o.body)
        assertEquals("Shapes GET /v1/shapes no-response - -", o.logLine("/v1/shapes"))
    }

    @Test
    fun timeout() {
        val o = Outcome.fromFailure(InterruptedIOException("timeout"))
        assertEquals("The request timed out after 15 seconds.", o.body)
    }

    @Test
    fun pinning() {
        val o = Outcome.fromFailure(SSLPeerUnverifiedException("Certificate pinning failure"))
        assertEquals("Not sent", o.pill)
        assertEquals("The connection failed Approov's pinning check", o.title)
        assertEquals("Shapes GET /v3/shapes not-sent - -", o.logLine("/v3/shapes"))
    }

    @Test
    fun approovRejection() {
        val o = Outcome.fromFailure(io.approov.service.okhttp.ApproovRejectionException("rejected", "ABCDEFGHIJ", "rooted"))
        assertEquals(Graphic.REJECTED, o.graphic)
        assertEquals("Not sent", o.pill)
        assertEquals("The device failed Approov's checks", o.title)
        assertEquals("rejected", o.body)
        assertEquals("ARC: ABCDEFGHIJ. Rejection reasons: rooted. Send the ARC to Approov support to find out why.", o.hint)
    }

    @Test
    fun approovNetwork() {
        val o = Outcome.fromFailure(io.approov.service.okhttp.ApproovNetworkException("no network"))
        assertEquals(Graphic.OFFLINE, o.graphic)
        assertEquals(Tone.NETWORK, o.tone)
        assertEquals("Approov couldn't reach its service", o.title)
    }

    @Test
    fun approovOther() {
        val o = Outcome.fromFailure(io.approov.service.okhttp.ApproovException("not initialized"))
        assertEquals("Approov isn't set up correctly", o.title)
        assertEquals("not initialized", o.body)
    }

    @Test
    fun plainIOExceptionIsNoResponse() {
        assertEquals("No response", Outcome.fromFailure(IOException("closed")).pill)
    }
}
