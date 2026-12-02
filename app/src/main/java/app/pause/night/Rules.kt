package app.pause.night

import java.util.Calendar
import kotlin.random.Random

/*
 * v1.2 rules from IDEA.md ("After real nights"). Kept free of Android types so they can be unit tested.
 * The numbers are proposed starting defaults to tune after a few real nights.
 */

/** Type it back: the phrase you retype to get past an app prompt. */
object Phrases {

    /** Level 0: early in the night. */
    private val short = listOf(
        "This can wait",
        "Not right now",
        "Tomorrow is fine",
        "I can leave it",
        "Morning me decides",
        "Phone down soon",
    )

    /** Level 1: a few drinks in, or after the second skip. */
    private val medium = listOf(
        "I’ll still want this in the morning",
        "This can wait until tomorrow",
        "Nothing here is urgent tonight",
        "I can decide this after some sleep",
        "The people here matter more right now",
        "If it matters, it will keep till morning",
    )

    /** Level 2: well into the night and past your pace. */
    private val long = listOf(
        "I’ll still want this in the morning, so it can wait",
        "Nothing on this phone is more important than tonight",
        "If it still matters tomorrow, I can do it tomorrow",
        "I am choosing to open this after a few drinks",
        "Whatever this is, morning me can make the call",
    )

    fun pool(level: Int): List<String> = when (level.coerceIn(0, 2)) {
        0 -> short
        1 -> medium
        else -> long
    }

    /**
     * How strict the prompt is: 0, 1 or 2. Phrases get longer after more drinks are logged and
     * after the second skip in a night.
     */
    fun level(drinks: Int, skips: Int, loose: Boolean = false): Int {
        var level = 0
        if (drinks >= 4 || loose) level++
        if (drinks >= 7) level++
        if (skips >= 2) level++
        return level.coerceAtMost(2)
    }

    /**
     * Picks a phrase that isn't [last], so you can't type one from memory. An app's own phrase is
     * used as-is early on and gets a longer tail later in the night.
     */
    fun pick(level: Int, appPhrase: String?, last: String?, random: Random = Random): String {
        val own = appPhrase?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() }
        if (own != null) {
            if (level == 0) return own
            val tails = if (level == 1) ownTailsMedium else ownTailsLong
            val options = tails.map { "$own. $it" }.filter { it != last }
            return options[random.nextInt(options.size)]
        }
        val options = pool(level).filter { it != last }
        return options[random.nextInt(options.size)]
    }

    private val ownTailsMedium = listOf("I can decide tomorrow", "It will keep till morning", "Not tonight")
    private val ownTailsLong = listOf(
        "I’ll still want this in the morning",
        "If it still matters, I can do it tomorrow",
        "Morning me can make the call",
    )

    /** Ignores case, punctuation and extra spaces. */
    fun normalize(s: String): String =
        s.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** One wrong letter allowed for every 12 characters of the phrase. */
    fun allowedMistakes(phrase: String): Int = normalize(phrase).length / 12

    fun matches(typed: String, phrase: String): Boolean {
        val a = normalize(typed)
        val b = normalize(phrase)
        if (a.isEmpty()) return false
        return distance(a, b) <= b.length / 12
    }

    /** Levenshtein distance. */
    fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }
}

/** Nudges that keep up with you. All times in milliseconds. */
object Pace {
    const val FIRST_NUDGE = 45 * Timing.MINUTE
    const val GAP_STEP = 5 * Timing.MINUTE
    const val MIN_GAP = 15 * Timing.MINUTE
    const val FAST_NEXT = 15 * Timing.MINUTE
    const val WATER_PUSH = 10 * Timing.MINUTE
    const val FAST_DRINKS_PER_HOUR = 2
    const val HOUR = 60 * Timing.MINUTE

    /** Gap after the [sent]th nudge: 45 minutes before the first, 5 minutes shorter each time, never under 15. */
    fun gapAfter(sent: Int): Long = (FIRST_NUDGE - GAP_STEP * sent).coerceAtLeast(MIN_GAP)

    /** More than 2 drinks in the last hour. */
    fun isFast(drinkTimes: List<Long>, now: Long): Boolean =
        drinkTimes.count { it in (now - HOUR)..now } > FAST_DRINKS_PER_HOUR

    /** A fast drink rate, or a "Getting loose" answer, brings the next nudge forward to 15 minutes. */
    fun tightened(nextNudgeAt: Long, now: Long): Long = minOf(nextNudgeAt, now + FAST_NEXT)

    /** A logged water pushes the next nudge back by 10 minutes. */
    fun afterWater(nextNudgeAt: Long): Long = nextNudgeAt + WATER_PUSH

    /** Every third nudge is a check-in, and so is the one after two swiped-away nudges in a row. */
    fun isCheckIn(sent: Int, ignoredInRow: Int): Boolean = ignoredInRow >= 2 || sent % 3 == 2

    /** Drinks per hour when nobody has history yet. */
    const val DEFAULT_RATE = 1.5

