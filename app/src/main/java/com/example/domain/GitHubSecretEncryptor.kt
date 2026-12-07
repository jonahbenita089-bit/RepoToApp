package com.example.domain

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import kotlin.experimental.and

/**
 * Pure-Kotlin implementation of libsodium `crypto_box_seal` (X25519 + BLAKE2b-192 nonce +
 * HSalsa20 + XSalsa20-Poly1305) for encrypting GitHub Actions Repository Secrets locally
 * before calling `PUT /repos/{owner}/{repo}/actions/secrets/{secret_name}`.
 */
object GitHubSecretEncryptor {

    private val secureRandom = SecureRandom()

    fun seal(recipientPublicKeyBase64: String, secretValue: String): String {
        val cleanKey = recipientPublicKeyBase64.trim()
        val recipientPk = decodeBase64Flexible(cleanKey)
        require(recipientPk.size == 32) {
            "Expected 32-byte Curve25519 public key from GitHub, got ${recipientPk.size} bytes."
        }
        val sealed = sealBytes(
            recipientPublicKey = recipientPk,
            message = secretValue.toByteArray(StandardCharsets.UTF_8),
        )
        return encodeBase64(sealed)
    }

    internal fun sealBytes(
        recipientPublicKey: ByteArray,
        message: ByteArray,
        ephemeralPrivateKeyOverride: ByteArray? = null,
    ): ByteArray {
        require(recipientPublicKey.size == 32) { "Recipient public key must be 32 bytes" }
        val ephemeralSk = ephemeralPrivateKeyOverride?.copyOf() ?: ByteArray(32).also {
            secureRandom.nextBytes(it)
        }
        require(ephemeralSk.size == 32) { "Ephemeral secret key must be 32 bytes" }
        val ephemeralPk = X25519.publicFromPrivate(ephemeralSk)
        val nonce = computeSealNonce(ephemeralPk, recipientPublicKey)
        val boxed = cryptoBox(message, nonce, recipientPublicKey, ephemeralSk)

        return ByteArray(32 + boxed.size).apply {
            System.arraycopy(ephemeralPk, 0, this, 0, 32)
            System.arraycopy(boxed, 0, this, 32, boxed.size)
        }
    }

    internal fun openBytes(
        sealedBox: ByteArray,
        recipientPublicKey: ByteArray,
        recipientPrivateKey: ByteArray,
    ): ByteArray? {
        if (sealedBox.size < 32 + 16) return null
        val ephemeralPk = sealedBox.copyOfRange(0, 32)
        val cipherAndTag = sealedBox.copyOfRange(32, sealedBox.size)
        val nonce = computeSealNonce(ephemeralPk, recipientPublicKey)
        return cryptoBoxOpen(cipherAndTag, nonce, ephemeralPk, recipientPrivateKey)
    }

    internal fun computeSealNonce(ephemeralPk: ByteArray, recipientPk: ByteArray): ByteArray {
        val combined = ByteArray(64)
        System.arraycopy(ephemeralPk, 0, combined, 0, 32)
        System.arraycopy(recipientPk, 0, combined, 32, 32)
        return Blake2b.hash(combined, outLen = 24)
    }

    private fun cryptoBox(
        message: ByteArray,
        nonce: ByteArray,
        theirPk: ByteArray,
        mySk: ByteArray,
    ): ByteArray {
        val sharedKey = boxBeforeNm(theirPk, mySk)
        return secretBox(message, nonce, sharedKey)
    }

    private fun cryptoBoxOpen(
        cipherAndTag: ByteArray,
        nonce: ByteArray,
        theirPk: ByteArray,
        mySk: ByteArray,
    ): ByteArray? {
        val sharedKey = boxBeforeNm(theirPk, mySk)
        return secretBoxOpen(cipherAndTag, nonce, sharedKey)
    }

    internal fun boxBeforeNm(theirPk: ByteArray, mySk: ByteArray): ByteArray {
        val sharedSecret = X25519.scalarMult(mySk, theirPk)
        return hsalsa20(ByteArray(16), sharedSecret)
    }

