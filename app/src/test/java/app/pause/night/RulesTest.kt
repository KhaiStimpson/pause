package app.pause.night

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.random.Random

class PhrasesTest {

    @Test fun exactPhraseMatches() = assertTrue(Phrases.matches("I’ll still want this in the morning", "I’ll still want this in the morning"))

    @Test fun ignoresCasePunctuationAndSpaces() {
        assertTrue(Phrases.matches("  ill STILL want   this in the morning!! ", "I’ll still want this in the morning"))
        assertTrue(Phrases.matches("I'll still want this in the morning", "I’ll still want this in the morning"))
    }

    @Test fun allowsOneWrongLetterPerTwelveCharacters() {
        val phrase = "I’ll still want this in the morning" // 34 normalized characters: 2 mistakes allowed
        assertEquals(2, Phrases.allowedMistakes(phrase))
        assertTrue(Phrases.matches("ill stll want this in the mornin", phrase))
        assertFalse(Phrases.matches("ill stll wnt this in the mornin", phrase))
    }

    @Test fun shortPhrasesMustBeExact() {
        // "this can wait" is 13 characters: 1 mistake.
        assertTrue(Phrases.matches("this can wait", "This can wait"))
        assertTrue(Phrases.matches("this cn wait", "This can wait"))
        // "not right now" is 13: one mistake allowed, two not.
        assertFalse(Phrases.matches("nt rght now", "Not right now"))
    }

    @Test fun emptyNeverMatches() = assertFalse(Phrases.matches("   ", "a"))

    @Test fun somethingElseDoesNotMatch() = assertFalse(Phrases.matches("whatever", "This can wait until tomorrow"))

    @Test fun phrasesRotateBetweenOpens() {
        val r = Random(1)
        var last: String? = null
        repeat(50) {
            val p = Phrases.pick(0, null, last, r)
            assertNotEquals(last, p)
            last = p
        }
    }

    @Test fun phrasesGetLongerLaterInTheNight() {
        assertEquals(0, Phrases.level(drinks = 0, skips = 0))
        assertEquals(1, Phrases.level(drinks = 4, skips = 0))
        assertEquals(1, Phrases.level(drinks = 0, skips = 2))
        assertEquals(0, Phrases.level(drinks = 0, skips = 1))
        assertEquals(2, Phrases.level(drinks = 7, skips = 0))
        assertEquals(2, Phrases.level(drinks = 9, skips = 5))
        assertEquals(1, Phrases.level(drinks = 0, skips = 0, loose = true))
        val shortest = Phrases.pool(0).maxOf { it.length }
        val longer = Phrases.pool(2).minOf { it.length }
        assertTrue(longer > shortest)
    }

    @Test fun appPhraseUsedEarlyAndExtendedLater() {
        assertEquals("Sam can wait till morning", Phrases.pick(0, "Sam can wait till morning", null))
        val later = Phrases.pick(2, "Sam can wait till morning", null, Random(3))
        assertTrue(later.startsWith("Sam can wait till morning. "))
        val next = Phrases.pick(2, "Sam can wait till morning", later, Random(3))
        assertNotEquals(later, next)
    }
}

class PaceTest {
    private val m = Timing.MINUTE

    @Test fun rampsFrom45MinutesDownTo15() {
        assertEquals(45 * m, Pace.gapAfter(0))
        assertEquals(40 * m, Pace.gapAfter(1))
        assertEquals(35 * m, Pace.gapAfter(2))
        assertEquals(15 * m, Pace.gapAfter(6))
        assertEquals(15 * m, Pace.gapAfter(20))
    }

    @Test fun moreThanTwoDrinksInAnHourIsFast() {
        val now = 10 * 60 * m
        assertFalse(Pace.isFast(listOf(now - 50 * m, now - 10 * m), now))
        assertTrue(Pace.isFast(listOf(now - 50 * m, now - 30 * m, now - 1 * m), now))
        // Older drinks don't count.
        assertFalse(Pace.isFast(listOf(now - 90 * m, now - 70 * m, now - 1 * m), now))
    }

    @Test fun fastPaceBringsNextNudgeForwardTo15Minutes() {
        val now = 1000 * m
        assertEquals(now + 15 * m, Pace.tightened(now + 40 * m, now))
        // Never pushes a nudge that's already sooner further away.
        assertEquals(now + 5 * m, Pace.tightened(now + 5 * m, now))
    }

    @Test fun waterPushesNextNudgeBack10Minutes() = assertEquals(50 * m, Pace.afterWater(40 * m))

    @Test fun everyThirdNudgeIsACheckIn() {
        assertFalse(Pace.isCheckIn(sent = 0, ignoredInRow = 0))
        assertFalse(Pace.isCheckIn(sent = 1, ignoredInRow = 0))
        assertTrue(Pace.isCheckIn(sent = 2, ignoredInRow = 0))
        assertFalse(Pace.isCheckIn(sent = 3, ignoredInRow = 0))
        assertTrue(Pace.isCheckIn(sent = 5, ignoredInRow = 0))
    }

    @Test fun twoSwipedAwayInARowMakesTheNextACheckIn() {
        assertFalse(Pace.isCheckIn(sent = 3, ignoredInRow = 1))
        assertTrue(Pace.isCheckIn(sent = 3, ignoredInRow = 2))
    }

