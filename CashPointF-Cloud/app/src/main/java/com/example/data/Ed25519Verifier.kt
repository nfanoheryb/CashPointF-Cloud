package com.example.data

import java.math.BigInteger
import java.security.MessageDigest
import java.util.Locale

/**
 * Pure-Kotlin RFC 8032 Ed25519 signature verifier.
 * Works on all Android API levels (24+) and plain JVM unit tests with zero external dependencies.
 */
object Ed25519Verifier {
    private val TWO: BigInteger = BigInteger.valueOf(2)
    private val THREE: BigInteger = BigInteger.valueOf(3)
    private val FOUR: BigInteger = BigInteger.valueOf(4)
    private val FIVE: BigInteger = BigInteger.valueOf(5)
    private val EIGHT: BigInteger = BigInteger.valueOf(8)

    private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val L: BigInteger = BigInteger.ONE.shiftLeft(252)
        .add(BigInteger("27742317777372353535851937790883648493"))
    private val D: BigInteger = BigInteger.valueOf(-121665)
        .multiply(BigInteger.valueOf(121666).modInverse(P))
        .mod(P)
    private val D2: BigInteger = D.multiply(TWO).mod(P)
    private val SQRT_M1: BigInteger = TWO.modPow(P.subtract(BigInteger.ONE).divide(FOUR), P)
    private val P_PLUS_3_DIV_8: BigInteger = P.add(THREE).divide(EIGHT)

    private val BASE_X = BigInteger(
        "15112221349535400772501151409588531511454012693041857206046113283949847762202"
    )
    private val BASE_Y = FOUR.multiply(FIVE.modInverse(P)).mod(P)

    private class ExtPoint(
        val x: BigInteger,
        val y: BigInteger,
        val z: BigInteger,
        val t: BigInteger,
    )

    private val IDENTITY = ExtPoint(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
    private val BASE_POINT = ExtPoint(BASE_X, BASE_Y, BigInteger.ONE, BASE_X.multiply(BASE_Y).mod(P))

    fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false

        val rBytes = signature.copyOfRange(0, 32)
        val sBytes = signature.copyOfRange(32, 64)
        val s = fromLittleEndian(sBytes)
        if (s.signum() < 0 || s >= L) return false

        val aPoint = decodePoint(publicKey) ?: return false
        val rPoint = decodePoint(rBytes) ?: return false

        val md = MessageDigest.getInstance("SHA-512")
        md.update(rBytes)
        md.update(publicKey)
        md.update(message)
        val k = fromLittleEndian(md.digest()).mod(L)

        val lhs = scalarMult(BASE_POINT, s)
        val rhs = add(rPoint, scalarMult(aPoint, k))
        return MessageDigest.isEqual(encodePoint(lhs), encodePoint(rhs))
    }

    fun isValidPublicKey(publicKey: ByteArray): Boolean =
        publicKey.size == 32 && decodePoint(publicKey) != null

    fun sha256Fingerprint(publicKey: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(publicKey)
        val hex = StringBuilder(16)
        for (i in 0 until 8) {
            hex.append(String.format(Locale.ROOT, "%02X", digest[i]))
        }
        return "${hex.substring(0, 4)}:${hex.substring(4, 8)}:${hex.substring(8, 12)}:${hex.substring(12, 16)}"
    }

