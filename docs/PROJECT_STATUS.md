# EXTENZA — Project Status

**Last updated:** 2026-12-23  
**Branch:** main  
**Latest implementation/test commit:** bcc51f9ee328b700121a460a457a0eb9a12320fe  
**Current phase:** Phase 2 — plugin security foundations  
**Overall status:** In progress — native Android browser with package validation, capability allowlist, and tested permission broker  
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
- [x] Dependency-free tests pass: 22 package/capability assertions and 15 permission-broker assertions.
- [ ] Implement a persistent, atomic, integrity-protected PluginGrantStore.
- [ ] Implement plugin registry, atomic disabled-only installation, and lifecycle state persistence.
- [ ] Define publisher signature/trust, key enrolment, revocation, and recovery.
- [ ] Select and prove an isolated JavaScript runtime and resource controls before enabling execution.
- [ ] Add a sample plugin and verify import, trust review, permission grant, execution, disable, update, and removal.

### Validation and remaining work

- [x] CI validates Gradle Wrapper, runs three dependency-free test harnesses, assembles the debug APK, and runs Android lint.
- [x] CI run 51422568699 passed 44 URL assertions, 22 package/capability assertions, 15 broker assertions, :app:assembleDebug, and :app:lintDebug.
- [ ] Implement a safe download manager and user-controlled site permission grants/revocation.
- [ ] Complete browser security/functional coverage for redirects, TLS failures, local-resource access, downloads, popups, permissions, and renderer recovery.
- [ ] Complete lifecycle/recovery and accessibility hardening.
- [ ] At the integrated acceptance gate, perform real-device and performance testing and record evidence.
- [ ] Complete browser and plugin acceptance tests.

## Approved product direction

EXTENZA is an Android-first browser platform with a secure plugin ecosystem. Build the actual Android application directly with a native UI and replaceable rendering adapter. Do not build a separate web app first or use a hybrid web-interface/native-shell architecture. The core remains independently useful and deliberately minimal. Advanced capabilities are intended to arrive through permission-controlled plugins. Arbitrary websites receive no privileged native bridge.

## Current trust limitations

The package validator proves only that the archive and manifest meet the current structural rules and that listed file hashes match. It does not authenticate the publisher, certify code as safe, or install packages. PluginSession and PluginPermissionBroker are host-side enforcement foundations, but there is no persistent grant store, plugin installer/registry, or runtime. No validated package may execute.

## Build and verification evidence

- Gradle Wrapper: 9.6.0; distribution SHA-256: bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01.
- Successful CI run 51422568699 on commit bcc51f9ee328b700121a460a457a0eb9a12320fe: https://github.com/PeareMichael/Extenza/actions/runs/51422568699
- Verified: AddressInputResolver 44 assertions; PluginPackageValidator 22 assertions; PluginPermissionBroker 15 assertions; :app:assembleDebug; :app:lintDebug.
- Debug artifact extenza-debug-apk, ID 17700698649, 899,450 bytes; expires 2026-12-30.
- Artifact archive digest: sha256:84f8095162ff2d4f70cebfc99e0f8bfd99e5339019894c38dbb55884d3f47506. This is the ZIP archive digest, not the extracted APK digest.
- No real-device installation, browser functional/security test, or performance measurement is verified.

## Constraints and approval boundaries

- Keep website content, trusted host UI, and plugin runtime strictly separated.
- No privileged JavaScript bridge for ordinary websites.
- No paid services, mandatory accounts, or cloud dependency for core browsing.
- Pause for approval for spending, credentials/security-sensitive access, destructive or materially irreversible actions, public release/deployment, legal commitments, major scope changes, or significant unresolved security risks.
- Follow RESOURCE_CONSERVATION_RULE.md: batch related changes, conserve CI minutes, diagnose failures before rerunning, and never skip necessary verification.

## Next exact action

Implement the persistent grant store and plugin registry with fail-closed storage, then define publisher trust and runtime isolation. Keep plugin execution disabled until those gates are proven.
