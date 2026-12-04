package ir.edex.student.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import ir.edex.student.exam.ExamSession
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-bound encrypted checkpoint storage. The key never leaves Android Keystore.
 * Files are written under noBackupFilesDir and are excluded from Android backup.
 */
class EncryptedSessionStore(private val noBackupDir: File) {
    private val alias = "edex.student.session.aes.v1"

    fun save(session: ExamSession) {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(session.toJson().toString().toByteArray(Charsets.UTF_8))
        val blob = cipher.iv + encrypted
        val dir = File(noBackupDir, "secure-sessions").apply { mkdirs() }
        File(dir, fileName(session.examId, session.studentHash)).writeBytes(blob)
    }

    fun load(examId: String, studentHash: String): ExamSession? {
        val file = File(File(noBackupDir, "secure-sessions"), fileName(examId, studentHash))
        if (!file.exists()) return null
        return try {
            val blob = file.readBytes()
            require(blob.size > 12 + 16)
            val iv = blob.copyOfRange(0, 12)
            val cipherText = blob.copyOfRange(12, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            ExamSession.fromJson(JSONObject(cipher.doFinal(cipherText).toString(Charsets.UTF_8)))
        } catch (e: Exception) {
            file.delete()
            null
        }
    }

    fun clear(examId: String, studentHash: String) {
        File(File(noBackupDir, "secure-sessions"), fileName(examId, studentHash)).delete()
    }

    /**
     * Retain only an encrypted one-way tombstone after expiry. This prevents
     * reopening the same exam while removing the student's answers and name.
     */
    fun expire(examId: String, studentHash: String) {
        val tombstone = JSONObject()
            .put("expired", true)
            .put("examId", examId)
            .put("studentHash", studentHash)
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(tombstone.toString().toByteArray(Charsets.UTF_8))
        val dir = File(noBackupDir, "secure-sessions").apply { mkdirs() }
        File(dir, fileName(examId, studentHash)).writeBytes(cipher.iv + encrypted)
    }

    fun isExpired(examId: String, studentHash: String): Boolean {
        val file = File(File(noBackupDir, "secure-sessions"), fileName(examId, studentHash))
        if (!file.exists()) return false
        return try {
            val blob = file.readBytes()
            require(blob.size > 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, blob.copyOfRange(0, 12)))
            val json = JSONObject(cipher.doFinal(blob.copyOfRange(12, blob.size)).toString(Charsets.UTF_8))
            json.optBoolean("expired", false)
        } catch (e: Exception) {
            file.delete()
            false
        }
    }

    private fun fileName(examId: String, studentHash: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$examId|$studentHash".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) } + ".enc"
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
