# Working on PiSpark for Android

A thin native shell around PiSpark's web UI. **Pi runs the agent, PiSpark hosts the experience, extensions make it their own** ([PiSpark's VISION.md](https://github.com/prakashrx/pispark/blob/main/VISION.md)); this app only carries that experience to the phone.

## What belongs here

- **A container, not a second PiSpark.** The app shows the server's own web UI. It does only what a browser can't: the server list, the lock, fitting the screen and keyboard, files, and (later) notifications and sharing. Never rebuild PiSpark screens natively: extensions bring their own Svelte UI, and the app must show it unchanged.
- **No PiSpark changes required.** The app works with PiSpark as it is. When a feature needs the server (notifications), that is a separate PiSpark change, designed and reviewed there.
- **Small, explicit, no speculative abstraction.** No DI framework, no architecture layers for their own sake, no dependency without a clear need. A new dependency is a decision: say why.

## Layout

```
android/app/src/main/java/dev/pispark/app/
  MainActivity.kt   the one Activity: edge to edge, the lock, the Compose content
  App.kt            the app's pages or the servers kept loaded (the latest few); the lock on top
  servers/          Address (what may be opened), Store (saved.json), ServerWatch (each server's /api/live: how it stands, live, for the screen, notifications and widget), ServerHttp (requests to a server, signed in as its page), OpenPages (the servers' pages kept loaded, and what each holds), Home (its tabs: NowTab, AppsTab, the servers), ServerActions (a server's long-press sheet), ServerSwitcher (switching from inside a server), ServerNow, EdgeSwitch (the edge handles)
  widget/           NeedsWidget (the home-screen widget, Glance: what needs you, from what the app last heard)
  notify/           NotifyService (keeps the ServerWatch going while the app is away; notifications follow it), Notifier (the grouped notifications), Told (which lines are told), Notifications (start, stop, the 15-minute check, battery), TurnOn
  pairing/          FirstRun, Scanner (CameraX + ZXing), PairingLink, ConfirmPairing + Pair, AddressPage
  settings/         SettingsPage (notifications, the lock), AboutPage (the version, what's new, the update), Rows (their shared rows)
  web/              ServerScreen (the WebView), HostBridge (host contract), Command (PiSpark's commands, as the page's sign-in), Navigation (which links stay), PagePermissions (what a page may use of the phone), PageShare (the web's share button, to Android's sheet), Forget
  lock/             Lock (biometric prompt, when to ask), LockScreen
  ui/               Theme (PiSpark's colours and Inter), AgentIcon (an app's icon from its server, drawn by Coil), shared parts, app-icon shortcuts, server colours, system-bar icons
  updates/          Asks GitHub for a newer release (releases only); Install hands its APK to Android's installer
```

Rules that matter are plain functions with JVM unit tests (`parseAddress`, `parsePairingLink`, `readQr`, `navigationFor`, `Store`). Keep Android-free logic Android-free so it stays testable without a device.

## Security rules

- HTTPS only; plain HTTP only for loopback in debug builds (`BuildConfig.LOOPBACK_HTTP`, `src/debug/res/xml/network_security_config.xml`).
- Never accept a certificate error, enable file access in the WebView, or add a JavaScript interface without a reviewed design (the future bridge is versioned and feature-detected by the web UI).
- Only the server's origin stays in the WebView (`navigationFor`). Never pass cookies to another origin.
- No keys, tokens or signing material in the repository; nothing secret in `saved.json` or logs.

## UI

Quiet by default, like PiSpark: its colours and Inter, text actions, lines rather than cards, the system's light or dark. Strings in `strings.xml`. Every control has a label (`contentDescription` where there is no text). Status never by colour alone.

## Checks

```sh
cd android
./gradlew spotlessCheck lint testDebugUnitTest assembleDebug assembleRelease
```

Kotlin warnings and lint warnings fail the build. Format with `./gradlew spotlessApply` (ktlint, 140 columns). CI runs the same on every pull request; Actions are pinned to commits, the Gradle wrapper is validated, and Dependabot proposes updates weekly after a 7-day cooldown.

Before a change counts as done, try it on an emulator (or a phone) against a real PiSpark: `adb reverse tcp:5200 tcp:5200` and add `http://127.0.0.1:5200` in a debug build. Also start a shrunk release build (`assembleRelease`, signed with the debug key by `apksigner`) on the emulator before a new dependency ships: R8 strips what a library reads by name, and only a release build shows it. Say what you tested live and what only automatically. A change to what pages can use (permissions, share, new tabs, full screen) is tried with `checks/web-features.html`: copy it into the dev PiSpark checkout's `apps/web/public`, open `/web-features.html` in the app and tap each row.

## Releases

A push to `main` that passes CI with a new version in `VERSION` (major.minor.patch) is released by `.github/workflows/release.yml` as `v<VERSION>`; one that keeps the version releases nothing. Raise `VERSION` in the change that should ship (patch for fixes, minor for features), and write `notes/<VERSION>.md`: what's new for the person, one `- ` line each, in plain words (CI refuses a version without it). The release shows it, and the app's About lists it. The version code is the workflow's run number. Releases are signed with the release key from Actions secrets, signature checked, attested. Never weaken those steps, and never print or commit the key or its password.

## Delivery

Commit messages are short plain statements of the outcome ("Servers keep their colour"). Commit, push or publish only with the owner's authorization for the current work; never merge without their explicit approval.
