package app.pause.night

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.Calendar

/** Starts, runs and ends a night: reminders, the drink log, the session timer and the morning hand-back. */
object Night {

    const val ACTION_NUDGE = "app.pause.night.NUDGE"
    const val ACTION_WARN = "app.pause.night.WARN"
    const val ACTION_END = "app.pause.night.END"
    const val ACTION_END_NOW = "app.pause.night.END_NOW"
    const val ACTION_SNOOZE = "app.pause.night.SNOOZE"
    const val ACTION_ADD_HOUR = "app.pause.night.ADD_HOUR"
    const val ACTION_MORNING = "app.pause.night.MORNING"
    const val ACTION_DELETE_DRAFTS = "app.pause.night.DELETE_DRAFTS"
    const val ACTION_START = "app.pause.night.START"
    const val ACTION_DRINK = "app.pause.night.DRINK"
    const val ACTION_WATER = "app.pause.night.WATER"
    const val ACTION_UNDO = "app.pause.night.UNDO"
    const val ACTION_UNDO_EXPIRED = "app.pause.night.UNDO_EXPIRED"
    const val ACTION_GOOD = "app.pause.night.CHECKIN_GOOD"
    const val ACTION_LOOSE = "app.pause.night.CHECKIN_LOOSE"
    const val ACTION_NUDGE_SWIPED = "app.pause.night.NUDGE_SWIPED"
    const val ACTION_CHECKIN_SWIPED = "app.pause.night.CHECKIN_SWIPED"
    const val ACTION_NOT_TONIGHT = "app.pause.night.NOT_TONIGHT"
    const val ACTION_START_FROM_ASK = "app.pause.night.START_FROM_ASK"

    const val ANSWER_GOOD = "Good"
    const val ANSWER_LOOSE = "Getting loose"
    const val ANSWER_RESET = "Need a reset"
    const val ANSWER_SWIPED = "Swiped away"

    fun isOn(ctx: Context) = Store(ctx).session != null

    fun start(ctx: Context): Session {
        val store = Store(ctx)
        store.session?.let { return it }
        val now = System.currentTimeMillis()
        val focus = store.focus
        val note = store.note
        val tags = store.tags
        val session = Session(
            id = now,
            startedAt = now,
            endsAt = now + Timing.NIGHT_LENGTH,
            focus = focus,
            note = note,
            lastNudgeAt = now,
            nextNudgeAt = now + Pace.gapAfter(0),
            lines = Lines.tonight(focus, tags, note, store.customLines, store.disabledLines),
            pos = 0,
            tags = tags,
        )
        store.session = session
        store.graces = emptyMap()
        store.addEvent(session.id, EventKind.START, text = focus.label, at = now)
        // A new night replaces yesterday's morning summary.
        store.summary?.let { if (!it.seen) store.summary = it.copy(seen = true) }
        Notifs.cancel(ctx, Notifs.ID_ASK)
        cancel(ctx, ACTION_MORNING)
        schedule(ctx, session)
        Notifs.ongoing(ctx, session)
        NightWallpaper.sync(ctx, force = true)
        GuardService.instance?.refreshHome()
        Surfaces.refresh(ctx)
        return session
    }

    /** The line for the next reminder. Lines rotate without repeats until the pool runs out. */
    fun nextLine(session: Session): String {
        if (session.lines.isEmpty()) return Lines.base(session.focus).first()
        return session.lines[session.pos % session.lines.size]
    }

    fun onNudge(ctx: Context) {
        val store = Store(ctx)
        val s = store.session ?: return
        val now = System.currentTimeMillis()
        if (now >= s.endsAt) { end(ctx); return }
        val checkIn = Pace.isCheckIn(s.sent, s.ignoredInRow)
        if (checkIn) Notifs.checkIn(ctx) else Notifs.nudge(ctx, nextLine(s))
        val next = store.updateSession {
            it.copy(
                lastNudgeAt = now,
                nextNudgeAt = now + Pace.gapAfter(it.sent + 1),
                pos = if (checkIn) it.pos else it.pos + 1,
                sent = it.sent + 1,
                ignoredInRow = if (checkIn) 0 else it.ignoredInRow,
            )
        } ?: return
        setAlarm(ctx, ACTION_NUDGE, next.nextNudgeAt)
        Surfaces.refresh(ctx)
    }