    /**
     * Pure-Kotlin RFC 4648 Base64URL decoder (handles missing or present '=' padding).
     * Avoids java.util.Base64 (API 26+) and android.util.Base64 (unavailable in JVM tests).
     */
    fun decodeBase64Url(input: String): ByteArray? {
        val clean = input.trim().trimEnd('=')
        if (clean.isEmpty()) return ByteArray(0)
        if (clean.length % 4 == 1) return null

        val out = ByteArray((clean.length * 3) / 4)
        var buffer = 0
        var bits = 0
        var outIdx = 0

        for (ch in clean) {
            val val6 = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> (ch - 'a') + 26
                in '0'..'9' -> (ch - '0') + 52
                '-', '+' -> 62
                '_', '/' -> 63
                else -> return null
            }
            buffer = (buffer shl 6) or val6
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[outIdx++] = ((buffer ushr bits) and 0xFF).toByte()
            }
        }
        return if (outIdx == out.size) out else out.copyOf(outIdx)
    }

    private fun add(p1: ExtPoint, p2: ExtPoint): ExtPoint {
        val a = p1.y.subtract(p1.x).multiply(p2.y.subtract(p2.x)).mod(P)
        val b = p1.y.add(p1.x).multiply(p2.y.add(p2.x)).mod(P)
        val c = p1.t.multiply(D2).multiply(p2.t).mod(P)
        val d = p1.z.multiply(TWO).multiply(p2.z).mod(P)
        val e = b.subtract(a).mod(P)
        val f = d.subtract(c).mod(P)
        val g = d.add(c).mod(P)
        val h = b.add(a).mod(P)
        return ExtPoint(
            x = e.multiply(f).mod(P),
            y = g.multiply(h).mod(P),
            z = f.multiply(g).mod(P),
            t = e.multiply(h).mod(P),
        )
    }

    private fun scalarMult(point: ExtPoint, scalar: BigInteger): ExtPoint {
        var result = IDENTITY
        var current = point
        var n = scalar
        while (n.signum() > 0) {
            if (n.testBit(0)) {
                result = add(result, current)
            }
            current = add(current, current)
            n = n.shiftRight(1)
        }
        return result
    }

    private fun encodePoint(point: ExtPoint): ByteArray {
        val zInv = point.z.modInverse(P)
        val x = point.x.multiply(zInv).mod(P)
        val y = point.y.multiply(zInv).mod(P)
        val encoded = toLittleEndian32(y)
        if (x.testBit(0)) {
            encoded[31] = (encoded[31].toInt() or 0x80).toByte()
        }
        return encoded
    }

    private fun decodePoint(bytes: ByteArray): ExtPoint? {
        if (bytes.size != 32) return null
        val sign = (bytes[31].toInt() ushr 7) and 1
        val copy = bytes.copyOf()
        copy[31] = (copy[31].toInt() and 0x7F).toByte()
        val y = fromLittleEndian(copy)
        if (y >= P) return null

        val y2 = y.multiply(y).mod(P)
        val u = y2.subtract(BigInteger.ONE).mod(P)
        val v = D.multiply(y2).add(BigInteger.ONE).mod(P)
        val x2 = u.multiply(v.modInverse(P)).mod(P)

        if (x2.signum() == 0) {
            return if (sign == 1) null else ExtPoint(
                BigInteger.ZERO,
                y,
                BigInteger.ONE,
                BigInteger.ZERO,
            )
        }

        var x = x2.modPow(P_PLUS_3_DIV_8, P)
        if (x.multiply(x).subtract(x2).mod(P).signum() != 0) {
            x = x.multiply(SQRT_M1).mod(P)
            if (x.multiply(x).subtract(x2).mod(P).signum() != 0) {
                return null
            }
        }

        if (x.testBit(0) != (sign == 1)) {
            x = P.subtract(x)
        }

        return ExtPoint(x, y, BigInteger.ONE, x.multiply(y).mod(P))
    }

    private fun fromLittleEndian(bytes: ByteArray): BigInteger {
        val be = ByteArray(bytes.size)
        for (i in bytes.indices) {
            be[bytes.size - 1 - i] = bytes[i]
        }
        return BigInteger(1, be)
    }

    private fun toLittleEndian32(value: BigInteger): ByteArray {
        val be = value.toByteArray()
        val le = ByteArray(32)
        val start = if (be.isNotEmpty() && be[0] == 0.toByte()) 1 else 0
        var leIdx = 0
        for (i in be.size - 1 downTo start) {
            if (leIdx >= 32) break
            le[leIdx++] = be[i]
        }
        return le
    }
}
