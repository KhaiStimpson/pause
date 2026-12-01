# Pause

Pause is a small Android app that gives you a chance to think while you’re drinking. Before the first drink, you decide what you want to remember and which apps you want to think twice about opening. During the night, Pause brings those decisions back when they’re easy to forget.

## Before the first drink

Choose **Slow down**, **Listen more**, or **Leave it till tomorrow** as your focus for the night. You can add a note in your own words, like “Let people finish. If I’m getting loud, ask a question.” Pause remembers your last focus and note so you can tap **Start night** and put the phone away.

You can also choose installed apps that should prompt you when opened. Start with the apps you personally tend to regret using after a few drinks. Each selected app can have its own line or use “What did you open this for?” as the default. The list and wording stay on your phone.

## During the night

**Scheduled nudges.** About every 30 minutes, Pause sends a short reminder based on your focus. Each reminder gives you one thing you can do immediately. The lock-screen preview says “Quick check-in,” and the notification gives you a **Snooze 15 min** action.

- **Slow down.** “Someone ordering another round? ‘I’m good for now’ is a complete sentence.”
- **Listen more.** “Let them finish. Then ask a question before you jump in.”
- **Leave it till tomorrow.** “If the text starts with ‘I’ve been meaning to say this,’ save it for tomorrow.”

**App-opening prompts.** When you open a selected app during a session, Pause puts a short prompt over it. A prompt for Instagram might say this.

> **What did you open Instagram for?**  
> If it’s to send that DM, give it until morning.
>
> **Go home** · **Continue to Instagram**

**Go home** returns you to your home screen. If you reopen Instagram, Pause asks again. **Continue** dismisses the prompt and gives that app a 10-minute grace period, so switching back and forth doesn’t keep interrupting you. Apps you haven’t selected open as usual.

**I need a reset.** Tap the large button on the active screen for a concrete next step. “Put the glass down. Take a breath. If the conversation’s getting heated, say ‘I’m going to grab some water’ and step away.”

**End night.** One tap dismisses any active prompt and clears pending reminders. The session also ends automatically after four hours. The 30-minute reminder interval, 10-minute grace period, and four-hour session are proposed starting defaults.

## First Android build

Keep setup and the active session on one main screen, with a separate picker for the app list. Use local notifications and add a **Send a test nudge** button so you can check the reminder sober with the phone locked. App-opening prompts are opt-in and can use an Android Accessibility service to detect app changes and show the prompt. Use the app identity only, with screen-content retrieval disabled. [Android AccessibilityService documentation](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)

If the app goes to Google Play, review the Accessibility API requirements for disclosure, consent, and using the narrowest available permission. [Google Play Accessibility API policy](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en)

Check these flows on your phone before trying the first build on a night out.

- Start a session in one tap after setup and see or snooze a test nudge without opening Pause.
- Open a selected app from the launcher, a notification, or Recents on your phone and get one prompt on entry.
- Go home and get prompted again on reopening, or continue and switch back within the grace period without a repeat prompt.
- End the night or let it expire and confirm that app prompts and reminders stop.
