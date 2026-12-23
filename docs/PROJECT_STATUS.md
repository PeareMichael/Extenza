# EXTENZA — Project Status

**Last updated:** 2026-12-23  
**Branch:** main  
**Latest implementation commit:** 8a7ab02b172019a510e919a8bb9ff468c3ec2561  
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
- [x] Address entry and browser navigation share the same HTTP(S) validation policy.
- [x] Dependency-free resolver test harness passes 44 assertions.
- [x] Browser status line identifies HTTPS and explicitly warns "Not secure · HTTP" for unencrypted pages.
- [x] Pop-up windows are explicitly blocked; user-initiated attempts receive a short explanation.
- [x] File chooser requests are cancelled and reported as unsupported.
- [x] WebView device permission requests and geolocation prompts are explicitly denied by default.
- [x] Automatic JavaScript-created windows are disabled.
- [x] CI validates the Gradle Wrapper, builds the debug APK, runs resolver tests, and runs Android lint.
- [x] CI run 51419580539 passed 44 resolver assertions, :app:assembleDebug, and :app:lintDebug.
- [ ] Implement a safe download manager and recovery behaviour.
- [ ] Implement user-controlled site permission grants/revocation; current behaviour is deny-by-default.
- [ ] Complete controlled browser functional/security tests, including redirects, TLS failures, unsafe schemes, local-resource access, and renderer recovery.
- [ ] Complete lifecycle/recovery and accessibility hardening.
- [ ] Implement strict plugin package/manifest validation, registry/lifecycle, capability registry, and broker-enforced permission model.
- [ ] Implement and test an isolated plugin runtime and sample plugin without exposing browser internals or arbitrary website content.
- [ ] At the integrated acceptance gate, install and test the APK on a real Android device; record device, Android version, WebView provider/version, and actual results.
- [ ] Measure startup, memory, scrolling, page loading, and package footprint on representative hardware.
- [ ] Compare GeckoView only if mandatory WebView requirements fail or measured trade-offs justify it.
- [ ] Select and document the rendering engine and minimum supported API using evidence.
- [ ] Complete standalone browser and plugin acceptance tests.

## Approved product direction

EXTENZA is an Android-first browser platform with a secure plugin ecosystem. Build the actual Android application directly, using a native Android UI and a rendering-engine adapter. Do not build a separate web app first and do not use a hybrid web-interface/native-shell architecture. The core remains independently useful and deliberately minimal. Advanced capabilities are intended to arrive through permission-controlled plugins. No plugin execution or privileged website bridge is included in the current browser.

## Current implementation

The browser shell uses the engine-neutral BrowserEngine interface and provisional WebViewBrowserEngine. AddressInputResolver is independent of Android and has 44 passing automated assertions. Address entry, browser navigation validation, and HTTPS identification use the same URL policy. The status line distinguishes HTTPS from HTTP and visibly labels unencrypted HTTP as not secure.

Popups are blocked, file chooser requests are cancelled, and site device/geolocation permissions are denied by default. Downloads and user-controlled site permission grants are not implemented. No real-device installation, browser functional/security test, or performance measurement is verified. WebView is not the final engine decision. Plugin execution is not implemented.

## Build and verification evidence

- Gradle Wrapper: 9.6.0; distribution SHA-256: bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01.
- Successful CI run 51419580539 on commit 8a7ab02b172019a510e919a8bb9ff468c3ec2561: https://github.com/PeareMichael/Extenza/actions/runs/51419580539
- Verified: AddressInputResolver 44 assertions passed, :app:assembleDebug, and :app:lintDebug.
- Debug artifact extenza-debug-apk, ID 17700160391, 878,537 bytes; expires 2026-12-30.
- Artifact archive digest: sha256:40248942b431e4df75b386f35c6d78cc4d5b110c422e450df62ad72bb506ab5a. This digest covers the ZIP archive, not the extracted APK.
- No real-device installation, browser functional/security test, or performance measurement is verified.

## Constraints and approval boundaries

- Keep the core minimal and plugin execution isolated from website content.
- Do not add a privileged JavaScript bridge for ordinary websites.
- Do not spend money, add paid infrastructure, or require credentials without approval.
- Pause for approval for destructive or materially irreversible actions, public release/deployment, legal commitments, major scope changes, or significant unresolved security risks.
- Follow [RESOURCE_CONSERVATION_RULE.md](RESOURCE_CONSERVATION_RULE.md): batch related changes, conserve CI minutes, diagnose failures before rerunning, and never skip necessary verification.

## Next exact action

Review the plugin threat model and API contract, then implement the plugin package/manifest validation, registry, capability registry, and permission broker foundations while continuing browser-core hardening. Keep the runtime isolated from website content and defer user device testing until the integrated acceptance gate.
