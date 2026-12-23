# EXTENZA — Android Prototype Implementation Notes

**Status:** Native Android browser prototype with engine adapter, shared HTTP(S) policy, tested URL resolver, and HTTP security indicator; CI passed  
**Date:** 2026-12-23

## Chosen evaluation baseline

- Language: Java, avoiding an additional Kotlin compiler/plugin dependency for the first thin prototype.
- UI: platform Android Views, with no third-party UI toolkit.
- Build: Android Gradle Plugin 9.5.0, Gradle 9.6.0, JDK 17.
- SDK: compile/target 36; min API 26.
- Renderer: Android System WebView, provisional evaluation candidate behind the BrowserEngine interface.
- Search endpoint: DuckDuckGo, provisional and replaceable.
- No plugin runtime, privileged JavaScript bridge, account, analytics, cloud dependency, or paid service.

## Engine boundary now implemented

- `BrowserEngine` defines the engine-neutral operations required by the browser shell: view attachment, load, stop, reload, back/forward capability and navigation, and destruction.
- `BrowserEngine.Listener` reports navigation decisions, page lifecycle, main-frame errors, TLS errors, renderer exit, and download requests without exposing engine-specific request or view objects.
- `WebViewBrowserEngine` contains all WebView construction, settings, clients, callbacks, cookie policy, and renderer-specific handling.
- `MainActivity` now depends on the BrowserEngine contract rather than holding or calling a WebView directly.
- Renderer recovery replaces the adapter and reattaches its view through the same interface.
- The adapter is an architectural seam, not evidence that WebView has been selected as the final engine.
- `AddressInputResolver` is a pure Java component that distinguishes search input from HTTP(S) navigation, normalises internationalised domains, supports bracketed IPv6 and host/port input, and rejects unsupported schemes, credentials, malformed hosts, and invalid ports.
- A dependency-free JDK test harness runs 44 resolver/navigation-policy assertions in CI; no JUnit or other test-library dependency is required.
- The browser status line distinguishes HTTPS from unencrypted HTTP, using a warning colour and explicit `Not secure · HTTP` text for HTTP pages.
- No privileged JavaScript bridge is registered; arbitrary websites remain untrusted.

## Implemented source-level safeguards

- Only HTTP and HTTPS are accepted by the navigation policy.
- TLS certificate errors are cancelled; there is no proceed path.
- File and content access are disabled in WebView settings.
- File-origin cross-access is disabled.
- Mixed content is blocked.
- Safe Browsing is enabled on API 26+.
- Third-party cookies are disabled.
- Downloads are explicitly not implemented.
- The manifest declares internet access and cleartext traffic for HTTP browsing. HTTP is inherently unencrypted; a production UI must clearly communicate insecure transport.

## Known prototype limitations / follow-up

1. The engine adapter has not yet been build-verified after this refactor.
2. No real-device installation or browser functional/security test has been verified.
3. URL parsing remains inside MainActivity and needs a dedicated testable resolver, including IDNs, IPv6, malformed authorities, ports, whitespace, and deceptive inputs.
4. There is no explicit insecure-HTTP indicator.
5. A managed download flow, site permission grant/revoke UX, history, bookmarks, settings, private sessions, and accessibility review remain incomplete. Popups, file chooser requests, and site permissions currently follow explicit deny-by-default policies. CI run 51419580539 passed build and lint after these policy changes.
6. The default search endpoint is provisional.
7. WebView/provider version and device-specific behaviour must be recorded during test runs.
8. No plugin API or execution path exists. Do not add one until plugin runtime isolation and broker verification are separately complete.

## Next verification actions

1. Install the latest debug APK on a real Android device and confirm the connection-status wording/colour for HTTP and HTTPS.
2. Extend browser functional/security coverage for redirects, unsafe schemes, TLS failures, file access, Safe Browsing, popups, and renderer recovery.
3. Record device, Android version, WebView provider/version, and repeatable performance measurements.
4. Fix acceptance defects before deciding whether to retain WebView or prototype GeckoView.
