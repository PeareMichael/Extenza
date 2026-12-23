# EXTENZA — Continuation Checkpoint

**Last updated:** 2026-12-23  
**Repository:** PeareMichael/Extenza  
**Branch:** main  
**Latest source commit:** a1d48c28773a8151bc00badec059f7debc673b91  
**Status:** Native Android browser with isolated rendering adapter, tested URL policy, safe site defaults, strict plugin package validator, and initial capability registry; CI passed  
**Current phase:** Phase 1 — independent Android browser foundation

## Resume command

Send /continue to resume from this checkpoint.

## Approved product direction

Build EXTENZA directly as an Android application with a native Android UI. Do not build a separate web app first and do not use a hybrid browser architecture. The browser core remains deliberately minimal and independently useful. Advanced features are intended to arrive through permission-controlled plugins, but plugin execution is not part of the current prototype.

## Verified completed work

- Product identity, approved direction, 20 product decisions, and Master Development Plan v2.3 are recorded in the repository.
- Autonomous development workflow, decision log, project status, and continuation protocol are present.
- Engineering architecture, plugin security threat model/API contract, and browser engine evaluation plan are present.
- Android prototype source exists: app/build.gradle.kts, AndroidManifest.xml, and app/src/main/java/com/extenza/browser/MainActivity.java.
- Prototype implements native address/search input, HTTP(S) loading, back/forward/reload, TLS-error cancellation, non-HTTP(S) navigation blocking, disabled file/content access, mixed-content blocking, Safe Browsing where supported, no privileged JavaScript bridge, and renderer recreation.
- GitHub Actions workflow exists and attempted an Android debug build plus lint.
- Workflow run 17 logs were retrieved. :app:assembleDebug succeeded; :app:lintDebug failed on the single GestureBackNavigation lint error.

## Verification evidence and limitations

- Current reviewed branch head: bf31abbd0aaed154c91686b2c69c49b382e9aba5.
- Android workflow run 17: https://github.com/PeareMichael/Extenza/actions/runs/51412666643
- Workflow setup steps for checkout, JDK 17, Android SDK 36, and Gradle 9.6 completed.
- Workflow run 17 job 158860627900: :app:assembleDebug passed; :app:lintDebug failed because the deprecated onBackPressed override is not called for Android 16+ predictive-back gestures.
- Targeted repair: commit 89600fe15990343d94e42c4c1f3f386e0df3d5e6 replaces onBackPressed with Android 13+ OnBackInvokedDispatcher and a legacy dispatchKeyEvent path.
- Stop control: commit 02d4368175743befacdb1519d92deb44f9dd3153.
- Workflow run 26: https://github.com/PeareMichael/Extenza/actions/runs/51413174677; job 158862420292 completed successfully. Both :app:assembleDebug and :app:lintDebug passed.
- Uploaded debug artifact ID 17695354049 (extenza-debug-apk). Extracted APK SHA-256: 3ab2e299fefd189f14b56af69bc335471c315d2c400f2f5bd992907f618e2ab3.
- Debug APK artifact was uploaded successfully and retrieved. No device installation, browser functional test, security test, or performance measurement is verified.
- A Gradle 9.6.0 Wrapper is committed at `gradlew`, `gradlew.bat`, and `gradle/wrapper/`; its distribution SHA-256 is pinned and the Wrapper validation action passed in workflow run 51414992806.
- The engine is not selected; WebView remains the provisional evaluation candidate.
- The source is not release-ready. No dedicated rendering-engine adapter or clear insecure-HTTP indication is present, and URL parsing needs dedicated tests. Stop-loading control has now been added.

## Current work item

The Android browser core has an engine-neutral BrowserEngine contract, a WebView-only adapter, a pure-Java URL resolver, shared HTTP(S) navigation policy, visible HTTP security warning, and explicit deny-by-default policies for popups, file chooser, and site permissions.

