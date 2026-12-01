package app.pause.night

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/** Starts, runs and ends a night: reminders, the session timer and the morning hand-back. */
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

    fun isOn(ctx: Context) = Store(ctx).session != null

    fun start(ctx: Context): Session {
        val store = Store(ctx)
        store.session?.let { return it }
        val now = System.currentTimeMillis()
        val focus = store.focus
        val note = store.note
        val pool = Lines.pool(focus, note)
        val session = Session(
            id = now,
            startedAt = now,
            endsAt = now + Timing.NIGHT_LENGTH,
            focus = focus,
            note = note,
            lastNudgeAt = now,
            nextNudgeAt = now + Timing.NUDGE_EVERY,
            order = pool.indices.shuffled(),
            pos = 0,
        )
        store.session = session
        store.graces = emptyMap()
        // A new night replaces yesterday's morning summary.
        store.summary?.let { if (!it.seen) store.summary = it.copy(seen = true) }
        cancel(ctx, ACTION_MORNING)
        schedule(ctx, session)
        Notifs.ongoing(ctx, session)
        Surfaces.refresh(ctx)
        return session
    }

    /** The line for the next reminder. Lines rotate without repeats until the pool runs out. */
    fun nextLine(session: Session): String {
        val pool = Lines.pool(session.focus, session.note)
        val idx = session.order.getOrNull(session.pos % session.order.size.coerceAtLeast(1)) ?: 0
        return pool[idx.coerceIn(0, pool.lastIndex)]
    }

    fun onNudge(ctx: Context) {
        val store = Store(ctx)
        val s = store.session ?: return
        val now = System.currentTimeMillis()
        if (now >= s.endsAt) { end(ctx); return }
        Notifs.nudge(ctx, nextLine(s))
        val next = store.updateSession {
            it.copy(lastNudgeAt = now, nextNudgeAt = now + Timing.NUDGE_EVERY, pos = it.pos + 1)
        } ?: return
        setAlarm(ctx, ACTION_NUDGE, next.nextNudgeAt)
    }

    fun snooze(ctx: Context) {
        Notifs.cancel(ctx, Notifs.ID_NUDGE)
        val now = System.currentTimeMillis()
        val s = Store(ctx).updateSession { it.copy(lastNudgeAt = now, nextNudgeAt = now + Timing.SNOOZE) } ?: return
        setAlarm(ctx, ACTION_NUDGE, s.nextNudgeAt)
    }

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
        store.summary = Summary(s.id, now, s.focus, s.prompts, s.wentHome, s.resets, morningAt)
        store.session = null
        store.graces = emptyMap()
        listOf(ACTION_NUDGE, ACTION_WARN, ACTION_END).forEach { cancel(ctx, it) }
        Notifs.cancel(ctx, Notifs.ID_NUDGE)
        Notifs.cancel(ctx, Notifs.ID_WARN)
        Notifs.cancel(ctx, Notifs.ID_ONGOING)
        GuardService.instance?.dismissPrompt()
        setAlarm(ctx, ACTION_MORNING, morningAt)
        pruneHistory(store, now)
        Surfaces.refresh(ctx)
    }

    /** Morning notification, only when something was saved. */
    fun onMorning(ctx: Context) {
        val count = Store(ctx).pendingDrafts.size
        if (count > 0) Notifs.morning(ctx, count)
    }

    fun record(ctx: Context, prompt: Boolean = false, wentHome: Boolean = false, reset: Boolean = false) {
        Store(ctx).updateSession {
            it.copy(
                prompts = it.prompts + if (prompt) 1 else 0,
                wentHome = it.wentHome + if (wentHome) 1 else 0,
                resets = it.resets + if (reset) 1 else 0,
            )
        }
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

    private fun pruneHistory(store: Store, now: Long) {
        val keep = store.drafts.filter { now - it.createdAt < Timing.KEEP_HISTORY }
        if (keep.size != store.drafts.size) store.drafts = keep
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
