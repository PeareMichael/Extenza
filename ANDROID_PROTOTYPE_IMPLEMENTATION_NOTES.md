# EXTENZA — Android WebView Prototype Implementation Notes

**Status:** Initial source committed; build and runtime verification pending  
**Date:** 2026-12-23

## Chosen evaluation baseline

- Language: Java, avoiding an additional Kotlin compiler/plugin dependency for the first thin prototype.
- UI: platform Android Views, with no third-party UI toolkit.
- Build: Android Gradle Plugin 9.5.0, Gradle 9.6.0, JDK 17.
- SDK: compile/target 36; min API 26.
- Renderer: Android System WebView, provisional evaluation candidate.
- Search endpoint: DuckDuckGo, provisional and replaceable.
- No plugin runtime, privileged JavaScript bridge, account, analytics, cloud dependency, or paid service.

The official AGP 9.5 release notes list Gradle 9.6.0 and JDK 17 as compatibility requirements. The selected versions are pinned in the build files; compatibility must still be verified by an actual build.

## Implemented source-level safeguards

- Only HTTP and HTTPS are accepted by the navigation policy.
- TLS certificate errors are cancelled; there is no proceed path.
- File and content access are disabled in WebView settings.
- File-origin cross-access is disabled.
- Mixed content is blocked.
- Safe Browsing is enabled on API 26+.
- Third-party cookies are disabled.
- No privileged JavaScript bridge is registered.
- Renderer process exit recreates the WebView and attempts to restore the last allowed URL.
- Download requests are explicitly not implemented.
- The manifest declares internet access and cleartext traffic for HTTP browsing. HTTP is inherently unencrypted; a production UI must clearly communicate insecure transport.

## Known prototype limitations / follow-up

1. No Gradle wrapper is included yet; a wrapper JAR and checksum verification are required for reproducible builds.
2. No build, lint, unit, instrumentation, or on-device test has been run.
3. HTTP is allowed for browser compatibility; add clear insecure-connection indication and consider a user preference before production.
4. The current URL parser is intentionally simple and needs dedicated tests for IDNs, IPv6, malformed authorities, ports, whitespace, and deceptive inputs.
5. Popup handling, file chooser, download manager, site permission UX, history, bookmarks, settings, private sessions, and accessibility review are incomplete.
6. The default search endpoint is provisional.
7. WebView/provider version and device-specific behaviour must be recorded during test runs.
8. No plugin API or execution path exists. Do not add one until plugin runtime isolation and broker verification are separately complete.

## Next verification actions

1. Add a verified Gradle wrapper or equivalent pinned build runner.
2. Run :app:assembleDebug, lint, and tests on a real Android SDK/JDK environment.
3. Install on a documented low/mid-range device and record WebView provider version.
4. Exercise URL parsing, HTTPS/HTTP, redirects, unsafe schemes, TLS failures, file access, Safe Browsing, downloads, popups, and renderer recovery.
5. Fix issues before deciding whether to retain WebView or prototype GeckoView.
