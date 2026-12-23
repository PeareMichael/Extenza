# EXTENZA — Project Status

**Last updated:** 2026-12-23  
**Branch:** main  
**Current phase:** Phase 0 — Specification and architecture freeze  
**Overall status:** In progress — direct Android app development approved  
**Continuation:** Use /continue; see CONTINUATION_CHECKPOINT.md.

## Verified repository baseline

- [x] Master Development Plan v2.1 and all 20 approved product decisions saved and read back.
- [x] Autonomous development workflow, decision log, project status, and continuation protocol saved and read back.
- [x] Engineering Architecture Specification v0.1 saved and read back.
- [x] Plugin Security Threat Model and API Contract v0.1 saved and read back.
- [x] Browser Engine Evaluation and Prototype Plan v0.1 saved and read back.
- [x] Confirm direct Android application development; no separate web app first and no hybrid browser architecture.
- [x] Update master plan, engineering architecture, decision log, and continuation checkpoint to record the Android-first route.
- [ ] Reconcile architecture and security specifications into final Phase 0 baseline.
- [x] Locate and read back the existing native Android Java/WebView evaluation prototype source and Gradle project files.
- [ ] Complete the existing prototype against the core-browser checklist, including Stop navigation and security review.
- [ ] Generate a Gradle Wrapper and obtain a reproducible Android build.
- [ ] Run WebView functional/security/performance tests and record evidence.
- [ ] Compare GeckoView if mandatory WebView requirements fail or measured trade-offs justify it.
- [ ] Select and document engine, Android UI/build stack, and minimum supported API.
- [ ] Configure CI after build stack is real and reproducible.
- [ ] Pass standalone browser acceptance suite.
- [ ] Implement and verify plugin engine foundation.

## Approved direction

EXTENZA is a complete Android-first browser platform with a secure plugin ecosystem. The approved implementation route is to build the actual Android application directly, using a native Android UI and a rendering-engine adapter. Do not build a separate web app first and do not use a hybrid web-interface/native-shell architecture. HTML/CSS/JavaScript/TypeScript remain available for website content and isolated plugins where appropriate. The core remains independently useful and local-first; enhanced tabs, custom navigation, AI, automation, and other advanced capabilities are plugin-provided. Plugins must run in isolated contexts through permission-checked APIs. The earlier hybrid route was superseded by the product owner's later explicit decision.

## Current work item

Reconcile the architecture, threat model/API contract, and engine evaluation plan as one coherent Phase 0 design for a directly built native Android app. Use a native Android UI for the browser shell; retain web technologies for website content and isolated plugins where appropriate. The first prototype remains limited to address/search input, HTTP(S) rendering, essential navigation, safe scheme/TLS handling, renderer recovery, and measurable tests. Open-web pages must not receive privileged native APIs. Plugin runtime execution remains deferred until its isolation boundary and permission broker are proven.

## Validation evidence

- Master plan v2.3: updated in this Android-first decision commit; read-back verification recorded after commit.
- Engineering architecture specification v0.3: updated in this Android-first decision commit; read-back verification recorded after commit.
- Plugin security threat model/API contract blob SHA: 7714e2fcbd954e014963a96d8b65f08edd2a6ff3.
- Browser engine evaluation plan blob SHA: 41e89bfdeb4ceb51a93606e6713fd3e2db3390c9.
- Browser engine evaluation plan commit: 9441ab3f99bd4e48e1754afb5a5838af874a196e.
- Android source/build configuration and the WebView prototype source exist. No successful Android build, CI test, or application security test has been verified. Documentation and planned test cases are not execution evidence.

## Blockers and constraints

- Native Android project files and a Java/WebView prototype are present and have been read back from GitHub; no successful Android build has been verified.
- Gradle Wrapper scripts/properties are absent, and no Android build/test execution evidence is available.
- Engine not selected; WebView/GeckoView comparison requires a prototype and measurements.
- Concrete plugin JavaScript runtime and defensible isolation boundary remain open.
- Package signature/publisher trust model and hard resource quotas require design/test evidence.
- No spending, paid infrastructure, mandatory account, or public release is authorised.

## Resume command

Send /continue to recover the latest verified checkpoint and resume the exact next incomplete action.

## Next action

Audit and finish the existing native Android WebView prototype rather than creating a duplicate. Add the missing Stop control, review navigation/TLS/cleartext policy, generate a Gradle Wrapper, and obtain a reproducible build. Then run browser functional/security tests and compare GeckoView only if evidence justifies it.


## Existing Android scaffold audit (2026-12-23)

Direct GitHub reads confirmed the following files exist on main:
- `settings.gradle.kts` — blob `1fd92951f67dc503b42778a74483c8b5586bb6ae`.
- `build.gradle.kts` — blob `5deeb4c17e70a8a2661fb0ec28cc04746e0b0ba4` (Android Gradle Plugin 9.5.0).
- `app/build.gradle.kts` — blob `79ce034236c02df68c0dff9b2828dcf53bbe9dbf` (compile/target SDK 36, min SDK 26, Java 17).
- `app/src/main/AndroidManifest.xml` — blob `cca80d36e9db6d12cd07aa77f4210f5b95311b19`.
- `app/src/main/java/com/extenza/browser/MainActivity.java` — blob `29bf3f2783bad9c313d1892cde010615461172df`.
- `app/src/main/res/values/styles.xml` and `strings.xml` are present.
- `README.md` — blob `fbe211dd2903dabfb832dcd1e504aac86010a5f4`.

The existing prototype uses a native Android Activity and Android System WebView; it is not a web app or hybrid UI. It has search/address input, back/forward/reload, HTTP(S) URL filtering, TLS-error cancellation, file/content access disabled, Safe Browsing where supported, third-party cookies disabled, no privileged JavaScript bridge, and renderer recovery.

Known gaps/risks to resolve: Stop control is missing; manifest currently allows cleartext traffic to support HTTP pages and needs an explicit documented policy; no Gradle Wrapper files, unit/instrumentation tests, successful build, or runtime test evidence were found. The rendering engine remains provisional.
