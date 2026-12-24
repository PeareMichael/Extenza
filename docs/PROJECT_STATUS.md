
### Plugin creator signed export and Android recreation safety — CI accepted (2026-12-23)

- [x] Added **Build & export** alongside **Build & install**. Export signs a package with the local Android Keystore publisher key and saves the signed ZIP using Android's document picker.
- [x] Bounded export copy, safe filename, cancellation/error handling and temporary archive cleanup.
- [x] Pending export archive survives Activity recreation using a saved filename and canonical private-cache path verification.
- [x] CI run 51455125370 (#162) passed the full dependency-free suite, Android debug assembly, lint, and artifact upload at commit bcb90f8e847f614f5f4482da4b609a3d5de0e07a.
- [x] Debug artifact ext​enza-debug-apk ID 17715165771, ZIP 2,454,809 bytes, SHA-256 5bc0fa16d0791e1c20ac5528a6f6b5181c12f18fb21200c333aa2cb0f15fc2bc. Debug-only candidate.
- [ ] End-to-end signed ZIP export → public GitHub release asset → GitHub link download → publisher review → permission approval → run → stop → uninstall on the target handset.
- [ ] Target Samsung Android device acceptance; Android Keystore validation; independent security review; production signing and final APK.

### Host-dispatched plugin lifecycle v1 — CI accepted (2026-12-23)

- [x] Added versioned globalThis.extenzaPlugin lifecycle contract with host-dispatched optional async onStart and onStop callbacks.
- [x] onStart runs after signed entry evaluation; failures/timeouts fail plugin startup. onStop runs with a two-second bound before sandbox termination; callback failure cannot prevent closure.
- [x] Updated the Admin Diagnostics starter to use host lifecycle dispatch rather than invoking onStart itself. Refreshed manifest payload size/hash and read back the files.
- [x] Added eight dependency-free lifecycle contract assertions and wired them into the standard test runner.
- [x] CI run 51453749658 (#157) passed all self-tests, Android compilation, debug assembly, lint, and artifact upload at source commit d3078274c58420d90cfd915c6bf8388dd0c23920.
- [x] Debug artifact ext​enza-debug-apk ID 17714092162, ZIP 2,452,221 bytes, SHA-256 801eeebea0f8d25444d4804dc66efb4884cdb9383d0aea0644ea328711c434a6. Debug test artifact only.
- [ ] Physical-device lifecycle and plugin workflow acceptance; Android Keystore validation; independent security review; production signing and final APK.


### GitHub release redirect security — CI accepted (2026-12-23)

- [x] Manual HTTPS redirect handling with a five-hop ceiling and validation of every redirect destination before connecting.
- [x] Explicit GitHub/API/release-asset host allowlist; reject HTTP, lookalike domains, URL user-info, non-standard ports, fragments, malformed URLs, and excessive redirects.
- [x] Added 19 dependency-free redirect-policy assertions to the standard test runner; all 19 passed in CI.
- [x] CI run 51453110317 (#151) passed all self-tests, :app:assembleDebug, :app:lintDebug, and artifact upload at app-source commit 3f08b600646104914b47be2cb54fbcafa634798b.
- [x] Debug artifact ext​enza-debug-apk ID 17712862377, ZIP 2,451,541 bytes, SHA-256 65f980bb7be51d6dfdbae50e877859121bd31ca1bc6b6ec6d498ed48df298bf2. Debug test artifact only; not final release.
- [ ] End-to-end sample plugin build/sign/install/trust/permission/run/stop/uninstall, target-device acceptance, Android Keystore validation, independent security review, and final production-signed APK.


### GitHub release redirect security — 2026-12-23

- [x] Added manual, bounded HTTPS redirect handling for GitHub plugin downloads; each redirect destination is validated against the explicit GitHub host allowlist before connecting.
- [x] Added strict URL policy checks for scheme, host, user-info, port, fragment, malformed destinations, and redirect limit.
- [x] Added 19 dependency-free regression assertions and wired them into scripts/test-address-resolver.sh.
- [x] Local Java 17 execution of the 19 redirect-policy assertions passed.
- [ ] Matching GitHub Actions run (full self-tests, Android debug assembly, lint) not yet verified.
- [ ] End-to-end sample plugin acceptance, physical Android acceptance, Android Keystore validation, independent security review, and final signed APK remain outstanding.

## GitHub-link installer implementation — 2026-12-23

- Feature branch: feature/github-link-plugin-install; draft PR: https://github.com/PeareMichael/Extenza/pull/1.
- Added Plugins → Install from GitHub link. It accepts a public repository URL (latest release), a tagged/latest release URL, or a direct GitHub release asset URL.
- The installer downloads only .zip release assets, enforces HTTPS and a 20 MiB compressed-size ceiling, uses bounded timeouts, and rejects redirects outside GitHub's trusted HTTPS asset hosts.
- Downloaded packages enter the existing signed-package validation and publisher fingerprint review flow. They remain disabled until the user explicitly reviews and saves permissions. No silent publisher trust or execution.
- Public GitHub repositories only. Private-repository authentication and automatic updates are not part of this change.
- README now documents the supported links and release-asset format.
- Validation: CI run 51450200120 passed all dependency-free tests, Android debug assembly, lint, and APK artifact upload at app-source commit 7d2a718a8f6a80822553e2d00b4416cc97a373c6. Artifact ext​enza-debug-apk ID 17712666996, ZIP size 2,451,123 bytes, SHA-256 b8108e86363a57ef027aee0ed6f442c5a5065494554f622340a4b0165db3d8d7. This remains a debug candidate, not a production-signed or device-accepted release.
- Still required before final handoff: successful CI build/test/lint, end-to-end sample plugin build/sign/install/trust/permission/run/stop/uninstall, target-device browser and plugin-runtime acceptance, and final APK production/verification. Do not mark finished or claim a release APK until these pass.

# EXTENZA — Project Status

**Last updated:** 2026-12-23
**Branch:** feature/github-link-plugin-install (draft PR #1; main unchanged)
**Latest app-source commit tested by CI:** 7d2a718a8f6a80822553e2d00b4416cc97a373c6
**Current focus:** Complete the plugin-ready Android browser handoff, then run the final device acceptance and release build.
**Overall status:** The native browser and isolated plugin foundations are implemented. The browser and Plugins manager have a consistent premium dark/cyan visual refinement. A constrained, host-rendered native information-panel capability (`ui.panel.show`) is now implemented with explicit per-plugin permission, plain-text bounds, attribution to the calling plugin, and rate limiting. The separate Admin Diagnostics starter now demonstrates this API; it remains an unsigned source skeleton until built and signed by EXTENZA. CI run 51447946369 (#128) passed the expanded dependency-free test suite, Android debug assembly, lint, and artifact upload, including the dedicated native panel contract tests. No final plugin-ready APK has been accepted or handed off.
**Continuation:** Use /continue; see [CONTINUATION_CHECKPOINT.md](CONTINUATION_CHECKPOINT.md).

## Verified progress

### Android browser core
- [x] Native Android browser core: search/address, HTTP(S) rendering, essential navigation, TLS rejection, safe WebView defaults, renderer recovery, and HTTP(S) downloads.
- [x] Engine-neutral BrowserEngine interface; WebView implementation isolated behind the adapter.
- [x] EXTENZA DNA identity, premium dark palette, refined address surface, icon-led controls, accessibility descriptions, and 48 dp touch targets.
- [ ] Physical-device browser acceptance on the target Android handset, including offline/failure handling, downloads, TLS rejection, renderer recovery, and accessibility.
- [ ] Production signing/release packaging after acceptance.

### Plugin readiness
- [x] Signed package validation, P-256 ECDSA/SHA-256 publisher verification, first-use fingerprint review, key rotation, and revocation.
- [x] Native Plugins manager: import, permission review, enable/run, stop/disable, publisher revocation, and uninstall.
- [x] Isolated AndroidX JavaScriptSandbox runtime with signed-entry checks, resource limits, request bounds, timeouts, and per-call permission enforcement.
- [x] Authenticated lifecycle state and per-plugin HMAC-authenticated storage with quotas and uninstall cleanup.
- [x] Five allowlisted capabilities: `browser.navigation.read`, `storage.plugin.read`, `storage.plugin.write`, `ui.toast.show`, and `ui.panel.show`.
- [x] `ui.panel.show` renders only bounded plain text in a host-owned native dialog; the dialog identifies the calling plugin, rejects control characters, and is rate-limited. It does not load HTML, WebView content, or inject browser chrome.
- [x] In-app creator exposes the native panel capability as an explicit permission choice and signs packages using the Android Keystore publisher signer.
- [x] Separate Admin Diagnostics starter repository updated to demonstrate the native panel API; manifest payload sizes and SHA-256 values have been refreshed.
- [ ] End-to-end sample package build/sign, install, trust, permission review, run, panel display, stop, and uninstall validation.
- [ ] Complete developer package workflow and device verification of JavaScriptSandbox and Android Keystore behavior.
- [ ] Final plugin-ready APK build and target-device acceptance.

### Latest validation evidence
- [x] CI run 51447946369 (#128) passed the dependency-free test suite (including native panel contract tests), :app:assembleDebug, :app:lintDebug, and artifact upload at source commit 1f7ca34ab9e5dac792d3babe07663da890231d52.
- [x] Artifact ext​enza-debug-apk ID 17711782103, ZIP size 2,446,500 bytes, archive SHA-256 a807f7d10217fb9d6284f52ffaa22ffb3b98c6b295d460455044b451378dddbb.
- [x] Extracted APK size 2,483,360 bytes; SHA-256 72d599c38341349c53bdb6e072046dd94fd6bac22bb033509dbae3f145013c1a. This is an installable debug candidate, not a final production-signed release.
- [ ] End-to-end sample plugin installation/run/stop/uninstall, physical-device browser acceptance, Android Keystore invalidation checks, independent security review, and final release packaging.

## Historical implementation log — superseded

The dated checklist sections below record earlier intermediate development states. Use the current verified sections above and the continuation checkpoint for present status.

## Historical implementation log — superseded

The dated checklist sections below record earlier intermediate development states. Their unchecked items and statements about plugin runtime integration or disabled execution predate the current implementation. Use the current verified sections at the top of this document and the continuation checkpoint for present status.


### Plugin security foundations

- [x] Isolated JavaScriptSandbox runtime connected to explicit manager enable/run and stop/disable controls; runtime checks signed entry bytes, current publisher trust, lifecycle identity, and per-call permission broker.
- [x] Authenticated lifecycle state bound to plugin ID/version, publisher fingerprint, and signed archive hash; publisher revocation cancels pending/active sessions and disables all records for the revoked key.
- [x] Per-plugin HMAC-authenticated JSON storage with strict quotas and uninstall cleanup.
- [x] Host handlers for origin-only navigation metadata and plugin-scoped storage.
- [ ] Add constrained host-rendered plugin UI contributions and a developer package/signing workflow.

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
- [x] CI run 51434664455 passed tests, :app:assembleDebug, :app:lintDebug, and artifact upload on source commit 7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa.
- [ ] CI run 51435379616 validates the embedded public-key manifest schema and unknown-key signature verification.
- [x] Artifact ext​enza-debug-apk ID 17705033002, 2,396,977 bytes, digest sha256:e9c58fde8b99fd03982f0038a142b3c3d029f702438531f19fa580b7d84d5f57.
- [ ] Verify Android Keystore HMAC behaviour on a physical device, including key loss/invalidation recovery.
- [x] Implement disabled-only atomic package installation: copy to bounded app-private staging, validate the staged archive, extract only manifest-listed payload files, verify each payload hash, write a host-owned disabled/unverified record, and publish with an atomic directory rename. Updates/replacements remain disabled.
- [x] Add persistent registry enumeration/recovery and explicit uninstall lifecycle. The registry rechecks host-owned install records, exact payload inventory, sizes, and SHA-256 hashes; uninstall atomically removes only a verified disabled/untrusted package. CI validation passed for the latest trust-store and trusted-install batch.
- [x] Define publisher signature/trust, key enrolment, revocation, rotation, and recovery policy in the security contract.
- [x] Add P-256 ECDSA/SHA-256 manifest signature parsing, canonical signing payload, fail-closed verifier, trust-store interface, and signed-package test harness. CI validation passed for the latest trust-store and trusted-install batch.
- [x] Implement persistent HMAC-authenticated publisher key pins with a dedicated Android Keystore key, explicit fingerprint enrollment, old-key-authorised rotation, revocation tombstones, and fail-closed key-loss/corruption handling.
- [x] Add a trusted package-admission path that verifies signatures against active enrolled publisher keys on the staged archive. Trusted installs preserve the signed archive; registry recovery revalidates it against current trust pins and compares signed inventory to installed payload. Packages remain disabled.
- [x] Add AndroidX JavaScriptEngine 1.1.1 dependency and fail-closed feature probe for heap limit, termination, and MessagePort support. CI validation pending.
- [x] Add one-plugin-at-a-time JavaScriptSandbox runtime with bounded heap/source/messages, startup deadlines, host request deadlines, MessagePort protocol, and broker authorization. Runtime hardening CI pending.
- [x] Persist signed source archive and revalidate publisher signature state during registry recovery; reject signed recovery without trust services and compare the signed inventory to installed payload.
- [x] Embed canonical X.509 publisher public key in signed manifests; validate fingerprint and verify unknown-key signatures before first-use fingerprint confirmation.
- [ ] Add native import and exact-fingerprint publisher trust review.
- [ ] Add a sample plugin and verify import, trust review, permission grant, execution, disable, update, revocation, and removal.
- [ ] Keep plugin execution disabled until runtime and end-to-end security acceptance checks pass.

### Runtime decision

- [x] Preferred first runtime selected provisionally: stable androidx.javascriptengine:javascriptengine:1.1.1.
- [x] Security constraints documented: isolated process, one plugin session at a time, required heap-limit/termination/message-port/file-descriptor features, fail-closed on unsupported WebView/device.
- [ ] Dependency integration, runtime adapter, timeout/termination, adversarial tests, and real-device verification remain outstanding.
- Do not mistake the runtime selection for an implemented or operational plugin runtime.

### Validation and remaining work

- [x] CI run 51434664455 passed dependency-free tests, `:app:assembleDebug`, `:app:lintDebug`, and debug APK artifact upload on source commit `7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa`.
- [x] Latest artifact: `extenza-debug-apk`, ID `17705033002`, 2,396,977 bytes, SHA-256 `e9c58fde8b99fd03982f0038a142b3c3d029f702438531f19fa580b7d84d5f57` (expires 2026-12-30).
- [x] Browser HTTP(S) download support added through Android DownloadManager; cookies are not forwarded.
- [x] CI run 51435682183 passed all dependency-free tests, :app:assembleDebug, :app:lintDebug, and artifact upload on c9e9d4e5841abdbb5ae71fdaa0d97676afbd77c0.
- [x] Artifact ext​enza-debug-apk ID 17706183048, size 2,416,875 bytes; digest sha256:436e371b75702a20a58b1d4887770ed62be4f3d0da4e587712e3ea4172e70b32.
- [ ] Verify Android Keystore HMAC behaviour on a physical device, including key loss/invalidation recovery.
- [x] Embed publisher P-256 public-key material in the signed package manifest; verify the signature against that key before first-use trust, while checking enrolled/revoked pins against the embedded key.
- [x] Add native signed-package import action and first-use embedded-key fingerprint review/enrolment; imports remain disabled.
- [x] Add installed-plugin management UI, signed import, publisher fingerprint review, key revocation, disabled removal, and capability grant/deny UI.
- [ ] Connect recovered installed packages to runtime startup and implement native capability handlers/storage namespace.
- [ ] Add a sample plugin and verify import, trust review, permission grant, execution, disable, update, revocation, recovery, and removal.
- [x] Keep plugin execution disabled; runtime activation is not yet integrated into the manager.
- [ ] Complete runtime startup/stop/disable, capability handlers, and physical-device end-to-end acceptance.
- [ ] Complete browser security/functional coverage, real-device testing, release signing, and final release APK.

### Native import and first-use trust review

- [x] Android document picker, 20 MiB bounded archive copy, strict package validation, and signature verification.
- [x] Cryptographically valid unknown publishers display publisher identity and the exact embedded public-key SHA-256 fingerprint. The UI warns that embedded key material is not proof of identity and requires explicit user confirmation before enrollment.
- [x] Trusted atomic package installation; imported packages remain disabled.
- [x] Capability grant/revoke UI and installed-plugin removal/revocation controls are implemented.


### Plugin manager and uninstall consent cleanup — 2026-12-23

- [x] Native Plugins manager provides package import, publisher fingerprint trust review, installed-package listing, capability grant/deny review, publisher-key revocation, and disabled-package removal.
- [x] Removing a plugin revokes all stored grants for its plugin ID across every version before package deletion. This prevents old consent from silently returning if the same plugin ID/version is installed again.
- [x] Added dependency-free regression coverage for multi-version grant cleanup while preserving other plugins' grants.
- [x] Consolidated plugin management entry point: browser opens the Plugins manager; removed the duplicate direct import path from the browser screen.
- [x] CI run `51436041879` passed dependency-free tests, Android debug APK assembly, lint, and artifact upload for source commit `942a0a6b10a93b26d5491636fb5743aa36775a6f`.
- [x] Add a separate HMAC-authenticated lifecycle state store bound to plugin ID, version, publisher fingerprint, and signed archive hash.
- [ ] Connect lifecycle state to explicit manager enable/disable/start/stop controls and safe runtime orchestration; plugin execution remains disabled.


### Runtime integration readiness review — 2026-12-23

- [x] Verified the isolated JavaScript runtime foundation exists with bounded heap, one active plugin session, message-size/rate/time limits, signed-entry hash matching, live publisher trust checks, and permission-broker enforcement.
- [x] Verified runtime startup requires a host-created active `PluginSession`, a currently verified publisher signature, exact signed entry-point bytes, a permission broker, and a host capability handler.
- [x] The package registry and install record deliberately hard-code `enabled=false`; separate authenticated lifecycle state is now implemented and bound to exact package identity.
- [ ] Connect lifecycle state to explicit manager start/stop controls and enforce atomic disable/revocation behaviour before runtime activation. Do not bypass this gate or instantiate active sessions from imported packages.
- [ ] Implement allowlisted native capability handlers and plugin-scoped storage with strict quotas and integrity protection.
- [ ] Add runtime protocol, capability dispatch, enable/disable, timeout, publisher revocation, and recovery regression tests.


### Native capability and plugin-owned storage implementation — 2026-12-23

- [x] Implement a native allowlisted dispatcher for `browser.navigation.read`, `storage.plugin.read`, and `storage.plugin.write`; navigation discloses only HTTP(S) origin and secure-transport status.
- [x] Add per-plugin isolated key/value storage authenticated with the Android Keystore-backed HMAC provider, atomic replacement, strict key/value/entry/store quotas, and fail-closed corruption handling.
- [x] Clear plugin-owned storage during uninstall so reinstalling the same plugin ID cannot recover stale private data.
- [x] Add dependency-free regression tests for persistence, namespace isolation, bounds, tampering, wrong-key detection, capability declaration/payload checks, origin-only navigation data, and uninstall cleanup.
- [x] Validate the capability/storage batch in CI: run `51437681730` passed dependency-free tests, debug APK assembly, lint, and artifact upload. The dispatcher is not yet connected to the sandbox runtime; no plugins are enabled.


### Plugin-scoped storage and capability handler — 2026-12-23

- [x] Added isolated per-plugin key/value namespaces with strict ID/key validation, atomic writes, 8 KiB per-value, 128-key and 128 KiB per-plugin limits.
- [x] Added a dedicated Android Keystore HMAC-SHA-256 key for plugin storage record integrity; tampering and missing keys fail closed.
- [x] Added host dispatch for `storage.plugin.read` and `storage.plugin.write`; unimplemented capabilities return a safe error.
- [x] Added dependency-free tests for namespace isolation, persistence, JSON validation, quotas, deletion, and tamper detection.
- [ ] Validate the storage batch in CI. The handler is not yet connected to plugin activation; all plugins remain disabled.
- [ ] Add a browser navigation snapshot provider and connect the lifecycle store, manager controls, runtime, permission broker, and capability handler behind explicit user approval.


### CI correction — executable test runner — 2026-12-23

- The workflow for commit `16ce05c4df7ece2a524ce23c2513fce56dced865` failed before test execution because `scripts/test-address-resolver.sh` was committed without its executable bit (exit 126, permission denied).
- This is a repository file-mode issue, not a test or application compile result.
- Corrected the tracked mode to executable (`100755`) without changing its content. Awaiting rerun evidence.


### Capability dispatcher compile correction and current validation — 2026-12-23

- [x] Added the checked `StrictJsonParser.ParseException` to the dispatcher error-handling path; commit `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac`.
- [x] Follow-on source state includes the empty checkpoint commit `7704687d0c314753e6e7090fa608f27c59e5aa58`; no further source changes were made there.
- [x] CI run `51437681730` passed for commit `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac`: dependency-free tests, debug APK assembly, lint, and artifact upload all succeeded. Artifact `extenza-debug-apk`, ID `17706632239`, 2,424,800 bytes, archive digest `sha256:b28f5eb061bcf8128a5208629638e2175ec46f514f7b37dbd9c65360cd606b13`.


### Plugin storage/capability CI acceptance — 2026-12-23

- [x] Confirmed the CI run `51437681730` passed all dependency-free tests, `:app:assembleDebug`, `:app:lintDebug`, and APK artifact upload for source commit `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac`.
- [x] Artifact: `extenza-debug-apk`, ID `17706632239`, size 2,424,800 bytes, archive digest `sha256:b28f5eb061bcf8128a5208629638e2175ec46f514f7b37dbd9c65360cd606b13`, expires 2026-12-30.
- [ ] Connect the allowlisted dispatcher to the sandbox runtime, with live publisher re-verification and per-call permission checks.
- [ ] Add lifecycle start/stop orchestration and a constrained plugin UI contribution contract before enabling third-party plugin execution.
- [ ] Add sample plugin and physical Android acceptance. Current CI does not verify Android Keystore provider behaviour or on-device isolation.


### Lifecycle recovery test correction — 2026-12-23

- CI run `51438352695` reached the dependency-free test harness and failed in `PluginPackageSignatureSelfTest`: its generic equality helper dereferenced an expected null when asserting lifecycle consent had been removed after uninstall.
- The test helper now compares null safely; the expected production behaviour is unchanged.
- Awaiting a fresh CI run for this correction.

### Latest verified runtime and revocation state — 2026-12-23

- [x] CI run 51440399077 passed dependency-free tests, :app:assembleDebug, :app:lintDebug, and artifact upload on source commit ae98b3bdd37641a94a0d7a927338e49a3886e91f.
- [x] Artifact ext​enza-debug-apk ID 17708405966, size 2,430,008 bytes; digest sha256:7c5445ee603dd7dff501a3ee0bee3b617d066635b869a42f44d05d8afa275854.
- [x] Plugin manager runtime enable/run and stop/disable controls are connected to JavaScriptSandbox, signed package verification, lifecycle records, and per-call permission checks.
- [x] Permission review requires a decision for each declared capability; DENIED decisions remain denied by the broker but do not prevent a plugin from running with its other granted capabilities.
- [x] Pending runtime starts are cancelled safely on stop/removal; a late sandbox completion is closed instead of becoming active.
- [x] Publisher revocation stops active and pending runtime sessions and disables every lifecycle record bound to the revoked publisher fingerprint.
- [x] Navigation capability reads the live last-successfully-loaded HTTP(S) origin only; path, query, fragment, cookies, and page content are not exposed.
- [ ] Add host-rendered plugin UI contributions, developer package builder/signing workflow, and a sample plugin.
- [ ] Physical-device runtime/Keystore acceptance and final release APK remain outstanding.

### Browser visual refinement — 2026-12-23

- [x] User-approved direction: more professional, refined, futuristic browser appearance while retaining the established EXTENZA DNA identity.
- [x] Refined native browser screen styling and Android theme palette committed to `main` (source: `41a56c08824a56ee0dd3be8cae339426a9a5e549`; theme: `19549a01b373200559bb3095008198f6a01d5bcf`).
- [ ] Confirm CI build and lint on the latest theme commit.
- [ ] Confirm actual appearance, touch targets, and WebView layout on the target Android device.


## Refined browser APK handoff — 2026-12-23

- [x] Refined professional/futuristic native Android browser appearance committed.
- [x] Corrected API 26 theme lint compatibility without raising minimum Android version.
- [x] CI run 51444465192 passed dependency-free tests, :app:assembleDebug, :app:lintDebug, and artifact upload on commit 7a08eed73dc39d3faef14cb95ada6f8c11ff26fe.
- [x] APK artifact 17707779315 downloaded and archive integrity verified.
- [x] Extracted APK size 2,480,536 bytes; SHA-256 22761461427152ce9b88ff7dc941a7c179713aa08bc46a6d8a081c65e5ccb468.
- [x] Persistent Library copy verified at /EXTENZA/EXTENZA-0.1.0-debug.apk.
- [ ] Physical-device acceptance and Android Keystore invalidation tests.
- [ ] Production release signing/package after acceptance.
- [ ] Minimal Admin, Testing & Diagnostics sample-plugin skeleton and developer handoff workflow.


### Admin Diagnostics sample-plugin framework — 2026-12-23

- [x] Dedicated repository located and access verified: https://github.com/PeareMichael/-Adim-diagnostics-plugin.
- [x] Read back README, manifest, isolated JavaScript entry point, and UI placeholder.
- [x] Manifest payload inventory integrity verified independently: declared byte sizes and SHA-256 hashes match both sample payload files.
- [x] Confirmed minimal skeleton only; no full diagnostics suite, privileged bridge, telemetry, or fabricated signing material.
- [ ] Formal lifecycle callback dispatch and trusted host-rendered plugin UI contribution are not yet supported by EXTENZA host.
- [ ] Developer package/signing workflow and trusted sample package validation remain.
- [ ] Physical-device browser acceptance and Android Keystore behavior remain unverified.


## Current verified continuation state — 2026-12-23 22:17 UTC

- App-source head `a8d4a5c1e0df0275983ab006906e8355a0e63df9` passed CI run `51451091344` (#140): dependency-free tests, Android debug assembly, lint, and artifact upload.
- Debug artifact ID `17710729185` (`extenza-debug-apk`), ZIP digest `sha256:acf79b77e7efd87f6cf982cc90d4d85e6f190ce43c5a492d46317abd0b076c0a`. It is not production-signed or device-accepted.
- Latest documentation checkpoint commit: `8fe9d19d076e9fae108af23dcd6190674e363791`; checkpoint was read back and verified.
- Draft PR #1 remains open/unmerged. The feature branch is the only target for current work; main is unchanged.
- Remaining release gates: plugin lifecycle acceptance on a real Android device, browser/device security and usability acceptance, Android Keystore validation, and production signing with a user-controlled keystore. No release APK is available yet.


### Plugin authoring workflow — accepted 2026-12-23

- [x] Record ChatGPT as the collaborative plugin authoring workspace.
- [x] Keep each plugin's source in its own GitHub repository.
- [x] Distribute installable signed ZIPs as public GitHub Release assets.
- [x] Install through EXTENZA's GitHub-link flow, with explicit publisher trust and capability decisions.
- [x] Documented in docs/PLUGIN_AUTHORING_WORKFLOW.md and linked from README.
- [ ] Keep the workflow aligned with future host API versions and verify each plugin's repository, tests, signature and release evidence independently.


### Runtime shutdown race hardening — validation pending

- [x] Runtime session is invalidated immediately when stop begins, before the bounded onStop callback.
- [x] Queued native plugin panels and toast notifications are suppressed after session stop/revocation.
- [x] Changes read back from the feature branch.
- [x] CI run 51456289482 (#165) passed dependency-free tests, Android debug assembly, lint and artifact upload on source commit 2bec8f7f72a199a2c5393db1b7b07b979593dbde.
- [x] Debug artifact ext​enza-debug-apk ID 17714207303, ZIP 2,454,934 bytes, SHA-256 63a0ac7a66313e52844863836326914fbe2fbe7f8f4891db063c9f45f5efb74f. Debug-only candidate.
- [ ] Physical-device lifecycle and plugin UI acceptance remain outstanding.


### Publisher first-use review UX — validation pending

- [x] Show package and plugin identity before first-use publisher trust.
- [x] Show valid-signature/untrusted-key status and every requested capability, purpose, risk and publisher reason before trust is granted.
- [x] Make the review scrollable and clarify the no-capability disabled state.
- [ ] Obtain CI test/build/lint evidence for latest source commit 85ecd48592e3409aae2008dd7fed6beb8be7bc74.


### Storage capability stop-race hardening — validation pending

- [x] Synchronize plugin session activation/disable/stop/quarantine state transitions.
- [x] Guard plugin storage reads and writes with the session lock and re-check active state.
- [x] Read back both changed Java files from the feature branch.
- [ ] CI run 51456950264 (#169) was cancelled before tests/build completed; no acceptance evidence.
- [x] CI run 51457035468 (#170) passed dependency-free tests, Android debug assembly, lint and artifact upload for latest source commit e25d1722b9fbe39ce6a9e06ead86c3a349b47d46.
- [x] Debug candidate artifact ext​enza-debug-apk ID 17715781197, 2,455,389 bytes, SHA-256 446c3b028347f207542bf7a7c791bc631a5b897b97861f3bdf6c17d2f00c2969; available for initial device testing, not a production release.
- [ ] Physical-device browser, lifecycle, storage and plugin UI acceptance remain outstanding.

# EXTENZA — Master development checklist (user-approved, 2026-12-23)

**Current goal:** Get the complete Android app ready to download, install and install plugins. No Play Store launch for now.

## Browser app
- [x] Premium EXTENZA design
- [x] Native Android browser
- [x] Search and address bar
- [x] Back, forward, reload and stop
- [x] HTTPS and browser security foundations
- [x] Downloads and renderer recovery

## Plugin installation readiness
- [x] Plugin manager
- [x] GitHub-link installation
- [x] Signed plugin package validation
- [x] Publisher trust and permissions
- [x] Plugin runtime and lifecycle foundations
- [ ] Final plugin integration diagnostics — **deferred until after APK delivery**

## Personal APK build and delivery
- [ ] Final source and security review
- [ ] Release build configuration
- [ ] Build the complete personal-use APK with a locally generated signing key
- [ ] Verify APK signature and integrity
- [ ] Deliver download link

## After APK delivery
- [ ] Admin Diagnostics plugin checks
- [ ] Plugin installation end-to-end validation
- [ ] Fix any issues discovered

## Future — not part of current goal
- [ ] Google Play Store preparation
- [ ] Store listing and publication

## Continuation rules
- This is the exact user-approved checklist and sequence. Preserve its headings, order, and wording; update completion only when supported by evidence.
- The immediate deliverable is a directly downloadable and installable full personal-use Android APK. Sign it locally with a generated personal-use key; no permanent production signing identity or public release setup is required. Retain that key securely if future in-place app updates are wanted. Google Play Store readiness is explicitly out of scope.
- The existing GitHub-link plugin installation capability is included in the delivered app. Do not silently install or trust plugins; publisher trust and permission decisions remain explicit.
- Do not delay APK delivery for Admin Diagnostics or plugin integration diagnostics. Perform those after the user receives the APK.
- Do not give the user a debug APK as the final deliverable.
- Never commit keystores, passwords, or signing secrets. The personal-use APK can be signed with a locally generated key; keep the key private and retain it for future updates.
- Last verified source checkpoint: `feature/github-link-plugin-install` at `e25d1722b9fbe39ce6a9e06ead86c3a349b47d46`; CI run #170 passed dependency-free tests, Android debug assembly, lint, and artifact upload. This is not production-signing or device-acceptance evidence.
- PR #1 remains draft/open/unmerged; `main` remains unchanged.

## Production release preparation resumed — 2026-12-23

- Added guarded production signing configuration in `app/build.gradle.kts`. Release signing reads four owner-controlled values from Gradle properties or environment variables: `EXTENZA_RELEASE_STORE_FILE`, `EXTENZA_RELEASE_STORE_PASSWORD`, `EXTENZA_RELEASE_KEY_ALIAS`, and `EXTENZA_RELEASE_KEY_PASSWORD`.
- The `packageRelease` task now depends on `verifyReleaseSigningConfiguration`, which fails when required values are missing or the keystore file does not exist. Debug builds remain independent of production signing.
- Added `docs/PRODUCTION_SIGNING.md` documenting secure key creation, private storage, backups, configuration, and post-build signature verification. No keystore, password, or signing secret was created or committed.
- **Signing is still unconfigured** until the project owner supplies/creates their private keystore and credentials in their local secure environment. Do not ask for or accept passwords in chat.
- CI validation is required for this Gradle change; do not mark release configuration validated until the matching workflow passes. The existing #170 result predates this change.
- Immediate next action: inspect the branch workflow result for this change, fix any Gradle or lint issues, then continue release-critical source review. Keep the user-approved master checklist above authoritative; diagnostics remain deferred until after APK delivery and Play Store work remains out of scope.


## Production signing configuration CI verification — 2026-12-23

- Current source branch head: `d870ebee89d88b12ad6f6482530cb3bbe7ed818c`.
- CI run #175 (`51458905841`) completed successfully on this exact head. Dependency-free tests, Android debug assembly, lint, and debug artifact upload all passed. This validates that the production-signing Gradle configuration does not break the normal build; it does not validate a signed release build.
- Debug artifact `extenza-debug-apk`, ID `17714838844`, size 2,455,389 bytes. Debug-only; do not deliver as the requested production APK.
- The release signing guard and `docs/PRODUCTION_SIGNING.md` are present on the branch. The owner-controlled keystore and credentials are still not configured; no signing secrets or keystore are stored in GitHub.
- Physical-device acceptance and independent security review remain unverified. These limitations must be reported honestly, but optional Admin Diagnostics/plugin integration checks remain deferred until after APK delivery as the master checklist specifies.
- Next release-critical action: continue source/security review and prepare a safe production-signed release build path. The master checklist above remains unchanged and authoritative; do not perform Play Store preparation or merge PR #1.


### Local signing-material exclusion — 2026-12-23

- Added ignore rules for `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `keystore.properties`, and `signing.properties` to reduce accidental signing-secret commits.
- Read back the updated `.gitignore` on `feature/github-link-plugin-install`; tracked-file tree inspection at source commit `5cdddf6e45150ad28501c391fb04ea1b9a30f2c1` found no tracked keystore or signing-property files.
- This is a repository hygiene safeguard, not a substitute for keeping the keystore outside the working tree and passwords in private local Gradle properties.
- Latest app-source CI evidence remains run #175 (`51458905841`) on app-source commit `d870ebee89d88b12ad6f6482530cb3bbe7ed818c`; the later commits are documentation/repository-hygiene changes only.


## Personal-use APK decision and resumed continuation — 2026-12-23

- User confirmed the immediate deliverable is the complete Android browser APK for their own use only; no public distribution or Play Store work is requested.
- The active checklist removes the separate permanent production-signing-identity setup step. Build the complete release variant and sign it for personal installation using a temporary, locally generated build key. Do not publish a release or expose the signing key. Because the temporary key is not retained, a future differently signed update may require uninstall/reinstall; disclose this at handoff unless a secure owner-held key workflow is later chosen.
- The exact active checklist is the **Personal APK build and delivery** section above. Plugin integration diagnostics and Admin Diagnostics remain deferred until after APK delivery. The Future section remains out of scope.
- Current feature branch head after checklist updates: `fcd91cd649c940ed603b634b9a819df49db3d0fe`; PR #1 remains draft/open/unmerged and `main` remains unchanged.
- Read-back confirmed the personal-use checklist and updated delivery requirement in both `docs/CONTINUATION_CHECKPOINT.md` and `docs/PROJECT_STATUS.md`.
- CI run #180 (`51459901264`) succeeded on superseded head `f1be2d55d93d587d9129487f7b47fa26d01c5b49`. Run #181 (`51460429856`) was in progress on `fcd91cd649c940ed603b634b9a819df49db3d0fe` at checkpoint inspection; do not claim its result until read back.
- Source review resumed: Android navigation input policy, WebView hardening, download policy, GitHub release redirect allowlist/downloader, plugin archive bounds and validation, manifest, and release signing configuration inspected. No physical-device acceptance has been performed. Continue the remaining source/security review and adapt the release build to a temporary personal-use signing key; avoid unnecessary CI runs.
- Exact next action: inspect remaining plugin package signature/runtime and lifecycle paths plus download URL validation; then implement the minimal personal-use release signing/build workflow and perform one meaningful final build, APK signature/integrity verification, and delivery. Do not merge PR #1 or publish a public release.


## Continuation verification — 2026-12-23 (run #182)

- Re-read current PR #1: open, draft, unmerged; feature branch `feature/github-link-plugin-install`; latest inspected head before this documentation update was `a5f3806a63013c896716632b9b44763968ea8861`. `main` remains unchanged.
- Repository visibility is currently public. Do not upload the user's personal APK or personal signing material as a GitHub Actions artifact while this remains public. Changing repository visibility requires the user's explicit approval.
- GitHub Actions run #182 (`51460692095`) completed successfully on `a5f3806a63013c896716632b9b44763968ea8861`. The job passed the dependency-free test script (address resolver, redirect policy, package validation/store/signatures, permission broker, lifecycle, grant/namespace/trust stores and related tests), Android `:app:assembleDebug`, `:app:lintDebug`, and the check that an unsigned release build is blocked. This is not a signed release APK and not physical-device validation.
- Source review reconfirmed: navigation is HTTP(S)-only; WebView file/content access and mixed content are disabled; TLS errors cancel; no privileged JavaScript bridge is exposed; website media/geolocation permissions and file chooser requests are denied; popups are blocked; plugin packages are bounded and hash-inventoried; publisher signatures and trust are separate gates; plugin runtime feature checks fail closed.
- Release build currently requires all four local signing values and checks that the keystore exists. This is technically reusable for a personal-use key, but the current docs and error text still say “production”; align those labels and the final build procedure with the user's personal-use-only decision before handoff.
- Exact next action: complete remaining source-level review; then align the signing guide/build configuration for a personal-use key. Before creating or uploading a personal APK, obtain explicit approval to make the currently public repository private, or use another genuinely private delivery route. Do not change repository visibility without approval, do not upload a personal APK/key to this public repository, do not merge PR #1, and do not start another CI run unless the completed release workflow needs a final meaningful validation.


## Personal signing guide alignment — 2026-12-23

- Updated `docs/PRODUCTION_SIGNING.md` to describe a personal-use APK signing key, explicitly state that a permanent production identity, Play Store setup, and public release are not required, and explain secure key retention for future in-place updates.
- Read-back verified the guide at blob `f96c7477f72570fa74546d4e48cbcc1136b8f382` on `feature/github-link-plugin-install`.
- Latest PR #1 head at this checkpoint: `8940a4a393134e48c8459994d9d8160f9a44aa7d`. PR remains open/draft/unmerged; `main` unchanged.
- Remaining release blocker is a private delivery route for the personal APK: the repository is public, so do not upload the user's APK or signing material as an Actions artifact. Obtain explicit approval before changing repository visibility or use another private delivery mechanism.


## Personal APK build pipeline prepared — 2026-12-23

- User explicitly confirmed the repository may remain public and accepted proceeding with a publicly accessible GitHub Actions artifact for the personal-use APK. The repository visibility remains public; no visibility change was made.
- Added shared HTTP(S) URL-policy validation before downloads are passed to Android DownloadManager in `MainActivity.enqueueDownload` (blob `30983bc475669074955c0c5e76acb3f51b4cc95f`).
- Updated the release signing guard messages to personal-use APK terminology (blob `2132794948a697213f63ceda3bcac2ac3e78c8e4`).
- Updated `.github/workflows/android-build.yml` to generate a random temporary JKS key on the runner, build the signed release APK, verify it with `apksigner`, calculate SHA-256, and upload `extenza-personal-use-apk` as a seven-day Actions artifact. The ephemeral key/passwords are masked and are not uploaded or committed. Because the key is not retained, a future APK update signed with a different key may require uninstall/reinstall.
- Workflow read-back verified at blob `4d0c5b6419eca27e827b762e46bb62d4572db7fd`; shell line continuations and output formatting were corrected and read back.
- Final pipeline validation is running as Actions run #188 (`51461578776`) on feature head `b141abe806a60ab5203e30205e31bd7c3bb6fd83`. Do not claim success or deliver the APK until the run completes successfully, the signed APK artifact exists, and signature/integrity evidence is read back.
- Repository remains public by user's explicit choice. Anyone with repository read access may access public workflow artifacts. No APK artifact is available yet.
- PR #1 remains open, draft, unmerged; `main` remains unchanged. Admin Diagnostics and final plugin integration checks remain deferred until after APK delivery.
- Exact next action: monitor run #188; inspect failed step logs if it fails and fix the pipeline, or download the release artifact and independently verify APK bytes/signature and SHA-256 if it succeeds. Then deliver the APK download link.
