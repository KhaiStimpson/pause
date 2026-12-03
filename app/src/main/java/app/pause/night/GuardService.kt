package app.pause.night

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.pause.night.ui.AskSheet
import app.pause.night.ui.HomeBanner
import app.pause.night.ui.PauseTheme
import app.pause.night.ui.PromptSheet
import app.pause.night.ui.UnlockCard

/**
 * Watches which app comes to the front during a night, and inside the evening window, and shows
 * the prompt over selected apps. Only the package name of the front window is used. Screen
 * content retrieval is off in accessibility_service.xml. What you type into the prompt is kept
 * on the phone for the morning timeline.
 *
 * During a night it also puts a banner with your focus over the home screen, and in strict mode
 * shows your focus full screen when you unlock the phone.
 */
class GuardService : AccessibilityService() {

    companion object {
        @Volatile var instance: GuardService? = null
            private set

        fun isEnabled(ctx: Context): Boolean {
            val am = ctx.getSystemService(AccessibilityManager::class.java)
            return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
                it.resolveInfo.serviceInfo.packageName == ctx.packageName &&
                    it.resolveInfo.serviceInfo.name == GuardService::class.java.name
            }
        }
    }

    private enum class Kind { PROMPT, ASK, CARD, BANNER }

    private var previousPkg: String? = null
    private var keyboards: Set<String> = emptySet()
    private var promptView: View? = null
    private var promptPkg: String? = null
    private var promptLabel: String? = null
    private var promptKind: Kind? = null
    private var promptOwner: OverlayOwner? = null

    // Strict mode. 0 means Pause didn't see the screen go off.
    private var screenOffAt = 0L
    private var cardNight = 0L

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOffAt = System.currentTimeMillis()
                    stopWatchingUnlock()
                    // Keep the banner off the lock screen; it comes back on unlock.
                    if (promptKind == Kind.BANNER) dismissPrompt()
                }
                Intent.ACTION_SCREEN_ON -> watchForUnlock()
                Intent.ACTION_USER_PRESENT -> unlocked()
            }
        }
    }

    // Android 14+ holds USER_PRESENT back from background apps until they're next active, so it
    // can't be relied on. After the screen turns on, check the lock screen until it's gone.
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var watchUntil = 0L
    private var unlockHandled = true
    private val checkUnlock = object : Runnable {
        override fun run() {
            val km = getSystemService(android.app.KeyguardManager::class.java)
            when {
                !km.isKeyguardLocked -> unlocked()
                System.currentTimeMillis() < watchUntil -> handler.postDelayed(this, 250)
            }
        }
    }

    private fun watchForUnlock() {
        unlockHandled = false
        watchUntil = System.currentTimeMillis() + 2 * Timing.MINUTE
        handler.removeCallbacks(checkUnlock)
        handler.post(checkUnlock)
    }

    private fun stopWatchingUnlock() {
        handler.removeCallbacks(checkUnlock)
    }

    /** Once per screen-on, whichever of the check or USER_PRESENT gets here first. */
    private fun unlocked() {
        stopWatchingUnlock()
        if (unlockHandled) return
        unlockHandled = true
        onUnlock()
        refreshHome()
    }

    override fun onServiceConnected() {
        instance = this
        keyboards = getSystemService(InputMethodManager::class.java)
            .enabledInputMethodList.map { it.packageName }.toSet()
        home = defaultHome()
        ContextCompat.registerReceiver(
            this, screen,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // After a reboot this can connect before BOOT_COMPLETED arrives, so restore from here too.
        Night.restore(this)
        Store.bump()
    }

    override fun onDestroy() {
        stopWatchingUnlock()
        runCatching { unregisterReceiver(screen) }
        dismissPrompt()
        instance = null
        Store(this).session?.let { Notifs.ongoing(this, it) }
        Store.bump()
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (!PromptPolicy.isPassThrough(pkg, packageName, keyboards, promptView != null)) frontPkg = pkg
        // The unlock card covers everything until it's dismissed; apps behind it don't count.
        if (promptKind == Kind.CARD) return
        // Opening Pause itself takes the banner down. Pause's own overlay windows don't.
        if (promptKind == Kind.BANNER && pkg == packageName && event.className?.toString() == MainActivity::class.java.name) dismissPrompt()
        val showing = promptView != null
        if (PromptPolicy.isPassThrough(pkg, packageName, keyboards, showing)) return

        // The user left the app the prompt was for, e.g. with the home gesture.
        if (showing && pkg != promptPkg) {
            if (promptKind == Kind.PROMPT) promptLabel?.let { Night.promptOutcome(this, it, "left the app", skipped = false) }
            dismissPrompt()
        }

        val store = Store(this)
        val previous = previousPkg
        previousPkg = pkg
        val rules = store.rules
        val now = System.currentTimeMillis()
        val session = store.session
        // The end alarm can arrive late; the night still ends on time.
        if (session != null && now >= session.endsAt) { Night.end(this); return }
        val selected = rules.map { it.pkg }.toSet()

        // No night running: inside the evening window, a watched app asks "Out tonight?".
        if (session == null) {
            if (pkg in selected && pkg != previous && promptView == null && Night.shouldAsk(store, now)) {
                showAsk(rules.first { it.pkg == pkg })
            }
            return
        }

        val prompt = PromptPolicy.shouldPrompt(
            pkg = pkg,
            previousPkg = previous,
            selected = selected,
            graceUntil = store.graces[pkg],
            now = now,
            nightOn = true,
            promptShowing = promptView != null,
        )
        if (prompt) showPrompt(store, session, rules.first { it.pkg == pkg })
        else if (pkg == home()) showBanner(store, session)
    }

    // --- Home banner -----------------------------------------------------------

    private var home: String? = null

    /** The app in front, kept even while the unlock card is up, so the banner knows where it is. */
    private var frontPkg: String? = null

    private fun defaultHome(): String? = packageManager
        .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName
        // "android" is the chooser when no home app is set as default.
        ?.takeIf { it != "android" }

    private fun home(): String? = home ?: defaultHome().also { home = it }

    /**
     * Shows the banner if the home screen is in front, e.g. after a night starts from the shade
     * or the setting is turned on, when no new window event will come.
     */
    fun refreshHome() {
        val store = Store(this)
        val s = store.session
        if (s == null || !store.homeBanner) { if (promptKind == Kind.BANNER) dismissPrompt(); return }
        if (frontPkg != null && frontPkg == home()) showBanner(store, s)
    }

    /** Your focus over the top of the home screen. Taps go straight through to what's under it. */
    private fun showBanner(store: Store, s: Session) {
        if (promptView != null || !store.homeBanner) return
        val view = composeView { HomeBanner(focus = s.focus.label, note = s.note) }
        val statusBar = resources.getIdentifier("status_bar_height", "dimen", "android")
            .takeIf { it != 0 }?.let { resources.getDimensionPixelSize(it) } ?: 0
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            y = statusBar
        }
        addOverlay(view, params, home(), null, Kind.BANNER)
    }

    private fun showPrompt(store: Store, session: Session, rule: AppRule) {
        val phrase = if (rule.hold) null else Night.phraseFor(store, session, rule)
        val view = composeView {
            PromptSheet(
                appLabel = rule.label,
                body = rule.line ?: Lines.defaultPromptBody(session.focus),
                phrase = phrase,
                onGoHome = { goHome(rule) },
                onContinue = { typed -> continueTo(rule, typed) },
                onWriteDown = { writeDown(rule) },
            )
        }
        // Focusable so the keyboard can type into the prompt.
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        if (!addOverlay(view, params, rule.pkg, rule.label, Kind.PROMPT)) return
        Night.promptShown(this)
    }

    /** A small card that doesn't block the app: "Out tonight?" with Start night and Not tonight. */
    private fun showAsk(rule: AppRule) {
        val view = composeView {
            AskSheet(
                onStart = {
                    dismissPrompt()
                    Notifs.createChannels(this)
                    Night.start(this)
                    // Already in the app: don't prompt until it's opened again.
                    previousPkg = rule.pkg
                },
                onNotTonight = {
                    dismissPrompt()
                    Night.notTonight(this)
                },
            )
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM }
        addOverlay(view, params, rule.pkg, rule.label, Kind.ASK)
    }

    private fun onUnlock() {
        val store = Store(this)
        val s = store.session
        val now = System.currentTimeMillis()
        val show = PromptPolicy.shouldShowUnlockCard(
            enabled = store.unlockCard,
            nightOn = s != null && now < s.endsAt,
            shownThisNight = s != null && cardNight == s.id,
            screenOffAt = screenOffAt,
            now = now,
            // The banner gives way to the card.
            overlayShowing = promptView != null && promptKind != Kind.BANNER,
        )
        if (show && s != null) {
            if (promptKind == Kind.BANNER) dismissPrompt()
            showUnlockCard(s)
        }
    }

    private fun showUnlockCard(s: Session) {
        val view = composeView {
            UnlockCard(
                focus = s.focus.label,
                note = s.note,
                holdMillis = Timing.UNLOCK_CARD_HOLD,
                onDone = { dismissPrompt(); refreshHome() },
                onReset = {
                    dismissPrompt()
                    startActivity(Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_RESET)
                    })
                },
            )
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.OPAQUE,
        )
        if (addOverlay(view, params, null, null, Kind.CARD)) cardNight = s.id
    }

    private fun composeView(content: @androidx.compose.runtime.Composable () -> Unit): Pair<ComposeView, OverlayOwner> {
        val owner = OverlayOwner().also { it.start() }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { PauseTheme { content() } }
        }
        return view to owner
    }

    private fun addOverlay(v: Pair<ComposeView, OverlayOwner>, params: WindowManager.LayoutParams, pkg: String?, label: String?, kind: Kind): Boolean {
        val (view, owner) = v
        try {
            getSystemService(WindowManager::class.java).addView(view, params)
        } catch (_: Exception) {
            owner.stop()
            return false
        }
        promptView = view
        promptPkg = pkg
        promptLabel = label
        promptKind = kind
        promptOwner = owner
        return true
    }

    fun dismissPrompt() {
        val view = promptView ?: return
        runCatching { getSystemService(WindowManager::class.java).removeView(view) }
        promptOwner?.stop()
        promptView = null
        promptPkg = null
        promptLabel = null
        promptKind = null
        promptOwner = null
    }

    private fun goHome(rule: AppRule) {
        Night.promptOutcome(this, rule.label, "went home", skipped = false, wentHome = true)
        dismissPrompt()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /** [typed] is the phrase typed back, or null for a hold. */
    private fun continueTo(rule: AppRule, typed: String?) {
        val store = Store(this)
        val session = store.session
        val grace = if (session != null) Night.grace(store, session) else Timing.GRACE
        store.graces = store.graces + (rule.pkg to System.currentTimeMillis() + grace)
        Night.promptOutcome(this, rule.label, typed?.trim()?.let { "typed “$it”" } ?: "held to continue", skipped = true)
        dismissPrompt()
    }

    private fun writeDown(rule: AppRule) {
        Night.promptOutcome(this, rule.label, "wrote it down instead", skipped = false)
        dismissPrompt()
        startActivity(Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_SLEEP)
        })
    }

    /** Minimal lifecycle so Compose can run inside a window owned by this service. */
    private class OverlayOwner : SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
        fun start() {
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }
        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}
