# PiSpark for Android

A small Android app for [PiSpark](https://github.com/prakashrx/pispark): it shows your PiSpark servers' own web UI and adds what a browser can't.

- **All your servers in one app, with one Now.** The app opens on Now, and how each server stands is live: one that's off or out of reach says so at once, and opens by itself when it's back. Its home has three tabs: **Now** (what needs you, what is at work and what is new, on every server, each with its app's icon; a tap goes straight there), **Apps** (every app on every server in one grid, its count of new notes on its corner; a long press adds one to the home screen) and **Servers** (each server and how it stands). Opening a server lands where you were on it, even after the app restarts. Swipe a line in Now's "Since you looked" away, or Clear all, and it's seen on every device (with Undo).
- **Pairs by scanning.** Point the camera at PiSpark's pairing code; the app asks "this one?" and pairs.
- **Locks with your fingerprint** (or the phone's screen lock) when it opens, and when you come back after a minute away.
- **Fits the phone.** The page sits between the system bars and above the keyboard; back goes back in the page to its home, then to your servers.
- **Notifications, without Google or any service in between.** Turn them on (Home asks once, or Settings) and the app stays connected to your own servers, so a question waiting, a run that didn't finish or, if you like, a finished session reaches you at once, in one grouped entry; tap a line to open that session. A question can be answered right there: Yes or No, one of its choices, or a reply typed in the notification. A muted app's news isn't told. Android shows a quiet "Connected" notice while it does, and asks once to let PiSpark run in the background so it isn't stopped. Each kind has its own switch in Settings, and a server is muted from its long press; Android's Do Not Disturb covers quiet hours.
- **Each server at a glance, and its pages a long press away.** Servers shows how each stands ("1 working · 2 new", what waits for you, or that it can't be reached), with a dot on its tile, and Update when a newer PiSpark is ready. A long press opens a sheet with Update, Mute notifications, its Settings, Remote access and Background, Rename and Remove. Tapping the server's name inside PiSpark opens a sheet to switch to another server or go to the app's home.
- **Swipe between servers:** swipe sideways anywhere on a server's page and the next one slides in, live; let go a third of the way across and you're there, where you left it. A wide code block or table still scrolls as usual. With a PiSpark from before, a thin handle on each edge does the same. It needs two servers.
- **Your names, inside PiSpark too:** the name you give a server on the phone shows at the top of its page, and PiSpark's Settings › Notifications points to the app's own.
- **Shortcuts on the app icon:** long-press it for the screen you were on last and each of your servers.
- **Says when a server can't be reached**, with Retry, instead of a blank page. A certificate the phone doesn't trust is refused.
- **A home-screen widget:** what needs you on every server, with a count; a tap goes straight to it.
- **Share into PiSpark:** share a link or some text from any app; pick the server in Android's sheet and it starts a new session there with it, ready to send.
- **Files:** pick one or several files to attach; downloads go to Downloads.
- **Works like a browser for your server's pages:** voice, video and photos (microphone and camera), where you are (location), Share to other apps, full-screen video, and links that open a new tab (other sites open in your browser). Android asks the first time for the microphone, camera and location; only your servers' own pages can ask.

Everything you see inside a server is that server's PiSpark, so every PiSpark update, and every extension's own screens, reach the app without an app update.

## Install

On your phone, open the [latest release](https://github.com/prakashrx/pispark-mobile/releases/latest) and tap the `.apk` there. (GitHub's download links last a few minutes, so a link saved or shared earlier can fail at 0 KB; tap it on the release page instead.) The first time, Android asks you to allow installs from your browser; turn it on, and confirm Play Protect if it asks. Later releases install over it and keep your servers. When a newer release is out, a line at the top of Now says so; it leads to Settings › About, which lists what's new and updates the app, with its progress, and the app says when it's done: the first time, Android asks you to let PiSpark install updates, and it confirms each one.

Every release is signed with the same key (certificate SHA-256 `69:80:F0:15:FB:E5:69:53:54:89:FB:3F:55:33:6B:D1:4F:B5:3A:7F:43:02:9D:C8:C5:33:72:1E:F8:35:0D:13`) and built by this repository's Release workflow: `gh attestation verify pispark-<version>.apk --repo prakashrx/pispark-mobile` checks a download.

## Add a server

Turn on remote access on the computer (Settings › Remote access in PiSpark) and choose **Pair a device**. In the app, choose **Scan pairing code** (or **+** on Servers) and point the camera at the code. Without a camera, **Type an address instead** takes the pairing link (`https://…/pair#code=…`) or the address. The camera is asked for only when you scan.

## Build

Needs JDK 21 and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `android/local.properties`).

```sh
cd android
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew spotlessApply        # format
./gradlew spotlessCheck lint testDebugUnitTest   # what CI checks
```

To try it against a PiSpark on your computer, from an emulator: `adb reverse tcp:5200 tcp:5200`, then add `http://127.0.0.1:5200`. Plain HTTP works only for loopback, and only in debug builds.

The app's text is set in [Inter](https://github.com/rsms/inter) (SIL Open Font License, `LICENSE-Inter.txt`), as PiSpark is.

See [AGENTS.md](AGENTS.md) for how the code is organised and the rules it keeps, and [SECURITY.md](SECURITY.md) for what the app protects.

Found a problem, or have an idea? Tell us in [PiSpark's issues](https://github.com/prakashrx/pispark/issues/new/choose): one list for PiSpark and this app.
