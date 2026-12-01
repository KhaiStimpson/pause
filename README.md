# Pause

A small Android app that gives you a chance to think while you're drinking. Pick a focus before the first drink, choose apps you want to think twice about, and Pause brings those decisions back during the night. See [IDEA.md](IDEA.md) for the full plan and [mockups/pause-mockups.html](mockups/pause-mockups.html) for the design.

![Prompt over an app](screenshots/10-app-prompt.png)

## Install

Download the APK from the latest [release](../../releases/latest) and open it on your phone.

## Build

Requires JDK 17 and the Android SDK.

```
./gradlew testDebugUnitTest assembleRelease
```

Without signing secrets, local release builds are signed with the debug key.

## Releases

GitHub Actions runs the tests and builds the APK on every push and pull request; the APK is attached to each run as an artifact. Pushing a tag like `v0.2.0` publishes a GitHub release with the signed APK:

```
git tag v0.2.0
git push origin v0.2.0
```

Release signing uses these repository secrets: `PAUSE_KEYSTORE_BASE64`, `PAUSE_KEYSTORE_PASSWORD`, `PAUSE_KEY_ALIAS`, `PAUSE_KEY_PASSWORD`. Keep a backup of the keystore: Android only installs updates signed with the same key.
