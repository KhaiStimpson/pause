# Pause

**A small Android app that gives you a chance to think while you're drinking.**

Before the first drink, you decide what kind of night you want and which apps you'd rather not open on autopilot. During the night, Pause brings those decisions back right when they're easiest to forget. The next morning, it shows you what happened, without scores or judgement.

<table>
  <tr>
    <td align="center" width="33%"><img src="screenshots/v1.2/01-home.png" alt="Choosing a focus for the night" width="260"></td>
    <td align="center" width="33%"><img src="screenshots/v1.2/13b-type-back-typed.png" alt="A prompt over Messages asking you to type a phrase to continue" width="260"></td>
    <td align="center" width="33%"><img src="screenshots/v1.2/18-morning.png" alt="The morning timeline of last night" width="260"></td>
  </tr>
  <tr>
    <td align="center"><b>Before you go out</b><br>Pick a focus and a note to self</td>
    <td align="center"><b>During the night</b><br>A pause before the apps you'll regret</td>
    <td align="center"><b>The next morning</b><br>What happened, in plain facts</td>
  </tr>
</table>

## How it works

### Before the first drink

Choose what you want from tonight: **Slow down**, **Listen more** or **Leave it till tomorrow**. Add a note in your own words, like *"Let people finish. If I'm getting loud, ask a question."* Optionally tag who you're out with (work people, family, a date) and Pause adds a few lines that fit.

Then pick the apps you tend to regret opening after a few drinks: Messages, Instagram, your banking app, food delivery, the Phone. Tap **Start night** and put your phone away. You can also start from a Quick Settings tile or the home-screen widget without opening the app.

### During the night

- **Nudges.** Short, practical reminders based on your focus, like *"Let them finish. Then ask a question before you jump in."* They start gently and come more often as the night goes on. Some are quick check-ins ("How's it going?") you answer with one tap.
- **A pause before risky apps.** Open one of your chosen apps and Pause asks what you opened it for. **Go home** is the big, easy button. To carry on, you type a short phrase back, like *"Sam can wait till morning. Not tonight"*. That's enough to make you actually think instead of tapping through on reflex.
- **Sleep on it.** Write the message you're dying to send. There's no send button, on purpose. Pause keeps it and hands it back in the morning.
- **I need a reset.** One big button for a concrete next step: put the glass down, take a breath, grab some water. It also links to **Get home** (your ride app or home address) and a trusted contact.
- **+1 drink / +1 water.** Log as you go from the notification, widget or tile. The counts stay hidden during the night, so there's no scoreboard to play against, but they help Pause pace its nudges.

### The next morning

A single timeline of the night: when it started, drinks and water, check-ins, which apps you went home from and which you got past (with the phrase you typed), resets and saved messages. Then one question: *"Anything you'd do differently?"* Your answer becomes the note for your next night.

### Nights you didn't plan

Forgetting to start is the easiest way for Pause to fail. Set an evening window (say, Thursday to Saturday, 7pm to 2am) or save a few places, and Pause asks "Out tonight?" when it looks like you might be. It never starts a night without your tap.

## Private by design

Everything stays on your phone. There are no accounts, no servers and no social features. App prompts use Android's accessibility service only to see *which* app is open, never what's on the screen, and only during a night or your evening window. Old nights are deleted after 30 days.

## Install

Download the APK from the latest [release](../../releases/latest) and open it on your Android phone.

More screenshots are in [screenshots/v1.2](screenshots/v1.2). The full design thinking is in [IDEA.md](IDEA.md), and the original mockups are in [mockups/pause-mockups.html](mockups/pause-mockups.html).

---

## For developers

Requires JDK 17 and the Android SDK.

```
./gradlew testDebugUnitTest assembleRelease
```

Without signing secrets, local release builds are signed with the debug key.

GitHub Actions runs the tests and builds the APK on every push and pull request; the APK is attached to each run as an artifact. Pushing a tag like `v0.2.0` publishes a GitHub release with the signed APK:

```
git tag v0.2.0
git push origin v0.2.0
```

Release signing uses these repository secrets: `PAUSE_KEYSTORE_BASE64`, `PAUSE_KEYSTORE_PASSWORD`, `PAUSE_KEY_ALIAS`, `PAUSE_KEY_PASSWORD`. Keep a backup of the keystore: Android only installs updates signed with the same key.
