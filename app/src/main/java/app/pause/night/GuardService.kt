package app.pause.night

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.pause.night.ui.AskSheet
import app.pause.night.ui.PauseTheme
import app.pause.night.ui.PromptSheet

/**
 * Watches which app comes to the front during a night, and inside the evening window, and shows
 * the prompt over selected apps. Only the package name of the front window is used. Screen
 * content retrieval is off in accessibility_service.xml. What you type into the prompt is kept
 * on the phone for the morning timeline.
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

    private enum class Kind { PROMPT, ASK }

    private var previousPkg: String? = null
    private var keyboards: Set<String> = emptySet()
    private var promptView: View? = null
    private var promptPkg: String? = null
    private var promptLabel: String? = null
    private var promptKind: Kind? = null
    private var promptOwner: OverlayOwner? = null

    override fun onServiceConnected() {
        instance = this
        keyboards = getSystemService(InputMethodManager::class.java)
            .enabledInputMethodList.map { it.packageName }.toSet()
        // After a reboot this can connect before BOOT_COMPLETED arrives, so restore from here too.
        Night.restore(this)
        Store.bump()
    }

    override fun onDestroy() {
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
        if (!addOverlay(view, params, rule, Kind.PROMPT)) return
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
        addOverlay(view, params, rule, Kind.ASK)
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

    private fun addOverlay(v: Pair<ComposeView, OverlayOwner>, params: WindowManager.LayoutParams, rule: AppRule, kind: Kind): Boolean {
        val (view, owner) = v
        try {
            getSystemService(WindowManager::class.java).addView(view, params)
        } catch (_: Exception) {
            owner.stop()
            return false
        }
        promptView = view
        promptPkg = rule.pkg
        promptLabel = rule.label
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
