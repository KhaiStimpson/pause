package app.pause.night.ui

import android.Manifest
import android.app.StatusBarManager
import android.app.TimePickerDialog
import android.content.ComponentName
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.pause.night.CustomLine
import app.pause.night.DrinkTile
import app.pause.night.EveningWindow
import app.pause.night.Focus
import app.pause.night.Geo
import app.pause.night.GuardService
import app.pause.night.Lines
import app.pause.night.Place
import app.pause.night.R
import app.pause.night.Store
import java.text.DateFormat
import java.util.Calendar

// ---------------------------------------------------------------------------
// Nudge lines
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinesScreen(version: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var focus by remember { mutableStateOf(store.focus) }
    val custom = remember(version) { store.customLines.filter { it.focus == focus } }
    val disabled = remember(version) { store.disabledLines }
    // A line being edited: an existing custom line, a built-in line (copied on save), or a new one.
    var editing by remember { mutableStateOf<Pair<CustomLine?, String>?>(null) }

    Page(
        top = { TopBar("Nudge lines", onBack) },
        bottom = { PButton("Add a line", { editing = null to "" }, Modifier.fillMaxWidth(), icon = R.drawable.ic_plus) },
    ) {
        Spacer(Modifier.height(6.dp))
        Text("What Pause says during a night", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text("Lines you write come up twice as often as built-in ones. Your note and tonight’s tags add lines too.", style = Type.small)
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Focus.entries.forEach { f -> Chip(f.label, f == focus) { focus = f } }
        }
        Spacer(Modifier.height(22.dp))
        Overline("Yours")
        Spacer(Modifier.height(4.dp))
        Divider()
        if (custom.isEmpty()) {
            ListRow("None yet", "Add one in your own words, like “Sam’s here. Be kind, be brief.”", titleStyle = Type.body)
        }
        custom.forEach { line ->
            ListRow(
                line.text,
                titleStyle = Type.body,
                onClick = { editing = line to line.text },
                trailing = {
                    PSwitch(line.enabled) { on ->
                        store.customLines = store.customLines.map { if (it.id == line.id) it.copy(enabled = on) else it }
                    }
                },
            )
        }
        Spacer(Modifier.height(22.dp))
        Overline("Built-in")
        Spacer(Modifier.height(4.dp))
        Divider()
        Lines.base(focus).forEach { text ->
            ListRow(
                text,
                titleStyle = Type.body,
                onClick = { editing = null to text },
                trailing = {
                    PSwitch(text !in disabled) { on ->
                        store.disabledLines = if (on) store.disabledLines - text else store.disabledLines + text
                    }
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("Editing a built-in line saves your version under Yours and turns the original off.", style = Type.small.copy(color = P.faint))
    }

    editing?.let { (existing, original) ->
        var text by remember(editing) { mutableStateOf(original) }
        val builtIn = existing == null && original.isNotEmpty()
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = P.raised,
            title = { Text(if (existing == null && !builtIn) "New line for ${focus.label.lowercase()}" else "Edit line", style = Type.item) },
            text = {
                Column {
                    Text("Give yourself one thing you can do right now.", style = Type.small)
                    Spacer(Modifier.height(10.dp))
                    Field(text, { text = it }, "Sam’s here. Be kind, be brief.", singleLine = false, bg = P.raised2)
                }
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    val t = text.trim()
                    when {
                        existing != null -> store.customLines = store.customLines.map { if (it.id == existing.id) it.copy(text = t) else it }
                        else -> {
                            store.customLines = store.customLines + CustomLine(System.currentTimeMillis(), focus, t)
                            if (builtIn && t != original) store.disabledLines = store.disabledLines + original
                        }
                    }
                    editing = null
                }) { Text("Save", style = Type.button.copy(color = P.moon)) }
            },
            dismissButton = {
                if (existing != null) {
                    TextButton(onClick = {
                        store.customLines = store.customLines.filter { it.id != existing.id }
                        editing = null
                    }) { Text("Delete", style = Type.button.copy(color = P.dim)) }
                } else {
                    TextButton(onClick = { editing = null }) { Text("Cancel", style = Type.button.copy(color = P.dim)) }
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Nights you didn't plan
// ---------------------------------------------------------------------------

private val dayOrder = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)
private val dayShort = mapOf(
    Calendar.MONDAY to "Mon", Calendar.TUESDAY to "Tue", Calendar.WEDNESDAY to "Wed", Calendar.THURSDAY to "Thu",
    Calendar.FRIDAY to "Fri", Calendar.SATURDAY to "Sat", Calendar.SUNDAY to "Sun",
)

fun clock(minutes: Int): String {
    val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60) }
    return DateFormat.getTimeInstance(DateFormat.SHORT).format(c.time)
}

/** "Thu–Sat, 7:00 PM–2:00 AM" */
fun windowLabel(w: EveningWindow): String {
    val days = dayOrder.filter { it in w.days }
    val idx = days.map { dayOrder.indexOf(it) }
    val contiguous = idx.isNotEmpty() && idx.last() - idx.first() == idx.size - 1
    val dayText = when {
        days.size == 7 -> "every day"
        days.isEmpty() -> "no days"
        contiguous && days.size > 2 -> "${dayShort[days.first()]}–${dayShort[days.last()]}"
        else -> days.joinToString(", ") { dayShort[it]!! }
    }
    return "$dayText, ${clock(w.startMin)}–${clock(w.endMin)}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnplannedScreen(version: Int, onBack: () -> Unit, onTurnOnPrompts: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val window = remember(version) { store.window }
    val places = remember(version) { store.places }
    val promptsOn = remember(version) { GuardService.isEnabled(ctx) }
    val watched = remember(version) { store.rules.isNotEmpty() }
    val hasLocation = remember(version) { Geo.hasLocation(ctx) }
    val hasBackground = remember(version) { Geo.hasBackground(ctx) }
    var naming by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locating by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }

    fun saveHere() {
        locating = true
        locationError = null
        Geo.currentLocation(ctx) { loc ->
            locating = false
            if (loc == null) locationError = "Couldn’t get your location. Check location is on and try again."
            else naming = loc.latitude to loc.longitude
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        Store.bump()
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) saveHere()
    }
    val backgroundPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        Store.bump()
        Geo.register(ctx)
    }

    fun pickTime(current: Int, done: (Int) -> Unit) {
        TimePickerDialog(ctx, { _, h, m -> done(h * 60 + m) }, current / 60, current % 60, android.text.format.DateFormat.is24HourFormat(ctx)).show()
    }

    Page(top = { TopBar("Nights you didn’t plan", onBack) }) {
        Spacer(Modifier.height(6.dp))
        Text("Pause asks. It never starts a night without your tap.", style = Type.h2)
        Spacer(Modifier.height(18.dp))

        // Evening window
        Divider()
        ListRow(
            "Evening window",
            "Inside it, opening an app you chose asks “Out tonight?”",
            onClick = { store.window = window.copy(enabled = !window.enabled) },
            trailing = { PSwitch(window.enabled) { store.window = window.copy(enabled = it) } },
        )
        if (window.enabled) {
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dayOrder.forEach { d ->
                    Chip(dayShort[d]!!, d in window.days) {
                        store.window = window.copy(days = if (d in window.days) window.days - d else window.days + d)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            ListRow("From", clock(window.startMin), onClick = { pickTime(window.startMin) { store.window = store.window.copy(startMin = it) } })
            ListRow("Until", clock(window.endMin) + if (window.endMin <= window.startMin) " the next day" else "",
                onClick = { pickTime(window.endMin) { store.window = store.window.copy(endMin = it) } })
            if (!watched || !promptsOn) {
                Spacer(Modifier.height(12.dp))
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_alert), null, tint = P.warn, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (!watched) "No apps chosen yet" else "App prompts are off", style = Type.item)
                            Text(
                                if (!watched) "The window asks when you open an app you chose."
                                else "The window uses the same accessibility service as app prompts.",
                                style = Type.small,
                            )
                        }
                        if (watched) {
                            Text("Turn on", style = Type.button.copy(color = P.moon, fontSize = Type.small.fontSize),
                                modifier = Modifier.clickable(onClick = onTurnOnPrompts).padding(8.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("“Not tonight” stops the question until the next window.", style = Type.small.copy(color = P.faint))
        }

        // Places
        Spacer(Modifier.height(30.dp))
        Text("Places", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text(
            "Save the area around your usual pubs or a friend’s flat. Arriving at one inside the evening window sends “Out tonight?”. " +
                "This runs on your phone and keeps no location history, only the places you save.",
            style = Type.small,
        )
        Spacer(Modifier.height(12.dp))
        Divider()
        places.forEach { p ->
            ListRow(
                p.name,
                "Within ${p.radiusM.toInt()} m",
                trailing = {
                    Text("Remove", style = Type.button.copy(color = P.dim, fontSize = Type.small.fontSize),
                        modifier = Modifier.clickable {
                            Geo.remove(ctx, p)
                            store.places = store.places.filter { it.id != p.id }
                        }.padding(8.dp))
                },
            )
        }
        Spacer(Modifier.height(12.dp))
        PButton(
            if (locating) "Finding you…" else "Save where I am now",
            {
                if (hasLocation) saveHere()
                else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            Modifier.fillMaxWidth(), Style.Quiet, enabled = !locating,
        )
        locationError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = Type.small.copy(color = P.warn))
        }
        if (places.isNotEmpty() && !hasBackground) {
            Spacer(Modifier.height(12.dp))
            Card {
                Column {
                    Text("Allow location all the time", style = Type.item)
                    Spacer(Modifier.height(4.dp))
                    Text("Places only work with Pause closed if location is set to “Allow all the time”. You can skip this: the evening window and +1 drink work without it.", style = Type.small)
                    Spacer(Modifier.height(12.dp))
                    PButton("Allow", { backgroundPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }, Modifier.fillMaxWidth(), Style.Quiet, height = 46.dp)
                }
            }
        }

        // First drink
        Spacer(Modifier.height(30.dp))
        Text("First drink", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text("Tapping +1 drink on the widget or the +1 drink tile starts a night if none is running, with your last focus and apps.", style = Type.small)
        if (Build.VERSION.SDK_INT >= 33) {
            Spacer(Modifier.height(12.dp))
            PButton("Add the +1 drink tile", {
                ctx.getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(ctx, DrinkTile::class.java), "+1 drink",
                    AndroidIcon.createWithResource(ctx, R.drawable.ic_plus), ctx.mainExecutor,
                ) { }
            }, Modifier.fillMaxWidth(), Style.Quiet)
        }
    }

    naming?.let { (lat, lng) ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = null },
            containerColor = P.raised,
            title = { Text("Name this place", style = Type.item) },
            text = {
                Column {
                    Text("Pause asks “Out tonight?” when you arrive within 300 m, inside your evening window.", style = Type.small)
                    Spacer(Modifier.height(10.dp))
                    Field(name, { name = it }, "The Crown, Sam’s flat…", bg = P.raised2)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    store.places = store.places + Place(System.currentTimeMillis() % Int.MAX_VALUE, name.trim(), lat, lng)
                    Geo.register(ctx)
                    naming = null
                }) { Text("Save", style = Type.button.copy(color = P.moon)) }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel", style = Type.button.copy(color = P.dim)) } },
        )
    }
}
