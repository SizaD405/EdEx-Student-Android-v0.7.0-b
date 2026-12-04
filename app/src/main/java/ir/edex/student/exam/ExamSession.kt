package ir.edex.student.exam

import org.json.JSONArray
import org.json.JSONObject

data class ExamSession(
    val sessionId: String,
    val examId: String,
    val title: String,
    val studentHash: String,
    val studentName: String,
    val studentId: String?,
    val responsePassword: String,
    val questions: List<PreparedQuestion>,
    val answers: Map<String, Any?>,
    val currentIndex: Int,
    val startedAt: Long,
    val endsAt: Long,
    val finished: Boolean = false,
    val endedAt: Long? = null,
    val starred: Set<String> = emptySet()
) {
    fun answeredCount(): Int = answers.values.count { value ->
        when (value) {
            null -> false
            is String -> value.isNotBlank()
            is List<*> -> value.isNotEmpty()
            else -> true
        }
    }

    fun isAnswered(index: Int): Boolean {
        val id = questions.getOrNull(index)?.source?.id ?: return false
        return when (val v = answers[id]) {
            null -> false
            is String -> v.isNotBlank()
            is List<*> -> v.isNotEmpty()
            else -> true
        }
    }

    fun toJson(): JSONObject {
        val qs = JSONArray()
        questions.forEach { prepared ->
            val q = prepared.source
            qs.put(JSONObject()
                .put("id", q.id).put("type", q.type).put("text", q.text)
                .put("html", q.html).put("score", q.score)
                .put("options", stringsJson(q.options))
                .put("lefts", stringsJson(q.lefts))
                .put("rights", stringsJson(q.rights))
                .put("items", stringsJson(q.items))
                .put("displayOptions", stringsJson(prepared.displayOptions))
                .put("optionMap", prepared.optionMap?.let { intsJson(it) } ?: JSONObject.NULL))
        }
        val answerObject = JSONObject()
        answers.forEach { (key, value) -> answerObject.put(key, anyToJson(value)) }
        return JSONObject()
            .put("sessionId", sessionId).put("examId", examId).put("title", title)
            .put("studentHash", studentHash).put("studentName", studentName)
            .put("studentId", studentId ?: JSONObject.NULL)
            .put("responsePassword", responsePassword)
            .put("questions", qs).put("answers", answerObject)
            .put("currentIndex", currentIndex).put("startedAt", startedAt)
            .put("endsAt", endsAt).put("finished", finished)
            .put("endedAt", endedAt ?: JSONObject.NULL)
            .put("starred", JSONArray(starred.toList()))
    }

    companion object {
        fun fromJson(json: JSONObject): ExamSession {
            val qArray = json.getJSONArray("questions")
            val questions = buildList {
                for (i in 0 until qArray.length()) {
                    val item = qArray.getJSONObject(i)
                    val source = ExamQuestion(
                        id = item.getString("id"), type = item.getString("type"),
                        text = item.optString("text"), html = item.optString("html"),
                        score = item.optString("score"), options = readStrings(item.optJSONArray("options")),
                        lefts = readStrings(item.optJSONArray("lefts")),
                        rights = readStrings(item.optJSONArray("rights")),
                        items = readStrings(item.optJSONArray("items"))
                    )
                    val mapArray = item.optJSONArray("optionMap")
                    add(PreparedQuestion(
                        source,
                        readStrings(item.optJSONArray("displayOptions")),
                        if (mapArray == null) null else (0 until mapArray.length()).map { mapArray.getInt(it) }
                    ))
                }
            }
            val answersObject = json.optJSONObject("answers") ?: JSONObject()
            val answers = mutableMapOf<String, Any?>()
            val keys = answersObject.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                answers[key] = jsonToAny(answersObject.opt(key))
            }
            return ExamSession(
                sessionId = json.getString("sessionId"),
                examId = json.getString("examId"),
                title = json.optString("title"),
                studentHash = json.getString("studentHash"),
                studentName = json.optString("studentName"),
                studentId = json.optString("studentId").ifBlank { null },
                responsePassword = json.getString("responsePassword"),
                questions = questions,
                answers = answers,
                currentIndex = json.optInt("currentIndex", 0),
                startedAt = json.getLong("startedAt"),
                endsAt = json.getLong("endsAt"),
                finished = json.optBoolean("finished", false),
                endedAt = json.opt("endedAt")?.takeUnless { it == JSONObject.NULL }?.toString()?.toLongOrNull(),
                starred = json.optJSONArray("starred")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()
            )
        }

        private fun stringsJson(values: List<String>) = JSONArray().also { a -> values.forEach { v -> a.put(v) } }
        private fun intsJson(values: List<Int>) = JSONArray().also { a -> values.forEach { v -> a.put(v) } }
        private fun readStrings(a: JSONArray?): List<String> =
            if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }
        private fun anyToJson(value: Any?): Any = when (value) {
            null -> JSONObject.NULL
            is List<*> -> JSONArray().also { a -> value.forEach { a.put(it ?: JSONObject.NULL) } }
            else -> value
        }
        private fun jsonToAny(value: Any?): Any? = when (value) {
            null, JSONObject.NULL -> null
            is JSONArray -> (0 until value.length()).map { jsonToAny(value.opt(it)) }
            else -> value
        }
    }
}
