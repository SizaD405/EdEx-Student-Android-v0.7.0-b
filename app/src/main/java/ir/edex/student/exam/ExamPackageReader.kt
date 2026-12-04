package ir.edex.student.exam

import org.json.JSONObject
import java.security.MessageDigest
import java.util.Base64

data class ExamSummary(
    val examId: String,
    val title: String,
    val durationMinutes: Int,
    val questionCount: Int,
    val salt: String,
    val instructions: String,
    val hoursAfterEnd: Int,
    val allowResume: Boolean,
    val allowedStudents: List<AllowedStudent>,
    val rawPayload: JSONObject,
    val responsePassword: String
)

data class AllowedStudent(val hash: String, val name: String, val studentId: String?)

class ExamPackageReader {
    fun open(fileBytes: ByteArray, password: String, nationalId: String = ""): ExamSummary {
        require(fileBytes.size <= 50 * 1024 * 1024) { "حجم فایل آزمون بیش از حد مجاز است." }
        val outer = JSONObject(fileBytes.toString(Charsets.UTF_8))
        require(outer.optString("type") == "edex-exam") { "این فایل، بسته آزمون EdEx نیست." }

        val outerMeta = outer.optJSONObject("meta") ?: JSONObject()
        val passMode = outerMeta.optString("passMode", "custom")
        val nidVersion = outerMeta.optInt("nidV", 0)
        val actualPassword = if (passMode == "nationalId" && nidVersion >= 3) {
            val access = outer.optJSONObject("nidAccess")
                ?: throw IllegalArgumentException("بخش دسترسی کد ملی (nidAccess) در فایل آزمون وجود ندارد.")
            ExamCrypto.unwrapNationalIdSecret(access, nationalId)
                ?: throw IllegalArgumentException("این کد ملی در فهرست مجاز آزمون نیست یا اطلاعات دسترسی فایل معتبر نیست.")
        } else if (passMode == "nationalId") {
            val salt = outerMeta.optString("salt")
            val examId = outerMeta.optString("examId")
            require(salt.isNotBlank() && examId.isNotBlank()) {
                "اطلاعات لازم برای بازکردن بسته قدیمی با کد ملی در فایل وجود ندارد."
            }
            "edex-nid::$examId::$salt"
        } else {
            require(password.isNotBlank()) { "رمز آزمون را وارد کنید." }
            password
        }
        val encrypted = outer.getJSONObject("payload")
        val payload = ExamCrypto.decryptJson(encrypted, actualPassword)
        val meta = payload.getJSONObject("meta")
        val questions = payload.optJSONArray("questions")
            ?: throw IllegalArgumentException("فهرست سؤال‌های آزمون وجود ندارد.")
        require(questions.length() > 0) { "این آزمون هیچ سؤالی ندارد." }

        val studentsJson = payload.optJSONArray("allowedStudents")
        val students = buildList {
            if (studentsJson != null) {
                for (i in 0 until studentsJson.length()) {
                    val s = studentsJson.getJSONObject(i)
                    val hash = s.optString("hash")
                    val name = s.optString("name")
                    if (hash.isNotBlank() && name.isNotBlank()) {
                        add(AllowedStudent(hash, name, s.optString("studentId").ifBlank { null }))
                    }
                }
            }
        }

        return ExamSummary(
            examId = meta.optString("examId"),
            title = meta.optString("title").ifBlank { "آزمون بدون عنوان" },
            durationMinutes = meta.optInt("durationMinutes", 60).coerceIn(1, 600),
            questionCount = questions.length(),
            salt = meta.optString("salt"),
            instructions = meta.optString("instructions"),
            hoursAfterEnd = meta.optJSONObject("expiry")?.optInt("hoursAfterEnd", 1)?.coerceIn(1, 168) ?: 1,
            // Recovery is enabled unless the teacher explicitly disables it.
            allowResume = meta.optJSONObject("expiry")?.optBoolean("allowResume", true) ?: true,
            allowedStudents = students,
            rawPayload = payload,
            responsePassword = actualPassword
        )
    }

    fun matchStudent(exam: ExamSummary, nationalId: String): AllowedStudent? {
        val normalizedId = ExamCrypto.normalizeNationalId(nationalId)
        if (!normalizedId.matches(Regex("\\d{10}"))) return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$normalizedId|${exam.salt}".toByteArray(Charsets.UTF_8))
        val hash = Base64.getEncoder().encodeToString(digest)
        return exam.allowedStudents.firstOrNull {
            MessageDigest.isEqual(it.hash.toByteArray(), hash.toByteArray())
        }
    }

    companion object {
        /** Reads only the unencrypted outer header: returns "nationalId" or "custom". */
        fun detectPassMode(fileBytes: ByteArray): String {
            require(fileBytes.size <= 50 * 1024 * 1024) { "حجم فایل آزمون بیش از حد مجاز است." }
            val outer = try { JSONObject(fileBytes.toString(Charsets.UTF_8)) }
                catch (e: Exception) { throw IllegalArgumentException("این فایل، بسته آزمون EdEx نیست.") }
            require(outer.optString("type") == "edex-exam") { "این فایل، بسته آزمون EdEx نیست." }
            val meta = outer.optJSONObject("meta") ?: JSONObject()
            return if (meta.optString("passMode", "custom") == "nationalId") "nationalId" else "custom"
        }

        fun passwordForPackage(fileBytes: ByteArray, customPassword: String): Pair<String, Boolean> {
            val outer = JSONObject(fileBytes.toString(Charsets.UTF_8))
            require(outer.optString("type") == "edex-exam") { "این فایل، بسته آزمون EdEx نیست." }
            val packageMeta = outer.optJSONObject("meta") ?: JSONObject()
            val passMode = packageMeta.optString("passMode", "custom")
            if (passMode == "nationalId" && packageMeta.optInt("nidV", 0) >= 3) {
                return "" to true
            }
            if (passMode != "nationalId") {
                require(customPassword.isNotBlank()) { "رمز آزمون را وارد کنید." }
                return customPassword to false
            }
            val examId = packageMeta.optString("examId")
            val salt = packageMeta.optString("salt")
            require(examId.isNotBlank() && salt.isNotBlank()) {
                "اطلاعات لازم برای بازکردن خودکار بسته قدیمی با کد ملی در فایل وجود ندارد."
            }
            return "edex-nid::$examId::$salt" to true
        }
    }
}
