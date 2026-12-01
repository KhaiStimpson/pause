# Pause

Pause is a small Android app that gives you a chance to think while you’re drinking. Before the first drink, you decide what you want to remember and which apps you want to think twice about opening. During the night, Pause brings those decisions back when they’re easy to forget. The next morning, it hands back anything you decided to sleep on.

Design mockups: [mockups/pause-mockups.html](mockups/pause-mockups.html)

## Before the first drink

Choose **Slow down**, **Listen more**, or **Leave it till tomorrow** as your focus for the night. You can add a note in your own words, like “Let people finish. If I’m getting loud, ask a question.” Pause remembers your last focus and note so you can tap **Start night** and put the phone away.

You can also choose installed apps that should prompt you when opened. Start with the apps you personally tend to regret using after a few drinks. Each selected app can have its own line or use “What did you open this for?” as the default. The list and wording stay on your phone.

The picker suggests a few apps that aren’t social media but are common regrets: Phone, banking, food delivery and shopping. Suggestions are only shown, never turned on for you.

**Ride home.** Optionally pick a ride app or save a home address, and one trusted contact. These show up as **Get home** and **Call [name]** during the night.

### Starting without opening the app

Forgetting to start is the most likely way Pause fails, so starting the night shouldn’t need the app.

- **Quick Settings tile.** One tap starts the night with your last focus, note and apps. During a night, the tile shows it’s on and opens the active screen.
- **Home-screen widget.** Shows your saved focus and a **Start** button.
- **Heading-out reminder (optional).** Pick days and a time, like Friday at 8:30pm. Pause sends “Heading out tonight?” with a **Start night** action. Off by default.

### Ready check

The first time you start a night, and again whenever something breaks, Pause checks the things that silently stop it working.

- Notification permission (Android 13 and later).
- Battery optimisation. Some phones (Samsung, Xiaomi, OnePlus) kill background apps, so Pause links to the right setting for your phone.
- The accessibility service for app-opening prompts, if you turned prompts on. This screen is also the prominent disclosure Google Play requires: Pause only sees which app is in front, only during a night, and nothing leaves the phone.
- A test nudge, so you can confirm it arrives while the phone is locked.

## During the night

**Ongoing notification.** While a night is on, a quiet, low-priority notification shows “Night on · ends 1:42am” with **I need a reset** and **End night** actions. It keeps the session visible and helps Pause survive battery savers.

**Scheduled nudges.** About every 30 minutes, Pause sends a short reminder based on your focus. Each reminder gives you one thing you can do immediately. The lock-screen preview says “Quick check-in,” and the notification gives you **Snooze 15 min** and **I need a reset** actions.

- **Slow down.** “Someone ordering another round? ‘I’m good for now’ is a complete sentence.”
- **Listen more.** “Let them finish. Then ask a question before you jump in.”
- **Leave it till tomorrow.** “If the text starts with ‘I’ve been meaning to say this,’ save it for tomorrow.”

Each focus has a pool of 8 to 10 lines that rotate without repeats in a night, so the nudges don’t become wallpaper. You can add your own lines to the pool. Your note shows up as one of the nudges.

**App-opening prompts.** When you open a selected app during a session, Pause puts a short prompt over it. A prompt for Instagram might say this.

> **What did you open Instagram for?**  
> If it’s to send that DM, give it until morning.
>
> **Go home** · **Hold to continue** · **Write it down instead**

**Go home** is the large, default button and returns you to your home screen. If you reopen Instagram, Pause asks again. **Hold to continue** needs a press of about 1.5 seconds, so it can’t be a reflex tap. It dismisses the prompt and gives that app a 10-minute grace period, so switching back and forth doesn’t keep interrupting you. **Write it down instead** opens Sleep on it. Apps you haven’t selected open as usual.

**Sleep on it.** A place to write the message you want to send right now. Pause keeps it on your phone and brings it back at 10am the next day. There is no send button, on purpose. Writing it out takes the edge off the urge, and the morning decides whether it gets sent. You can reach it from the active screen, from an app prompt, and from the **Leave it till tomorrow** nudges.

**I need a reset.** Tap the large button on the active screen for a concrete next step. “Put the glass down. Take a breath. If the conversation’s getting heated, say ‘I’m going to grab some water’ and step away.” The reset screen paces one slow breath, offers **Another one** for a different step, and links to **Get home** and your trusted contact.