The first plugin foundation is implemented:
- StrictJsonParser rejects duplicate keys, malformed JSON, excessive nesting, too many values, oversized strings, invalid escapes, and invalid Unicode.
- PluginPackageValidator validates the ZIP signature, manifest v1 schema, plugin/publisher IDs, stable semantic versions, runtime/API compatibility, declared capabilities/dependencies/files, exact archive inventory, and SHA-256 file hashes.
- ZIP constraints: 20 MiB compressed archive, 50 MiB expanded total, 10 MiB per payload file, 256 entries, 64 KiB manifest, and maximum path depth of 8. Paths are ASCII-only, relative, and traversal/collision checked. Directory entries are rejected.
- PluginCapabilityRegistry initially allows only browser.navigation.read, storage.plugin.read, and storage.plugin.write. Unknown capabilities and unsupported versions are rejected.
- Successful validation is structural only. Publisher signature verification, explicit trust UI, atomic installation, registry/lifecycle, permission broker, and isolated execution are not implemented. Validated packages remain untrusted and must never be activated.

Latest implementation commit: a1d48c28773a8151bc00badec059f7debc673b91. CI run 51421477872 passed 44 URL assertions, 22 plugin validation/capability assertions, Android debug assembly, and lint.

## Next exact action

1. Implement a host-owned plugin grant model and permission broker that checks plugin identity, exact manifest declaration, capability version, scope, expiry, lifecycle state, and revocation on every operation.
2. Keep grant persistence behind a fail-closed store interface; test unavailable/corrupt storage and revocation.
3. Add an atomic app-private package installation and disabled-plugin registry only after package trust policy is defined.
4. Do not implement plugin execution until the runtime isolation choice can enforce the broker boundary and resource limits.
5. Continue browser core hardening; defer real-device testing until the integrated acceptance gate.

## Interruption protocol

Before an intentional pause, update this checkpoint and PROJECT_STATUS.md, read both back from GitHub, report completed work, blockers, exact next action, and present a Continue button. Unexpected app, network, or session interruptions may occur without warning; /continue must recover the latest verified checkpoint before proceeding. Never claim an unverified action was saved or completed.

## Recovery integrity note — 2026-12-23

- A repository tree audit found that commit 95561bbfcf856bca14aa055817ccd8fd1d75e3dd had unintentionally removed 21 previously tracked files, including the Android app, build configuration, and CI workflow.
- Recovery commit 4f2edaa5f4b67746622f669f3b2ba53fd8b0ed43 restored those exact file blobs from parent commit 96de893cf4038f8f751b6be0a61df0219fa4b7b9. This was a normal fast-forward commit; no force-push or history rewrite was used.
- Verified current branch head: 4f2edaa5f4b67746622f669f3b2ba53fd8b0ed43.
- Verified restored Android source blob: fa299c6b9ea9a0a5eeeedb7650ebbf1d4f4df803.
- Verified restored CI workflow blob: f52d247227ed1cc4b1fc4d1c23adb991ef9c8c34.
- Verified resource-conservation rule remains present at docs/RESOURCE_CONSERVATION_RULE.md (blob 41c92c1046bb819e8c7d3874018891499eab7c7a).
- No build or GitHub Actions run was triggered during recovery. No Android source changes were made.
- Next action remains: add a pinned Gradle Wrapper and update CI to use it; then perform documented real-device smoke testing. Wrapper generation is not yet complete.


## Verified continuation update — 2026-12-23

