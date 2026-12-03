package app.pause.night.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pause.night.AppRule
import app.pause.night.Draft
import app.pause.night.Focus
import app.pause.night.Geo
import app.pause.night.GuardService
import app.pause.night.Tag
import app.pause.night.Timeline
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import app.pause.night.Lines
import app.pause.night.Night
import app.pause.night.NightWallpaper
import app.pause.night.Notifs
import app.pause.night.R
import app.pause.night.Session
import app.pause.night.Store
import app.pause.night.Summary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------
// Layout
// ---------------------------------------------------------------------------

@Composable
fun Page(
    top: @Composable () -> Unit,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        top()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            content()
            Spacer(Modifier.height(16.dp))
        }
        if (bottom != null) Column(Modifier.padding(top = 8.dp, bottom = 18.dp)) { bottom() }
    }
}

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

data class AppInfo(val pkg: String, val label: String, val icon: ImageBitmap? = null)

suspend fun loadApps(ctx: Context): List<AppInfo> = withContext(Dispatchers.IO) {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .distinctBy { it.activityInfo.packageName }
        .map {
            val icon = runCatching { it.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString(), icon)
        }
        .sortedBy { it.label.lowercase() }
}

/** Apps that are common regrets after a few drinks, not just social media. */
private val oftenRegretted = setOf(
    "com.instagram.android", "com.whatsapp", "com.facebook.orca", "com.facebook.katana",
    "com.snapchat.android", "com.zhiliaoapp.musically", "com.twitter.android",
    "com.google.android.apps.messaging", "com.google.android.dialer", "com.samsung.android.dialer",
    "com.samsung.android.messaging", "com.google.android.gm", "com.microsoft.office.outlook",
    "com.tinder", "co.hinge.app", "com.bumble.app",
    "com.ubercab.eats", "com.dd.doordash", "com.deliveroo.orderapp", "com.grubhub.android",
    "com.amazon.mShop.android.shopping", "com.paypal.android.p2pmobile", "com.venmo",
)

data class Readiness(
    val notifications: Boolean,
    val battery: Boolean,
    val prompts: Boolean,
    val wantsPrompts: Boolean,
    val testAt: Long,
    val exact: Boolean,
    val hasPlaces: Boolean,
    val backgroundLocation: Boolean,
    val window: Boolean,
    val liveUpdates: Boolean,
) {
    val ok get() = notifications && (!wantsPrompts || prompts)
}

fun readiness(ctx: Context): Readiness {
    val store = Store(ctx)
    val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
    val pm = ctx.getSystemService(PowerManager::class.java)
    return Readiness(
        notifications = nm.areNotificationsEnabled(),
        battery = pm.isIgnoringBatteryOptimizations(ctx.packageName),
        prompts = GuardService.isEnabled(ctx),
        // The home banner and unlock card run on the same accessibility service as app prompts.
        wantsPrompts = store.rules.isNotEmpty() || store.homeBanner || store.unlockCard,
        testAt = store.testNudgeAt,
        exact = Night.exactAllowed(ctx),
        hasPlaces = store.places.isNotEmpty(),
        backgroundLocation = Geo.hasBackground(ctx),
        window = store.window.enabled,
        liveUpdates = Notifs.liveUpdatesAllowed(ctx),
    )
}

/** Names the brand only for phones known to stop background apps aggressively. */
private fun batteryWarning(): String {
    val maker = Build.MANUFACTURER.lowercase()
    val aggressive = listOf("samsung", "xiaomi", "redmi", "poco", "oneplus", "oppo", "realme", "vivo", "huawei", "honor", "motorola")
    val name = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    return if (aggressive.any { maker.contains(it) }) "$name phones often stop apps in the background" else "Your phone may delay check-ins to save battery"
}

fun duration(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

/** Opens the ride app or maps to the saved address. Returns false if neither is set up. */
fun getHome(ctx: Context): Boolean {
    val store = Store(ctx)
    if (store.rideApp.isNotBlank()) {
        ctx.packageManager.getLaunchIntentForPackage(store.rideApp)?.let {
            ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
        }
    }
    if (store.homeAddress.isNotBlank()) {
        val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(store.homeAddress))
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
    return false
}

fun callContact(ctx: Context) {
    val phone = Store(ctx).contactPhone
    if (phone.isBlank()) return
    ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun rememberNow(periodMs: Long = 1000): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(periodMs) }
    }
    return now
}

