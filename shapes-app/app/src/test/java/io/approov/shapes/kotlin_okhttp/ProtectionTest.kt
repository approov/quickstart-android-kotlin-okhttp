package io.approov.shapes.kotlin_okhttp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ProtectionTest {
    @Test
    fun v1IsApiKeyOnly() {
        val p = Protection.of("/v1/shapes", null)
        assertEquals("Protection: API key on, Approov off, Signature off", p.accessibilityLabel)
        assertEquals("API key only. Anyone who copies the key can call the API.", p.sentence)
    }

    @Test
    fun v3AddsApproov() {
        val p = Protection.of("/v3/shapes", "valid")
        assertEquals("Protection: API key on, Approov on, Signature off", p.accessibilityLabel)
        assertEquals("Only the genuine app on a safe device gets a shape.", p.sentence)
    }

    @Test
    fun v5BeforeFirstShape() {
        val p = Protection.of("/v5/shapes", null)
        assertEquals("Protection: API key on, Approov on, Signature off", p.accessibilityLabel)
        assertEquals("The API also checks request signatures when message signing is on.", p.sentence)
    }

    @Test
    fun v5WithValidSignature() {
        val p = Protection.of("/v5/shapes", "valid")
        assertEquals("Protection: API key on, Approov on, Signature on", p.accessibilityLabel)
        assertEquals("Each request is also signed by this app install.", p.sentence)
    }

    @Test
    fun v5WithSigningOff() {
        val p = Protection.of("/v5/shapes", "not_required")
        assertFalse(p.signature)
        assertEquals("Message signing is off for this app, so its requests are not signed.", p.sentence)
    }

    @Test
    fun otherPathHidesTheMeter() {
        val p = Protection.of("/v2/shapes", null)
        assertFalse(p.isKnown)
        assertNull(p.sentence)
    }
}
