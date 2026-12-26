package id.lapis.vpn.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SecretCipherTest {

    @Test
    fun plainCipherRoundTrip() {
        assertEquals("rahasia123", PlainSecretCipher.decrypt(PlainSecretCipher.encrypt("rahasia123")))
        assertEquals("", PlainSecretCipher.decrypt(PlainSecretCipher.encrypt("")))
    }

    @Test
    fun fakeCipherRoundTripAndHidesPlaintext() {
        val cipher = FakeSecretCipher()
        val encrypted = cipher.encrypt("rahasia123")
        assertNotEquals("rahasia123", encrypted)
        assertEquals("rahasia123", cipher.decrypt(encrypted))
        assertEquals("", cipher.encrypt(""))
        assertEquals("", cipher.decrypt(""))
    }
}