// ---------------------------------------------------------------------------
// Home / setup
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    version: Int,
    onApps: () -> Unit,
    onSettings: () -> Unit,
    onStart: () -> Unit,
    onTestNudge: () -> Unit,
    onMorning: () -> Unit,
    onLines: () -> Unit,
    testSent: Boolean,
) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var focus by remember(version) { mutableStateOf(store.focus) }
    var note by remember { mutableStateOf(store.note) }
    var tags by remember(version) { mutableStateOf(store.tags) }
    val rules = remember(version) { store.rules }
    val pending = remember(version) { store.pendingDrafts.size }
    val own = remember(version) { store.customLines.count { it.focus == focus && it.enabled } }

    Page(
        top = {
            BrandBar {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onSettings), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_settings), "Settings", tint = P.dim, modifier = Modifier.size(22.dp))
                }
            }
        },
        bottom = {
            PButton("Start night", onStart, Modifier.fillMaxWidth())
            Text(
                if (testSent) "Sent. Lock your phone to check how it looks." else "Send a test nudge",
                style = Type.small.copy(color = if (testSent) P.moon else P.dim),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onTestNudge).padding(top = 14.dp, bottom = 4.dp),
            )
        },
    ) {
        Spacer(Modifier.height(10.dp))
        Text("Tonight, I want to…", style = Type.h1)
        Spacer(Modifier.height(20.dp))
        Divider()
        Focus.entries.forEach { f ->
            ListRow(
                title = f.label,
                onClick = { focus = f; store.focus = f },
                trailing = { Radio(focus == f) },
            )
        }
        Spacer(Modifier.height(24.dp))
        Overline("Note to self")
        Spacer(Modifier.height(10.dp))
        NoteField(note, { note = it; store.note = it }, "Something you want to remember tonight")
        Spacer(Modifier.height(24.dp))
        Overline("Tonight I’m out… (optional)")
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag.entries.forEach { t ->
                Chip(t.label, t in tags) {
                    tags = if (t in tags) tags - t else tags + t
                    store.tags = tags
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Divider()
        ListRow(
            title = "Nudge lines",
            subtitle = if (own == 0) "Built-in lines for ${focus.label.lowercase()}" else "$own of yours, plus built-in lines",
            onClick = onLines,
            trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) },
        )
        ListRow(
            title = "Apps to think twice about",
            subtitle = if (rules.isEmpty()) "None yet" else rules.joinToString(", ") { it.label },
            onClick = onApps,
            trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) },
        )
        if (pending > 0) {
            ListRow(
                title = if (pending == 1) "1 saved message" else "$pending saved messages",
                subtitle = "From last night. Decide what to do with it.",
                onClick = onMorning,
                trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// App picker
// ---------------------------------------------------------------------------

@Composable
fun AppsScreen(version: Int, onBack: () -> Unit, onTurnOnPrompts: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val rules = remember(version) { store.rules }
    val apps by produceState(emptyList<AppInfo>()) { value = loadApps(ctx) }
    var editing by remember { mutableStateOf<AppRule?>(null) }
    val promptsOn = remember(version) { GuardService.isEnabled(ctx) }

    val icons = apps.associate { it.pkg to it.icon }
    val selected = rules.map { it.pkg }.toSet()
    val suggested = apps.filter { it.pkg in oftenRegretted && it.pkg !in selected }
    val rest = apps.filter { it.pkg !in oftenRegretted && it.pkg !in selected }

    fun toggle(app: AppInfo, on: Boolean) {
        store.rules = if (on) store.rules + AppRule(app.pkg, app.label, null) else store.rules.filter { it.pkg != app.pkg }
    }

    Page(top = { TopBar("Apps", onBack) }) {
        Spacer(Modifier.height(6.dp))
        Text("Ask me before I open…", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text("Tap an app you’ve chosen to change what Pause says.", style = Type.small)
        if (rules.isNotEmpty() && !promptsOn) {
            Spacer(Modifier.height(16.dp))
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_alert), null, tint = P.warn, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("App prompts are off", style = Type.item)
                        Text("Pause can’t ask you until they’re on.", style = Type.small)
                    }
                    Text("Turn on", style = Type.button.copy(color = P.moon, fontSize = Type.small.fontSize),
                        modifier = Modifier.clickable(onClick = onTurnOnPrompts).padding(8.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Divider()
        rules.forEach { r ->
            ListRow(
                title = r.label,
                subtitle = (r.line ?: Lines.DEFAULT_LINE) + when {
                    r.hold -> " · Light prompt"
                    r.phrase != null -> " · Type “${r.phrase}”"
                    else -> ""
                },
                onClick = { editing = r },
                leading = { AppTile(r.label, icons[r.pkg]) },
                trailing = { PSwitch(true) { toggle(AppInfo(r.pkg, r.label), false) } },
            )
        }
        if (suggested.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            Overline("Often regretted")
            Spacer(Modifier.height(4.dp))
            suggested.forEach { a ->
                ListRow(a.label, onClick = { toggle(a, true) }, leading = { AppTile(a.label, a.icon) }, trailing = { PSwitch(false) { toggle(a, true) } })
            }
        }
        if (rest.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            Overline("All apps")
            Spacer(Modifier.height(4.dp))
            rest.forEach { a ->
                ListRow(a.label, onClick = { toggle(a, true) }, leading = { AppTile(a.label, a.icon) }, trailing = { PSwitch(false) { toggle(a, true) } })
            }
        }
        if (apps.isEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("Loading your apps…", style = Type.small)
        }
    }

    editing?.let { rule ->
        var text by remember(rule) { mutableStateOf(rule.line ?: "") }
        var phrase by remember(rule) { mutableStateOf(rule.phrase ?: "") }
        var hold by remember(rule) { mutableStateOf(rule.hold) }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = P.raised,
            title = { Text("Before ${rule.label}", style = Type.item) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Shown under “What did you open ${rule.label} for?”", style = Type.small)
                    Spacer(Modifier.height(8.dp))
                    Field(text, { text = it }, "If it’s that DM, give it till morning.", singleLine = false, bg = P.raised2)
                    Spacer(Modifier.height(16.dp))
                    Text("Phrase to type back (optional)", style = Type.small)
                    Spacer(Modifier.height(8.dp))
                    Field(phrase, { phrase = it }, "Sam can wait till morning", bg = P.raised2)
                    Spacer(Modifier.height(4.dp))
                    Text("Empty uses a different phrase each time. Later in the night, phrases get longer.", style = Type.small.copy(color = P.faint))
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.clickable { hold = !hold }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Light prompt", style = Type.item)
                            Text("Hold for 1.5 seconds instead of typing", style = Type.small)
                        }
                        PSwitch(hold) { hold = it }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.rules = store.rules.map {
                        if (it.pkg == rule.pkg) it.copy(line = text.trim().ifBlank { null }, phrase = phrase.trim().ifBlank { null }, hold = hold) else it
                    }
                    editing = null
                }) { Text("Save", style = Type.button.copy(color = P.moon)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    store.rules = store.rules.map { if (it.pkg == rule.pkg) it.copy(line = null, phrase = null, hold = false) else it }
                    editing = null
                }) { Text("Use defaults", style = Type.button.copy(color = P.dim)) }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Ready check and disclosure
// ---------------------------------------------------------------------------

@Composable
fun ReadyScreen(
    version: Int,
    startAfter: Boolean,
    onBack: () -> Unit,
    onAllowNotifications: () -> Unit,
    onTurnOnPrompts: () -> Unit,
    onPlaces: () -> Unit,
    onTestNudge: () -> Unit,
    onDone: () -> Unit,
) {
    val ctx = LocalContext.current
    val r = remember(version) { readiness(ctx) }

    Page(
        top = { TopBar("Ready check", onBack) },
        bottom = { PButton(if (startAfter) "Start night" else "Done", onDone, Modifier.fillMaxWidth()) },
    ) {
        Spacer(Modifier.height(6.dp))
        Text("Can Pause reach you tonight?", style = Type.h2)
        Spacer(Modifier.height(16.dp))
        Divider()
        CheckRow(r.notifications, "Notifications",
            if (r.notifications) "Allowed" else "Check-ins can’t show until you allow them",
            if (r.notifications) null else "Allow", onAllowNotifications)
        CheckRow(r.battery, "Battery saver",
            if (r.battery) "Pause can run in the background"
            else batteryWarning(),
            if (r.battery) null else "Fix",
            onAction = {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)))
                }
            },
            warn = true,
        )
        CheckRow(r.prompts || !r.wantsPrompts, "App prompts",
            when {
                !r.wantsPrompts -> "No apps chosen"
                r.prompts -> "Accessibility service on"
                Store(ctx).rules.isEmpty() -> "Turn on for the home screen banner"
                else -> "Turn on so Pause can ask before your apps"
            },
            if (r.wantsPrompts && !r.prompts) "Turn on" else null, onTurnOnPrompts)
        if (Build.VERSION.SDK_INT >= 36) {
            CheckRow(r.liveUpdates, "Live update",
                if (r.liveUpdates) "Your focus stays pinned on the lock screen and status bar"
                else "Turn on so your focus stays pinned at the top of the lock screen",
                if (r.liveUpdates) null else "Turn on",
                onAction = {
                    runCatching {
                        ctx.startActivity(Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                    }
                },
            )
        }
        CheckRow(r.exact, "On-time check-ins",
            if (r.exact) "Check-ins and the end of the night arrive on time" else "Optional. Without it, check-ins can be a few minutes late",
            if (r.exact) null else "Allow",
            onAction = {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)))
                }
            },
            neutral = true,
        )
        CheckRow(r.testAt > 0, "Test nudge",
            if (r.testAt > 0) "Sent at ${Notifs.time(r.testAt)}. Check it showed on the lock screen." else "Send one and lock your phone to see it",
            if (r.testAt > 0) "Again" else "Send", onTestNudge, neutral = r.testAt == 0L)
        if (r.hasPlaces) {
            CheckRow(r.backgroundLocation, "Places",
                if (r.backgroundLocation) "Pause can notice when you arrive at a saved place"
                else "Optional. Needs location “Allow all the time”. Skip it and use the evening window and +1 drink.",
                if (r.backgroundLocation) null else "Allow", onPlaces, neutral = true)
        }
        Spacer(Modifier.height(18.dp))
        Card {
            Column {
                Text("What Pause can see", style = Type.item)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (r.window) "Which app is open, only during a night or inside your evening window. Never what’s on the screen or what you type in other apps. Nothing leaves your phone."
                    else "Which app is open, only during a night. Never what’s on the screen or what you type in other apps. Nothing leaves your phone.",
                    style = Type.small,
                )
            }
        }
    }
}

