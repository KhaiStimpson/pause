package app.pause.night

/** Everything Pause says. Each line gives one thing you can do right now. */
object Lines {

    private val slowDown = listOf(
        "Someone ordering another round? “I’m good for now” is a complete sentence.",
        "Next drink: make it a water. Nobody’s counting but you.",
        "Put the glass down between sips. It lasts longer than you think.",
        "Before you order, check the time. Is this the one you’ll feel tomorrow?",
        "Eat something. Chips count.",
        "Halfway through this one? Order a soft drink next.",
        "If you’re keeping up with someone, stop. Drink at your own pace.",
        "Step outside for five minutes. The drink will still be there.",
        "Sip, don’t gulp. Set it down after each one.",
    )

    private val listenMore = listOf(
        "Let them finish. Then ask a question before you jump in.",
        "Ask someone how their week actually went, then listen to the answer.",
        "If you’ve told the same story twice tonight, let someone else talk.",
        "Notice who hasn’t said much. Ask them something.",
        "Count to two before you reply.",
        "If you’re getting loud, lower your voice and lean in instead.",
        "Ask a follow-up question. “What happened next?” works.",
        "Don’t correct anyone tonight. Let small things go.",
        "Put your phone face down while someone’s talking.",
    )

    private val tomorrow = listOf(
        "If the text starts with “I’ve been meaning to say this,” save it for tomorrow.",
        "Want to message someone? Write it in Sleep on it. Decide in the morning.",
        "No big decisions tonight. Money, plans and feelings can wait till morning.",
        "Thinking of calling your ex? Write it down instead.",
        "Hold off on posting. If it’s still funny tomorrow, post it then.",
        "Don’t start a serious conversation tonight. Book it for tomorrow.",
        "No online shopping after midnight. Leave it in the basket.",
        "If you’re typing a long message, stop and save it in Pause.",
        "Agreeing to something big? Say “let’s talk tomorrow.”",
    )

    fun pool(focus: Focus, note: String): List<String> {
        val base = when (focus) {
            Focus.SLOW_DOWN -> slowDown
            Focus.LISTEN_MORE -> listenMore
            Focus.TOMORROW -> tomorrow
        }
        return if (note.isBlank()) base else base + note.trim()
    }

    /** Default prompt body when an app has no line of its own. */
    fun defaultPromptBody(focus: Focus): String = when (focus) {
        Focus.SLOW_DOWN -> "If it can wait till you’re home, let it wait."
        Focus.LISTEN_MORE -> "The people in front of you are better company."
        Focus.TOMORROW -> "If it can wait till morning, give it until morning."
    }

    const val DEFAULT_LINE = "What did you open this for?"

    data class Reset(val title: String, val body: String)

    val resets = listOf(
        Reset("Put the glass down.", "Take a breath. If the conversation’s getting heated, say “I’m going to grab some water” and step away."),
        Reset("Get some water.", "Go to the bar and ask for a glass of water. Drink all of it before anything else."),
        Reset("Step outside.", "Say “I’m getting some air” and go outside for five minutes. Breathe slowly."),
        Reset("Go to the bathroom.", "Splash cold water on your face. Look in the mirror and ask: how am I doing?"),
        Reset("Sit down.", "Find a seat for a few minutes. Let the room slow down."),
        Reset("Change the subject.", "If it’s getting tense, ask someone an easy question. “Any plans this weekend?”"),
        Reset("Check the time.", "Decide now what time you’re leaving. Tell one person so they can hold you to it."),
        Reset("Put your phone away.", "Whatever you were about to send can wait. Put the phone in your pocket."),
    )
}
