package app.pause.night

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything Pause keeps lives here, in private app storage on the phone.
 * Every write bumps [changes] so open screens, the tile and the widget can refresh.
 */
class Store(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("pause", Context.MODE_PRIVATE)

    companion object {
        private val _changes = MutableStateFlow(0)
        val changes: StateFlow<Int> = _changes
        fun bump() { _changes.value = _changes.value + 1 }
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        bump()
    }

    // --- Setup -------------------------------------------------------------

    var focus: Focus
        get() = runCatching { Focus.valueOf(prefs.getString("focus", null)!!) }.getOrDefault(Focus.LISTEN_MORE)
        set(v) = edit { putString("focus", v.name) }

    var note: String
        get() = prefs.getString("note", "Let people finish. If I’m getting loud, ask a question.")!!
        set(v) = edit { putString("note", v) }

    var rules: List<AppRule>
        get() {
            val arr = JSONArray(prefs.getString("rules", "[]"))
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                AppRule(o.getString("pkg"), o.getString("label"), o.optString("line").ifBlank { null })
            }
        }
        set(v) = edit {
            val arr = JSONArray()
            v.forEach { arr.put(JSONObject().put("pkg", it.pkg).put("label", it.label).put("line", it.line ?: "")) }
            putString("rules", arr.toString())
        }

    var contactName: String
        get() = prefs.getString("contactName", "")!!
        set(v) = edit { putString("contactName", v) }

    var contactPhone: String
        get() = prefs.getString("contactPhone", "")!!
        set(v) = edit { putString("contactPhone", v) }

    var homeAddress: String
        get() = prefs.getString("homeAddress", "")!!
        set(v) = edit { putString("homeAddress", v) }

    var rideApp: String
        get() = prefs.getString("rideApp", "")!!
        set(v) = edit { putString("rideApp", v) }

    var rideAppLabel: String
        get() = prefs.getString("rideAppLabel", "")!!
        set(v) = edit { putString("rideAppLabel", v) }

    var readyChecked: Boolean
        get() = prefs.getBoolean("readyChecked", false)
        set(v) = edit { putBoolean("readyChecked", v) }

    var testNudgeAt: Long
        get() = prefs.getLong("testNudgeAt", 0)
        set(v) = edit { putLong("testNudgeAt", v) }

    // --- Night -------------------------------------------------------------

    var session: Session?
        get() = prefs.getString("session", null)?.let { parseSession(JSONObject(it)) }
        set(v) = edit { if (v == null) remove("session") else putString("session", sessionJson(v).toString()) }

    /** App package to time (ms) until which it opens without a prompt. */
    var graces: Map<String, Long>
        get() {
            val o = JSONObject(prefs.getString("graces", "{}")!!)
            return o.keys().asSequence().associateWith { o.getLong(it) }
        }
        set(v) = edit { putString("graces", JSONObject(v).toString()) }

    fun updateSession(block: (Session) -> Session): Session? {
        val s = session ?: return null
        val next = block(s)
        session = next
        return next
    }

    // --- Sleep on it ---------------------------------------------------------

    var drafts: List<Draft>
        get() {
            val arr = JSONArray(prefs.getString("drafts", "[]"))
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Draft(o.getLong("id"), o.getString("to"), o.getString("text"), o.getLong("createdAt"), o.getLong("nightId"), o.optBoolean("kept"))
            }
        }
        set(v) = edit {
            val arr = JSONArray()
            v.forEach {
                arr.put(JSONObject().put("id", it.id).put("to", it.to).put("text", it.text)
                    .put("createdAt", it.createdAt).put("nightId", it.nightId).put("kept", it.kept))
            }
            putString("drafts", arr.toString())
        }

    /** Drafts waiting for a morning decision. */
    val pendingDrafts: List<Draft> get() = drafts.filter { !it.kept }

    var summary: Summary?
        get() = prefs.getString("summary", null)?.let {
            val o = JSONObject(it)
            Summary(o.getLong("nightId"), o.getLong("endedAt"), Focus.valueOf(o.getString("focus")),
                o.getInt("prompts"), o.getInt("wentHome"), o.getInt("resets"), o.getLong("morningAt"), o.optBoolean("seen"))
        }
        set(v) = edit {
            if (v == null) remove("summary") else putString("summary", JSONObject()
                .put("nightId", v.nightId).put("endedAt", v.endedAt).put("focus", v.focus.name)
                .put("prompts", v.prompts).put("wentHome", v.wentHome).put("resets", v.resets)
                .put("morningAt", v.morningAt).put("seen", v.seen).toString())
        }

    // --- JSON ----------------------------------------------------------------

    private fun sessionJson(s: Session) = JSONObject()
        .put("id", s.id).put("startedAt", s.startedAt).put("endsAt", s.endsAt)
        .put("focus", s.focus.name).put("note", s.note)
        .put("lastNudgeAt", s.lastNudgeAt).put("nextNudgeAt", s.nextNudgeAt)
        .put("order", JSONArray(s.order)).put("pos", s.pos)
        .put("prompts", s.prompts).put("wentHome", s.wentHome).put("resets", s.resets)
        .put("endWarned", s.endWarned)

    private fun parseSession(o: JSONObject): Session {
        val order = o.getJSONArray("order")
        return Session(
            id = o.getLong("id"), startedAt = o.getLong("startedAt"), endsAt = o.getLong("endsAt"),
            focus = Focus.valueOf(o.getString("focus")), note = o.getString("note"),
            lastNudgeAt = o.getLong("lastNudgeAt"), nextNudgeAt = o.getLong("nextNudgeAt"),
            order = (0 until order.length()).map { order.getInt(it) }, pos = o.getInt("pos"),
            prompts = o.getInt("prompts"), wentHome = o.getInt("wentHome"), resets = o.getInt("resets"),
            endWarned = o.optBoolean("endWarned"),
        )
    }
}
