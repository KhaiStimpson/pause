package app.pause.night

/** Proposed starting defaults from IDEA.md. */
object Timing {
    const val MINUTE = 60_000L
    const val NUDGE_EVERY = 30 * MINUTE
    const val SNOOZE = 15 * MINUTE
    const val GRACE = 10 * MINUTE
    const val NIGHT_LENGTH = 4 * 60 * MINUTE
    const val END_WARNING = 15 * MINUTE
    const val ADD_TIME = 60 * MINUTE
    const val MORNING_HOUR = 10
    const val KEEP_HISTORY = 30L * 24 * 60 * MINUTE
}

enum class Focus(val label: String) {
    SLOW_DOWN("Slow down"),
    LISTEN_MORE("Listen more"),
    TOMORROW("Leave it till tomorrow"),
}

/** An app the user wants to be asked about. [line] is null when it uses the default. */
data class AppRule(val pkg: String, val label: String, val line: String?)

data class Session(
    val id: Long,
    val startedAt: Long,
    val endsAt: Long,
    val focus: Focus,
    val note: String,
    val lastNudgeAt: Long,
    val nextNudgeAt: Long,
    val order: List<Int>,
    val pos: Int,
    val prompts: Int = 0,
    val wentHome: Int = 0,
    val resets: Int = 0,
    val endWarned: Boolean = false,
)

data class Draft(
    val id: Long,
    val to: String,
    val text: String,
    val createdAt: Long,
    val nightId: Long,
    val kept: Boolean = false,
)

/** What happened on the last night, shown the next morning. */
data class Summary(
    val nightId: Long,
    val endedAt: Long,
    val focus: Focus,
    val prompts: Int,
    val wentHome: Int,
    val resets: Int,
    val morningAt: Long,
    val seen: Boolean = false,
)
