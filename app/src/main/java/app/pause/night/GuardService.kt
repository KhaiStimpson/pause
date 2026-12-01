package app.pause.night

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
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
import app.pause.night.ui.PauseTheme
import app.pause.night.ui.PromptSheet

/**
 * Watches which app comes to the front during a night and shows the prompt over selected apps.
 * Only the package name of the front window is used. Screen content retrieval is off in
 * accessibility_service.xml, and nothing is stored beyond the night's counts.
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

    private var previousPkg: String? = null
    private var keyboards: Set<String> = emptySet()
    private var promptView: View? = null
    private var promptPkg: String? = null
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
        if (showing && pkg != promptPkg) dismissPrompt()

        val store = Store(this)
        val previous = previousPkg
        previousPkg = pkg
        val rules = store.rules
        val now = System.currentTimeMillis()
        val session = store.session
        // The end alarm can arrive late; the night still ends on time.
        if (session != null && now >= session.endsAt) { Night.end(this); return }
        val prompt = PromptPolicy.shouldPrompt(
            pkg = pkg,
            previousPkg = previous,
            selected = rules.map { it.pkg }.toSet(),
            graceUntil = store.graces[pkg],
            now = now,
            nightOn = session != null,
            promptShowing = promptView != null,
        )
        if (prompt) showPrompt(rules.first { it.pkg == pkg }, store.session!!.focus)
    }

    private fun showPrompt(rule: AppRule, focus: Focus) {
        val wm = getSystemService(WindowManager::class.java)
        val owner = OverlayOwner().also { it.start() }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                PauseTheme {
                    PromptSheet(
                        appLabel = rule.label,
                        body = rule.line ?: Lines.defaultPromptBody(focus),
                        onGoHome = { goHome() },
                        onContinue = { continueTo(rule.pkg) },
                        onWriteDown = { writeDown() },
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        )
        try {
            wm.addView(view, params)
        } catch (_: Exception) {
            owner.stop()
            return
        }
        promptView = view
        promptPkg = rule.pkg
        promptOwner = owner
        Night.record(this, prompt = true)
    }

    fun dismissPrompt() {
        val view = promptView ?: return
        runCatching { getSystemService(WindowManager::class.java).removeView(view) }
        promptOwner?.stop()
        promptView = null
        promptPkg = null
        promptOwner = null
    }

    private fun goHome() {
        Night.record(this, wentHome = true)
        dismissPrompt()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun continueTo(pkg: String) {
        val store = Store(this)
        store.graces = store.graces + (pkg to System.currentTimeMillis() + Timing.GRACE)
        dismissPrompt()
    }

    private fun writeDown() {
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
