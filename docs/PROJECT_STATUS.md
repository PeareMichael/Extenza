# EXTENZA — Project Status

**Last updated:** 2026-12-23  
**Branch:** main  
**Latest implementation commit:** 8d6f4cc736e8d89ff572ebda73d71d34cc8b7010
**Current phase:** Phase 2 — plugin security foundations and Android browser integration  
**Overall status:** In progress — native Android browser prototype; disabled-only package storage/registry, AndroidX JavaScriptEngine 1.1.1 dependency, fail-closed runtime feature probe, and P-256 signed-package verification foundation committed. Validation run 51429757115 pending.
**Continuation:** Use /continue; see [CONTINUATION_CHECKPOINT.md](CONTINUATION_CHECKPOINT.md).

## Verified progress

### Android browser core

- [x] Approved Android-first product direction and Master Development Plan recorded.
- [x] Native Android Java/platform-Views project and Gradle 9.6.0 Wrapper committed.
- [x] Address/search input, HTTP(S) page loading, back/forward/reload/stop controls.
- [x] Engine-neutral BrowserEngine interface; WebView-specific implementation isolated in WebViewBrowserEngine.
- [x] WebView remains provisional; final engine selection is evidence-led.
- [x] TLS certificate errors cancelled; unsupported URL schemes blocked.
- [x] Local file/content access and mixed content disabled; Safe Browsing enabled where supported; third-party cookies disabled.
- [x] No privileged JavaScript bridge exposed to arbitrary websites.
- [x] Renderer exit recreates the adapter and restores the last allowed URL.
- [x] Address entry and browser navigation share a pure-Java HTTP(S) validation policy.
- [x] URL resolver tests pass 44 assertions.
- [x] HTTPS is identified as secure transport; HTTP is visibly labelled "Not secure · HTTP".
- [x] Popups blocked; file chooser requests cancelled; device and geolocation permissions denied by default.

### Plugin security foundations

- [x] Strict JSON parser rejects duplicate keys and bounds input size, depth, node count, string size, escapes, and Unicode.
- [x] ZIP package validator checks ZIP signature, strict manifest v1 schema, package identity, runtime/API compatibility, dependencies, capabilities, file inventory, and SHA-256 hashes.
- [x] Package limits: 20 MiB compressed, 50 MiB expanded, 10 MiB per file, 256 entries, 64 KiB manifest, path depth 8.
- [x] Path traversal, absolute paths, backslashes, unexpected root files, case collisions, duplicate paths, and directory entries are rejected.
- [x] PluginCapabilityRegistry initially enables only browser.navigation.read, storage.plugin.read, and storage.plugin.write.
- [x] Unknown capability IDs and unsupported capability versions are rejected.
- [x] PluginSession binds host-owned identity/version and declared capabilities; unverified publishers require explicit trust before session creation.
- [x] PluginPermissionBroker enforces active session, exact declaration/version, exact identity, scope, grant decision, policy version, expiry, and fail-closed grant lookup on every operation.
- [x] Grant lookups are not cached; revocation is enforced on the next protected call.
- [x] FilePluginGrantStore persists grants in app-private storage with locking, strict parsing, bounded size, owner-only permissions, fsynced temporary writes, atomic replacement, schema/policy validation, and explicit fail-closed corruption recovery.
- [x] Grant-store payloads are authenticated with HMAC-SHA-256. AndroidKeystorePluginGrantIntegrity uses an Android Keystore key; verification does not silently create a replacement key.
- [x] CI tests pass: 22 package/capability assertions, 15 broker assertions, 11 persistent-store/integrity assertions, and 44 URL assertions.
- [ ] Verify Android Keystore HMAC behaviour on a physical device, including key loss/invalidation recovery.
- [x] Implement disabled-only atomic package installation: copy to bounded app-private staging, validate the staged archive, extract only manifest-listed payload files, verify each payload hash, write a host-owned disabled/unverified record, and publish with an atomic directory rename. Updates/replacements remain disabled.
- [x] Add persistent registry enumeration/recovery and explicit uninstall lifecycle. The registry rechecks host-owned install records, exact payload inventory, sizes, and SHA-256 hashes; uninstall atomically removes only a verified disabled/untrusted package. CI validation is pending.
- [x] Define publisher signature/trust, key enrolment, revocation, rotation, and recovery policy in the security contract.
- [x] Add P-256 ECDSA/SHA-256 manifest signature parsing, canonical signing payload, fail-closed verifier, trust-store interface, and signed-package test harness. CI validation pending.
- [ ] Implement persistent HMAC-authenticated publisher key pins, explicit fingerprint enrollment, rotation, revocation tombstones, and recovery.
- [x] Add AndroidX JavaScriptEngine 1.1.1 dependency and fail-closed feature probe for heap limit, termination, and MessagePort support. CI validation pending.
- [ ] Integrate serialized JavaScriptSandbox plugin sessions, heap/time limits, and bounded MessagePort protocol.
- [ ] Add a sample plugin and verify import, trust review, permission grant, execution, disable, update, revocation, and removal.
- [ ] Keep plugin execution disabled until runtime and end-to-end security acceptance checks pass.

