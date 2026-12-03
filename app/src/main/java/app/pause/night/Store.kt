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
                AppRule(
                    o.getString("pkg"), o.getString("label"), o.optString("line").ifBlank { null },
                    o.optString("phrase").ifBlank { null }, o.optBoolean("hold"),
                )
            }
        }
        set(v) = edit {
            val arr = JSONArray()
            v.forEach {
                arr.put(JSONObject().put("pkg", it.pkg).put("label", it.label).put("line", it.line ?: "")
                    .put("phrase", it.phrase ?: "").put("hold", it.hold))
            }
            putString("rules", arr.toString())
        }

    /** Situational tags from the last night, offered again next time. */
    var tags: Set<Tag>
        get() = (prefs.getStringSet("tags", emptySet()) ?: emptySet()).mapNotNull { runCatching { Tag.valueOf(it) }.getOrNull() }.toSet()
        set(v) = edit { putStringSet("tags", v.map { it.name }.toSet()) }

    var customLines: List<CustomLine>
        get() {
            val arr = JSONArray(prefs.getString("customLines", "[]"))
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                CustomLine(o.getLong("id"), Focus.valueOf(o.getString("focus")), o.getString("text"), o.optBoolean("enabled", true))
            }
        }
        set(v) = edit {
            val arr = JSONArray()
            v.forEach { arr.put(JSONObject().put("id", it.id).put("focus", it.focus.name).put("text", it.text).put("enabled", it.enabled)) }
            putString("customLines", arr.toString())
        }

    /** Built-in nudge lines the user turned off. */
    var disabledLines: Set<String>
        get() = prefs.getStringSet("disabledLines", emptySet())?.toSet() ?: emptySet()
        set(v) = edit { putStringSet("disabledLines", v) }

    var window: EveningWindow
        get() {
            val raw = prefs.getString("window", null) ?: return EveningWindow.DEFAULT
            val o = JSONObject(raw)
            val days = o.getJSONArray("days")
            return EveningWindow(o.getBoolean("enabled"), (0 until days.length()).map { days.getInt(it) }.toSet(), o.getInt("startMin"), o.getInt("endMin"))
        }
        set(v) = edit {
            putString("window", JSONObject().put("enabled", v.enabled).put("days", JSONArray(v.days.sorted()))
                .put("startMin", v.startMin).put("endMin", v.endMin).toString())
        }

    /** Start of the evening window in which the user said "Not tonight". */
    var notTonightWindow: Long
        get() = prefs.getLong("notTonightWindow", 0)
        set(v) = edit { putLong("notTonightWindow", v) }

    var places: List<Place>
        get() {
            val arr = JSONArray(prefs.getString("places", "[]"))
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Place(o.getLong("id"), o.getString("name"), o.getDouble("lat"), o.getDouble("lng"), o.optDouble("radius", 300.0).toFloat())
            }
        }
        set(v) = edit {
            val arr = JSONArray()
            v.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("lat", it.lat).put("lng", it.lng).put("radius", it.radiusM.toDouble())) }
            putString("places", arr.toString())
        }

    /** Last phrase shown per app, so the next open picks a different one. */
    var lastPhrases: Map<String, String>
        get() {
            val o = JSONObject(prefs.getString("lastPhrases", "{}")!!)
            return o.keys().asSequence().associateWith { o.getString(it) }
        }
        set(v) = edit { putString("lastPhrases", JSONObject(v).toString()) }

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

    // --- Front of mind ---------------------------------------------------------

    /** Swap the lock and home screen wallpaper for your focus while a night is on. */
    var wallpaperOn: Boolean
        get() = prefs.getBoolean("wallpaperOn", false)
        set(v) = edit { putBoolean("wallpaperOn", v) }

    /** The night wallpaper is currently set and needs putting back. Survives a crash or reboot. */
    var wallpaperApplied: Boolean
        get() = prefs.getBoolean("wallpaperApplied", false)
        set(v) = edit { putBoolean("wallpaperApplied", v) }

    /** A banner with your focus over the top of the home screen during a night. On by default. */
    var homeBanner: Boolean
        get() = prefs.getBoolean("homeBanner", true)
        set(v) = edit { putBoolean("homeBanner", v) }

    /** Strict mode: a full-screen card with your focus when you unlock the phone. */
    var unlockCard: Boolean
        get() = prefs.getBoolean("unlockCard", false)
        set(v) = edit { putBoolean("unlockCard", v) }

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

    // --- Night timeline ---------------------------------------------------------

    var events: List<Event>
        get() {
            val arr = JSONArray(prefs.getString("events", "[]"))
            return (0 until arr.length()).mapNotNull {
                val o = arr.getJSONObject(it)
                runCatching {
                    Event(o.getLong("id"), o.getLong("nightId"), o.getLong("at"), EventKind.valueOf(o.getString("kind")), o.optString("app"), o.optString("text"))
                }.getOrNull()
            }
        }
        set(v) = edit {
            val arr = JSONArray()
            v.forEach {
                arr.put(JSONObject().put("id", it.id).put("nightId", it.nightId).put("at", it.at)
                    .put("kind", it.kind.name).put("app", it.app).put("text", it.text))
            }
            putString("events", arr.toString())
        }

    fun eventsFor(nightId: Long): List<Event> = events.filter { it.nightId == nightId }.sortedBy { it.at }

    fun addEvent(nightId: Long, kind: EventKind, app: String = "", text: String = "", at: Long = System.currentTimeMillis()): Event {
        val all = events
        val id = maxOf(at, (all.maxOfOrNull { it.id } ?: 0) + 1)
        val e = Event(id, nightId, at, kind, app, text)
        events = all + e
        return e
    }

    // --- JSON ----------------------------------------------------------------

    private fun sessionJson(s: Session) = JSONObject()
        .put("id", s.id).put("startedAt", s.startedAt).put("endsAt", s.endsAt)
        .put("focus", s.focus.name).put("note", s.note)
        .put("lastNudgeAt", s.lastNudgeAt).put("nextNudgeAt", s.nextNudgeAt)
        .put("lines", JSONArray(s.lines)).put("pos", s.pos)
        .put("prompts", s.prompts).put("wentHome", s.wentHome).put("resets", s.resets)
        .put("endWarned", s.endWarned).put("sent", s.sent).put("ignoredInRow", s.ignoredInRow)
        .put("skips", s.skips).put("loose", s.loose).put("undoUntil", s.undoUntil)
        .put("tags", JSONArray(s.tags.map { it.name }))

    private fun parseSession(o: JSONObject): Session {
        val focus = Focus.valueOf(o.getString("focus"))
        val note = o.getString("note")
        // Nights started before v1.2 stored indexes into the built-in pool instead of lines.
        val lines = o.optJSONArray("lines")?.let { arr -> (0 until arr.length()).map { arr.getString(it) } }
            ?: Lines.builtIn(focus, emptySet(), note).shuffled()
        val tags = o.optJSONArray("tags")?.let { arr ->
            (0 until arr.length()).mapNotNull { runCatching { Tag.valueOf(arr.getString(it)) }.getOrNull() }.toSet()
        } ?: emptySet()
        return Session(
            id = o.getLong("id"), startedAt = o.getLong("startedAt"), endsAt = o.getLong("endsAt"),
            focus = focus, note = note,
            lastNudgeAt = o.getLong("lastNudgeAt"), nextNudgeAt = o.getLong("nextNudgeAt"),
            lines = lines, pos = o.getInt("pos"),
            prompts = o.getInt("prompts"), wentHome = o.getInt("wentHome"), resets = o.getInt("resets"),
            endWarned = o.optBoolean("endWarned"), sent = o.optInt("sent"), ignoredInRow = o.optInt("ignoredInRow"),
            skips = o.optInt("skips"), loose = o.optBoolean("loose"), undoUntil = o.optLong("undoUntil"), tags = tags,
        )
    }
}
