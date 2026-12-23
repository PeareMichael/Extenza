# EXTENZA — Project Status

**Last updated:** 2026-12-23  
**Branch:** main  
**Latest implementation commit:** a3f27f4f6c4976f90b60b881ead251ddf758cfaf  
**Current phase:** Phase 1 — independent Android browser foundation  
**Overall status:** In progress — native Android browser and plugin-ready architecture foundations  
**Continuation:** Use /continue; see [CONTINUATION_CHECKPOINT.md](CONTINUATION_CHECKPOINT.md).

## Verified progress

- [x] Approved product identity, Android-first direction, and Master Development Plan recorded.
- [x] Native Android Java/platform-Views project and Gradle 9.6.0 Wrapper committed.
- [x] Address/search input, HTTP(S) page loading, back/forward/reload/stop controls.
- [x] TLS certificate errors are cancelled; unsupported URL schemes are blocked.
- [x] Local file/content access and mixed content are disabled; Safe Browsing is enabled where supported; third-party cookies are disabled.
- [x] No privileged JavaScript bridge is exposed to arbitrary websites.
- [x] Renderer process exit recreates the browser adapter and restores the last allowed URL.
- [x] Engine-neutral BrowserEngine interface separates the app shell from rendering-engine implementation.
- [x] WebView-specific implementation is isolated in WebViewBrowserEngine; WebView remains provisional.
- [x] Pure-Java AddressInputResolver handles HTTP(S), search text, IDNs, bracketed IPv6, host/port inputs, and invalid/unsafe inputs.
- [x] Dependency-free resolver test harness passes 38 assertions.
- [x] Browser status line identifies HTTPS and explicitly warns "Not secure · HTTP" for unencrypted pages.
- [x] CI validates the Gradle Wrapper, builds the debug APK, runs resolver tests, and runs Android lint.
- [x] CI run 51418600713 passed resolver tests, :app:assembleDebug, and :app:lintDebug.
- [ ] Install and test the APK on a real Android device; record device, Android version, WebView provider/version, and actual results.
- [ ] Complete controlled browser functional/security tests, including redirects, TLS failures, unsafe schemes, local-resource access, downloads, popups, permissions, and renderer recovery.
- [ ] Measure startup, memory, scrolling, page loading, and package footprint on representative hardware.
- [ ] Compare GeckoView only if mandatory WebView requirements fail or measured trade-offs justify it.
- [ ] Select and document the rendering engine and minimum supported API using evidence.
- [ ] Complete standalone browser acceptance tests.
- [ ] Implement the isolated plugin runtime, package validation, capability registry, permission broker, lifecycle, and recovery only after their boundaries are proven and testable.

## Approved product direction

EXTENZA is an Android-first browser platform with a secure plugin ecosystem. Build the actual Android application directly, using a native Android UI and a rendering-engine adapter. Do not build a separate web app first and do not use a hybrid web-interface/native-shell architecture. The core remains independently useful and deliberately minimal. Advanced capabilities are intended to arrive through permission-controlled plugins. No plugin execution or privileged website bridge is included in the current browser.

## Current implementation

The browser shell uses the engine-neutral BrowserEngine interface and the provisional WebViewBrowserEngine implementation. AddressInputResolver is independent of Android and has 38 passing automated assertions. The status line distinguishes HTTPS from HTTP and visibly labels unencrypted HTTP as not secure.

The app is not release-ready. No real-device installation, browser functional/security test, or performance measurement is verified. WebView is not the final engine decision. Plugin execution is not implemented.

## Build and verification evidence

- Gradle Wrapper: 9.6.0; distribution SHA-256: bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01.
- Successful CI run 51418600713 on commit a3f27f4f6c4976f90b60b881ead251ddf758cfaf: https://github.com/PeareMichael/Extenza/actions/runs/51418600713
- Verified: AddressInputResolver: 38 assertions passed, :app:assembleDebug, and :app:lintDebug.
- Debug artifact ext enza-debug-apk, ID 17698652465, 877,906 bytes; expires 2026-12-30.
- Artifact archive digest: sha256:dc4a84681b5af51657f5326ef036570399c226f5fdd73ed50f4f19bd06326449. This digest covers the ZIP archive, not the extracted APK.
- No real-device installation, browser functional/security test, or performance measurement is verified.

## Constraints and approval boundaries

- Keep the core minimal and plugin execution isolated from website content.
- Do not add a privileged JavaScript bridge for ordinary websites.
- Do not spend money, add paid infrastructure, or require credentials without approval.
- Pause for approval for destructive or materially irreversible actions, public release/deployment, legal commitments, major scope changes, or significant unresolved security risks.
- Follow [RESOURCE_CONSERVATION_RULE.md](RESOURCE_CONSERVATION_RULE.md): batch related changes, conserve CI minutes, diagnose failures before rerunning, and never skip necessary verification.

## Next exact action

Perform real-device smoke testing with the current APK, confirm HTTPS and HTTP connection indicators, record device/provider details, then continue controlled browser security and functional acceptance work. Do not claim device testing until it has actually been performed.
