# Security

The app is a container for PiSpark's web UI. What protects your PiSpark is PiSpark's own trust model ([its SECURITY.md](https://github.com/prakashrx/pispark/blob/main/SECURITY.md)): paired devices, HTTPS, its cookies. The app adds no access of its own.

## What the app does

- **HTTPS only.** It opens only `https://` servers and trusts only the system's certificate authorities, never certificates the person added. A certificate error is refused, never accepted on your behalf. Plain HTTP is allowed only for loopback addresses (`127.0.0.1`, `localhost`), and only in debug builds.
- **Only the server's own pages stay in the app.** Links to other sites, mail and phone open in their own apps; any other kind of link (`intent:`, `file:`, `javascript:`) is refused. The WebView can't read files on the phone. The server's own pages get only two named channels to the app: the host contract (`pisparkHost`) and share (`pisparkShare`); no general JavaScript bridge.
- **Sign-ins stay on the phone.** A server's sign-in is its cookie, kept by the system WebView. The app is excluded from backups and device transfers. Removing a server deletes its cookies and stored data.
- **Pairing.** The camera is asked for only when you choose to scan, and only reads QR codes; a code that isn't a PiSpark pairing link is ignored. The app shows which server a code names and pairs only after you confirm, the way PiSpark's own pairing page does (`POST /api/remote/pair` with the one-time code); the sign-in cookie it answers with goes into the WebView's cookies for that server only.
- **The microphone, camera and location** are only for the server's own pages, as a browser lets a site use them. Android asks the first time a page wants each one; other pages, and anything else a page asks for (protected media, say), are refused. Android shows its indicator whenever the mic, camera or location is in use.
- **New tabs** a page opens (a link to a new tab, `window.open`) go where any link goes: the server's own pages in the app, other sites in their own apps. Only a tap can open one.
- **Share** (`navigator.share`) on the server's own pages opens Android's share sheet with what the page gave it; nothing is sent until you pick where. Files are written to the app's cache for it, replacing the last share's.
- **The lock** covers the screen until you unlock with your fingerprint or the phone's screen lock. It is a convenience against someone picking up an unlocked phone, not encryption.
- **What the app keeps** (`saved.json` in its private storage): server names, addresses and colours, the one open last, and whether it locks. Nothing secret.
- **Updates:** a release asks GitHub once per start whether a newer release exists (`api.github.com`, nothing about you or your servers is sent) and offers it. Updating downloads that release's APK and hands it to Android's installer, which asks you to confirm and installs it only if it carries this app's signing key. Installing updates needs your one-time permission ("install unknown apps" for PiSpark). Debug builds don't ask.
- **The app identifies itself** to the server by adding `PiSparkAndroid/<version>` to its user agent.

## In the repository

No keys, tokens or signing material are ever committed; `.gitignore` refuses the usual key files. Releases are signed with one key held by the owner and in this repository's Actions secrets; the Release workflow writes it only for the build, refuses an APK not signed with it, and attests each APK (`gh attestation verify`). Android installs an update only when it carries the same key, so a copy signed by anyone else can't replace an installed app.

## Reporting a vulnerability

Use [GitHub's private vulnerability reporting](https://github.com/prakashrx/pispark-mobile/security/advisories/new) on this repository. Never put secrets or exploit details in a public issue.
