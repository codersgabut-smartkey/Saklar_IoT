package id.sarama.smartiot

import id.sarama.smartiot.data.TokenCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenCryptoTest {

    @Test
    fun emptyValue_returnsEmpty() {
        assertEquals("", TokenCrypto.encrypt(""))
        assertEquals("", TokenCrypto.encrypt("   "))
        assertEquals("", TokenCrypto.decrypt(""))
    }

    @Test
    fun legacyPlaintext_passesThroughOnDecrypt() {
        val legacyToken = "abc123legacyBlynkToken"
        assertFalse(TokenCrypto.isEncrypted(legacyToken))
        assertEquals(legacyToken, TokenCrypto.decrypt(legacyToken))
    }

    @Test
    fun isEncrypted_detectsV1Prefix() {
        assertTrue(TokenCrypto.isEncrypted("enc:v1:dGVzdA=="))
        assertFalse(TokenCrypto.isEncrypted("plaintext-token"))
    }
}
