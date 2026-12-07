package com.example

import com.example.domain.GitHubSecretEncryptor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class GitHubSecretEncryptorTest {

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun bytesToHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `rfc7748 x25519 scalar multiplication matches official test vector`() {
        val aliceScalar = hexToBytes("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val expectedAlicePub = "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"
        val actualAlicePub = bytesToHex(GitHubSecretEncryptor.X25519.publicFromPrivate(aliceScalar))
        assertEquals(expectedAlicePub, actualAlicePub)

        val bobScalar = hexToBytes("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val bobPub = hexToBytes("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
        val expectedShared = "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742"

        val actualShared = bytesToHex(GitHubSecretEncryptor.X25519.scalarMult(aliceScalar, bobPub))
        assertEquals(expectedShared, actualShared)
        assertEquals(
            expectedShared,
            bytesToHex(GitHubSecretEncryptor.X25519.scalarMult(bobScalar, hexToBytes(expectedAlicePub))),
        )
    }

    @Test
    fun `rfc7693 blake2b matches abc test vector`() {
        val digest64 = GitHubSecretEncryptor.Blake2b.hash("abc".toByteArray(StandardCharsets.US_ASCII), 64)
        val expectedHex = "ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d1" +
            "7d87c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923"
        assertEquals(expectedHex, bytesToHex(digest64))
    }

    @Test
    fun `crypto_box_seal round trip encrypts and authenticates apple p12 payload`() {
        val recipientSk = hexToBytes("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val recipientPk = GitHubSecretEncryptor.X25519.publicFromPrivate(recipientSk)
        val recipientPkBase64 = Base64.getEncoder().encodeToString(recipientPk)

        val secretPayload = "MIIKQwIBAzCCCf8GCSqGSIb3DQEHAaCCCfAEggnsMIIJ6DCCBe8GCSqGSIb3DQEHBqCCBeAwggXc"
        val sealedBase64 = GitHubSecretEncryptor.seal(recipientPkBase64, secretPayload)
        val sealedBytes = Base64.getDecoder().decode(sealedBase64)

        // crypto_box_seal adds 32 bytes ephemeral PK + 16 bytes Poly1305 tag = 48 bytes overhead
        assertEquals(secretPayload.length + 48, sealedBytes.size)

        val decrypted = GitHubSecretEncryptor.openBytes(sealedBytes, recipientPk, recipientSk)
        assertNotNull(decrypted)
        assertArrayEquals(secretPayload.toByteArray(StandardCharsets.UTF_8), decrypted)

        // Tampering with ciphertext must fail Poly1305 authentication
        val tampered = sealedBytes.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        assertNull(GitHubSecretEncryptor.openBytes(tampered, recipientPk, recipientSk))
    }

    @Test
    fun `normalizeAndValidateBase64 strips whitespace and validates decoding`() {
        val raw = "  SGVs\nbG8g\r\nV29y\tbGQ=  "
        val normalized = GitHubSecretEncryptor.normalizeAndValidateBase64(raw)
        assertEquals("SGVsbG8gV29ybGQ=", normalized)

        assertNull(GitHubSecretEncryptor.normalizeAndValidateBase64("not!!valid!!base64"))
        assertTrue(GitHubSecretEncryptor.normalizeAndValidateBase64("data:application/x-pkcs12;base64,SGVsbG8=") == "SGVsbG8=")
    }
}
