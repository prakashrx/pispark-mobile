# PiSpark for Android

A small Android app for [PiSpark](https://github.com/prakashrx/pispark): it shows your PiSpark servers' own web UI and adds what a browser can't.

- **All your servers in one app.** Each has its name and colour; tap one to open it. The app opens on the one you used last.
- **Locks with your fingerprint** (or the phone's screen lock) when it opens, and when you come back after a minute away.
- **Fits the phone.** The page sits between the system bars and above the keyboard; back goes back in the page, then to your servers.
- **Says when a server can't be reached**, with Retry, instead of a blank page. A certificate the phone doesn't trust is refused.
- **Files:** pick files to attach; downloads go to Downloads.

Everything you see inside a server is that server's PiSpark, so every PiSpark update, and every extension's own screens, reach the app without an app update.

## Add a server

Turn on remote access on the computer (Settings › Remote access in PiSpark), then in the app tap **Add server** and paste the pairing link (`https://…/pair#CODE`) or the address. A pairing link opens straight onto pairing.

## Build

Needs JDK 21 and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `android/local.properties`).

```sh
cd android
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew spotlessApply        # format
./gradlew spotlessCheck lint testDebugUnitTest   # what CI checks
```

To try it against a PiSpark on your computer, from an emulator: `adb reverse tcp:5200 tcp:5200`, then add `http://127.0.0.1:5200`. Plain HTTP works only for loopback, and only in debug builds.

See [AGENTS.md](AGENTS.md) for how the code is organised and the rules it keeps, and [SECURITY.md](SECURITY.md) for what the app protects.