    fun snooze(ctx: Context) {
        Notifs.cancel(ctx, Notifs.ID_NUDGE)
        val now = System.currentTimeMillis()
        val s = Store(ctx).updateSession { it.copy(lastNudgeAt = now, nextNudgeAt = now + Timing.SNOOZE, ignoredInRow = 0) } ?: return
        setAlarm(ctx, ACTION_NUDGE, s.nextNudgeAt)
    }

    /** A nudge swiped away without an answer. Two in a row make the next nudge a check-in. */
    fun nudgeSwiped(ctx: Context, wasCheckIn: Boolean) {
        val store = Store(ctx)
        val s = store.updateSession { it.copy(ignoredInRow = it.ignoredInRow + 1) } ?: return
        if (wasCheckIn) store.addEvent(s.id, EventKind.CHECK_IN, text = ANSWER_SWIPED)
    }

    /** An answer to "How's it going?". */
    fun answer(ctx: Context, answer: String) {
        val store = Store(ctx)
        val now = System.currentTimeMillis()
        Notifs.cancel(ctx, Notifs.ID_NUDGE)
        val s = store.updateSession {
            when (answer) {
                // Getting loose tightens the pace the same way a fast drink rate does.
                ANSWER_LOOSE -> it.copy(ignoredInRow = 0, loose = true, nextNudgeAt = Pace.tightened(it.nextNudgeAt, now))
                else -> it.copy(ignoredInRow = 0)
            }
        } ?: return
        store.addEvent(s.id, EventKind.CHECK_IN, text = answer, at = now)
        if (answer == ANSWER_LOOSE) setAlarm(ctx, ACTION_NUDGE, s.nextNudgeAt)
        Surfaces.refresh(ctx)
    }

    // --- Drink log -----------------------------------------------------------

    /** +1 drink. With no night running, this starts one using your last focus and apps. */
    fun logDrink(ctx: Context) = log(ctx, EventKind.DRINK)

    fun logWater(ctx: Context) = log(ctx, EventKind.WATER)

    private fun log(ctx: Context, kind: EventKind) {
        val store = Store(ctx)
        if (store.session == null) {
            if (kind != EventKind.DRINK) return
            Notifs.createChannels(ctx)
            start(ctx)
        }
        val now = System.currentTimeMillis()
        val s0 = store.session ?: return
        store.addEvent(s0.id, kind, at = now)
        val s = store.updateSession {
            var next = it.nextNudgeAt
            if (kind == EventKind.WATER) next = Pace.afterWater(next)
            if (kind == EventKind.DRINK && Pace.isFast(drinkTimes(store, it.id), now)) next = Pace.tightened(next, now)
            it.copy(nextNudgeAt = next, undoUntil = now + Timing.UNDO)
        } ?: return
        setAlarm(ctx, ACTION_NUDGE, s.nextNudgeAt)
        Notifs.ongoing(ctx, s)
        scheduleUndoExpiry(ctx)
        Surfaces.refresh(ctx)
    }

    /** Removes the last drink or water if it was logged in the last 10 seconds. */
    fun undo(ctx: Context): Boolean {
        val store = Store(ctx)
        val s = store.session ?: return false
        val now = System.currentTimeMillis()
        val last = store.eventsFor(s.id).lastOrNull { it.kind == EventKind.DRINK || it.kind == EventKind.WATER }
        if (last == null || now - last.at > Timing.UNDO + 2_000) return false
        store.events = store.events.filter { it.id != last.id }
        val next = store.updateSession {
            it.copy(
                undoUntil = 0,
                nextNudgeAt = if (last.kind == EventKind.WATER) (it.nextNudgeAt - Pace.WATER_PUSH).coerceAtLeast(now + Timing.MINUTE) else it.nextNudgeAt,
            )
        } ?: return true
        setAlarm(ctx, ACTION_NUDGE, next.nextNudgeAt)
        Notifs.ongoing(ctx, next)
        Surfaces.refresh(ctx)
        return true
    }

    fun undoExpired(ctx: Context) {
        val s = Store(ctx).session ?: return
        if (System.currentTimeMillis() >= s.undoUntil) {
            Notifs.ongoing(ctx, s)
            Surfaces.refresh(ctx)
        }
    }