    /**
     * Past your usual pace: more drinks than your usual rate allows for the time so far.
     * [usualRate] is drinks per hour from earlier nights.
     */
    fun pastUsualPace(drinks: Int, startedAt: Long, now: Long, usualRate: Double?): Boolean {
        if (drinks == 0) return false
        val hours = ((now - startedAt).toDouble() / HOUR).coerceAtLeast(1.0)
        return drinks > (usualRate ?: DEFAULT_RATE) * hours
    }

    /** The grace period shrinks from 10 minutes to 5 once you're past your usual pace. */
    fun grace(pastPace: Boolean): Long = if (pastPace) 5 * Timing.MINUTE else Timing.GRACE

    /**
     * Shuffles the nudge pool so lines don't repeat in a night. Your own lines come up twice as
     * often as built-in ones, without the same line twice in a row.
     */
    fun order(builtIn: List<String>, own: List<String>, random: Random = Random): List<String> {
        val deck = (builtIn + own + own).shuffled(random).toMutableList()
        // Swap any back-to-back duplicate with a line elsewhere where neither ends up touching a twin.
        fun fits(at: Int, value: String, skip: Int) =
            (at - 1 < 0 || at - 1 == skip || deck[at - 1] != value) && (at + 1 >= deck.size || at + 1 == skip || deck[at + 1] != value)
        for (i in 1 until deck.size) {
            if (deck[i] != deck[i - 1]) continue
            val j = deck.indices.firstOrNull { j ->
                j != i && j != i - 1 && deck[j] != deck[i] && fits(j, deck[i], i) && fits(i, deck[j], j)
            } ?: continue
            val t = deck[i]; deck[i] = deck[j]; deck[j] = t
        }
        return deck
    }
}

/**
 * Days and a time window, like Thursday to Saturday from 7pm to 2am. A window that ends after
 * midnight belongs to the day it started.
 */
data class EveningWindow(
    val enabled: Boolean,
    /** Calendar.SUNDAY..Calendar.SATURDAY */
    val days: Set<Int>,
    /** Minutes after midnight. */
    val startMin: Int,
    val endMin: Int,
) {
    /** Start of the window that [now] is inside, or null when outside. */
    fun windowStart(now: Long): Long? {
        if (!enabled || days.isEmpty()) return null
        val wraps = endMin <= startMin
        for (back in 0..1) {
            val c = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, -back)
                set(Calendar.HOUR_OF_DAY, startMin / 60)
                set(Calendar.MINUTE, startMin % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (c.get(Calendar.DAY_OF_WEEK) !in days) continue
            val start = c.timeInMillis
            val lengthMin = if (wraps) endMin + 24 * 60 - startMin else endMin - startMin
            val end = start + lengthMin * Timing.MINUTE
            if (now in start until end) return start
        }
        return null
    }

    fun contains(now: Long) = windowStart(now) != null

    companion object {
        val DEFAULT = EveningWindow(
            enabled = false,
            days = setOf(Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY),
            startMin = 19 * 60,
            endMin = 2 * 60,
        )
    }
}

/** The morning timeline: plain times and facts, no scores. */
object Timeline {
    const val QUESTION = "Anything you’d do differently?"

    fun describe(e: Event): String = when (e.kind) {
        EventKind.START -> if (e.text.isBlank()) "Started the night" else "Started the night · ${e.text}"
        EventKind.DRINK -> "Drink"
        EventKind.WATER -> "Water"
        EventKind.CHECK_IN -> "Check-in: ${e.text}"
        EventKind.PROMPT -> "${e.app}: ${e.text}"
        EventKind.RESET -> "Reset"
        EventKind.SAVED -> if (e.text.isBlank()) "Saved a message" else "Saved a message to ${e.text}"
        EventKind.END -> "Night ended"
    }

    /** One plain line of counts above the timeline. */
    fun counts(events: List<Event>, prompts: Int? = null, wentHome: Int? = null, resets: Int? = null): String {
        fun n(count: Int, one: String, many: String = one + "s") = "$count ${if (count == 1) one else many}"
        val p = prompts ?: events.count { it.kind == EventKind.PROMPT }
        val h = wentHome ?: events.count { it.kind == EventKind.PROMPT && it.text == "went home" }
        val r = resets ?: events.count { it.kind == EventKind.RESET }
        val parts = mutableListOf<String>()
        if (events.isNotEmpty()) {
            parts += n(events.count { it.kind == EventKind.DRINK }, "drink")
            parts += n(events.count { it.kind == EventKind.WATER }, "water")
        }
        parts += n(p, "app prompt")
        parts += "$h went home"
        parts += n(r, "reset")
        return parts.joinToString(" · ")
    }
}

/** Whether to ask "Out tonight?" when a watched app opens or you arrive at a place. */
object Unplanned {
    fun shouldAsk(window: EveningWindow, now: Long, nightOn: Boolean, notTonightWindow: Long): Boolean {
        if (nightOn) return false
        val start = window.windowStart(now) ?: return false
        return start != notTonightWindow
    }
}
