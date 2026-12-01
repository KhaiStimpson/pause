package app.pause.night

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Notifs.createChannels(ctx)
        when (intent.action) {
            Night.ACTION_NUDGE -> Night.onNudge(ctx)
            Night.ACTION_WARN -> Night.onWarn(ctx)
            Night.ACTION_END, Night.ACTION_END_NOW -> Night.end(ctx)
            Night.ACTION_SNOOZE -> Night.snooze(ctx)
            Night.ACTION_ADD_HOUR -> Night.addHour(ctx)
            Night.ACTION_MORNING -> Night.onMorning(ctx)
            Night.ACTION_START -> Night.start(ctx)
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
        Night.restore(ctx)
    }
}