    internal fun secretBox(message: ByteArray, nonce24: ByteArray, key32: ByteArray): ByteArray {
        val subkey = hsalsa20(nonce24.copyOfRange(0, 16), key32)
        val subNonce = nonce24.copyOfRange(16, 24)

        val paddedInput = ByteArray(32 + message.size)
        System.arraycopy(message, 0, paddedInput, 32, message.size)
        val streamOut = salsa20Xor(paddedInput, subNonce, subkey)

        val polyKey = streamOut.copyOfRange(0, 32)
        val ciphertext = streamOut.copyOfRange(32, streamOut.size)
        val mac = poly1305(ciphertext, polyKey)

        return ByteArray(16 + ciphertext.size).apply {
            System.arraycopy(mac, 0, this, 0, 16)
            System.arraycopy(ciphertext, 0, this, 16, ciphertext.size)
        }
    }

    internal fun secretBoxOpen(cipherAndTag: ByteArray, nonce24: ByteArray, key32: ByteArray): ByteArray? {
        if (cipherAndTag.size < 16) return null
        val tag = cipherAndTag.copyOfRange(0, 16)
        val ciphertext = cipherAndTag.copyOfRange(16, cipherAndTag.size)

        val subkey = hsalsa20(nonce24.copyOfRange(0, 16), key32)
        val subNonce = nonce24.copyOfRange(16, 24)

        val zeroBlock = salsa20Xor(ByteArray(32), subNonce, subkey)
        val expectedTag = poly1305(ciphertext, zeroBlock)
        if (!constantTimeEquals(tag, expectedTag)) return null

        val paddedCipher = ByteArray(32 + ciphertext.size)
        System.arraycopy(ciphertext, 0, paddedCipher, 32, ciphertext.size)
        val decrypted = salsa20Xor(paddedCipher, subNonce, subkey)
        return decrypted.copyOfRange(32, decrypted.size)
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or ((a[i].toInt() and 0xFF) xor (b[i].toInt() and 0xFF))
        }
        return diff == 0
    }

    // ---- Salsa20 / HSalsa20 ----

    private val SIGMA = intArrayOf(
        0x61707865,
        0x3320646e,
        0x79622d32,
        0x6b206574,
    )

    internal fun hsalsa20(in16: ByteArray, k32: ByteArray): ByteArray {
        val x = IntArray(16)
        x[0] = SIGMA[0]
        x[1] = loadLe32(k32, 0)
        x[2] = loadLe32(k32, 4)
        x[3] = loadLe32(k32, 8)
        x[4] = loadLe32(k32, 12)
        x[5] = SIGMA[1]
        x[6] = loadLe32(in16, 0)
        x[7] = loadLe32(in16, 4)
        x[8] = loadLe32(in16, 8)
        x[9] = loadLe32(in16, 12)
        x[10] = SIGMA[2]
        x[11] = loadLe32(k32, 16)
        x[12] = loadLe32(k32, 20)
        x[13] = loadLe32(k32, 24)
        x[14] = loadLe32(k32, 28)
        x[15] = SIGMA[3]

        repeat(10) {
            x[4] = x[4] xor rotl32(x[0] + x[12], 7)
            x[8] = x[8] xor rotl32(x[4] + x[0], 9)
            x[12] = x[12] xor rotl32(x[8] + x[4], 13)
            x[0] = x[0] xor rotl32(x[12] + x[8], 18)

            x[9] = x[9] xor rotl32(x[5] + x[1], 7)
            x[13] = x[13] xor rotl32(x[9] + x[5], 9)
            x[1] = x[1] xor rotl32(x[13] + x[9], 13)
            x[5] = x[5] xor rotl32(x[1] + x[13], 18)

            x[14] = x[14] xor rotl32(x[10] + x[6], 7)
            x[2] = x[2] xor rotl32(x[14] + x[10], 9)
            x[6] = x[6] xor rotl32(x[2] + x[14], 13)
            x[10] = x[10] xor rotl32(x[6] + x[2], 18)

            x[3] = x[3] xor rotl32(x[15] + x[11], 7)
            x[7] = x[7] xor rotl32(x[3] + x[15], 9)
            x[11] = x[11] xor rotl32(x[7] + x[3], 13)
            x[15] = x[15] xor rotl32(x[11] + x[7], 18)

            x[1] = x[1] xor rotl32(x[0] + x[3], 7)
            x[2] = x[2] xor rotl32(x[1] + x[0], 9)
            x[3] = x[3] xor rotl32(x[2] + x[1], 13)
            x[0] = x[0] xor rotl32(x[3] + x[2], 18)

            x[6] = x[6] xor rotl32(x[5] + x[4], 7)
            x[7] = x[7] xor rotl32(x[6] + x[5], 9)
            x[4] = x[4] xor rotl32(x[7] + x[6], 13)
            x[5] = x[5] xor rotl32(x[4] + x[7], 18)

            x[11] = x[11] xor rotl32(x[10] + x[9], 7)
            x[8] = x[8] xor rotl32(x[11] + x[10], 9)
            x[9] = x[9] xor rotl32(x[8] + x[11], 13)
            x[10] = x[10] xor rotl32(x[9] + x[8], 18)

            x[12] = x[12] xor rotl32(x[15] + x[14], 7)
            x[13] = x[13] xor rotl32(x[12] + x[15], 9)
            x[14] = x[14] xor rotl32(x[13] + x[12], 13)
            x[15] = x[15] xor rotl32(x[14] + x[13], 18)
        }

        val out = ByteArray(32)
        storeLe32(out, 0, x[0])
        storeLe32(out, 4, x[5])
        storeLe32(out, 8, x[10])
        storeLe32(out, 12, x[15])
        storeLe32(out, 16, x[6])
        storeLe32(out, 20, x[7])
        storeLe32(out, 24, x[8])
        storeLe32(out, 28, x[9])
        return out
    }

    private fun salsa20Core(in16: ByteArray, k32: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = SIGMA[0]
        state[1] = loadLe32(k32, 0)
        state[2] = loadLe32(k32, 4)
        state[3] = loadLe32(k32, 8)
        state[4] = loadLe32(k32, 12)
        state[5] = SIGMA[1]
        state[6] = loadLe32(in16, 0)
        state[7] = loadLe32(in16, 4)
        state[8] = loadLe32(in16, 8)
        state[9] = loadLe32(in16, 12)
        state[10] = SIGMA[2]
        state[11] = loadLe32(k32, 16)
        state[12] = loadLe32(k32, 20)
        state[13] = loadLe32(k32, 24)
        state[14] = loadLe32(k32, 28)
        state[15] = SIGMA[3]

        val x = state.copyOf()
        repeat(10) {
            x[4] = x[4] xor rotl32(x[0] + x[12], 7)
            x[8] = x[8] xor rotl32(x[4] + x[0], 9)
            x[12] = x[12] xor rotl32(x[8] + x[4], 13)
            x[0] = x[0] xor rotl32(x[12] + x[8], 18)

            x[9] = x[9] xor rotl32(x[5] + x[1], 7)
            x[13] = x[13] xor rotl32(x[9] + x[5], 9)
            x[1] = x[1] xor rotl32(x[13] + x[9], 13)
            x[5] = x[5] xor rotl32(x[1] + x[13], 18)

            x[14] = x[14] xor rotl32(x[10] + x[6], 7)
            x[2] = x[2] xor rotl32(x[14] + x[10], 9)
            x[6] = x[6] xor rotl32(x[2] + x[14], 13)
            x[10] = x[10] xor rotl32(x[6] + x[2], 18)

            x[3] = x[3] xor rotl32(x[15] + x[11], 7)
            x[7] = x[7] xor rotl32(x[3] + x[15], 9)
            x[11] = x[11] xor rotl32(x[7] + x[3], 13)
            x[15] = x[15] xor rotl32(x[11] + x[7], 18)

            x[1] = x[1] xor rotl32(x[0] + x[3], 7)
            x[2] = x[2] xor rotl32(x[1] + x[0], 9)
            x[3] = x[3] xor rotl32(x[2] + x[1], 13)
            x[0] = x[0] xor rotl32(x[3] + x[2], 18)

            x[6] = x[6] xor rotl32(x[5] + x[4], 7)
            x[7] = x[7] xor rotl32(x[6] + x[5], 9)
            x[4] = x[4] xor rotl32(x[7] + x[6], 13)
            x[5] = x[5] xor rotl32(x[4] + x[7], 18)

            x[11] = x[11] xor rotl32(x[10] + x[9], 7)
            x[8] = x[8] xor rotl32(x[11] + x[10], 9)
            x[9] = x[9] xor rotl32(x[8] + x[11], 13)
            x[10] = x[10] xor rotl32(x[9] + x[8], 18)

            x[12] = x[12] xor rotl32(x[15] + x[14], 7)
            x[13] = x[13] xor rotl32(x[12] + x[15], 9)
            x[14] = x[14] xor rotl32(x[13] + x[12], 13)
            x[15] = x[15] xor rotl32(x[14] + x[13], 18)
        }

        val out = ByteArray(64)
        for (i in 0 until 16) {
            storeLe32(out, i * 4, x[i] + state[i])
        }
        return out
    }

    private fun salsa20Xor(input: ByteArray, nonce8: ByteArray, key32: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        val counter = ByteArray(16)
        System.arraycopy(nonce8, 0, counter, 0, 8)
        var offset = 0
        while (offset < input.size) {
            val block = salsa20Core(counter, key32)
            val take = minOf(64, input.size - offset)
            for (i in 0 until take) {
                out[offset + i] = ((input[offset + i].toInt() and 0xFF) xor (block[i].toInt() and 0xFF)).toByte()
            }
            offset += take
            var carry = 1
            for (i in 8 until 16) {
                val sum = (counter[i].toInt() and 0xFF) + carry
                counter[i] = sum.toByte()
                carry = sum ushr 8
                if (carry == 0) break
            }
        }
        return out
    }

    // ---- Poly1305 (RFC 7539 / NaCl 17-limb mod 2^130 - 5) ----

    private fun poly1305(message: ByteArray, key32: ByteArray): ByteArray {
        val r = IntArray(17)
        r[0] = key32[0].toInt() and 0xFF
        r[1] = key32[1].toInt() and 0xFF
        r[2] = key32[2].toInt() and 0xFF
        r[3] = key32[3].toInt() and 0x0F
        r[4] = key32[4].toInt() and 0xFC
        r[5] = key32[5].toInt() and 0xFF
        r[6] = key32[6].toInt() and 0xFF
        r[7] = key32[7].toInt() and 0x0F
        r[8] = key32[8].toInt() and 0xFC
        r[9] = key32[9].toInt() and 0xFF
        r[10] = key32[10].toInt() and 0xFF
        r[11] = key32[11].toInt() and 0x0F
        r[12] = key32[12].toInt() and 0xFC
        r[13] = key32[13].toInt() and 0xFF
        r[14] = key32[14].toInt() and 0xFF
        r[15] = key32[15].toInt() and 0x0F
        r[16] = 0

        val h = IntArray(17)
        val c = IntArray(17)
        var offset = 0
        while (offset < message.size) {
            c.fill(0)
            val blockLen = minOf(16, message.size - offset)
            for (i in 0 until blockLen) {
                c[i] = message[offset + i].toInt() and 0xFF
            }
            c[blockLen] = 1
            polyAdd(h, c)
            polyMulMod(h, r)
            offset += blockLen
        }

        polyFreeze(h)
        for (i in 0 until 16) {
            c[i] = key32[16 + i].toInt() and 0xFF
        }
        c[16] = 0
        polyAdd(h, c)

        return ByteArray(16) { i -> h[i].toByte() }
    }

    private fun polyAdd(h: IntArray, c: IntArray) {
        var u = 0
        for (i in 0 until 17) {
            u += h[i] + c[i]
            h[i] = u and 0xFF
            u = u ushr 8
        }
    }

    private fun polySqueeze(h: LongArray) {
        var u = 0L
        for (i in 0 until 16) {
            u += h[i]
            h[i] = u and 0xFFL
            u = u ushr 8
        }
        u += h[16]
        h[16] = u and 3L
        u = 5L * (u ushr 2)
        for (i in 0 until 16) {
            u += h[i]
            h[i] = u and 0xFFL
            u = u ushr 8
        }
        h[16] += u
    }

    private fun polyFreeze(h: IntArray) {
        val horig = h.copyOf()
        polyAdd(h, intArrayOf(5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 252))
        val negative = -(h[16] ushr 7)
        for (i in 0 until 17) {
            h[i] = h[i] xor (negative and (horig[i] xor h[i]))
        }
    }

    private fun polyMulMod(h: IntArray, r: IntArray) {
        val hr = LongArray(17)
        for (i in 0 until 17) {
            var u = 0L
            for (j in 0..i) {
                u += h[j].toLong() * r[i - j].toLong()
            }
            for (j in (i + 1) until 17) {
                u += 320L * h[j].toLong() * r[i + 17 - j].toLong()
            }
            hr[i] = u
        }
        polySqueeze(hr)
        for (i in 0 until 17) {
            h[i] = hr[i].toInt()
        }
    }

    // ---- X25519 (RFC 7748 / TweetNaCl 16-limb field arithmetic) ----

    internal object X25519 {
        private val BASE_POINT = ByteArray(32).apply { this[0] = 9 }
        private val C_121665 = LongArray(16).apply {
            this[0] = 0xDB41
            this[1] = 1
        }

        fun publicFromPrivate(privateKey: ByteArray): ByteArray = scalarMult(privateKey, BASE_POINT)

        fun scalarMult(scalar: ByteArray, uBytes: ByteArray): ByteArray {
            val z = scalar.copyOf()
            z[0] = z[0] and 0xF8.toByte()
            z[31] = (z[31] and 0x7F.toByte())
            z[31] = (z[31].toInt() or 0x40).toByte()

            val x = unpack25519(uBytes)
            val a = LongArray(16).apply { this[0] = 1 }
            val b = x.copyOf()
            val c = LongArray(16)
            val d = LongArray(16).apply { this[0] = 1 }
            val e = LongArray(16)
            val f = LongArray(16)

            for (i in 254 downTo 0) {
                val bit = ((z[i ushr 3].toInt() ushr (i and 7)) and 1)
                sel25519(a, b, bit)
                sel25519(c, d, bit)
                add(e, a, c)
                sub(a, a, c)
                add(c, b, d)
                sub(b, b, d)
                mult(d, e, e)
                mult(f, a, a)
                mult(a, c, a)
                mult(c, b, e)
                add(e, a, c)
                sub(a, a, c)
                mult(b, a, a)
                sub(c, d, f)
                mult(a, c, C_121665)
                add(a, a, d)
                mult(c, c, a)
                mult(a, d, f)
                mult(d, b, x)
                mult(b, e, e)
                sel25519(a, b, bit)
                sel25519(c, d, bit)
            }

            inv25519(c, c)
            mult(a, a, c)
            return pack25519(a)
        }

        private fun unpack25519(n: ByteArray): LongArray {
            val o = LongArray(16)
            for (i in 0 until 16) {
                o[i] = ((n[2 * i].toInt() and 0xFF) + ((n[2 * i + 1].toInt() and 0xFF) shl 8)).toLong()
            }
            o[15] = o[15] and 0x7FFFL
            return o
        }

        private fun pack25519(n: LongArray): ByteArray {
            val t = n.copyOf()
            val m = LongArray(16)
            carry25519(t)
            carry25519(t)
            carry25519(t)
            repeat(2) {
                m[0] = t[0] - 0xFFEDL
                for (i in 1 until 15) {
                    m[i] = t[i] - 0xFFFFL - ((m[i - 1] ushr 16) and 1L)
                    m[i - 1] = m[i - 1] and 0xFFFFL
                }
                m[15] = t[15] - 0x7FFFL - ((m[14] ushr 16) and 1L)
                val b = ((m[15] ushr 16) and 1L).toInt()
                m[14] = m[14] and 0xFFFFL
                sel25519(t, m, 1 - b)
            }
            val o = ByteArray(32)
            for (i in 0 until 16) {
                o[2 * i] = (t[i] and 0xFFL).toByte()
                o[2 * i + 1] = ((t[i] ushr 8) and 0xFFL).toByte()
            }
            return o
        }

        private fun sel25519(p: LongArray, q: LongArray, b: Int) {
            val c = -(b.toLong())
            for (i in 0 until 16) {
                val t = c and (p[i] xor q[i])
                p[i] = p[i] xor t
                q[i] = q[i] xor t
            }
        }

        private fun add(o: LongArray, a: LongArray, b: LongArray) {
            for (i in 0 until 16) o[i] = a[i] + b[i]
        }

        private fun sub(o: LongArray, a: LongArray, b: LongArray) {
            for (i in 0 until 16) o[i] = a[i] - b[i]
        }

        private fun carry25519(o: LongArray) {
            for (i in 0 until 16) {
                o[i] += 1L shl 16
                val c = o[i] shr 16
                if (i < 15) {
                    o[i + 1] += c - 1L
                } else {
                    o[0] += 38L * (c - 1L)
                }
                o[i] -= c shl 16
            }
        }

        private fun mult(o: LongArray, a: LongArray, b: LongArray) {
            val t = LongArray(31)
            for (i in 0 until 16) {
                for (j in 0 until 16) {
                    t[i + j] += a[i] * b[j]
                }
            }
            for (i in 0 until 15) {
                t[i] += 38L * t[i + 16]
            }
            for (i in 0 until 16) {
                o[i] = t[i]
            }
            carry25519(o)
            carry25519(o)
        }

        private fun inv25519(o: LongArray, i: LongArray) {
            val c = i.copyOf()
            for (a in 253 downTo 0) {
                mult(c, c, c)
                if (a != 2 && a != 4) {
                    mult(c, c, i)
                }
            }
            for (a in 0 until 16) o[a] = c[a]
        }
    }

    // ---- BLAKE2b (RFC 7693) ----

    internal object Blake2b {
        private val IV = longArrayOf(
            0x6a09e667f3bcc908L,
            -0x4498517a7b3558c5L,
            0x3c6ef372fe94f82bL,
            -0x5ab00ac5a0e2c90fL,
            0x510e527fade682d1L,
            -0x64fa9773d4c193e1L,
            0x1f83d9abfb41bd6bL,
            0x5be0cd19137e2179L,
        )

        private val SIGMA = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
            intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
            intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
            intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
            intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
            intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
            intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
            intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
            intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
            intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0),
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
            intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
        )

        fun hash(input: ByteArray, outLen: Int): ByteArray {
            require(outLen in 1..64) { "Invalid BLAKE2b output length" }
            val h = IV.copyOf()
            h[0] = h[0] xor (0x01010000L or outLen.toLong())

            val block = ByteArray(128)
            var offset = 0
            var totalCompressed = 0L

            if (input.isEmpty()) {
                compress(h, block, 0L, isLast = true)
            } else {
                while (offset + 128 < input.size) {
                    System.arraycopy(input, offset, block, 0, 128)
                    totalCompressed += 128L
                    compress(h, block, totalCompressed, isLast = false)
                    offset += 128
                }
                block.fill(0)
                val remaining = input.size - offset
                System.arraycopy(input, offset, block, 0, remaining)
                totalCompressed += remaining.toLong()
                compress(h, block, totalCompressed, isLast = true)
            }

            val fullOut = ByteArray(64)
            for (i in 0 until 8) {
                storeLe64(fullOut, i * 8, h[i])
            }
            return fullOut.copyOfRange(0, outLen)
        }

        private fun compress(h: LongArray, block: ByteArray, counterLow: Long, isLast: Boolean) {
            val v = LongArray(16)
            val m = LongArray(16)
            for (i in 0 until 8) {
                v[i] = h[i]
                v[i + 8] = IV[i]
            }
            v[12] = v[12] xor counterLow
            if (isLast) {
                v[14] = v[14] xor -1L
            }
            for (i in 0 until 16) {
                m[i] = loadLe64(block, i * 8)
            }

            for (round in 0 until 12) {
                val s = SIGMA[round]
                g(v, 0, 4, 8, 12, m[s[0]], m[s[1]])
                g(v, 1, 5, 9, 13, m[s[2]], m[s[3]])
                g(v, 2, 6, 10, 14, m[s[4]], m[s[5]])
                g(v, 3, 7, 11, 15, m[s[6]], m[s[7]])
                g(v, 0, 5, 10, 15, m[s[8]], m[s[9]])
                g(v, 1, 6, 11, 12, m[s[10]], m[s[11]])
                g(v, 2, 7, 8, 13, m[s[12]], m[s[13]])
                g(v, 3, 4, 9, 14, m[s[14]], m[s[15]])
            }

            for (i in 0 until 8) {
                h[i] = h[i] xor v[i] xor v[i + 8]
            }
        }

        private fun g(v: LongArray, a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
            v[a] = v[a] + v[b] + x
            v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
            v[c] = v[c] + v[d]
            v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
            v[a] = v[a] + v[b] + y
            v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
            v[c] = v[c] + v[d]
            v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
        }
    }

    // ---- Helpers ----

    private fun rotl32(v: Int, c: Int): Int = (v shl c) or (v ushr (32 - c))

    private fun loadLe32(src: ByteArray, offset: Int): Int {
        return (src[offset].toInt() and 0xFF) or
            ((src[offset + 1].toInt() and 0xFF) shl 8) or
            ((src[offset + 2].toInt() and 0xFF) shl 16) or
            ((src[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun storeLe32(dst: ByteArray, offset: Int, v: Int) {
        dst[offset] = v.toByte()
        dst[offset + 1] = (v ushr 8).toByte()
        dst[offset + 2] = (v ushr 16).toByte()
        dst[offset + 3] = (v ushr 24).toByte()
    }

    private fun loadLe64(src: ByteArray, offset: Int): Long {
        var r = 0L
        for (i in 0 until 8) {
            r = r or ((src[offset + i].toLong() and 0xFFL) shl (i * 8))
        }
        return r
    }

    private fun storeLe64(dst: ByteArray, offset: Int, v: Long) {
        for (i in 0 until 8) {
            dst[offset + i] = ((v ushr (i * 8)) and 0xFFL).toByte()
        }
    }

    private fun decodeBase64Flexible(input: String): ByteArray {
        return try {
            java.util.Base64.getDecoder().decode(input)
        } catch (_: Throwable) {
            Base64.decode(input, Base64.DEFAULT)
        }
    }

    private fun encodeBase64(bytes: ByteArray): String {
        return try {
            java.util.Base64.getEncoder().encodeToString(bytes)
        } catch (_: Throwable) {
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }

    fun normalizeAndValidateBase64(rawInput: String): String? {
        val cleaned = rawInput
            .replace(Regex("^data:[^;]+;base64,", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), "")
        if (cleaned.isEmpty()) return null
        return runCatching {
            val decoded = decodeBase64Flexible(cleaned)
            if (decoded.isEmpty()) null else encodeBase64(decoded)
        }.getOrNull()
    }

    fun encodeBytesToBase64(bytes: ByteArray): String = encodeBase64(bytes)
}
