package app.pause.night

/** Proposed starting defaults from IDEA.md. Nudge pacing lives in [Pace]. */
object Timing {
    const val MINUTE = 60_000L
    const val SNOOZE = 15 * MINUTE
    const val GRACE = 10 * MINUTE
    const val NIGHT_LENGTH = 4 * 60 * MINUTE
    const val END_WARNING = 15 * MINUTE
    const val ADD_TIME = 60 * MINUTE
    const val MORNING_HOUR = 10
    const val KEEP_HISTORY = 30L * 24 * 60 * MINUTE
    const val UNDO = 10_000L
    /** Strict mode: the unlock card shows when the screen has been off at least this long. */
    const val UNLOCK_CARD_GAP = 5 * MINUTE
    /** The unlock card can't be dismissed until it has been up this long, so it gets read. */
    const val UNLOCK_CARD_HOLD = 1_500L
}

/** [chip] is the few characters that fit in the status bar chip of a Live Update. */
enum class Focus(val label: String, val chip: String) {
    SLOW_DOWN("Slow down", "Slow"),
    LISTEN_MORE("Listen more", "Listen"),
    TOMORROW("Leave it till tomorrow", "Wait"),
}

/** Optional situational tags picked before a night. Each adds a few lines to the pool. */
enum class Tag(val label: String) {
    WORK("with work people"),
    FAMILY("with family"),
    DATE("date"),
}

/**
 * An app the user wants to be asked about. [line] is null when it uses the default, [phrase]
 * is null when it uses the rotating phrases, and [hold] makes it a light prompt (hold, no typing).
 */
data class AppRule(
    val pkg: String,
    val label: String,
    val line: String?,
    val phrase: String? = null,
    val hold: Boolean = false,
)

/** A nudge line you wrote, or a built-in one you edited. */
data class CustomLine(val id: Long, val focus: Focus, val text: String, val enabled: Boolean = true)

/** A saved place, like the area around your usual pubs. */
data class Place(val id: Long, val name: String, val lat: Double, val lng: Double, val radiusM: Float = 300f)

data class Session(
    val id: Long,
    val startedAt: Long,
    val endsAt: Long,
    val focus: Focus,
    val note: String,
    val lastNudgeAt: Long,
    val nextNudgeAt: Long,
    /** Tonight's nudge lines, already shuffled and weighted. */
    val lines: List<String>,
    val pos: Int,
    val prompts: Int = 0,
    val wentHome: Int = 0,
    val resets: Int = 0,
    val endWarned: Boolean = false,
    /** Nudges sent so far, for the ramp. */
    val sent: Int = 0,
    /** Nudges swiped away without an answer, in a row. */
    val ignoredInRow: Int = 0,
    /** Times you typed or held past a prompt. */
    val skips: Int = 0,
    /** Answered "Getting loose" at some point tonight. */
    val loose: Boolean = false,
    /** The Undo action shows on the ongoing notification until this time. */
    val undoUntil: Long = 0,
    val tags: Set<Tag> = emptySet(),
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

enum class EventKind { START, DRINK, WATER, CHECK_IN, PROMPT, RESET, SAVED, END }

/**
 * One thing that happened during a night, for the morning timeline.
 * - CHECK_IN: [text] is the answer ("Good", "Getting loose", "Need a reset", "Swiped away").
 * - PROMPT: [app] is the app label, [text] is the phrase typed, or "went home", "held", "wrote it down".
 * - SAVED: [text] is who the message was to, if anyone.
 */
data class Event(val id: Long, val nightId: Long, val at: Long, val kind: EventKind, val app: String = "", val text: String = "")
