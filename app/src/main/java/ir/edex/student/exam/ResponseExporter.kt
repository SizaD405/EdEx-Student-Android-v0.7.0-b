package ir.edex.student.exam

import org.json.JSONArray
import org.json.JSONObject
import ir.edex.student.fileStamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ResponseExporter {
    fun build(session: ExamSession): ByteArray {
        val answers = JSONObject()
        session.answers.forEach { (key, value) ->
            answers.put(key, when (value) {
                null -> JSONObject.NULL
                is List<*> -> JSONArray().also { a -> value.forEach { a.put(it ?: JSONObject.NULL) } }
                else -> value
            })
        }
        val order = JSONArray()
        session.questions.forEach { prepared ->
            val mapping = prepared.optionMap?.let { JSONArray(it) } ?: JSONObject.NULL
            order.put(JSONObject().put("id", prepared.source.id).put("optionMap", mapping))
        }
        val response = JSONObject()
            .put("type", "edex-response")
            .put("version", 1)
            .put("examId", session.examId)
            .put("sessionId", session.sessionId)
            .put("student", JSONObject()
                .put("hash", session.studentHash)
                .put("name", session.studentName)
                .put("studentId", session.studentId ?: JSONObject.NULL))
            .put("startedAt", session.startedAt)
            .put("endedAt", session.endedAt ?: System.currentTimeMillis())
            .put("answers", answers)
            .put("questionOrder", order)
            .put("meta", JSONObject().put("title", session.title))
        val encrypted = ExamCrypto.encryptJson(response, session.responsePassword + ":response")
        val outer = JSONObject()
            .put("type", "edex-response")
            .put("version", 1)
            .put("examId", session.examId)
            .put("studentName", session.studentName)
            .put("createdAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date()))
            .put("payload", encrypted)
        return outer.toString().toByteArray(Charsets.UTF_8)
    }

    fun suggestedName(session: ExamSession): String {
        fun clean(value: String, max: Int): String =
            value.replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), " ").replace(Regex("\\s+"), " ").trim().take(max)
        val title = clean(session.title, 40).ifBlank { "آزمون" }
        val student = clean(session.studentName, 40).ifBlank { "دانش‌آموز" }
        val stamp = fileStamp(session.endedAt ?: System.currentTimeMillis())
        return "$title - پاسخنامه دانش آموز - $student - $stamp.edex-response"
    }
}