### Runtime decision

- [x] Preferred first runtime selected provisionally: stable androidx.javascriptengine:javascriptengine:1.1.1.
- [x] Security constraints documented: isolated process, one plugin session at a time, required heap-limit/termination/message-port/file-descriptor features, fail-closed on unsupported WebView/device.
- [ ] Dependency integration, runtime adapter, timeout/termination, adversarial tests, and real-device verification remain outstanding.
- Do not mistake the runtime selection for an implemented or operational plugin runtime.

### Validation and remaining work

- [x] CI validates Gradle Wrapper, runs five dependency-free test harnesses (including package-store/registry recovery and uninstall checks), assembles the debug APK, and runs Android lint.
- [x] CI run 51424805101 passed: AddressInputResolver 44, PluginPackageValidator 22, PluginPermissionBroker 15, FilePluginGrantStore 11 assertions; :app:assembleDebug; :app:lintDebug.
- [ ] Implement a safe download manager and user-controlled site permission grants/revocation.
- [ ] Complete browser security/functional coverage for redirects, TLS failures, local-resource access, downloads, popups, permissions, and renderer recovery.
- [ ] Complete lifecycle/recovery and accessibility hardening.
- [ ] At the integrated acceptance gate, perform real-device and performance testing and record evidence.
- [ ] Complete browser and plugin acceptance tests.

## Approved product direction

EXTENZA is an Android-first browser platform with a secure plugin ecosystem. Build the actual Android application directly with a native UI and replaceable rendering adapter. Do not build a separate web app first or use a hybrid web-interface/native-shell architecture. The core remains independently useful and deliberately minimal. Advanced capabilities are intended to arrive through permission-controlled plugins. Arbitrary websites receive no privileged native bridge.

## Current trust limitations

Package validation is structural only; it does not authenticate publishers. The package store and persistent registry can install, discover, integrity-check, and remove packages, but every package remains disabled and publisher-unverified. The registry record is host-owned app-private metadata, not a publisher signature. Grant records are authenticated by HMAC-SHA-256 using Android Keystore; actual Keystore behaviour has not yet been device-tested. PluginSession and PluginPermissionBroker are host-side enforcement foundations, but no JavaScript runtime is integrated. No package may execute.

## Build and verification evidence

- Gradle Wrapper: 9.6.0; distribution SHA-256: bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01.
- Successful CI run 51424805101 on commit 162d63c2a1d0b1170f23a0e1f7a39e52578a5cae: https://github.com/PeareMichael/Extenza/actions/runs/51424805101
- Verified: 44 URL assertions; 22 package/capability assertions; 15 permission-broker assertions; 11 persistent-grant-store/integrity assertions; :app:assembleDebug; :app:lintDebug.
- Debug artifact extenza-debug-apk, ID 17699599761, 908,626 bytes; expires 2026-12-30.
- Artifact archive digest: sha256:d93588a1ecdfef147e9587677ac9ae6515a8e39963bbffd870578864b88f97d3. This is the ZIP archive digest, not the extracted APK digest.
- No real-device installation, browser functional/security test, or performance measurement is verified.

## Constraints and approval boundaries

- Keep website content, trusted host UI, and plugin runtime strictly separated.
- No privileged JavaScript bridge for ordinary websites.
- No paid services, mandatory accounts, or cloud dependency for core browsing.
- Pause for approval for spending, credentials/security-sensitive access, destructive or materially irreversible actions, public release/deployment, legal commitments, major scope changes, or significant unresolved security risks.
- Follow RESOURCE_CONSERVATION_RULE.md: batch related changes, conserve CI minutes, diagnose failures before rerunning, and never skip necessary verification.

## Next exact action

Poll CI run 51428308845 and verify package registry tests, Android debug assembly, lint, and APK artifact upload. If it passes, define publisher signature/trust, key enrolment, revocation, key rotation, and recovery policy. Keep every imported plugin disabled and untrusted until publisher authentication and isolated runtime acceptance are complete.


## Current continuation evidence — 2026-12-23

- Latest source commit: ba2952ba60d7c63965f682e78d5ac3c71ae2e7cd.
- Registry implementation and self-tests are committed and read back from GitHub.
- CI run 51428308845 is pending/in progress; no result is claimed.
- No current-batch APK artifact is verified. Previous successful build run 51426788232 predates the registry changes and does not validate them.
- No real-device installation, browser functional/security test, or performance measurement has been performed.


## Latest source and CI checkpoint — 2026-12-23

- Source commit: 8d6f4cc736e8d89ff572ebda73d71d34cc8b7010.
- Previous CI run 51429572789 failed at Java compilation due to a missing Manifest constructor parameter for the new signature record. Corrected in the current source commit.
- CI run 51429757115 is in progress; no test/build/lint/artifact success is claimed for this source yet.
- The earlier registry source commit ba2952ba60d7c63965f682e78d5ac3c71ae2e7cd remains validated by successful run 51428308845.
