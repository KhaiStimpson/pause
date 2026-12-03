package app.pause.night

/**
 * Decides when an app opening gets a prompt. Kept free of Android types so it can be unit tested.
 *
 * Rules from IDEA.md:
 * - Only during a night, only for selected apps.
 * - One prompt on entry: moving around inside the same app never prompts again.
 * - After Continue, the app opens freely until its grace period ends.
 */
object PromptPolicy {

    /**
     * Windows that sit on top of an app without the user leaving it: the notification shade,
     * the keyboard, and Pause's own prompt while it is showing. Opening Pause's main screen
     * does count as leaving, so coming back to the app asks again.
     */
    fun isPassThrough(pkg: String, ownPkg: String, keyboards: Set<String>, promptShowing: Boolean): Boolean =
        pkg in systemOverlays || pkg in keyboards || (pkg == ownPkg && promptShowing)

    /**
     * System windows that appear over an app: the shade, "app isn't responding" and other system
     * dialogs, the share sheet and permission requests. These must not dismiss the prompt.
     */
    private val systemOverlays = setOf(
        "com.android.systemui",
        "android",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.intentresolver",
    )

    fun shouldPrompt(
        pkg: String,
        previousPkg: String?,
        selected: Set<String>,
        graceUntil: Long?,
        now: Long,
        nightOn: Boolean,
        promptShowing: Boolean,
    ): Boolean {
        if (!nightOn || promptShowing) return false
        if (pkg !in selected) return false
        if (pkg == previousPkg) return false
        if (graceUntil != null && now < graceUntil) return false
        return true
    }

    /**
     * Strict mode: show your focus full screen on unlock. Once on the first unlock of a night,
     * then whenever the screen has been off for [Timing.UNLOCK_CARD_GAP]. [screenOffAt] is 0 when
     * Pause didn't see the screen go off, which counts as a long gap.
     */
    fun shouldShowUnlockCard(
        enabled: Boolean,
        nightOn: Boolean,
        shownThisNight: Boolean,
        screenOffAt: Long,
        now: Long,
        overlayShowing: Boolean,
    ): Boolean {
        if (!enabled || !nightOn || overlayShowing) return false
        if (!shownThisNight) return true
        return screenOffAt == 0L || now - screenOffAt >= Timing.UNLOCK_CARD_GAP
    }
}
