package ir.edex.student.exam

import org.json.JSONArray
import org.json.JSONObject

data class ExamQuestion(
    val id: String,
    val type: String,
    val text: String,
    val html: String,
    val score: String,
    val options: List<String>,
    val lefts: List<String>,
    val rights: List<String>,
    val items: List<String>
)

data class PreparedQuestion(
    val source: ExamQuestion,
    val displayOptions: List<String> = source.options,
    val optionMap: List<Int>? = null
)

object QuestionParser {
    fun parse(payload: JSONObject): List<ExamQuestion> {
        val array = payload.optJSONArray("questions") ?: JSONArray()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { "question_$i" }
                val type = obj.optString("type").ifBlank { "essay" }.lowercase()
                val options = strings(obj.optJSONArray("options"))
                val effectiveOptions = if (type == "tf" && options.isEmpty()) listOf("درست", "نادرست") else options
                add(
                    ExamQuestion(
                        id = id,
                        type = type,
                        text = obj.optString("text"),
                        html = obj.optString("html"),
                        score = obj.opt("score")?.toString()?.takeUnless { it == "null" } ?: "",
                        options = effectiveOptions,
                        lefts = strings(obj.optJSONArray("lefts")),
                        rights = strings(obj.optJSONArray("rights")),
                        items = strings(obj.optJSONArray("items"))
                    )
                )
            }
        }
    }

    private fun strings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else buildList {
            for (i in 0 until array.length()) add(array.optString(i))
        }
}

object QuestionRandomizer {
    fun prepare(payload: JSONObject, scrambleOptions: Boolean): List<PreparedQuestion> {
        return QuestionParser.parse(payload).shuffled().map { q ->
            when (q.type) {
                "matching" -> PreparedQuestion(q.copy(rights = q.rights.shuffled()))
                "ordering" -> PreparedQuestion(q.copy(items = q.items.shuffled()))
                "mcq" -> if (scrambleOptions && q.options.size >= 2) {
                    val indexes = q.options.indices.shuffled()
                    PreparedQuestion(q, indexes.map { q.options[it] }, indexes)
                } else PreparedQuestion(q)
                else -> PreparedQuestion(q)
            }
        }
    }
}
