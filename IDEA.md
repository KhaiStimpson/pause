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

## After real nights (v1.2)

Pause is a personal tool for now, so these changes come from real nights out rather than store requirements. Three things went wrong in practice. Prompts were too easy to get past, nudges got ignored, and on unplanned nights Pause never got started. Everything below stays on the phone, and there are no social features.

### Prompts that make you think

Hold to continue became muscle memory. A hold proves you meant to tap, but it doesn't make you stop and think.

- **Type it back.** To continue, you retype a short phrase shown on the prompt, like “I’ll still want this in the morning.” **Go home** stays the large default button, and **Write it down instead** stays where it is.
- **Phrases rotate.** Each app open picks a different phrase from a small pool, so you can't type one from memory. You can set a phrase for each app, for example “Sam can wait till morning” for Messages.
- **Forgiving matching.** Matching ignores case, punctuation and extra spaces, and allows one wrong letter for every 12 characters. The point is to slow you down, not to test your spelling.
- **Stricter later in the night.** Phrases get longer after more drinks are logged (see below) and after the second skip in a night. The grace period shrinks from 10 minutes to 5 once you're past your usual pace.
- **Typed phrases are kept for the morning**, along with the app and the time, so you can see what you got past.

The 1.5-second hold stays available as a setting for apps that only need a light prompt.

### Drink log

- **+1 drink** and **+1 water** actions on the ongoing notification, on the active screen and on the widget. Tapping one takes a second and never opens the app.
- Tapping **+1 drink** with no night running starts one, using your last focus and apps.
- During the night the counts aren't shown anywhere, so there's no scoreboard to play against. They appear in the morning timeline.
- An **Undo** button stays on the notification for 10 seconds after each tap, for double taps.

### Nudges that keep up with you

A fixed nudge every 30 minutes was too often early in the night and not often enough late. People also swiped nudges away, and the lines felt generic.

- **Ramp up.** Proposed starting defaults: the first nudge comes 45 minutes after the start, the gap shrinks by 5 minutes after each nudge, and it never drops below 15 minutes.
- **Adapt to pace.** More than 2 drinks logged in the last hour brings the next nudge forward to 15 minutes. A logged water pushes the next nudge back by 10 minutes. These numbers are starting guesses to tune after a few nights.
- **Check-ins with answers.** Some nudges ask a question instead of making a statement: “How’s it going?” with **Good**, **Getting loose** and **Need a reset**. **Getting loose** tightens the pace the same way a fast drink rate does. **Need a reset** opens the reset screen. Answers go on the morning timeline. A nudge that's swiped away without an answer counts as one, and two in a row make the next nudge a check-in.
- **Your own lines.** Add, edit and turn off lines in each focus's pool. Lines you wrote come up twice as often as built-in ones.
- **Situational lines.** Optional tags before you start, like **with work people**, **with family** and **date**. Each tag adds a few lines to the pool, such as “Work people: no venting about your manager.”

### Starting on nights you didn't plan

The tile and widget only work if you remember them. On a night you didn't plan, nobody remembers. Pause asks; it never starts a night without your tap, except through **+1 drink**.

- **Evening window.** Choose days and a time window, like Thursday to Saturday from 7pm to 2am. Inside the window, opening a watched app without a night running shows a small prompt: “Out tonight?” with **Start night** and **Not tonight**. **Not tonight** stops the question until the next window. This needs the accessibility service to watch for app opens inside the window as well as during a night, so the disclosure and ready check need rewording to match.
- **Places.** Save a few places, like the area around your usual pubs or a friend's flat. Arriving at one inside the evening window sends “Out tonight?” with **Start night**. Geofences run on the phone using the platform location APIs, and no location history is kept. This needs background location permission, which the ready check explains and lets you skip.
- **First drink.** Tapping **+1 drink** on the widget or a Quick Settings tile starts a night if none is running.

### Mornings

- **Night timeline.** A single list in time order showing when the night started, each drink and water, check-in answers, app prompts with the phrase you typed or **went home**, resets and saved messages. Plain times and facts, no scores. This means storing events, not just the counts kept now. Events are deleted with the night after 30 days.
- **Morning question.** **One line for next time** becomes a question: “Anything you'd do differently?” The answer is still optional, and it still becomes the note for your next night. The timeline sits above it, so you answer after seeing what happened.

### Open questions

- Is typing a phrase too hard late in the night? Test it at the end of a real night before deciding whether hold stays the default for any app.
- How often should check-ins replace line nudges? Starting guess: every third nudge, plus after two swiped-away nudges in a row.
- Places need background location. If that permission feels like too much, the evening window together with **+1 drink** may be enough.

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

### Status (2 December 2026): v1.2

v1.2 is built: type-back prompts with rotating, per-app and longer-later phrases (light prompts keep the hold), forgiving matching, the drink log on the ongoing notification, active screen, widget and a **+1 drink** Quick Settings tile, ramping and pace-adapting nudges, check-ins with answers, custom and situational lines, the evening window, places, the night timeline and the morning question. The pure rules are in `Rules.kt` with tests in `RulesTest.kt`. Screenshots are in `screenshots/v1.2`.

Decisions made while building, to revisit after real nights:

- The ongoing notification has room for three actions: **+1 drink**, **+1 water** and **I need a reset**. For 10 seconds after a tap, **Undo** takes the reset slot. **End night** moved off the ongoing notification; it stays on the active screen (hold) and on the 15-minute warning.
- "Past your usual pace" means more drinks so far than your average drinks per hour on earlier nights allows (1.5 an hour with no history). Phrases step up at 4 and 7 drinks, after the second skip, or after a **Getting loose** answer.
- An app's own phrase is used as-is early on, and gets a longer tail ("Sam can wait till morning. Not tonight") later.
- Places use the platform `LocationManager` proximity alerts (300 m), not Play Services. "Save where I am now" is the only way to add one.
- Debug builds export `AlarmReceiver` so nudges can be fired from adb (`adb shell am broadcast -n app.pause.night/.AlarmReceiver -a app.pause.night.NUDGE`). Release builds don't.

### Scope

| Build | What’s in it |
|---|---|
| **v1** | Setup, app picker, active screen, nudges with rotating lines, app prompts with hold to continue, reset, hold to end night, ongoing notification, ready check, test nudge, reboot restore |
| **v1.1** | Sleep on it, morning screen, Quick Settings tile, widget, Get home and trusted contact |
| **v1.2** | Type-back prompts, drink log, nudges that ramp and adapt, check-in answers, custom nudge lines, unplanned-night starts, night timeline, morning question. See [After real nights](#after-real-nights-v12) |
| **Later** | Heading-out reminder, Add an hour on the active screen, app suggestions in the picker |

### Check these flows on your phone before a night out

- Start a session in one tap after setup and see or snooze a test nudge without opening Pause.
- Start a session from the Quick Settings tile without opening Pause.
- Open a selected app from the launcher, a notification, or Recents on your phone and get one prompt on entry.
- Go home and get prompted again on reopening, or hold to continue and switch back within the grace period without a repeat prompt.
- Tap **Continue** briefly and confirm the prompt stays up.
- Write a message in Sleep on it and confirm it comes back the next morning, and that nothing was sent.
- Restart the phone during a session and confirm reminders and prompts resume.
- End the night or let it expire and confirm that app prompts and reminders stop.
