package app.pause.night

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews

/** Places outside the app that show the night: the Quick Settings tile and the widget. */
object Surfaces {
    fun refresh(ctx: Context) {
        runCatching { TileService.requestListeningState(ctx, ComponentName(ctx, PauseTile::class.java)) }
        runCatching { TileService.requestListeningState(ctx, ComponentName(ctx, DrinkTile::class.java)) }
        PauseWidget.update(ctx)
    }
}

/** First drink: one tap logs a drink, and starts a night if none is running. Never opens the app. */
class DrinkTile : TileService() {
    override fun onStartListening() = update()

    private fun update() {
        val tile = qsTile ?: return
        val s = Store(this).session
        val undo = s != null && System.currentTimeMillis() < s.undoUntil
        tile.state = if (s != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "+1 drink"
        tile.subtitle = when {
            undo -> "Logged"
            s != null -> "Night on"
            else -> "Starts a night"
        }
        tile.updateTile()
    }

    override fun onClick() {
        Night.logDrink(this)
        update()
    }
}

class PauseTile : TileService() {
    override fun onStartListening() = update()

    private fun update() {
        val tile = qsTile ?: return
        val store = Store(this)
        val s = store.session
        tile.state = if (s != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (s != null) "Night on" else "Start night"
        tile.subtitle = if (s != null) "ends ${Notifs.time(s.endsAt)}" else store.focus.label
        tile.updateTile()
    }

    override fun onClick() {
        if (Night.isOn(this)) {
            val pi = Notifs.openApp(this)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
                startActivityAndCollapse(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } else {
            Notifs.createChannels(this)
            Night.start(this)
            update()
        }
    }
}

class PauseWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = update(ctx)

    companion object {
        fun update(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, PauseWidget::class.java))
            if (ids.isEmpty()) return
            val store = Store(ctx)
            val s = store.session
            val views = RemoteViews(ctx.packageName, R.layout.widget)
            val open = Notifs.openApp(ctx)
            // +1 drink and +1 water never open the app. +1 drink with no night running starts one.
            views.setOnClickPendingIntent(R.id.widget_drink, Notifs.broadcast(ctx, Night.ACTION_DRINK))
            views.setOnClickPendingIntent(R.id.widget_water, Notifs.broadcast(ctx, Night.ACTION_WATER))
            if (s == null) {
                val apps = store.rules.size
                views.setTextViewText(R.id.widget_title, "Going out?")
                views.setTextViewText(R.id.widget_subtitle,
                    store.focus.label + if (apps > 0) " · $apps app${if (apps == 1) "" else "s"}" else "")
                views.setTextViewText(R.id.widget_button, "Start")
                views.setViewVisibility(R.id.widget_water, android.view.View.GONE)
                views.setOnClickPendingIntent(R.id.widget_button, Notifs.broadcast(ctx, Night.ACTION_START))
            } else {
                val undo = System.currentTimeMillis() < s.undoUntil
                views.setTextViewText(R.id.widget_title, if (undo) "Logged" else "Night on")
                views.setTextViewText(R.id.widget_subtitle, "ends ${Notifs.time(s.endsAt)}")
                views.setViewVisibility(R.id.widget_water, android.view.View.VISIBLE)
                if (undo) {
                    views.setTextViewText(R.id.widget_button, "Undo")
                    views.setOnClickPendingIntent(R.id.widget_button, Notifs.broadcast(ctx, Night.ACTION_UNDO))
                } else {
                    views.setTextViewText(R.id.widget_button, "Open")
                    views.setOnClickPendingIntent(R.id.widget_button, open)
                }
            }
            views.setOnClickPendingIntent(R.id.widget_root, open)
            mgr.updateAppWidget(ids, views)
        }
    }
}
