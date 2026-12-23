# EXTENZA

**A smarter browser that expands with limitless possibilities.**

EXTENZA is an Android-first browser platform with a deliberately minimal core and an optional, permission-controlled plugin ecosystem.

## Current state

The repository contains the approved product and engineering specifications plus the first Android System WebView evaluation prototype.

The prototype is deliberately limited to:
- Search/address input (DuckDuckGo is a provisional search endpoint).
- HTTP and HTTPS page rendering.
- Back, forward, and reload.
- Rejection of non-HTTP(S) navigation.
- TLS certificate errors cancelled by default.
- File/content URL access disabled.
- Safe Browsing enabled where supported.
- No privileged JavaScript bridge and no plugin execution.

Downloads, file uploads, popups, plugin APIs, tabs, accounts, cloud services, AI, and automation are not implemented in this prototype.

## Build environment

- Android Gradle Plugin: 9.5.0
- Gradle: 9.6.0
- JDK: 17
- Compile SDK: 36
- Minimum Android API: 26
- Target SDK: 36

Open the repository in a compatible Android Studio installation or build with Gradle 9.6.0 and Android SDK platform 36 installed:

    gradle :app:assembleDebug

A Gradle wrapper has not yet been committed. Build reproducibility and CI setup remain pending until a wrapper and actual build execution are verified.

## Security note

This is an engine-evaluation prototype, not a release-ready browser. It has not yet been built, instrumented, penetration-tested, or audited. Do not use it as evidence that the full plugin security model is implemented.