    // The Undo action comes off the notification after 10 seconds. A handler covers the usual case;
    // the alarm covers the process being killed in between.
    private fun scheduleUndoExpiry(ctx: Context) {
        val app = ctx.applicationContext
        Handler(Looper.getMainLooper()).postDelayed({ undoExpired(app) }, Timing.UNDO + 300)
        setAlarm(ctx, ACTION_UNDO_EXPIRED, System.currentTimeMillis() + Timing.UNDO + 500)
    }

    fun drinkTimes(store: Store, nightId: Long) = store.eventsFor(nightId).filter { it.kind == EventKind.DRINK }.map { it.at }

    fun drinks(store: Store, nightId: Long) = drinkTimes(store, nightId).size

    /** Drinks per hour on earlier nights, or null with no history. */
    fun usualRate(store: Store, exceptNight: Long): Double? {
        val byNight = store.events.groupBy { it.nightId }.filterKeys { it != exceptNight }
        val rates = byNight.values.mapNotNull { ev ->
            val start = ev.firstOrNull { it.kind == EventKind.START }?.at ?: return@mapNotNull null
            val end = ev.firstOrNull { it.kind == EventKind.END }?.at ?: return@mapNotNull null
            val drinks = ev.count { it.kind == EventKind.DRINK }
            if (drinks == 0) null else drinks / ((end - start).toDouble() / Pace.HOUR).coerceAtLeast(1.0)
        }
        return if (rates.isEmpty()) null else rates.average()
    }

    fun pastUsualPace(store: Store, s: Session, now: Long = System.currentTimeMillis()): Boolean =
        Pace.pastUsualPace(drinks(store, s.id), s.startedAt, now, usualRate(store, s.id))

    /** How long an app opens freely after you get past its prompt. */
    fun grace(store: Store, s: Session): Long = Pace.grace(pastUsualPace(store, s))

    fun phraseLevel(store: Store, s: Session): Int = Phrases.level(drinks(store, s.id), s.skips, s.loose)

    /** Picks the phrase to type for [rule] and remembers it so the next open gets a different one. */
    fun phraseFor(store: Store, s: Session, rule: AppRule): String {
        val last = store.lastPhrases[rule.pkg]
        val phrase = Phrases.pick(phraseLevel(store, s), rule.phrase, last)
        store.lastPhrases = store.lastPhrases + (rule.pkg to phrase)
        return phrase
    }

    // --- Prompt outcomes -----------------------------------------------------

    fun promptShown(ctx: Context) {
        Store(ctx).updateSession { it.copy(prompts = it.prompts + 1) }
    }

    /** [outcome] is the phrase typed, or "went home", "held", "wrote it down". */
    fun promptOutcome(ctx: Context, app: String, outcome: String, skipped: Boolean, wentHome: Boolean = false) {
        val store = Store(ctx)
        val s = store.updateSession {
            it.copy(skips = it.skips + if (skipped) 1 else 0, wentHome = it.wentHome + if (wentHome) 1 else 0)
        } ?: return
        store.addEvent(s.id, EventKind.PROMPT, app = app, text = outcome)
    }

    fun recordReset(ctx: Context) {
        val store = Store(ctx)
        val s = store.updateSession { it.copy(resets = it.resets + 1) } ?: return
        store.addEvent(s.id, EventKind.RESET)
    }

    fun recordSaved(ctx: Context, to: String) {
        val store = Store(ctx)
        val s = store.session ?: return
        store.addEvent(s.id, EventKind.SAVED, text = to)
    }

    // --- Nights you didn't plan ----------------------------------------------

    /** "Not tonight" stops the question until the next evening window. */
    fun notTonight(ctx: Context) {
        val store = Store(ctx)
        store.window.windowStart(System.currentTimeMillis())?.let { store.notTonightWindow = it }
        Notifs.cancel(ctx, Notifs.ID_ASK)
    }

    fun shouldAsk(store: Store, now: Long = System.currentTimeMillis()) =
        Unplanned.shouldAsk(store.window, now, store.session != null, store.notTonightWindow)

    /** Arrived at a saved place. Asks, never starts on its own. */
    fun arrivedAt(ctx: Context, placeName: String) {
        val store = Store(ctx)
        if (!shouldAsk(store)) return
        Notifs.askOutTonight(ctx, placeName)
    }