@Composable
private fun CheckRow(
    ok: Boolean,
    title: String,
    subtitle: String,
    action: String?,
    onAction: () -> Unit,
    warn: Boolean = false,
    neutral: Boolean = false,
) {
    ListRow(
        title = title,
        subtitle = subtitle,
        onClick = if (action != null) onAction else null,
        leading = {
            val (icon, tint) = when {
                ok -> R.drawable.ic_check to P.moon
                neutral -> R.drawable.ic_plus to P.dim
                else -> R.drawable.ic_alert to if (warn) P.warn else P.warn
            }
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(22.dp))
        },
        trailing = action?.let { { Text(it, style = Type.button.copy(color = P.moon, fontSize = Type.small.fontSize)) } },
    )
}

@Composable
fun DisclosureScreen(onBack: () -> Unit, onOpenSettings: () -> Unit) {
    Page(
        top = { TopBar("App prompts", onBack) },
        bottom = {
            PButton("Open accessibility settings", onOpenSettings, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            PButton("Not now", onBack, Modifier.fillMaxWidth(), style = Style.Outline)
        },
    ) {
        Spacer(Modifier.height(6.dp))
        Text("Let Pause ask before your apps open", style = Type.h2)
        Spacer(Modifier.height(12.dp))
        Text(
            "Pause uses Android’s accessibility service to notice when an app you chose opens during a night. That’s how it can show the prompt before you use it. If you set an evening window, it also notices inside that window, so it can ask “Out tonight?” on nights you didn’t plan. During a night it also shows your focus over your home screen, and with the unlock card on, when you unlock the phone.",
            style = Type.bodyDim,
        )
        Spacer(Modifier.height(18.dp))
        Card {
            Column {
                Text("What Pause can see", style = Type.item)
                Spacer(Modifier.height(6.dp))
                Bullet("The name of the app that’s open")
                Bullet("Only while a night is on, or inside your evening window")
                Bullet("The phrase you type into Pause’s prompt, kept on the phone for the morning")
                Bullet("When your home screen is in front, for the banner")
                Bullet("When the screen turns off and when you unlock, for the unlock card")
                Spacer(Modifier.height(10.dp))
                Text("What Pause never sees", style = Type.item)
                Spacer(Modifier.height(6.dp))
                Bullet("What’s on your screen")
                Bullet("What you type in other apps, including passwords")
                Bullet("Nothing is sent anywhere. Pause has no internet access.")
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("In the next screen, tap Pause app prompts, then turn it on. You can turn it off there at any time.", style = Type.small)
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text("–", style = Type.small, modifier = Modifier.width(16.dp))
        Text(text, style = Type.small.copy(color = P.text))
    }
}

// ---------------------------------------------------------------------------
// Active night
// ---------------------------------------------------------------------------

@Composable
fun ActiveScreen(
    session: Session,
    version: Int,
    onReset: () -> Unit,
    onSleepOnIt: () -> Unit,
    onGetHome: () -> Unit,
    onEnd: () -> Unit,
    onFixPrompts: () -> Unit,
) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val promptsOff = remember(version) { Store(ctx).rules.isNotEmpty() && !GuardService.isEnabled(ctx) }
    val nightFill = (now - session.startedAt).toFloat() / (session.endsAt - session.startedAt).coerceAtLeast(1)
    val nudgeFill = (now - session.lastNudgeAt).toFloat() / (session.nextNudgeAt - session.lastNudgeAt).coerceAtLeast(1)
    val toNext = ((session.nextNudgeAt - now) / 60_000 + 1).coerceAtLeast(1)
    // The end alarm can be late on some phones; the night still ends on time.
    LaunchedEffect(now >= session.endsAt) { if (now >= session.endsAt) Night.end(ctx) }

    Page(
        top = {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                PauseGlyph()
                Spacer(Modifier.width(10.dp))
                Text("Night on", style = Type.bar.copy(color = P.moon, fontWeight = Type.item.fontWeight))
                Spacer(Modifier.weight(1f))
                Text("ends ${Notifs.time(session.endsAt)}", style = Type.bar)
            }
        },
        bottom = {
            PButton("I need a reset", onReset, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PButton("Get home", onGetHome, Modifier.weight(1f), Style.Quiet, R.drawable.ic_home)
                PButton("Sleep on it", onSleepOnIt, Modifier.weight(1f), Style.Quiet, R.drawable.ic_pen)
            }
            Spacer(Modifier.height(6.dp))
            HoldButton("Press and hold to end night", onEnd, Modifier.fillMaxWidth(), height = 44.dp, quiet = true)
        },
    ) {
        Spacer(Modifier.height(8.dp))
        Text(session.focus.label, style = Type.h1)
        if (session.note.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            NoteField(session.note, {}, "", readOnly = true)
        }
        if (promptsOff) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.clickable(onClick = onFixPrompts), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_alert), null, tint = P.warn, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("App prompts are off. Tap to fix.", style = Type.small.copy(color = P.warn))
            }
        }
        Spacer(Modifier.height(22.dp))
        // Counts are never shown during the night: no scoreboard to play against.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PButton("+1 drink", { Night.logDrink(ctx) }, Modifier.weight(1f), Style.Outline, height = 48.dp)
            PButton("+1 water", { Night.logWater(ctx) }, Modifier.weight(1f), Style.Outline, height = 48.dp)
        }
        val undo = now < session.undoUntil
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            if (undo) {
                Text("Logged.", style = Type.small.copy(color = P.moon))
                Spacer(Modifier.weight(1f))
                Text("Undo", style = Type.button.copy(color = P.moon, fontSize = Type.small.fontSize),
                    modifier = Modifier.clickable { Night.undo(ctx) }.padding(horizontal = 8.dp, vertical = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PauseBars(nightFill, nudgeFill, 190.dp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Text("${duration(now - session.startedAt)} in", style = Type.small, textAlign = TextAlign.Center, modifier = Modifier.width(76.dp))
                Text("next in ${toNext}m", style = Type.small, textAlign = TextAlign.Center, modifier = Modifier.width(76.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Reset
// ---------------------------------------------------------------------------

@Composable
fun ResetScreen(onBack: () -> Unit, onGetHome: () -> Unit, onAddContact: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var index by remember { mutableIntStateOf(Lines.resets.indices.random()) }
    val step = Lines.resets[index]
    LaunchedEffect(Unit) { Night.recordReset(ctx) }

    // One slow breath: in for 4 seconds, out for 6.
    // Clock-driven so the pace holds even with system animations turned off.
    val start = remember { System.currentTimeMillis() }
    val t by produceState(0f) {
        while (true) { value = ((System.currentTimeMillis() - start) % 10_000L).toFloat(); delay(32) }
    }
    val breathingIn = t < 4_000f
    val fill = if (breathingIn) 0.15f + 0.7f * ease(t / 4_000f) else 0.85f - 0.7f * ease((t - 4_000f) / 6_000f)

    Page(
        top = { TopBar("Reset", onBack) },
        bottom = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PButton("Another one", { index = (index + 1) % Lines.resets.size }, Modifier.weight(1f), Style.Quiet)
                PButton("I’m good", onBack, Modifier.weight(1f), height = 52.dp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PButton("Get home", onGetHome, Modifier.weight(1f), Style.Outline, R.drawable.ic_home, height = 48.dp)
                if (store.contactPhone.isNotBlank()) {
                    PButton("Call ${store.contactName.ifBlank { "contact" }}", { callContact(ctx) }, Modifier.weight(1f), Style.Outline, R.drawable.ic_phone, height = 48.dp)
                } else {
                    PButton("Add a contact", onAddContact, Modifier.weight(1f), Style.Outline, R.drawable.ic_phone, height = 48.dp)
                }
            }
        },
    ) {
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PauseBars(fill, fill, 130.dp, rightColor = P.moon, barWidth = 70.dp)
            Spacer(Modifier.height(12.dp))
            Text(if (breathingIn) "Breathe in" else "Breathe out", style = Type.small)
        }
        Spacer(Modifier.height(36.dp))
        Text(step.title, style = Type.h1)
        Spacer(Modifier.height(12.dp))
        Text(step.body, style = Type.bodyDim.copy(fontSize = Type.body.fontSize * 1.06f))
    }
}

private fun ease(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3 - 2 * c)
}

// ---------------------------------------------------------------------------
// Sleep on it
// ---------------------------------------------------------------------------

@Composable
fun SleepScreen(version: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var to by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val session = remember(version) { store.session }
    val tonight = remember(version) {
        val id = session?.id
        store.pendingDrafts.filter { if (id != null) it.nightId == id else true }.sortedByDescending { it.createdAt }
    }
    val back = Notifs.time(Night.nextMorning(System.currentTimeMillis()))

    Page(
        top = { TopBar("Sleep on it", onBack) },
        bottom = {
            if (tonight.isNotEmpty()) {
                Overline("Saved tonight · ${tonight.size}")
                Spacer(Modifier.height(6.dp))
                Divider()
                tonight.take(2).forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (if (d.to.isNotBlank()) "To ${d.to}: " else "") + d.text,
                            style = Type.small.copy(color = P.text), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(Notifs.time(d.createdAt), style = Type.small)
                    }
                    Divider()
                }
                Spacer(Modifier.height(14.dp))
            }
            PButton("Save till morning", {
                store.drafts = store.drafts + Draft(System.currentTimeMillis(), to.trim(), text.trim(), System.currentTimeMillis(), session?.id ?: 0L)
                Night.recordSaved(ctx, to.trim())
                to = ""; text = ""; saved = true
            }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
        },
    ) {
        Spacer(Modifier.height(6.dp))
        Text("Write it here. Decide tomorrow.", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text(
            if (saved) "Saved. Pause will give it back at $back." else "Back at $back. Pause can’t send it.",
            style = Type.small.copy(color = if (saved) P.moon else P.dim),
        )
        Spacer(Modifier.height(18.dp))
        Field(to, { to = it; saved = false }, "To (optional)")
        Spacer(Modifier.height(10.dp))
        Field(text, { text = it; saved = false }, "What do you want to say?", singleLine = false, minHeight = 180.dp)
    }
}

// ---------------------------------------------------------------------------
// Morning
// ---------------------------------------------------------------------------

@Composable
fun MorningScreen(version: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val summary: Summary? = remember(version) { store.summary }
    val drafts = remember(version) { store.pendingDrafts.sortedBy { it.createdAt } }
    var line by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf<Long?>(null) }
    val day = SimpleDateFormat("EEEE", Locale.getDefault()).format(Date())

    LaunchedEffect(Unit) { Notifs.cancel(ctx, Notifs.ID_MORNING) }

    Page(
        top = { BrandBar(day) },
        bottom = {
            PButton("Done", {
                if (line.isNotBlank()) store.note = line.trim()
                store.summary?.let { store.summary = it.copy(seen = true) }
                onDone()
            }, Modifier.fillMaxWidth())
        },
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            when (drafts.size) {
                0 -> "Morning."
                1 -> "Morning. You saved one message."
                else -> "Morning. You saved ${drafts.size} messages."
            },
            style = Type.h1,
        )
        Spacer(Modifier.height(20.dp))
        drafts.forEach { d ->
            Card {
                Column {
                    Text((if (d.to.isNotBlank()) "To ${d.to}" else "No name") + " · " + Notifs.time(d.createdAt), style = Type.small)
                    Spacer(Modifier.height(6.dp))
                    Text(d.text, style = Type.body)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PButton("Delete", { store.drafts = store.drafts.filter { it.id != d.id } }, Modifier.weight(1f), Style.Quiet, height = 44.dp)
                        PButton(if (copied == d.id) "Copied" else "Copy", {
                            ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pause", d.text))
                            copied = d.id
                        }, Modifier.weight(1f), Style.Quiet, height = 44.dp)
                        PButton("Keep", { store.drafts = store.drafts.map { if (it.id == d.id) it.copy(kept = true) else it } }, Modifier.weight(1f), Style.Quiet, height = 44.dp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (summary != null) {
            val events = remember(version) { store.eventsFor(summary.nightId) }
            Spacer(Modifier.height(14.dp))
            Overline("Last night")
            Spacer(Modifier.height(6.dp))
            if (events.isEmpty()) {
                // Nights from before the timeline existed only have counts.
                Text(Timeline.counts(emptyList(), summary.prompts, summary.wentHome, summary.resets), style = Type.small)
            } else {
                Text(Timeline.counts(events), style = Type.small)
                Spacer(Modifier.height(10.dp))
                Divider()
                events.forEach { e -> TimelineRow(e) }
            }
        }
        Spacer(Modifier.height(26.dp))
        Text(Timeline.QUESTION, style = Type.h2)
        Spacer(Modifier.height(12.dp))
        NoteField(line, { line = it }, "Optional. One line is plenty.")
        Spacer(Modifier.height(6.dp))
        Text("Becomes your note for the next night.", style = Type.small.copy(color = P.faint))
    }
}

@Composable
private fun TimelineRow(e: app.pause.night.Event) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
        Text(Notifs.time(e.at), style = Type.small, modifier = Modifier.width(78.dp))
        Text(Timeline.describe(e), style = Type.small.copy(color = P.text), modifier = Modifier.weight(1f))
    }
    Divider()
}

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

@Composable
fun SettingsScreen(version: Int, onBack: () -> Unit, onReady: () -> Unit, onUnplanned: () -> Unit, onLines: () -> Unit, onTurnOnPrompts: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var name by remember { mutableStateOf(store.contactName) }
    var phone by remember { mutableStateOf(store.contactPhone) }
    var address by remember { mutableStateOf(store.homeAddress) }
    val rideLabel = remember(version) { store.rideAppLabel }
    var picking by remember { mutableStateOf(false) }

    Page(top = { TopBar("Settings", onBack) }) {
        Spacer(Modifier.height(6.dp))
        FrontOfMind(version, onTurnOnPrompts)
        Spacer(Modifier.height(28.dp))
        Text("Getting home", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text("Used by the Get home button during a night.", style = Type.small)
        Spacer(Modifier.height(14.dp))
        Divider()
        ListRow(
            "Ride app",
            if (rideLabel.isBlank()) "None. Get home opens maps to your address." else rideLabel,
            onClick = { picking = true },
            trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) },
        )
        Spacer(Modifier.height(12.dp))
        Field(address, { address = it; store.homeAddress = it }, "Home address")
        Spacer(Modifier.height(28.dp))
        Text("Someone to call", style = Type.h2)
        Spacer(Modifier.height(6.dp))
        Text("Shown on the reset screen. Pause opens your dialler; it never calls by itself.", style = Type.small)
        Spacer(Modifier.height(14.dp))
        Field(name, { name = it; store.contactName = it }, "Name")
        Spacer(Modifier.height(10.dp))
        Field(phone, { phone = it; store.contactPhone = it }, "Phone number", keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
        Spacer(Modifier.height(28.dp))
        Divider()
        val window = remember(version) { store.window }
        val places = remember(version) { store.places.size }
        ListRow("Nights you didn’t plan",
            buildList {
                add(if (window.enabled) "Evening window ${windowLabel(window)}" else "Evening window off")
                if (places > 0) add(if (places == 1) "1 place" else "$places places")
            }.joinToString(" · "),
            onClick = onUnplanned,
            trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) })
        ListRow("Nudge lines", "Add, edit and turn off lines for each focus", onClick = onLines,
            trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) })
        ListRow("Ready check", "Notifications, battery and app prompts", onClick = onReady,
            trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) })
        Spacer(Modifier.height(16.dp))
        Text(
            "The first check-in comes 45 minutes in, then 5 minutes sooner each time, never closer than 15. More than 2 drinks in an hour brings the next one forward; a water pushes it back 10 minutes. A night lasts 4 hours unless you add time. After you get past a prompt, the app opens freely for 10 minutes, or 5 once you’re past your usual pace. Everything stays on this phone.",
            style = Type.small.copy(color = P.faint),
        )
    }

    if (picking) {
        val apps by produceState(emptyList<AppInfo>()) { value = loadApps(ctx) }
        AlertDialog(
            onDismissRequest = { picking = false },
            containerColor = P.raised,
            title = { Text("Ride app", style = Type.item) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    ListRow("None", onClick = { store.rideApp = ""; store.rideAppLabel = ""; picking = false })
                    apps.forEach { a ->
                        ListRow(a.label, leading = { AppTile(a.label, a.icon) }, onClick = {
                            store.rideApp = a.pkg; store.rideAppLabel = a.label; picking = false
                        })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Cancel", style = Type.button.copy(color = P.dim)) } },
        )
    }
}

/**
 * The places your focus shows up during a night without you looking for it: the night wallpaper
 * and, in strict mode, the unlock card. The Live Update is always on and lives in the ready check.
 */
@Composable
private fun FrontOfMind(version: Int, onTurnOnPrompts: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val wallpaperOn = remember(version) { store.wallpaperOn }
    val unlockCard = remember(version) { store.unlockCard }
    val homeBanner = remember(version) { store.homeBanner }
    val promptsOn = remember(version) { GuardService.isEnabled(ctx) }
    var photos by remember { mutableIntStateOf(0) }
    val hasUsual = remember(version, photos) { NightWallpaper.hasUsual(ctx) }
    var askUsual by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun turnOnWallpaper() {
        store.wallpaperOn = true
        NightWallpaper.sync(ctx, force = true)
    }

    // The first time, ask which wallpaper to put back.
    fun setWallpaper(on: Boolean) {
        when {
            !on -> { store.wallpaperOn = false; NightWallpaper.sync(ctx) }
            hasUsual -> turnOnWallpaper()
            else -> askUsual = true
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) { NightWallpaper.importUsual(ctx, uri) }
            photos++
            if (ok) turnOnWallpaper()
        }
    }

    Text("On your phone tonight", style = Type.h2)
    Spacer(Modifier.height(6.dp))
    Text("Only while a night is on. Your focus also stays pinned to the top of the lock screen.", style = Type.small)
    Spacer(Modifier.height(14.dp))
    Divider()
    ListRow(
        "Night wallpaper",
        "Your focus and note on the lock screen and home screen",
        onClick = { setWallpaper(!wallpaperOn) },
        trailing = { PSwitch(wallpaperOn) { setWallpaper(it) } },
    )
    if (wallpaperOn) {
        ListRow(
            "Put back afterwards",
            if (hasUsual) "Your photo" else "The system default wallpaper",
            onClick = { askUsual = true },
            trailing = { Icon(painterResource(R.drawable.ic_chev), null, tint = P.dim, modifier = Modifier.size(20.dp)) },
        )
        val preview by produceState<ImageBitmap?>(null, version, photos) {
            value = withContext(Dispatchers.Default) {
                runCatching { NightWallpaper.render(ctx, store.focus, store.note, width = 360).asImageBitmap() }.getOrNull()
            }
        }
        preview?.let {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(it, "Night wallpaper preview", Modifier.width(110.dp).clip(RoundedCornerShape(14.dp)))
                Spacer(Modifier.width(16.dp))
                Text(
                    "Your phone’s colours follow the wallpaper, so they’ll go dark for the night and come back after.",
                    style = Type.small, modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    fun setHomeBanner(on: Boolean) {
        store.homeBanner = on
        GuardService.instance?.refreshHome()
        if (on && !promptsOn) onTurnOnPrompts()
    }
    ListRow(
        "Home screen banner",
        if (homeBanner && !promptsOn) "Needs app prompts turned on. Tap to turn on."
        else "Your focus across the top of your home screen. Taps go through to your widgets",
        onClick = { if (homeBanner && !promptsOn) onTurnOnPrompts() else setHomeBanner(!homeBanner) },
        trailing = { PSwitch(homeBanner) { setHomeBanner(it) } },
    )
    fun setUnlockCard(on: Boolean) {
        store.unlockCard = on
        if (on && !promptsOn) onTurnOnPrompts()
    }
    ListRow(
        "Unlock card",
        if (unlockCard && !promptsOn) "Needs app prompts turned on. Tap to turn on."
        else "Strict. Your focus full screen when you unlock, after 5 minutes locked",
        onClick = { if (unlockCard && !promptsOn) onTurnOnPrompts() else setUnlockCard(!unlockCard) },
        trailing = { PSwitch(unlockCard) { setUnlockCard(it) } },
    )
    Divider()

    if (askUsual) {
        AlertDialog(
            onDismissRequest = { askUsual = false },
            containerColor = P.raised,
            title = { Text("Your usual wallpaper", style = Type.item) },
            text = {
                Text(
                    "Android doesn’t let apps read your wallpaper, so Pause can’t save it. Pick the photo you use and Pause puts it back when the night ends. It stays on this phone.",
                    style = Type.small,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askUsual = false
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Pick photo", style = Type.button.copy(color = P.moon)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askUsual = false
                    NightWallpaper.forgetUsual(ctx)
                    photos++
                    turnOnWallpaper()
                }) { Text("Use default", style = Type.button.copy(color = P.dim)) }
            },
        )
    }
}
