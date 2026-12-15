package fi.kameraprompti

import android.content.SharedPreferences
import fi.kameraprompti.core.Language
import fi.kameraprompti.core.Words
import org.json.JSONArray
import org.json.JSONObject

data class Draft(
    var title: String, var script: String = "", var language: Language = Language.FINNISH, var paragraph: Int = 0,
) {
    val start get() = Words.tokens(script.substring(0, paragraph.coerceIn(0, script.length))).size
    fun mark(cursor: Int) {
        val offset = cursor.coerceIn(0, script.length)
        val begin = script.lastIndexOf('\n', offset - 1) + 1
        paragraph = if (script.substring(begin).isBlank()) 0 else begin
    }
}

/** Keep the 1.4 keys as the current camera script and migrate on the first save. */
class Drafts(private val prefs: SharedPreferences) {
    private val source = JSONArray(prefs.getString("luonnokset", "[]"))
    val items = MutableList(source.length()) { i ->
        val entry = source.getJSONObject(i)
        Draft(entry.getString("title"), entry.getString("text"),
            Language.fromCode(entry.getString("language")), entry.optInt("paragraph"))
    }.apply {
        if (isEmpty()) add(Draft("Käsikirjoitus", prefs.getString(MainActivity.SCRIPT, MainActivity.DEMO).orEmpty(),
            Language.fromCode(prefs.getString(MainActivity.LANGUAGE, null))))
    }
    var index = prefs.getInt("valittu", 0).coerceIn(items.indices)
    val current get() = items[index]
    private var undo: Draft? = null
    val canUndo get() = undo != null

    fun add(draft: Draft) {
        items.add(draft)
        index = items.lastIndex
    }

    fun replace(text: String, replacing: Boolean) {
        if (current.script == text) return
        if (replacing && current.script.isNotBlank()) undo = current.copy()
        current.script = text
        current.paragraph = 0
    }

    fun remove() {
        undo = items.removeAt(index)
        if (items.isEmpty()) items.add(Draft("Käsikirjoitus"))
        index = index.coerceAtMost(items.lastIndex)
    }

    fun restore() {
        // Restore into a separate draft so later edits are never overwritten.
        undo?.let { add(it) }
        undo = null
    }

    fun save() {
        val data = JSONArray()
        items.forEach {
            data.put(JSONObject().put("title", it.title).put("text", it.script)
                .put("language", it.language.whisperCode).put("paragraph", it.paragraph))
        }
        prefs.edit().putString("luonnokset", data.toString()).putInt("valittu", index)
            .putString(MainActivity.SCRIPT, current.script)
            .putString(MainActivity.LANGUAGE, current.language.whisperCode)
            .putInt(MainActivity.START, current.start).apply()
    }
}