**End night.** Ending is a press-and-hold, so a tipsy thumb can’t end the session by accident. It dismisses any active prompt and clears pending reminders. The session also ends automatically after four hours. A notification 15 minutes before the end offers **Add an hour**. The 30-minute reminder interval, 10-minute grace period, and four-hour session are proposed starting defaults.

## The next morning

At 10am the day after a night, Pause sends one notification: “Morning. You saved 1 message last night.” If nothing was saved, it sends nothing.

The morning screen shows:

- **What happened**, as plain counts: app prompts, times you went home, resets. No streaks, scores or judgement.
- **Saved messages**, each with **Delete**, **Copy** and **Keep**. Copy puts the text on the clipboard so you can send it yourself if you still mean it.
- **One line for next time** (optional). Whatever you write becomes the note for your next night, so you can change it before you start.

Morning data stays on the phone, and old nights are deleted after 30 days.

## First Android build

Keep setup and the active session on one main screen, with a separate picker for the app list. Use local notifications and add a **Send a test nudge** button so you can check the reminder sober with the phone locked. App-opening prompts are opt-in and can use an Android Accessibility service to detect app changes and show the prompt. Use the app identity only, with screen-content retrieval disabled. Draw the prompt as an accessibility overlay so Pause doesn’t need the separate “display over other apps” permission. Use `GLOBAL_ACTION_HOME` for **Go home**. [Android AccessibilityService documentation](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)

If the app goes to Google Play, review the Accessibility API requirements for disclosure, consent, and using the narrowest available permission. [Google Play Accessibility API policy](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en)

**Keeping the session alive.** Save the session start, end time and focus to local storage, not just memory. On reboot (`BOOT_COMPLETED`), restore an unexpired session and re-schedule its reminders. The accessibility service also restores when it reconnects, because on slow phones it can connect minutes before the boot broadcast arrives.

**Timing.** Inexact alarms were tested and Android gave the end-of-night alarm a window of up to an hour. Pause now uses exact alarms when the user allows them (an optional row in the ready check) and inexact ones otherwise. Either way, prompts and the active screen stop at the end time even if the end alarm is late.

**Lessons from testing on the emulator.**

- System dialogs such as “App isn’t responding”, the share sheet and permission requests come from other packages. They must not count as leaving the app, or they dismiss the prompt and leave the app unguarded.
- Hold-to-continue and hold-to-end are timed with the clock, not an animation. With “Remove animations” turned on, animations finish instantly and a tap counted as a full hold.

**Known limits.** Write these down so nobody fixes them later by reading screen content.

- A site opened in a browser, like Instagram in Chrome, won’t trigger a prompt. Users can add their browser to the list if that’s their habit.
- Pause can’t prompt for one person or one chat, only for a whole app.
- If the user turns off the accessibility service mid-night, prompts stop. The ongoing notification should change to say so.

### Status (1 December 2026)

The first build is in `app/`: setup, app picker with per-app lines, ready check and disclosure, active night, check-ins, app prompts with hold to continue, reset, Sleep on it, morning screen, hold to end, Quick Settings tile, widget, Get home and a trusted contact. Not built yet: the heading-out reminder and custom nudge lines. Add an hour only exists as an action on the 15-minute warning notification.

Build with `gradlew assembleRelease`. Unit tests for the prompt rules are in `app/src/test`.

### Scope

| Build | What’s in it |
|---|---|
| **v1** | Setup, app picker, active screen, nudges with rotating lines, app prompts with hold to continue, reset, hold to end night, ongoing notification, ready check, test nudge, reboot restore |
| **v1.1** | Sleep on it, morning screen, Quick Settings tile, widget, Get home and trusted contact |
| **Later** | Heading-out reminder, custom nudge lines, Add an hour, app suggestions in the picker |

### Check these flows on your phone before a night out

- Start a session in one tap after setup and see or snooze a test nudge without opening Pause.
- Start a session from the Quick Settings tile without opening Pause.
- Open a selected app from the launcher, a notification, or Recents on your phone and get one prompt on entry.
- Go home and get prompted again on reopening, or hold to continue and switch back within the grace period without a repeat prompt.
- Tap **Continue** briefly and confirm the prompt stays up.
- Write a message in Sleep on it and confirm it comes back the next morning, and that nothing was sent.
- Restart the phone during a session and confirm reminders and prompts resume.
- End the night or let it expire and confirm that app prompts and reminders stop.
