# EXTENZA — Browser Engine Evaluation and Prototype Plan

**Version:** 0.1  
**Status:** Planned; no prototype or measurements have been run  
**Date:** 2026-12-23  
**Branch:** main

## 1. Purpose

Select the smallest maintainable Android rendering foundation that satisfies EXTENZA's browser requirements. Android System WebView is the first prototype candidate. GeckoView is the comparison candidate if WebView cannot meet a required capability, security condition, compatibility need, or recovery requirement. A custom Chromium build is excluded from the initial plan because its build, patching, and maintenance burden is disproportionate.

This plan does not make the final engine selection. The selection must be based on a working prototype and recorded evidence.

## 2. Repository and prototype starting point

The repository now contains a native Java/platform-Views Android application, Gradle 9.6.0 Wrapper, Android manifest, and a small WebView evaluation prototype. The browser shell now depends on the engine-neutral `BrowserEngine` contract; the provisional `WebViewBrowserEngine` contains WebView-specific APIs and configuration.

- The adapter refactor is committed as `eed699644c4368274eb429bcfdf7931d91da1aeb`.
- CI run 51416991631 was queued when this plan was updated; do not treat the refactor as build-verified until the run passes.
- The engine is still not selected. WebView is a provisional evaluation candidate, not a final decision.
- No real-device functional, security, or performance test has been verified.
- Keep the evaluation prototype deliberately small until the engine decision is supported by test evidence.
- Do not add plugin execution, account/cloud services, analytics, or unrelated UI features to the engine prototype.

## 3. Candidate comparison

### Android System WebView

Prototype first because it offers the smallest likely integration and package footprint and uses the Android-provided WebView implementation. Its provider/version can vary across devices, so runtime provider and version must be recorded. Treat it as an embedded renderer, not a complete browser product framework.

### Mozilla GeckoView

Retain as the browser-oriented alternative. It bundles Gecko and gives EXTENZA more direct control over the engine version, but adds package size, update responsibility, and engine maintenance. Build a comparable prototype only if WebView fails a mandatory requirement or the measured trade-off justifies it.

### Custom Chromium

Not an initial candidate. Reconsider only if a specific mandatory browser requirement cannot be satisfied by supported embedder APIs and a later engineering review justifies the cost and security-patching burden.

## 4. Minimum prototype scope

The prototype must implement only:
- Address/search input with explicit URL-versus-search parsing.
- HTTP and HTTPS page loading.
- Essential back, forward, reload, stop, and loading/error state.
- Safe scheme handling and external-intent policy.
- TLS/certificate error handling that never silently proceeds.
- Renderer/process death handling and recovery.
- Minimal settings to inspect engine/provider version and clear the test session.
- A small local test harness or documented test pages.

The prototype must not implement tabs, plugin execution, AI, automation, cloud sync, accounts, marketplace, custom search service, or advanced product UI.

## 5. Test matrix

Run the same scenarios on each candidate where the API supports them.

| Area | Test | Evidence |
|---|---|---|
| Basic browsing | Load common HTTPS pages and local controlled fixtures | Result, engine version, screenshot/log reference |
| URL parsing | Domain, full URL, search phrase, malformed input | Expected destination and parser result |
| Navigation | Back, forward, reload, stop, redirect | State/event trace |
| Security | HTTP downgrade, unsafe schemes, intent/deep-link input | Allow/deny/handoff result |
| TLS | Expired, mismatched, self-signed controlled certificates | Error UI; no silent proceed |
| Local resources | Remote page attempts file/content/local asset access | Access denied evidence |
| JavaScript | Modern site scripts work without native privileged bridge | Compatibility result and bridge exposure check |
| Safe Browsing | Verify availability and enabled state where supported | API/provider state and controlled test outcome |
| Downloads | Unknown file type, large file, interrupted download | Explicit policy and recovery |
| Uploads | File chooser request and cancellation | User-controlled result |
| Popups | window.open and target=_blank | Explicit host policy |
| Permissions | Geolocation, camera, microphone requests | Default denial and explicit user policy |
| Lifecycle | Background/foreground, rotation, process recreation | State restoration and no crash |
| Renderer failure | Terminate renderer/process where testable | Recovery state and ability to navigate |
| Accessibility | TalkBack labels, focus order, text scaling, keyboard | Checklist and defects |
| Performance | Cold start, warm start, memory, scrolling, load timings | Repeatable measurements and device/OS |
| Packaging | Debug/release artifact size and install footprint | APK/AAB size and dependency inventory |
| Maintenance | API support, update model, release cadence, licence | Dated source review and risks |

