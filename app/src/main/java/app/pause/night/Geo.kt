package app.pause.night

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal

/**
 * Places: arriving at one inside the evening window asks "Out tonight?". Uses the platform
 * LocationManager proximity alerts, which run on the phone. No location history is kept: only
 * the places you saved.
 */
object Geo {
    const val ACTION_PLACE = "app.pause.night.PLACE"
    const val EXTRA_NAME = "name"

    fun hasLocation(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Proximity alerts only fire with the app closed when location is allowed all the time. */
    fun hasBackground(ctx: Context) =
        hasLocation(ctx) && ctx.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun intent(ctx: Context, place: Place): PendingIntent = PendingIntent.getBroadcast(
        ctx, place.id.toInt(),
        Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_PLACE).putExtra(EXTRA_NAME, place.name),
        // Mutable: the system adds KEY_PROXIMITY_ENTERING.
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Re-registers every saved place. Proximity alerts don't survive a reboot. */
    fun register(ctx: Context) {
        if (!hasLocation(ctx)) return
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return
        Store(ctx).places.forEach { p ->
            val pi = intent(ctx, p)
            runCatching { lm.removeProximityAlert(pi) }
            try { lm.addProximityAlert(p.lat, p.lng, p.radiusM, -1, pi) } catch (_: SecurityException) { } catch (_: IllegalArgumentException) { }
        }
    }

    fun remove(ctx: Context, place: Place) {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return
        runCatching { lm.removeProximityAlert(intent(ctx, place)) }
    }

    /** One fix for "Save where I am now". */
    fun currentLocation(ctx: Context, done: (Location?) -> Unit) {
        val lm = ctx.getSystemService(LocationManager::class.java)
        if (lm == null || !hasLocation(ctx)) { done(null); return }
        try {
            val provider = when {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> { done(null); return }
            }
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, CancellationSignal(), ctx.mainExecutor) { loc ->
                    done(loc ?: lm.getLastKnownLocation(provider))
                }
            } else {
                done(lm.getLastKnownLocation(provider))
            }
        } catch (_: SecurityException) {
            done(null)
        }
    }
}
