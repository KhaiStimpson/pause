package app.pause.night

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.pause.night.ui.ActiveScreen
import app.pause.night.ui.AppsScreen
import app.pause.night.ui.DisclosureScreen
import app.pause.night.ui.HomeScreen
import app.pause.night.ui.LinesScreen
import app.pause.night.ui.UnplannedScreen
import app.pause.night.ui.MorningScreen
import app.pause.night.ui.P
import app.pause.night.ui.PauseTheme
import app.pause.night.ui.ReadyScreen
import app.pause.night.ui.ResetScreen
import app.pause.night.ui.SettingsScreen
import app.pause.night.ui.SleepScreen
import app.pause.night.ui.getHome

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SCREEN = "screen"
        const val SCREEN_RESET = "reset"
        const val SCREEN_SLEEP = "sleep"
        const val SCREEN_MORNING = "morning"
        const val SCREEN_READY = "ready"
        const val EXTRA_CHECK_IN = "checkIn"
    }

    private val requested = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always dark, so the system bar icons are always light.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        Notifs.createChannels(this)
        Night.restore(this)
        handleCheckIn(intent)
        requested.value = intent?.getStringExtra(EXTRA_SCREEN)
        setContent { PauseTheme { PauseApp(requested) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCheckIn(intent)
        requested.value = intent.getStringExtra(EXTRA_SCREEN)
    }
}

/** "Need a reset" on a check-in opens the reset screen and goes on the morning timeline. */
private fun MainActivity.handleCheckIn(intent: Intent?) {
    if (intent?.getBooleanExtra(MainActivity.EXTRA_CHECK_IN, false) == true) {
        intent.removeExtra(MainActivity.EXTRA_CHECK_IN)
        Night.answer(this, Night.ANSWER_RESET)
    }
}

private sealed interface Screen {
    data object Home : Screen
    data object Apps : Screen
    data class Ready(val startAfter: Boolean) : Screen
    data object Disclosure : Screen
    data object Active : Screen
    data object Reset : Screen
    data object Sleep : Screen
    data object Morning : Screen
    data object Settings : Screen
    data object Lines : Screen
    data object Unplanned : Screen
}

private fun rootScreen(store: Store): Screen {
    val summary = store.summary
    return when {
        store.session != null -> Screen.Active
        summary != null && !summary.seen && System.currentTimeMillis() >= summary.morningAt -> Screen.Morning
        else -> Screen.Home
    }
}

@Composable
private fun PauseApp(requested: MutableState<String?>) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val changes by Store.changes.collectAsState()

    // Settings screens change outside the app (accessibility, battery), so refresh on resume.
    var resumes by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumes++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val version = changes * 1000 + resumes
    val session = remember(version) { store.session }

    val stack = remember { mutableStateListOf(rootScreen(store)) }
    val screen = stack.last()
    fun go(s: Screen) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun root(s: Screen) { stack.clear(); stack.add(s) }

    var testSent by remember { mutableStateOf(false) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Store.bump() }
    fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
    }
    fun testNudge() {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) { allowNotifications(); return }
        Notifs.nudge(ctx, Lines.pool(store.focus, store.note).random())
        store.testNudgeAt = System.currentTimeMillis()
        testSent = true
    }
    fun startNight() {
        Night.start(ctx)
        store.readyChecked = true
        root(Screen.Active)
    }
    fun goHome() { if (!getHome(ctx)) go(Screen.Settings) }

    // Deep links from notifications, the tile and the prompt.
    LaunchedEffect(requested.value) {
        when (requested.value) {
            MainActivity.SCREEN_RESET -> if (store.session != null) { root(Screen.Active); go(Screen.Reset) } else go(Screen.Reset)
            MainActivity.SCREEN_SLEEP -> go(Screen.Sleep)
            MainActivity.SCREEN_MORNING -> root(Screen.Morning)
            MainActivity.SCREEN_READY -> go(Screen.Ready(false))
            null -> Unit
        }
        requested.value = null
    }

    // The night can start or end from a notification, the tile or the widget.
    // Also keyed on the screen: a night started from the tile or +1 drink while a settings screen
    // was open must still show as on when the user comes back to Home.
    LaunchedEffect(session?.id, screen) {
        if (session != null && screen == Screen.Home && Screen.Active !in stack) root(Screen.Active)
        if (session == null && stack.any { it == Screen.Active }) root(rootScreen(store))
    }

    BackHandler(enabled = stack.size > 1) { back() }

    Box(Modifier.fillMaxSize().background(P.ink).systemBarsPadding().imePadding()) {
        when (val s = screen) {
            Screen.Home -> HomeScreen(
                version = version,
                onApps = { go(Screen.Apps) },
                onSettings = { go(Screen.Settings) },
                onStart = {
                    val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
                    if (!store.readyChecked || !nm.areNotificationsEnabled()) go(Screen.Ready(true)) else startNight()
                },
                onTestNudge = { testNudge() },
                onMorning = { go(Screen.Morning) },
                onLines = { go(Screen.Lines) },
                testSent = testSent,
            )
            Screen.Apps -> AppsScreen(version, ::back) { go(Screen.Disclosure) }
            is Screen.Ready -> ReadyScreen(
                version = version,
                startAfter = s.startAfter,
                onBack = ::back,
                onAllowNotifications = { allowNotifications() },
                onTurnOnPrompts = { go(Screen.Disclosure) },
                onPlaces = { go(Screen.Unplanned) },
                onTestNudge = { testNudge() },
                onDone = { store.readyChecked = true; if (s.startAfter) startNight() else back() },
            )
            Screen.Disclosure -> DisclosureScreen(::back) {
                back()
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            Screen.Active -> {
                val current = session
                if (current != null) ActiveScreen(
                    session = current,
                    version = version,
                    onReset = { go(Screen.Reset) },
                    onSleepOnIt = { go(Screen.Sleep) },
                    onGetHome = { goHome() },
                    onEnd = { Night.end(ctx) },
                    onFixPrompts = { go(Screen.Ready(false)) },
                )
            }
            Screen.Reset -> ResetScreen(::back, { goHome() }) { go(Screen.Settings) }
            Screen.Sleep -> SleepScreen(version, ::back)
            Screen.Morning -> MorningScreen(version) { root(Screen.Home) }
            Screen.Settings -> SettingsScreen(version, ::back, { go(Screen.Ready(false)) }, { go(Screen.Unplanned) }, { go(Screen.Lines) }) { go(Screen.Disclosure) }
            Screen.Lines -> LinesScreen(version, ::back)
            Screen.Unplanned -> UnplannedScreen(version, ::back) { go(Screen.Disclosure) }
        }
    }
}