Use controlled local test pages for malicious inputs, certificate errors, redirects, downloads, and popup behaviour. Do not probe or attack unrelated public websites.

## 6. Measurement protocol

Record for each run:
- Device model, Android version/API, available memory, screen density, battery/thermal state.
- Engine name, engine/provider version, AndroidX WebKit version where relevant, GeckoView version where relevant.
- Build type, app version, commit SHA, build tools, dependency versions.
- Network conditions and test fixture versions.
- Cold and warm startup measurements, page load timing, memory after idle and during representative browsing, scroll responsiveness, app install size, and failure/recovery duration.
- Test repetitions, median and range; avoid treating one run as a reliable benchmark.
- Defects, limitations, reproducibility steps, and raw logs with sensitive data removed.

Do not invent universal numeric pass thresholds before the first baseline. First establish repeatable measurements on a documented low-to-mid-range Android device, then set acceptance thresholds based on the actual browser experience and resource budget.

## 7. Mandatory security acceptance conditions

A candidate is disqualified from the initial EXTENZA browser core if the prototype:
- Requires exposing privileged native methods to arbitrary website content.
- Silently bypasses TLS/certificate failures.
- Cannot safely handle untrusted URI schemes and external intents.
- Cannot explicitly disable unnecessary local file access or protect local resources from remote pages.
- Cannot recover to essential browsing after renderer/process failure.
- Requires disabling supported platform threat protections to pass ordinary tests.
- Cannot keep engine-specific objects out of the browser domain/plugin API boundary.

Ordinary websites must never receive the plugin permission broker or plugin host API. A browser that renders the open web is not an approved origin for privileged plugin bridges.

## 8. Decision scoring

Score each candidate 1–5 and attach evidence for every score. A score without evidence is marked unknown, not guessed.

| Criterion | Weight |
|---|---:|
| Security controls and safe failure behaviour | 25% |
| Required web compatibility | 20% |
| Android stability and lifecycle recovery | 15% |
| Performance on representative hardware | 15% |
| Package size and memory footprint | 10% |
| API control and adapter fit | 5% |
| Maintenance, patching, and dependency health | 10% |

Mandatory security conditions are pass/fail and cannot be offset by a high weighted score elsewhere. If WebView passes all mandatory conditions and provides acceptable compatibility/performance, prefer it for the initial minimal core. If it fails a mandatory condition or has a material measured limitation, prototype GeckoView and compare using the same suite. Document why the chosen engine is the best fit and record remaining trade-offs.

## 9. Exit criteria and decision record

The engine evaluation is complete only when:
- A reproducible prototype build exists.
- The same core tests have been run on the candidate(s).
- Security acceptance conditions are evidenced.
- Performance and package measurements are recorded with device/build context.
- Licensing, support, update ownership, and vulnerability response are reviewed.
- A final engine decision and rationale are recorded in DECISION_LOG.md and the master architecture specification.

Until then, status remains **engine not selected** and all performance/test claims remain **not run**.

## 10. References

- Android Developers — Manage WebView: https://developer.android.com/develop/ui/views/layout/webapps/managing-webview
- Android Developers — JavaScript bridge: https://developer.android.com/develop/ui/views/layout/webapps/native-api-access-jsbridge
- Android Developers — WebView native bridge security: https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges
- Android Developers — cross-app scripting: https://developer.android.com/privacy-and-security/risks/cross-app-scripting
- Mozilla GeckoView overview: https://mozilla.github.io/geckoview/
- OWASP MASVS Platform Interaction: https://mas.owasp.org/MASVS/09-MASVS-PLATFORM/

This is a test plan, not test execution evidence or a final engine selection.
