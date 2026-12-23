package com.tahaddi.aloqool.service

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

/**
 * Standard RFC-6238 TOTP 2-Factor Authentication Engine (Google Authenticator / Authy compatible).
 * 100% free forever with zero external SMS cost.
 */
object Totp2FAHelper {
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun generateSecret(length: Int = 16): String {
        val rng = SecureRandom()
        return buildString(length) {
            repeat(length) {
                append(BASE32_ALPHABET[rng.nextInt(BASE32_ALPHABET.length)])
            }
        }
    }

    fun verifyCode(base32Secret: String, inputCode: String, windowSteps: Int = 1): Boolean {
        val clean = inputCode.trim()
        if (clean.length != 6 || !clean.all { it.isDigit() }) return false
        val currentStep = System.currentTimeMillis() / 1000L / 30L
        for (offset in -windowSteps..windowSteps) {
            if (generateTotpAtStep(base32Secret, currentStep + offset) == clean) {
                return true
            }
        }
        return false
    }

    fun generateCurrentCode(base32Secret: String): String {
        return generateTotpAtStep(base32Secret, System.currentTimeMillis() / 1000L / 30L)
    }

    private fun generateTotpAtStep(base32Secret: String, step: Long): String {
        val keyBytes = decodeBase32(base32Secret)
        val msg = ByteBuffer.allocate(8).putLong(step).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hash = mac.doFinal(msg)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)
        val otp = binary % 10.0.pow(6).toInt()
        return otp.toString().padStart(6, '0')
    }

    private fun decodeBase32(input: String): ByteArray {
        val clean = input.uppercase().replace("=", "").replace(" ", "")
        val out = ByteArray((clean.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var idx = 0
        for (ch in clean) {
            val v = BASE32_ALPHABET.indexOf(ch)
            if (v < 0) continue
            buffer = (buffer shl 5) or v
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (idx < out.size) {
                    out[idx++] = ((buffer shr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        return out
    }
}
