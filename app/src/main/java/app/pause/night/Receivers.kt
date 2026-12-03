package app.pause.night

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.LocationManager

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Notifs.createChannels(ctx)
        // Starting or ending a night swaps the wallpaper on a background thread; keep the process
        // alive until that's done.
        val pending = goAsync()
        handle(ctx, intent)
        NightWallpaper.afterQueued { pending.finish() }
    }

    private fun handle(ctx: Context, intent: Intent) {
        when (intent.action) {
            Night.ACTION_NUDGE -> Night.onNudge(ctx)
            Night.ACTION_WARN -> Night.onWarn(ctx)
            Night.ACTION_END, Night.ACTION_END_NOW -> Night.end(ctx)
            Night.ACTION_SNOOZE -> Night.snooze(ctx)
            Night.ACTION_ADD_HOUR -> Night.addHour(ctx)
            Night.ACTION_MORNING -> Night.onMorning(ctx)
            Night.ACTION_START, Night.ACTION_START_FROM_ASK -> Night.start(ctx)
            Night.ACTION_NOT_TONIGHT -> Night.notTonight(ctx)
            Night.ACTION_DRINK -> Night.logDrink(ctx)
            Night.ACTION_WATER -> Night.logWater(ctx)
            Night.ACTION_UNDO -> Night.undo(ctx)
            Night.ACTION_UNDO_EXPIRED -> Night.undoExpired(ctx)
            Night.ACTION_GOOD -> Night.answer(ctx, Night.ANSWER_GOOD)
            Night.ACTION_LOOSE -> Night.answer(ctx, Night.ANSWER_LOOSE)
            Night.ACTION_NUDGE_SWIPED -> Night.nudgeSwiped(ctx, wasCheckIn = false)
            Night.ACTION_CHECKIN_SWIPED -> Night.nudgeSwiped(ctx, wasCheckIn = true)
            Geo.ACTION_PLACE -> {
                if (intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false)) {
                    Night.arrivedAt(ctx, intent.getStringExtra(Geo.EXTRA_NAME) ?: "a saved place")
                }
            }
            Night.ACTION_DELETE_DRAFTS -> {
                val store = Store(ctx)
                store.drafts = store.drafts.filter { it.kept }
                Notifs.cancel(ctx, Notifs.ID_MORNING)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Notifs.createChannels(ctx)
        val pending = goAsync()
        Night.restore(ctx)
        NightWallpaper.afterQueued { pending.finish() }
    }
}
