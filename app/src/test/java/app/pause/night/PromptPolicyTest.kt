package app.pause.night

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PromptPolicyTest {
    private val ig = "com.instagram.android"
    private val launcher = "com.google.android.apps.nexuslauncher"
    private val selected = setOf(ig)
    private val now = 1_000_000L

    private fun prompt(pkg: String = ig, previous: String? = launcher, grace: Long? = null, nightOn: Boolean = true, showing: Boolean = false) =
        PromptPolicy.shouldPrompt(pkg, previous, selected, grace, now, nightOn, showing)

    @Test fun promptsWhenSelectedAppOpensFromLauncher() = assertTrue(prompt())

    @Test fun noPromptOutsideANight() = assertFalse(prompt(nightOn = false))

    @Test fun noPromptForAppsNotChosen() = assertFalse(prompt(pkg = "com.android.chrome"))

    @Test fun onlyOnePromptOnEntry() = assertFalse(prompt(previous = ig))

    @Test fun noPromptWhileOneIsShowing() = assertFalse(prompt(showing = true))

    @Test fun graceLetsAppOpenFreely() = assertFalse(prompt(grace = now + Timing.GRACE))

    @Test fun promptsAgainAfterGraceEnds() = assertTrue(prompt(grace = now - 1))

    @Test fun reopeningAfterGoingHomePromptsAgain() {
        // Instagram -> prompt -> Go home (launcher) -> Instagram again.
        assertTrue(prompt(previous = launcher))
    }

    private fun card(enabled: Boolean = true, nightOn: Boolean = true, shown: Boolean = true, offAt: Long = now - Timing.UNLOCK_CARD_GAP, overlay: Boolean = false) =
        PromptPolicy.shouldShowUnlockCard(enabled, nightOn, shown, offAt, now, overlay)

    @Test fun unlockCardAfterScreenOffLongEnough() = assertTrue(card())

    @Test fun noUnlockCardForAQuickLock() = assertFalse(card(offAt = now - Timing.UNLOCK_CARD_GAP + 1))

    @Test fun firstUnlockOfTheNightAlwaysShowsCard() = assertTrue(card(shown = false, offAt = now - 1))

    @Test fun unknownScreenOffCountsAsLong() = assertTrue(card(offAt = 0))

    @Test fun noUnlockCardWhenOffOrNoNightOrPromptUp() {
        assertFalse(card(enabled = false))
        assertFalse(card(nightOn = false))
        assertFalse(card(overlay = true))
    }

    @Test fun shadeAndKeyboardDoNotCountAsLeaving() {
        assertTrue(PromptPolicy.isPassThrough("com.android.systemui", "app.pause.night", emptySet(), false))
        assertTrue(PromptPolicy.isPassThrough("com.google.android.inputmethod.latin", "app.pause.night", setOf("com.google.android.inputmethod.latin"), false))
    }

    @Test fun systemDialogsDoNotDismissThePrompt() {
        // Found on the emulator: "Chrome isn't responding" comes from package "android".
        assertTrue(PromptPolicy.isPassThrough("android", "app.pause.night", emptySet(), true))
        assertTrue(PromptPolicy.isPassThrough("com.google.android.permissioncontroller", "app.pause.night", emptySet(), true))
    }

    @Test fun pauseItselfOnlyPassesThroughWhileThePromptShows() {
        assertTrue(PromptPolicy.isPassThrough("app.pause.night", "app.pause.night", emptySet(), promptShowing = true))
        // Opening Pause's own screen (Write it down instead) counts as leaving the app.
        assertFalse(PromptPolicy.isPassThrough("app.pause.night", "app.pause.night", emptySet(), promptShowing = false))
    }

    @Test fun morningIsNextTenAm() {
        val c = Calendar.getInstance().apply { set(2026, 11, 4, 23, 30, 0) }
        val m = Calendar.getInstance().apply { timeInMillis = Night.nextMorning(c.timeInMillis) }
        assertEquals(5, m.get(Calendar.DAY_OF_MONTH))
        assertEquals(10, m.get(Calendar.HOUR_OF_DAY))

        val early = Calendar.getInstance().apply { set(2026, 11, 5, 1, 42, 0) }
        val m2 = Calendar.getInstance().apply { timeInMillis = Night.nextMorning(early.timeInMillis) }
        assertEquals(5, m2.get(Calendar.DAY_OF_MONTH))
    }

    @Test fun linesRotateWithoutRepeats() {
        val pool = Lines.pool(Focus.LISTEN_MORE, "My note")
        var s = Session(1, 0, 1, Focus.LISTEN_MORE, "My note", 0, 1, Lines.tonight(Focus.LISTEN_MORE, emptySet(), "My note", emptyList(), emptySet()), 0)
        val seen = mutableSetOf<String>()
        repeat(pool.size) { seen += Night.nextLine(s); s = s.copy(pos = s.pos + 1) }
        assertEquals(pool.size, seen.size)
        assertTrue("My note" in seen)
    }
}
