package com.ghostping.chat.crypto

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin Cryptographic Engine (Zero Native JNI Crashes)
 * - Curve: secp256k1
 * - Signatures: BIP-340 Schnorr (100% Nostr NIP-01 compliant)
 * - Key Exchange: x-only ECDH -> SHA-256 derived AES-256 key
 * - Encryption: AES-256-GCM (96-bit random IV, 128-bit auth tag)
 */
object CryptoEngine {

    private val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    private val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    private val GX = BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16)
    private val GY = BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16)
    private val TWO = BigInteger.valueOf(2)
    private val THREE = BigInteger.valueOf(3)
    private val SEVEN = BigInteger.valueOf(7)
    private val SQRT_EXP = P.add(BigInteger.ONE).shiftRight(2)
    private val secureRandom = SecureRandom()

    data class ECPoint(val x: BigInteger, val y: BigInteger)

    data class KeyPair(
        val privateKey: BigInteger,
        val publicKeyX: BigInteger,
        val publicKeyHex: String
    ) {
        val privateKeyHex: String
            get() = privateKey.toFixed32Bytes().toHex()
    }

    private val G = ECPoint(GX, GY)

    private fun pointAdd(p1: ECPoint?, p2: ECPoint?): ECPoint? {
        if (p1 == null) return p2
        if (p2 == null) return p1
        if (p1.x == p2.x) {
            if (p1.y != p2.y || p1.y == BigInteger.ZERO) return null
            val num = THREE.multiply(p1.x).multiply(p1.x).mod(P)
            val den = TWO.multiply(p1.y).modInverse(P)
            val lam = num.multiply(den).mod(P)
            val x3 = lam.multiply(lam).subtract(p1.x).subtract(p2.x).mod(P)
            val y3 = lam.multiply(p1.x.subtract(x3)).subtract(p1.y).mod(P)
            return ECPoint(x3, y3)
        }
        val num = p2.y.subtract(p1.y).mod(P)
        val den = p2.x.subtract(p1.x).mod(P).modInverse(P)
        val lam = num.multiply(den).mod(P)
        val x3 = lam.multiply(lam).subtract(p1.x).subtract(p2.x).mod(P)
        val y3 = lam.multiply(p1.x.subtract(x3)).subtract(p1.y).mod(P)
        return ECPoint(x3, y3)
    }

    private fun scalarMul(kInput: BigInteger, point: ECPoint): ECPoint? {
        var k = kInput.mod(N)
        var result: ECPoint? = null
        var addend: ECPoint? = point
        while (k > BigInteger.ZERO) {
            if (k.testBit(0)) {
                result = pointAdd(result, addend)
            }
            addend = pointAdd(addend, addend)
            k = k.shiftRight(1)
        }
        return result
    }

    private fun liftX(x: BigInteger): ECPoint? {
        if (x < BigInteger.ZERO || x >= P) return null
        val ySq = x.modPow(THREE, P).add(SEVEN).mod(P)
        var y = ySq.modPow(SQRT_EXP, P)
        if (y.modPow(TWO, P) != ySq) return null
        if (y.testBit(0)) {
            y = P.subtract(y)
        }
        return ECPoint(x, y)
    }

    fun generateKeyPair(): KeyPair {
        while (true) {
            val bytes = ByteArray(32)
            secureRandom.nextBytes(bytes)
            var d = BigInteger(1, bytes).mod(N)
            if (d == BigInteger.ZERO) continue
            val pt = scalarMul(d, G) ?: continue
            if (pt.y.testBit(0)) {
                d = N.subtract(d)
            }
            val pubHex = pt.x.toFixed32Bytes().toHex()
            return KeyPair(privateKey = d, publicKeyX = pt.x, publicKeyHex = pubHex)
        }
    }

    /**
     * Restores the user's permanent secp256k1 keypair from local storage without re-login.
     */
    fun restoreKeyPair(privateKeyHex: String): KeyPair? {
        return try {
            if (privateKeyHex.length != 64) return null
            var d = BigInteger(privateKeyHex, 16).mod(N)
            if (d == BigInteger.ZERO) return null
            val pt = scalarMul(d, G) ?: return null
            if (pt.y.testBit(0)) {
                d = N.subtract(d)
            }
            KeyPair(privateKey = d, publicKeyX = pt.x, publicKeyHex = pt.x.toFixed32Bytes().toHex())
        } catch (_: Throwable) {
            null
        }
    }

    fun sha256(data: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(data)
    }

    fun sha256Hex(text: String): String = sha256(text.toByteArray(Charsets.UTF_8)).toHex()

    private fun taggedHash(tag: String, msg: ByteArray): ByteArray {
        val tagHash = sha256(tag.toByteArray(Charsets.UTF_8))
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(tagHash)
        digest.update(tagHash)
        digest.update(msg)
        return digest.digest()
    }

    fun schnorrSign(msg32: ByteArray, keyPair: KeyPair): String {
        val aux = ByteArray(32)
        secureRandom.nextBytes(aux)
        val tHash = BigInteger(1, taggedHash("BIP0340/aux", aux))
        val tBytes = keyPair.privateKey.xor(tHash).toFixed32Bytes()
        val pxBytes = keyPair.publicKeyX.toFixed32Bytes()

        val nonceInput = tBytes + pxBytes + msg32
        val k0 = BigInteger(1, taggedHash("BIP0340/nonce", nonceInput)).mod(N)
        if (k0 == BigInteger.ZERO) return schnorrSign(msg32, keyPair)
        val rPt = scalarMul(k0, G) ?: return schnorrSign(msg32, keyPair)
        val k = if (rPt.y.testBit(0)) N.subtract(k0) else k0
        val rxBytes = rPt.x.toFixed32Bytes()

        val challengeInput = rxBytes + pxBytes + msg32
        val e = BigInteger(1, taggedHash("BIP0340/challenge", challengeInput)).mod(N)
        val s = k.add(e.multiply(keyPair.privateKey)).mod(N)

        return (rxBytes + s.toFixed32Bytes()).toHex()
    }

    fun schnorrVerify(msg32: ByteArray, pubKeyHex: String, sigHex: String): Boolean {
        return try {
            if (pubKeyHex.length != 64 || sigHex.length != 128) return false
            val px = BigInteger(pubKeyHex, 16)
            val pPt = liftX(px) ?: return false
            val sigBytes = sigHex.hexToBytes()
            val r = BigInteger(1, sigBytes.copyOfRange(0, 32))
            val s = BigInteger(1, sigBytes.copyOfRange(32, 64))
            if (r >= P || s >= N) return false

            val challengeInput = sigBytes.copyOfRange(0, 32) + px.toFixed32Bytes() + msg32
            val e = BigInteger(1, taggedHash("BIP0340/challenge", challengeInput)).mod(N)

            val sG = scalarMul(s, G)
            val eP = scalarMul(N.subtract(e).mod(N), pPt)
            val rPt = pointAdd(sG, eP) ?: return false
            !rPt.y.testBit(0) && rPt.x == r
        } catch (_: Throwable) {
            false
        }
    }

    fun deriveSharedAesKey(myKeyPair: KeyPair, peerPubKeyHex: String): ByteArray? {
        return try {
            if (peerPubKeyHex.length != 64) return null
            val peerX = BigInteger(peerPubKeyHex, 16)
            val peerPt = liftX(peerX) ?: return null
            val sharedPt = scalarMul(myKeyPair.privateKey, peerPt) ?: return null
            val salt = "ghostping-e2ee-v2".toByteArray(Charsets.UTF_8)
            sha256(sharedPt.x.toFixed32Bytes() + salt)
        } catch (_: Throwable) {
            null
        }
    }

    fun encryptAesGcm(plaintext: String, aesKey: ByteArray): String? {
        return try {
            val iv = ByteArray(12)
            secureRandom.nextBytes(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, iv))
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            Base64.getEncoder().encodeToString(iv + ciphertext)
        } catch (_: Throwable) {
            null
        }
    }

    fun decryptAesGcm(encoded: String, aesKey: ByteArray): String? {
        return try {
            val raw = Base64.getDecoder().decode(encoded)
            if (raw.size < 28) return null
            val iv = raw.copyOfRange(0, 12)
            val ciphertext = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    fun jsonEscape(str: String): String {
        val sb = StringBuilder(str.length + 16)
        sb.append('"')
        for (ch in str) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    fun BigInteger.toFixed32Bytes(): ByteArray {
        val raw = this.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }

    fun ByteArray.toHex(): String {
        val chars = CharArray(this.size * 2)
        val hexChars = "0123456789abcdef"
        for (i in this.indices) {
            val v = this[i].toInt() and 0xFF
            chars[i * 2] = hexChars[v ushr 4]
            chars[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(chars)
    }

    fun String.hexToBytes(): ByteArray {
        val len = this.length
        val out = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            out[i / 2] = ((Character.digit(this[i], 16) shl 4) + Character.digit(this[i + 1], 16)).toByte()
            i += 2
        }
        return out
    }
}