    // --- End -----------------------------------------------------------------

    fun onWarn(ctx: Context) {
        val s = Store(ctx).updateSession { it.copy(endWarned = true) } ?: return
        Notifs.endWarning(ctx, s)
    }

    fun addHour(ctx: Context) {
        Notifs.cancel(ctx, Notifs.ID_WARN)
        val s = Store(ctx).updateSession { it.copy(endsAt = it.endsAt + Timing.ADD_TIME, endWarned = false) } ?: return
        schedule(ctx, s)
        Notifs.ongoing(ctx, s)
        Surfaces.refresh(ctx)
    }

    fun end(ctx: Context) {
        val store = Store(ctx)
        val s = store.session ?: return
        val now = System.currentTimeMillis()
        val morningAt = nextMorning(now)
        store.addEvent(s.id, EventKind.END, at = now)
        store.summary = Summary(s.id, now, s.focus, s.prompts, s.wentHome, s.resets, morningAt)
        store.session = null
        store.graces = emptyMap()
        listOf(ACTION_NUDGE, ACTION_WARN, ACTION_END, ACTION_UNDO_EXPIRED).forEach { cancel(ctx, it) }
        Notifs.cancel(ctx, Notifs.ID_NUDGE)
        Notifs.cancel(ctx, Notifs.ID_WARN)
        Notifs.cancel(ctx, Notifs.ID_ONGOING)
        GuardService.instance?.dismissPrompt()
        NightWallpaper.sync(ctx)
        setAlarm(ctx, ACTION_MORNING, morningAt)
        pruneHistory(store, now)
        Surfaces.refresh(ctx)
    }

    /** Morning notification, only when something was saved. */
    fun onMorning(ctx: Context) {
        val count = Store(ctx).pendingDrafts.size
        if (count > 0) Notifs.morning(ctx, count)
    }

    /** After a reboot or an app update, pick the night back up or close it. */
    fun restore(ctx: Context) {
        val store = Store(ctx)
        val s = store.session
        val now = System.currentTimeMillis()
        if (s != null) {
            if (now >= s.endsAt) {
                end(ctx)
            } else {
                val fixed = if (s.nextNudgeAt <= now) store.updateSession { it.copy(nextNudgeAt = now + Timing.MINUTE) }!! else s
                schedule(ctx, fixed)
                Notifs.ongoing(ctx, fixed)
            }
        }
        store.summary?.let { if (!it.seen && it.morningAt > now) setAlarm(ctx, ACTION_MORNING, it.morningAt) }
        // Puts the usual wallpaper back if the night ended while Pause wasn't running.
        NightWallpaper.sync(ctx)
        Geo.register(ctx)
        Surfaces.refresh(ctx)
    }

    fun nextMorning(after: Long): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = after
            set(Calendar.HOUR_OF_DAY, Timing.MORNING_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= after) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** Old nights are deleted after 30 days, events with them. */
    private fun pruneHistory(store: Store, now: Long) {
        val keep = store.drafts.filter { now - it.createdAt < Timing.KEEP_HISTORY }
        if (keep.size != store.drafts.size) store.drafts = keep
        val events = store.events
        val keepEvents = events.filter { now - it.nightId < Timing.KEEP_HISTORY }
        if (keepEvents.size != events.size) store.events = keepEvents
    }

    private fun schedule(ctx: Context, s: Session) {
        setAlarm(ctx, ACTION_NUDGE, s.nextNudgeAt)
        setAlarm(ctx, ACTION_END, s.endsAt)
        if (!s.endWarned) setAlarm(ctx, ACTION_WARN, s.endsAt - Timing.END_WARNING) else cancel(ctx, ACTION_WARN)
    }

    private fun pending(ctx: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, action.hashCode(),
            Intent(ctx, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun exactAllowed(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    // Exact when the user allows it. Otherwise Android may deliver up to ~15 minutes late for
    // check-ins, which is acceptable; the end of the night is also enforced when Pause next runs.
    private fun setAlarm(ctx: Context, action: String, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx, action)
        if (exactAllowed(ctx)) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); return } catch (_: SecurityException) { }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun cancel(ctx: Context, action: String) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx, action))
    }
}