    @Test fun graceShrinksPastUsualPace() {
        val start = 0L
        val twoHours = 120 * m
        assertFalse(Pace.pastUsualPace(3, start, twoHours, usualRate = 2.0))
        assertTrue(Pace.pastUsualPace(5, start, twoHours, usualRate = 2.0))
        // No history: default 1.5 an hour, and the first hour counts as a full hour.
        assertFalse(Pace.pastUsualPace(1, start, 10 * m, usualRate = null))
        assertTrue(Pace.pastUsualPace(2, start, 10 * m, usualRate = null))
        assertEquals(10 * m, Pace.grace(false))
        assertEquals(5 * m, Pace.grace(true))
    }

    @Test fun ownLinesComeUpTwiceAsOftenWithoutBackToBackRepeats() {
        val built = listOf("a", "b", "c", "d")
        repeat(300) { seed ->
            val order = Pace.order(built, listOf("mine"), Random(seed))
            assertEquals(6, order.size)
            assertEquals(2, order.count { it == "mine" })
            for (i in 1 until order.size) assertNotEquals("seed $seed: $order", order[i - 1], order[i])
        }
    }

    @Test fun tagsAndCustomLinesJoinTonightsPool() {
        val custom = listOf(
            CustomLine(1, Focus.SLOW_DOWN, "Mine"),
            CustomLine(2, Focus.SLOW_DOWN, "Off", enabled = false),
            CustomLine(3, Focus.LISTEN_MORE, "Other focus"),
        )
        val disabled = setOf(Lines.base(Focus.SLOW_DOWN).first())
        val lines = Lines.tonight(Focus.SLOW_DOWN, setOf(Tag.WORK), "", custom, disabled)
        assertEquals(2, lines.count { it == "Mine" })
        assertFalse("Off" in lines)
        assertFalse("Other focus" in lines)
        assertFalse(disabled.first() in lines)
        assertTrue(lines.any { it.startsWith("Work people:") })
    }
}

class EveningWindowTest {
    private fun at(day: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        // Week of Sunday 6 Dec 2026.
        set(2026, Calendar.DECEMBER, 6, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
        while (get(Calendar.DAY_OF_WEEK) != day) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    private val thuToSat = EveningWindow(true, setOf(Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY), 19 * 60, 2 * 60)

    @Test fun insideOnASelectedEvening() = assertTrue(thuToSat.contains(at(Calendar.FRIDAY, 21)))

    @Test fun afterMidnightBelongsToTheNightBefore() {
        // 1am Sunday is still Saturday's window; 1am Thursday isn't (Wednesday isn't selected).
        assertTrue(thuToSat.contains(at(Calendar.SUNDAY, 1)))
        assertFalse(thuToSat.contains(at(Calendar.THURSDAY, 1)))
        assertEquals(thuToSat.windowStart(at(Calendar.FRIDAY, 23)), thuToSat.windowStart(at(Calendar.SATURDAY, 1, 30)))
    }

    @Test fun outsideTheTimes() {
        assertFalse(thuToSat.contains(at(Calendar.FRIDAY, 18, 59)))
        assertFalse(thuToSat.contains(at(Calendar.SATURDAY, 2, 0)))
        assertFalse(thuToSat.contains(at(Calendar.MONDAY, 21)))
    }

    @Test fun offMeansNever() = assertNull(thuToSat.copy(enabled = false).windowStart(at(Calendar.FRIDAY, 21)))

    @Test fun sameDayWindow() {
        val w = EveningWindow(true, setOf(Calendar.FRIDAY), 17 * 60, 23 * 60)
        assertTrue(w.contains(at(Calendar.FRIDAY, 22)))
        assertFalse(w.contains(at(Calendar.FRIDAY, 23, 30)))
    }

    @Test fun notTonightLastsUntilTheNextWindow() {
        val friday = at(Calendar.FRIDAY, 21)
        val start = thuToSat.windowStart(friday)!!
        assertTrue(Unplanned.shouldAsk(thuToSat, friday, nightOn = false, notTonightWindow = 0))
        assertFalse(Unplanned.shouldAsk(thuToSat, friday, nightOn = false, notTonightWindow = start))
        assertFalse(Unplanned.shouldAsk(thuToSat, at(Calendar.SATURDAY, 1), nightOn = false, notTonightWindow = start))
        assertTrue(Unplanned.shouldAsk(thuToSat, at(Calendar.SATURDAY, 20), nightOn = false, notTonightWindow = start))
        assertFalse(Unplanned.shouldAsk(thuToSat, friday, nightOn = true, notTonightWindow = 0))
    }
}

class TimelineTest {
    @Test fun describesEventsPlainly() {
        assertEquals("Instagram: went home", Timeline.describe(Event(1, 1, 0, EventKind.PROMPT, "Instagram", "went home")))
        assertEquals("Check-in: Getting loose", Timeline.describe(Event(1, 1, 0, EventKind.CHECK_IN, text = "Getting loose")))
        assertEquals("Saved a message to Sam", Timeline.describe(Event(1, 1, 0, EventKind.SAVED, text = "Sam")))
    }

    @Test fun countsLine() {
        val e = listOf(
            Event(1, 1, 0, EventKind.DRINK), Event(2, 1, 0, EventKind.DRINK), Event(3, 1, 0, EventKind.WATER),
            Event(4, 1, 0, EventKind.PROMPT, "Messages", "went home"), Event(5, 1, 0, EventKind.PROMPT, "Messages", "typed “x”"),
        )
        assertEquals("2 drinks · 1 water · 2 app prompts · 1 went home · 0 resets", Timeline.counts(e))
    }
}
