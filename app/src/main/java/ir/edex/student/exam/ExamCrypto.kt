package ir.edex.student.exam

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Compatible with EdEx Pro WebCrypto format:
 * PBKDF2-HMAC-SHA256 / 120,000 iterations / AES-256-GCM.
 */
object ExamCrypto {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private val random = SecureRandom()

    fun decryptJson(envelope: JSONObject, password: String): JSONObject {
        require(envelope.optInt("v") == 1) { "نسخه رمزنگاری بسته پشتیبانی نمی‌شود." }
        val salt = decode(envelope.getString("salt"))
        val iv = decode(envelope.getString("iv"))
        val cipherText = decode(envelope.getString("data"))
        require(salt.size == 16 && iv.size == 12) { "ساختار رمزنگاری فایل نامعتبر است." }
        val keyBytes = derive(password, salt)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            JSONObject(cipher.doFinal(cipherText).toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw IllegalArgumentException("رمز عبور اشتباه است یا فایل آزمون دستکاری شده است.")
        } finally {
            keyBytes.fill(0)
        }
    }

    fun encryptJson(value: JSONObject, password: String): JSONObject {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val keyBytes = derive(password, salt)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(value.toString().toByteArray(Charsets.UTF_8))
            JSONObject()
                .put("v", 1)
                .put("alg", "AES-256-GCM")
                .put("salt", encode(salt))
                .put("iv", encode(iv))
                .put("data", encode(encrypted))
        } finally {
            keyBytes.fill(0)
        }
    }


    /**
     * EdEx Pro nidV:3: derives 512 bits with PBKDF2-HMAC-SHA256.
     * First 32 bytes are the lookup tag; last 32 bytes are the AES-256-GCM wrapping key.
     */
    fun unwrapNationalIdSecret(access: JSONObject, nationalId: String): String? {
        require(access.optInt("v") == 3) { "نسخه سازوکار دسترسی کد ملی پشتیبانی نمی‌شود." }
        val nid = normalizeNationalId(nationalId)
        require(nid.matches(Regex("\\d{10}"))) { "کد ملی باید ۱۰ رقم باشد." }
        val salt = decode(access.getString("salt"))
        require(salt.size == 16) { "نمک دسترسی کد ملی نامعتبر است." }
        val spec = PBEKeySpec(("edex-nid-v3|$nid").toCharArray(), salt, ITERATIONS, 512)
        val material = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally { spec.clearPassword() }
        try {
            val tag = material.copyOfRange(0, 32)
            val wrappingKey = material.copyOfRange(32, 64)
            val entries = access.optJSONArray("entries") ?: return null
            for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                val candidate = try { decode(entry.getString("tag")) } catch (e: Exception) { continue }
                if (!MessageDigest.isEqual(tag, candidate)) continue
                return try {
                    val iv = decode(entry.getString("iv"))
                    require(iv.size == 12) { "بردار رمزنگاری دسترسی نامعتبر است." }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(128, iv))
                    String(cipher.doFinal(decode(entry.getString("data"))), Charsets.UTF_8)
                } catch (e: Exception) { null }
            }
            return null
        } finally { material.fill(0) }
    }

    fun normalizeNationalId(value: String): String = value.trim().map { ch ->
        when (ch) {
            in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
            in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
            else -> ch
        }
    }.joinToString("")

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray): String =
        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)

    private fun decode(value: String): ByteArray =
        android.util.Base64.decode(value, android.util.Base64.DEFAULT)
}
