# EXTENZA

**A smarter browser that expands with limitless possibilities.**

EXTENZA is an Android-first browser platform with a deliberately minimal core and an optional, permission-controlled plugin ecosystem.

## Current state

The repository contains the approved product and engineering specifications plus the first Android System WebView evaluation prototype.

The prototype is deliberately limited to:
- Search/address input (DuckDuckGo is a provisional search endpoint).
- HTTP and HTTPS page rendering.
- Back, forward, reload, and stop.
- Predictive back handling on Android 13+ and legacy back-key handling on earlier versions.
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

A Gradle wrapper has not yet been committed. GitHub Actions run 26 passed both Android debug APK assembly and lint: https://github.com/PeareMichael/Extenza/actions/runs/51413174677. The debug APK artifact was uploaded successfully. The build is not yet device-tested, and a pinned Gradle Wrapper is still pending.

## Security note

This is an engine-evaluation prototype, not a release-ready browser. It has not yet been built, instrumented, penetration-tested, or audited. Do not use it as evidence that the full plugin security model is implemented.
