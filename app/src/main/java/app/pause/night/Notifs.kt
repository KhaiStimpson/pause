package app.pause.night

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.text.DateFormat
import java.util.Date

object Notifs {
    const val ID_NUDGE = 1
    const val ID_ONGOING = 2
    const val ID_WARN = 3
    const val ID_MORNING = 4
    const val ID_ASK = 5

    private const val CH_NUDGES = "nudges"
    private const val CH_NIGHT = "night"
    private const val CH_MORNING = "morning"
    private const val CH_ASK = "ask"

    private const val MOON = 0xFFC8C2F5.toInt()

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_NUDGES, "Check-ins", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders about your focus during a night"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(CH_NIGHT, "Night on", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while a night is on, with +1 drink and +1 water"
                setShowBadge(false)
            },
            NotificationChannel(CH_MORNING, "Morning", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Messages you saved to sleep on"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(CH_ASK, "Out tonight?", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Asks whether to start a night when you arrive at a saved place"
            },
        ))
    }

    fun time(at: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))

    fun broadcast(ctx: Context, action: String) = PendingIntent.getBroadcast(
        ctx, action.hashCode(), Intent(ctx, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun openApp(ctx: Context, screen: String? = null, checkIn: Boolean = false): PendingIntent = PendingIntent.getActivity(
        ctx, (screen ?: "home").hashCode() + if (checkIn) 1 else 0,
        Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            screen?.let { putExtra(MainActivity.EXTRA_SCREEN, it) }
            if (checkIn) putExtra(MainActivity.EXTRA_CHECK_IN, true)
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun builder(ctx: Context, channel: String) = Notification.Builder(ctx, channel)
        .setSmallIcon(R.drawable.ic_pause)
        .setColor(MOON)

    private fun action(title: String, intent: PendingIntent) =
        Notification.Action.Builder(null, title, intent).build()

    private fun post(ctx: Context, id: Int, n: Notification) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        try { nm.notify(id, n) } catch (_: SecurityException) { }
    }

    fun cancel(ctx: Context, id: Int) = ctx.getSystemService(NotificationManager::class.java).cancel(id)

    /** A line nudge. The lock screen only ever shows "Quick check-in". */
    fun nudge(ctx: Context, line: String) {
        val public = builder(ctx, CH_NUDGES).setContentTitle("Quick check-in").build()
        val n = builder(ctx, CH_NUDGES)
            .setContentTitle("Quick check-in")
            .setContentText(line)
            .setStyle(Notification.BigTextStyle().bigText(line))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .setDeleteIntent(broadcast(ctx, Night.ACTION_NUDGE_SWIPED))
            .addAction(action("Snooze 15 min", broadcast(ctx, Night.ACTION_SNOOZE)))
            .addAction(action("I need a reset", openApp(ctx, MainActivity.SCREEN_RESET)))
            .build()
        post(ctx, ID_NUDGE, n)
    }

    /** A nudge that asks instead of telling. Answers go on the morning timeline. */
    fun checkIn(ctx: Context) {
        val public = builder(ctx, CH_NUDGES).setContentTitle("Quick check-in").build()
        val n = builder(ctx, CH_NUDGES)
            .setContentTitle(Lines.CHECK_IN)
            .setContentText("Tap an answer. It only goes on your morning timeline.")
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .setDeleteIntent(broadcast(ctx, Night.ACTION_CHECKIN_SWIPED))
            .addAction(action(Night.ANSWER_GOOD, broadcast(ctx, Night.ACTION_GOOD)))
            .addAction(action(Night.ANSWER_LOOSE, broadcast(ctx, Night.ACTION_LOOSE)))
            .addAction(action(Night.ANSWER_RESET, openApp(ctx, MainActivity.SCREEN_RESET, checkIn = true)))
            .build()
        post(ctx, ID_NUDGE, n)
    }

    /**
     * Quiet notification that stays up while a night is on. +1 drink and +1 water never open the
     * app, and the counts are never shown during the night. Undo takes the reset action's place
     * for 10 seconds after a tap.
     */
    fun ongoing(ctx: Context, s: Session) {
        val store = Store(ctx)
        val promptsOff = store.rules.isNotEmpty() && !GuardService.isEnabled(ctx)
        val undo = System.currentTimeMillis() < s.undoUntil
        val lastLogged = if (undo) store.eventsFor(s.id).lastOrNull { it.kind == EventKind.DRINK || it.kind == EventKind.WATER } else null
        val text = when {
            lastLogged != null -> (if (lastLogged.kind == EventKind.WATER) "Water" else "Drink") + " logged. Undo if that was a double tap."
            promptsOff -> "App prompts are off. Tap to turn them on."
            else -> s.focus.label
        }
        val n = builder(ctx, CH_NIGHT)
            .setContentTitle("Night on · ends ${time(s.endsAt)}")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(ctx, if (promptsOff) MainActivity.SCREEN_READY else null))
            .addAction(action("+1 drink", broadcast(ctx, Night.ACTION_DRINK)))
            .addAction(action("+1 water", broadcast(ctx, Night.ACTION_WATER)))
            .addAction(
                if (undo) action("Undo", broadcast(ctx, Night.ACTION_UNDO))
                else action("I need a reset", openApp(ctx, MainActivity.SCREEN_RESET))
            )
            .build()
        post(ctx, ID_ONGOING, n)
    }

    fun endWarning(ctx: Context, s: Session) {
        val n = builder(ctx, CH_NUDGES)
            .setContentTitle("Night ends at ${time(s.endsAt)}")
            .setContentText("Pause stops in 15 minutes. Still out?")
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(action("Add an hour", broadcast(ctx, Night.ACTION_ADD_HOUR)))
            .addAction(action("End now", broadcast(ctx, Night.ACTION_END_NOW)))
            .build()
        post(ctx, ID_WARN, n)
    }

    /** Arrived at a saved place inside the evening window. Never starts a night by itself. */
    fun askOutTonight(ctx: Context, placeName: String) {
        val n = builder(ctx, CH_ASK)
            .setContentTitle("Out tonight?")
            .setContentText("You’re near $placeName. Start a night with your last focus and apps?")
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(action("Start night", broadcast(ctx, Night.ACTION_START_FROM_ASK)))
            .addAction(action("Not tonight", broadcast(ctx, Night.ACTION_NOT_TONIGHT)))
            .build()
        post(ctx, ID_ASK, n)
    }

    /** Never includes the message itself, even when unlocked. */
    fun morning(ctx: Context, count: Int) {
        val text = if (count == 1) "You saved 1 message last night." else "You saved $count messages last night."
        val n = builder(ctx, CH_MORNING)
            .setContentTitle("Morning")
            .setContentText(text)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, MainActivity.SCREEN_MORNING))
            .addAction(action(if (count == 1) "Read it" else "Read them", openApp(ctx, MainActivity.SCREEN_MORNING)))
            .addAction(action(if (count == 1) "Delete it" else "Delete them", broadcast(ctx, Night.ACTION_DELETE_DRAFTS)))
            .build()
        post(ctx, ID_MORNING, n)
    }
}