- Gradle Wrapper added from the official Gradle v9.6.0 release source. Wrapper JAR validation passed using `gradle/actions/wrapper-validation@v4`.
- `gradle/wrapper/gradle-wrapper.properties` pins `gradle-9.6.0-bin.zip` and the official SHA-256 checksum `bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01`.
- Android CI now invokes `./gradlew --no-daemon :app:assembleDebug :app:lintDebug`.
- Workflow run 51414992806 passed: Wrapper validation, Gradle setup, `:app:assembleDebug`, `:app:lintDebug`, and debug APK upload. Run: https://github.com/PeareMichael/Extenza/actions/runs/51414992806
- Debug artifact `extenza-debug-apk`, artifact ID 17695459282, size 872,947 bytes, expires 2026-12-30. Artifact archive digest: `sha256:5f574c839959f394a54ce14f33c29ad459c1e50fd1c2015ea4ad040e904a6388`. This is the ZIP artifact digest, not the APK file hash.
- Wrapper and CI commit: `433811e8da1c526ad073b25c2f002e83c417bc49`.
- No real-device installation or browser functional/security/performance test has been performed.
- Resource-conservation rule remains authoritative: docs-only changes should not trigger Android CI; build/test changes should be validated at meaningful gates.


## Verified continuation — engine adapter — 2026-12-23

- Repository HEAD advanced normally to `eed699644c4368274eb429bcfdf7931d91da1aeb`.
- Added `app/src/main/java/com/extenza/browser/BrowserEngine.java`, an engine-neutral contract for view attachment, navigation, lifecycle, and safe event callbacks.
- Added `WebViewBrowserEngine.java`, containing WebView construction, settings, cookie policy, navigation callbacks, TLS cancellation, download placeholder, and renderer-exit handling.
- Refactored `MainActivity.java` to use only the BrowserEngine interface for browser operations and renderer recovery.
- Updated Android prototype implementation notes.
- Read-back verified all three Java files and the documentation from GitHub; their blob SHAs are recorded in the commit diff.
- Commit: `eed699644c4368274eb429bcfdf7931d91da1aeb`.
- CI run 51416991631 was queued at checkpoint time. Build/lint result is pending.
- No real-device installation, functional test, security test, or performance measurement has been performed.
- No plugin runtime, website JavaScript bridge, paid dependency, or cloud service was added.


## Verified continuation — URL resolver and HTTP transport status — 2026-12-23

- Latest implementation commit: a3f27f4f6c4976f90b60b881ead251ddf758cfaf.
- Added AddressInputResolver as a pure Java component independent of Android APIs.
- Added dependency-free test runner at scripts/test-address-resolver.sh and tools/tests/AddressInputResolverSelfTest.java. CI output: AddressInputResolver: 38 assertions passed.
- The test runner uses the JDK compiler/runtime only. A prior JUnit attempt failed because Maven Central returned HTTP 429; JUnit was removed rather than adding an unnecessary external dependency.
- Added explicit connection-state messaging: HTTPS is labelled secure; HTTP is labelled "Not secure · HTTP" in amber. TLS and page failures are shown in an error colour.
- CI run 51418600713 passed resolver tests, :app:assembleDebug, and :app:lintDebug: https://github.com/PeareMichael/Extenza/actions/runs/51418600713
- Debug artifact extenza-debug-apk, ID 17698652465, 877,906 bytes, expires 2026-12-30. ZIP digest: sha256:dc4a84681b5af51657f5326ef036570399c226f5fdd73ed50f4f19bd06326449 (archive digest, not APK hash).
- No real-device installation, functional test, security test, or performance measurement has been performed.
- No plugin runtime, website JavaScript bridge, paid service, or cloud dependency has been added.


## Verified continuation — shared navigation policy — 2026-12-23

- Latest implementation commit: dd0ee972af7a983e2d8b4b88e2e20ac968d96769.
- Moved HTTP(S) destination validation and HTTPS identification into AddressInputResolver so the address bar, browser navigation policy, and transport indicator share one policy.
- Removed the Android Uri dependency from MainActivity's URL policy; the shared resolver remains pure Java and independently testable.
- Expanded dependency-free test coverage to 44 passing assertions, including shared navigation-policy checks for HTTP, HTTPS, unsafe schemes, credentials, and HTTPS identification.
- CI run 51419124810 passed: AddressInputResolver 44 assertions, :app:assembleDebug, and :app:lintDebug. https://github.com/PeareMichael/Extenza/actions/runs/51419124810
- No real-device installation or performance measurement has been performed; defer these until the integrated acceptance gate.
