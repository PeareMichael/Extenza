# EXTENZA — Continuation Checkpoint

**Last updated:** 2026-12-23  
**Repository:** PeareMichael/Extenza  
**Branch:** main  
**Latest source implementation:** c9e9d4e5841abdbb5ae71fdaa0d97676afbd77c0
**Status:** Native Android browser prototype; persistent publisher trust, trusted-signature package admission, isolated JavaScript runtime, signed entry-point matching, and restart-time publisher re-attestation are committed. Latest CI run `51435682183` passed dependency-free tests, Android debug APK assembly, lint, and artifact upload on source commit `c9e9d4e5841abdbb5ae71fdaa0d97676afbd77c0`.
**Current phase:** Phase 2 — plugin security foundations and Android browser integration.

## Resume command

Send `/continue` to resume from this checkpoint without repeating completed work.

## Approved product direction

- Build EXTENZA directly as a native Android application. Do not build a separate web app first or use a hybrid architecture.
- EXTENZA is a deliberately minimal, independently useful browser: search/address input, webpage rendering, essential navigation, and browser security.
- Tabs, tab management, custom navigation, menus, panels, themes, AI, automation, research, cloud services, and other advanced capabilities are intended to be supplied by plugins rather than bloating the core.
- Product identity: EXTENZA. Approved visual direction: premium dark aesthetic with a futuristic DNA double-helix logo in electric blue, cyan, and purple. Approved tagline: “A smarter browser that expands with limitless possibilities.”
- The goal is a complete usable Android browser plus a safe, documented plugin foundation so plugin development can begin. Do not compromise required browser functionality, security, architecture, or quality to rush.

## Verified completed work

- Native Android project and browser prototype exist.
- Browser prototype provides address/search input, HTTP(S) loading, back/forward/reload, TLS-error cancellation, non-HTTP(S) navigation blocking, disabled file/content access, mixed-content blocking, Safe Browsing where supported, no privileged JavaScript bridge, renderer recovery, and DownloadManager-backed HTTP(S) downloads to the public Downloads collection.
- Download requests validate HTTP(S) URLs, derive and sanitize filenames, preserve the page user-agent, and deliberately do not forward website cookies to avoid credential leakage across redirects.
- Strict JSON and plugin package validation enforce manifest/runtime/API constraints, capability allowlisting, dependency metadata, entry path, exact file inventory, SHA-256 hashes, and bounded ZIP extraction inputs.
- Host-created plugin sessions and a native permission broker enforce declared capability/version, active session, grant identity/scope/policy version, expiry, and host-verified gesture requirements.
- Persistent plugin grants use app-private atomic storage and HMAC-SHA-256 integrity through Android Keystore. Real-device provider/key-loss behaviour remains to be checked.
- Disabled-only package store copies imports into bounded private staging, validates the staged copy, extracts only manifest-listed payload files, rechecks sizes and hashes, writes a host-owned installation record, and atomically publishes the package. Replacement is disabled.
- Persistent package registry reconstructs installed packages from host-owned records and verifies exact payload inventory, sizes, and SHA-256 hashes. Tampered packages are reported and not recovered as valid installed packages.
- Uninstall atomically moves a verified package out of the live registry and removes it. Installed package files remain read-only during normal operation.
- Installed packages remain disabled until explicit user enablement and permission approval. No production plugin has been enabled or accepted through an end-to-end UI flow.
- `PluginJavaScriptRuntime` uses a single legacy isolated sandbox process and one isolate at a time; it enforces a 16 MiB heap, bounded source/message/response sizes, 10-second startup evaluation deadlines, 15-second host request deadlines, rate limiting before parsing, MessagePort-only communication, and a 30-minute session expiry.
- Runtime sessions re-check the active publisher signature before processing each host request. Revocation is observed by the session and prevents further capability calls.
- `PluginSession` can only be marked publisher-verified when its manifest signature verifies against an active enrolled publisher key. Runtime admission also checks that the exact JavaScript source matches the signed entry-point inventory hash. Timed-out host capability requests terminate the session.
- Added AndroidX JavaScriptEngine 1.1.1 and a fail-closed PluginRuntimeGate probe. It checks sandbox availability and mandatory heap-limit, termination, and MessagePort features, then closes the sandbox. It does not create an isolate or execute plugin code; runtime integration remains incomplete.
- Added optional P-256 ECDSA/SHA-256 signature metadata to the strict manifest parser, a deterministic canonical signature payload, and a fail-closed verifier that checks publisher/key identity, enrolled-key state, P-256 curve, fingerprint, and signature. Added a trust-store interface and dependency-free signed-package tests. This is backed by a persistent app-private trust store authenticated with a dedicated Android Keystore HMAC-SHA-256 key. Explicit fingerprint enrolment, signed key rotation, and revocation tombstones are implemented. The Android Keystore key is not silently recreated if missing; trust-store verification fails closed. This does not enable plugins or prove real-world publisher identity.

## Current implementation checkpoint

- `FilePluginPublisherTrustStore` persists publisher key pins with a sorted, bounded, atomically replaced record set authenticated on every read using HMAC-SHA-256.
- `AndroidKeystorePluginPublisherTrustIntegrity` supplies a dedicated Android Keystore HMAC key; `PluginPublisherTrustStores` creates the app-private trust store.
- Publisher enrolment requires exact SHA-256 fingerprint confirmation. A publisher may have only one active key; rotation requires a valid P-256 ECDSA authorisation signed by the old key. Revoked/rotated keys remain tombstoned and cannot be re-enrolled.
- `PluginPackageStore.installTrusted` validates the staged archive and requires a valid signature from an active enrolled publisher key before admission. It retains the original signed archive with a host-owned format-3 record.
- `PluginPackageRegistry` can revalidate the retained signed archive after restart, compare its signed inventory with installed payload files, and recover publisher-verified state only when the current trust store still has the active key. Without trust services, signed installs fail closed during recovery. Revoked packages are reported and can still be uninstalled while disabled.
- `PluginJavaScriptRuntime` provides the isolated runtime, but must only be called with a verified `PluginSession` and the exact signed entry source. No production plugin has been enabled through a native trust/permission UI yet.
- Next exact implementation phase: complete publisher trust attestation across registry recovery, build the native import/fingerprint-confirmation/permission UI, and connect the verified package to the runtime. Then complete browser download, permission, lifecycle, accessibility, and security hardening.

## Latest validation evidence

- Latest source implementation: `dc6ea30819d515fef4b0dd0eff636a40e3817314` (main branch may also contain documentation-only commits).
- CI run **51432079494** completed successfully against source commit `8e7bdf78ac7409d411d6173d10e812638fd5dc0d`, including tests, Android debug APK assembly, lint, and artifact upload.
- Latest runtime hardening source commit: `dc6ea30819d515fef4b0dd0eff636a40e3817314`. CI run `51433238330` passed dependency-free tests, Android debug APK assembly, lint, and artifact upload.
- The first retained-archive run `51433603275` exposed a stale assertion expecting trusted installs to remain unverified; that expectation was corrected as the registry attestation path was added. Do not treat that failed run as validation.
- Earlier CI run **51431047983** completed successfully against `98c4d03db24532266cbec569b8ff17a796751c81`, validating the persistent publisher trust-store implementation and tests.
- Latest debug APK artifact: `extenza-debug-apk`, artifact ID `17702849353`, SHA-256 `e92d70c7cffe3d7df5ce201f002f087fb42ef306b692e682cc927e8586cd58d9`. Temporary GitHub artifact expires 2026-12-30.
- Workflow: https://github.com/PeareMichael/Extenza/actions/runs/51432079494
- This is CI evidence only. No physical-device installation, real Android Keystore provider/key-loss validation, live JavaScriptSandbox execution, end-to-end plugin execution, final release APK, or independent security audit has been completed.

## Publisher signature and trust policy — engineering decision

- Package signatures use ECDSA over P-256 with SHA-256 (`SHA256withECDSA`). Public keys use X.509 SubjectPublicKeyInfo encoding; key identity is the lowercase SHA-256 fingerprint of the DER-encoded public key.
- The signature covers a deterministic, versioned canonical representation of the plugin identity/version, claimed publisher ID, entry path, runtime/API compatibility, capability requests and reasons, dependencies, data schema version, and the sorted payload inventory (path, size, SHA-256). The signature envelope itself is excluded, while algorithm and key fingerprint are bound into the signed input.
- The signature proves possession of the signing key and integrity of the signed package. It does not prove a real-world publisher identity, safety, quality, or benign behaviour.
- First use is explicit local trust-on-first-use: show plugin ID, claimed publisher name/ID, key fingerprint, signature result, and requested capabilities; the user must confirm the exact fingerprint. No silent trust and no remote certificate authority are assumed.
- A valid signature from an unknown key is “signed, not trusted”; an invalid/missing signature is “unsigned/invalid”. Neither state may execute. An unknown-key package may be retained only as disabled/untrusted pending a separate explicit trust decision.
- A trusted key is pinned to one publisher ID. A different key cannot silently take over that publisher ID or plugin ID.
- Key rotation requires a rotation statement signed by the currently trusted key, binds the old and new fingerprints and publisher ID, and requires explicit user confirmation before atomic replacement. No trust reset or fallback is automatic.
- Revocation is a persistent host-owned tombstone. Revocation immediately blocks new sessions, invalidates existing sessions, and causes grants for the affected publisher/plugin versions to be rejected. Revoked keys cannot be re-enrolled without an explicit recovery flow.
- Updates are not yet enabled. When implemented, require a trusted signature, same publisher binding or approved key rotation, no downgrade, atomic replacement, and renewed user consent whenever requested capabilities or material permissions change. Existing grants are not silently expanded.
- Trust-store corruption, missing integrity keys, or ambiguous records fail closed. Recovery requires explicit user action, disables affected plugins, and never silently recreates trust.
- This is local key trust, not a marketplace certification scheme. No network trust service or auto-update is in scope for the first usable plugin foundation.

## Latest runtime-gate implementation — 2026-12-23

- Added `androidx.javascriptengine:javascriptengine:1.1.1` to the Android app.
- Added `PluginRuntimeGate`: checks static sandbox availability, connects to the sandbox, checks mandatory heap-limit, isolate-termination, and MessagePort features, then closes the sandbox. It does not create an isolate or evaluate JavaScript.
- Source commit: `99c1ba79d65b56e16c7a72510fc274e8e85007a8`.
- CI run `51429287260` is in progress. Its dependency resolution, Java compilation, tests, Android assembly, lint, and artifact upload are not yet verified.

## Next exact actions

1. Verify CI run 51429757115 for the P-256 signed-package parser/verifier and AndroidX runtime feature-probe batch. Fix only errors confirmed by the run.
2. Implement the persistent HMAC-authenticated publisher-key pin/revocation store, including explicit fingerprint confirmation, P-256 key validation, old-key-authorized rotation, revocation tombstones, and fail-closed recovery.
3. Connect signature verification to the package registry so signed/unknown/invalid/revoked states are visible and no package can be treated as trusted without an enrolled active key.
4. Integrate AndroidX JavaScriptSandbox sessions only after publisher trust and explicit user enablement; keep one serialized plugin session, bounded source/messages, heap/deadline/termination controls, and MessagePort-only broker communication.
2. Add tests for valid signatures, tampering, wrong publisher ID, unknown keys, revoked keys, key rotation, corrupted trust records, and downgrade rejection.
3. Integrate AndroidX JavaScriptSandbox 1.1.1 with runtime feature detection, serialized sessions, bounded source/message sizes, heap limits, deadlines, termination, and MessagePort-only communication.
4. Connect sandbox requests to host-created sessions and PluginPermissionBroker. Never expose Android Context, cookies, page contents, credentials, arbitrary files, raw native objects, or unrestricted network access.
5. Add native plugin import/management UI and a controlled sample plugin. Validate trust review, permission grants, execution isolation, disable, revocation, quarantine, and uninstall.
6. Continue browser-core completion: download handling, lifecycle/recovery, accessibility, navigation/security hardening, and performance on low-end Android.
7. Reserve meaningful final validation for device testing and release APK creation. Avoid repeated intermediate APK builds that do not answer a concrete verification question.

## User-input boundary

No product decisions are currently required. Make routine technical and sequencing decisions independently. Ask only when essential user input, irreversible/external action, spending, credentials/security access, legal commitment, public release, or a genuine blocker requires it.

## Pause and recovery protocol

Before an intentional pause, record exact branch/HEAD, completed work, validation evidence, blockers, and the next exact action here. Provide a visible Continue action that sends `/continue`. Do not claim background progress: work resumes when the user sends the command.


## Signed-package implementation checkpoint — 2026-12-23

- Source commit: 8d6f4cc736e8d89ff572ebda73d71d34cc8b7010.
- Manifest parser now accepts an optional strict signature object with algorithm SHA256withECDSA, lowercase SHA-256 public-key fingerprint, and canonical base64url ECDSA signature bytes.
- Canonical signature payload is versioned and deterministic; it binds algorithm, key fingerprint, plugin identity/version/metadata, publisher identity, entry/runtime/API compatibility, capabilities and reasons, dependencies, data schema version, and sorted payload inventory.
- PluginPackageSignatureVerifier fails closed for unsigned packages, unknown keys, revoked/inactive keys, publisher/key mismatch, fingerprint mismatch, unsupported public-key curves, invalid signatures, trust-store failure, and crypto failure. It accepts only P-256 EC keys.
- Added a publisher trust-store interface with explicit fingerprint confirmation for enrollment and a dependency-free signed-package test harness. Persistent key-store implementation and runtime activation integration remain outstanding.
- CI run 51429572789 failed on the first compile attempt because the new signature field was missing from the Manifest constructor parameters. This was corrected in source commit 8d6f4cc736e8d89ff572ebda73d71d34cc8b7010.
- CI run 51429757115 is currently validating the corrected source plus AndroidX JavaScriptEngine 1.1.1 dependency and PluginRuntimeGate. Do not claim success until it completes.


## Current verified checkpoint — 2026-12-23

**Source commit:** `7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa`  
**Latest CI run:** `51434664455` — passed.  
**Artifact:** `extenza-debug-apk`, ID `17705033002`, 2,396,977 bytes, SHA-256 `e9c58fde8b99fd03982f0038a142b3c3d029f702438531f19fa580b7d84d5f57`, expires 2026-12-30.

### Browser
- Native Android browser supports search/address input, HTTP(S) rendering, back/forward/reload/stop, TLS-error cancellation, unsupported-scheme blocking, Safe Browsing where supported, local file/content access disabled, mixed content blocked, popups blocked, file chooser blocked, and renderer recovery.
- HTTP(S) downloads use Android DownloadManager with sanitized bounded filenames and completion notifications. Website cookies are intentionally not copied into download request headers. Authenticated downloads may therefore require a future same-origin design.
- WebView remains the provisional rendering engine; final engine selection and device acceptance remain outstanding.

### Plugin security and runtime
- Persistent publisher trust pins use a dedicated Android Keystore HMAC key. Enrolment requires exact fingerprint confirmation; rotation requires an old-key signature; revocation tombstones are persistent; lost/corrupt trust state fails closed.
- Trusted install path validates the staged package and requires an active enrolled publisher signature. Format-3 installs preserve the signed archive and its size/hash.
- Registry recovery revalidates the preserved archive, verifies current publisher trust, compares the signed inventory with installed payload, and fails closed when trust services are unavailable. Revoked packages are not recovered; disabled packages can still be removed.
- Plugin sessions bind the signed entry path, size and SHA-256. They recheck live publisher trust; runtime source must match the signed entry hash.
- AndroidX JavaScriptEngine 1.1.1 runtime foundation is committed: one plugin at a time, separate sandbox process, 16 MiB heap, bounded source/messages, strict MessagePort request schema, rate limits, 15-second host-request deadline, 30-minute session expiry, and permission-broker authorization. The sandbox is closed on timeout/session end.
- All plugins remain disabled by default. No sample plugin has completed a real device execution test.

### Latest validation evidence
- CI run `51434664455` passed dependency-free tests, `:app:assembleDebug`, `:app:lintDebug`, and debug APK artifact upload against source commit `7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa`.
- This is CI evidence only. No physical-device install, real Android Keystore key-loss test, live JavaScriptSandbox execution, plugin end-to-end acceptance, final release signing, or independent security audit has been completed.

### Next exact actions
1. Build the native plugin import and publisher-key fingerprint review/enrolment UI. The signed manifest currently does not carry publisher public-key material, so the first-trust key distribution/enrolment path must be completed before an ordinary user can trust a new publisher.
2. Build capability permission review/grant/revoke UI and connect it to the existing grant store and PluginPermissionBroker.
3. Connect the installed-package registry to PluginJavaScriptRuntime and native capability handlers; add a controlled sample plugin.
4. Verify import, signature trust, permission grant, runtime start/stop, timeout, disable, revocation, uninstall and recovery on a physical Android device.
5. Complete remaining browser security/functional acceptance, release signing, and final release APK.

Resume with `/continue`. Do not enable plugin execution before the trust UI, permission UI, registry/runtime integration, and end-to-end acceptance are complete.


## Latest publisher-key signature model — 2026-12-23

- Signed plugin manifests now carry the publisher's X.509 P-256 public key. The verifier checks that its SHA-256 fingerprint matches the declared fingerprint, validates the curve, and verifies the package signature before returning UNKNOWN_KEY for a valid but unenrolled publisher. Existing trust pins must match the embedded key; revoked and inactive keys fail closed.
- Native import UI is being integrated against this model: unknown-key first-use review will show the exact fingerprint and warn that embedded key material alone does not prove publisher identity. User confirmation is required before pin enrollment.


## Native import UI integration update — 2026-12-23

- Source commit `9e42d6b98319f90aebc8084fb6deacb2ef9e7cea` adds an Android document-picker import action, 20 MiB bounded archive copy, strict validation, signed-package verification, and first-use trust confirmation using the embedded P-256 public key and exact SHA-256 fingerprint.
- Trust review warns that an embedded key is not proof of publisher identity. Explicit confirmation is required before the key is enrolled in the Android Keystore-backed trust store.
- Successfully imported packages remain disabled. Capability grants, package management, and runtime activation are not yet implemented.
- CI run `51435513242` is queued for this source commit; verify it before further source changes.
- Next exact action: inspect CI run `51435513242`; correct only confirmed failures, then implement permission grant/revoke and installed-plugin management.


## Publisher public-key trust bootstrap — 2026-12-23

- Source commits: `4b6d11aae9cd5f471f1e7bee4e632913a89e01bf` and `2572218aac8bcb664cec655cd786b1d5280ae8e7`.
- Signed manifest signature object now includes `algorithm`, `keyFingerprint`, `publicKey`, and `value`. `publicKey` is canonical base64url X.509 DER; its SHA-256 fingerprint must equal `keyFingerprint`.
- The canonical signature payload binds the fingerprint and package manifest/file inventory. The embedded public key is used to verify the signature even when the key is unknown; a cryptographically valid unknown key returns UNKNOWN_KEY, while invalid signatures are rejected. Known revoked/inactive keys remain blocked.
- The native PluginManagerActivity now provides signed package import, first-use publisher fingerprint review/enrolment, installed package listing, key revocation, removal, and capability grant/deny review. Packages remain disabled; runtime activation is not wired into the UI.
- CI run `51435379616` is pending/in progress against source commit `2572218aac8bcb664cec655cd786b1d5280ae8e7`.
- CI run `51435682183` passed tests, debug assembly, lint, and artifact upload. Artifact ID `17706183048`, size 2,416,875 bytes, digest `sha256:436e371b75702a20a58b1d4887770ed62be4f3d0da4e587712e3ea4172e70b32`.
- Next exact action: implement the three native capability handlers and a per-plugin storage namespace with quotas, then connect the verified installed package to the isolated runtime behind an explicit Enable action. Keep execution disabled until end-to-end security acceptance.


## Plugin manager completion and grant-cleanup hardening — 2026-12-23

- Source baseline: `c9e9d4e5841abdbb5ae71fdaa0d97676afbd77c0`; preceding CI run `51435682183` passed tests, Android debug assembly, lint, and artifact upload.
- Native Plugins manager now includes signed import, first-use publisher fingerprint confirmation, installed package display, capability grant/deny decisions, publisher-key revocation, and removal. All plugins remain disabled.
- Hardening change: uninstall now revokes all grants for the plugin ID across every version before deleting package files. Without this, reinstalling an identical ID/version could have resurrected prior consent.
- Added a dependency-free regression test covering all-version grant cleanup and ensuring another plugin's grants remain untouched.
- Removed the duplicate Import plugin control and direct import implementation from the browser screen; the Plugins manager is the single management entry point.
- Next: validate this batch in CI, then continue native runtime integration and capability handlers without enabling plugin execution prematurely.


## Native plugin manager validation — 2026-12-23

- `PluginManagerActivity` is registered as a non-exported native activity and is reachable from the browser's Plugins button.
- It supports bounded document-picker import, strict package validation, signature verification, explicit first-use fingerprint trust, atomic trusted installation, installed package listing, permission review/grant/deny, publisher-key revocation, and disabled package removal.
- Permission decisions are persisted through `FilePluginGrantStore`; every plugin remains disabled. The manager does not start the JavaScript runtime yet.
- CI run `51435682183` passed all dependency-free tests, Android debug APK assembly, lint, and artifact upload on source commit `c9e9d4e5841abdbb5ae71fdaa0d97676afbd77c0`.
- Artifact `extenza-debug-apk`, ID `17706183048`, size 2,416,875 bytes, archive digest `sha256:436e371b75702a20a58b1d4887770ed62be4f3d0da4e587712e3ea4172e70b32`.
- No physical-device test, Android Keystore key-loss test, plugin runtime execution test, or release APK validation has occurred.
- Next exact action: implement host capability handlers and plugin-scoped storage, then integrate runtime start/stop/disable with user-approved permissions and revocation checks.


## Runtime integration readiness review — 2026-12-23

- Verified latest source branch head before this checkpoint: `1f18b6518a745943228eae1fcffce16fc40a0130`.
- CI run `51436041879` completed successfully for source commit `942a0a6b10a93b26d5491636fb5743aa36775a6f`: dependency-free tests, `:app:assembleDebug`, `:app:lintDebug`, and APK artifact upload all succeeded.
- Artifact: `extenza-debug-apk`, ID `17706797236`, 2,413,182 bytes, archive digest `sha256:1d25e78904c82c6c9e139acbe1c87fd78fb991bf333c8ff9e4e45627356265e8`, expires 2026-12-30.
- Latest main head includes the documentation-only checkpoint commit `1f18b6518a745943228eae1fcffce16fc40a0130`; no later source change was made during this validation.
- Code review confirms the isolated JavaScript runtime foundation exists and enforces signed entry bytes, active trusted publisher, a host-created active session, capability declarations, broker grants, message/rate/request limits, and bounded sandbox resources.
- Critical remaining lifecycle gap: install records and recovered package objects always report `enabled=false`; the Plugins manager has no enable/start/stop control and runtime is not wired into the app. This is an intentional fail-closed state, not a defect to bypass. A separate authenticated enablement/lifecycle store and explicit user control are prerequisites.
- Next exact action: design and implement authenticated plugin lifecycle state and safe disable/revocation behaviour; then implement allowlisted native capability handlers and plugin-scoped storage. Keep plugin execution disabled until these controls and regression tests are in place.
- No physical-device runtime validation or release APK has been completed.


## Native capability dispatcher and plugin namespace storage — 2026-12-23

- Added `PluginCapabilityDispatcher` for the allowlisted navigation-origin and plugin-owned storage capabilities. It rejects inactive/untrusted sessions, undeclared capability IDs, and payloads with missing or unexpected fields.
- Navigation metadata is reduced to HTTP(S) origin plus a secure-transport boolean; URL path, query, fragment, cookies, and page content are not exposed.
- Added `PluginNamespaceStore` with per-plugin files, Android Keystore HMAC integrity, atomic replacement, strict UTF-8 decoding, bounded entry/value/store quotas, and fail-closed tamper/key mismatch handling.
- Plugin uninstall now clears its namespace data in addition to revoking all grants; other plugin namespaces remain intact.
- Added signed-session tests for the dispatcher and dependency-free persistence, isolation, quota, tamper, key mismatch, origin-only disclosure, and uninstall-cleanup tests. CI script includes the new sources and test class.
- Lifecycle-state foundation has also landed in commits `832d06d` through `fa868a6`; it provides authenticated identity-bound enabled state but is not yet integrated into manager controls or runtime orchestration.
- Next: validate this batch in CI, then connect lifecycle state and capability dispatcher to the isolated runtime with explicit enable/disable controls and immediate stop on trust revocation.


## Plugin lifecycle and storage foundation — 2026-12-23

- Latest base branch at start of this batch: `0daca854c622b733499f36cc9391f7e73c26e7e8`.
- CI run `51436041879` completed successfully: dependency-free tests, debug APK assembly, lint, and artifact upload. Artifact ID `17706797236`, size 2,413,182 bytes, archive digest `sha256:1d25e78904c82c6c9e139acbe1c87fd78fb991bf333c8ff9e4e45627356265e8`.
- A separate HMAC-authenticated lifecycle store is now present. It binds enablement to plugin ID/version, publisher fingerprint, and signed archive hash. It is not yet connected to manager controls or runtime start/stop.
- Added plugin-scoped key/value storage with strict identifiers, atomic records, 8 KiB value limit, 128-key and 128 KiB namespace quotas, and fail-closed integrity checks.
- Added a dedicated Android Keystore HMAC-SHA-256 key for plugin storage records. Missing keys and tampered records block reads.
- Added host capability dispatch for `storage.plugin.read` and `storage.plugin.write`; other capabilities remain unavailable until an explicit safe implementation exists.
- Added dependency-free tests for plugin namespace isolation, persistence, JSON validation, quotas, deletion and tamper detection.
- Next: validate this source batch in CI. Then connect authenticated lifecycle state to explicit manager enable/disable/start/stop controls, integrate runtime and permission broker, and provide a safe browser navigation snapshot. Keep plugins disabled until those paths are complete and device-validated.


## CI runner permission correction — 2026-12-23

- Run `51437062770` for `16ce05c4df7ece2a524ce23c2513fce56dced865` failed at the first command: `./scripts/test-address-resolver.sh: Permission denied` (exit 126). No tests or Android tasks ran.
- Corrective action: preserve script content and restore executable Git mode `100755`.
- Next: inspect new CI run; only diagnose/fix issues evidenced by its logs.


## Current CI recovery checkpoint — 2026-12-23

- Latest main branch at checkpoint: `7704687d0c314753e6e7090fa608f27c59e5aa58`.
- Corrected the checked JSON parse exception in `PluginCapabilityDispatcher` in commit `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac`.
- The follow-on commit `7704687d0c314753e6e7090fa608f27c59e5aa58` has no file changes; it does not alter the tested source tree.
- CI run `51437681730`, attempt 2, is the active validation for the corrected source tree. At last read-back, Android setup and Gradle setup had succeeded; the combined dependency-free tests, debug APK assembly and lint step was still running.
- Earlier run `51437447985` failed on the pre-correction source commit `86ea99e0f186e66aee938b581875508eadae16f1`; its job-log download was unavailable. A compile-time checked-exception issue was identified by source review and fixed in `cf3b3c`.
- Next exact action: poll run `51437681730`; if successful, record the artifact and continue to runtime/lifecycle integration. If it fails, retrieve available evidence and fix only confirmed issues.
- Remaining plugin work: connect the authenticated lifecycle store to explicit manager enable/disable and runtime start/stop; connect the native storage handler and navigation snapshot; stop immediately on disable or publisher revocation; add sample plugin and end-to-end device validation. Keep plugin execution gated until all checks pass.


## Authenticated lifecycle and plugin data foundations — 2026-12-23

- Source commit `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac` passed CI run `51437681730`: dependency-free tests, Android debug APK assembly, lint, and artifact upload.
- Artifact `extenza-debug-apk`, ID `17706632239`, size 2,424,800 bytes, archive digest `sha256:b28f5eb061bcf8128a5208629638e2175ec46f514f7b37dbd9c65360cd606b13`.
- `FilePluginLifecycleStore` uses a dedicated Android Keystore HMAC key and binds enablement to plugin ID/version, publisher fingerprint, and signed archive SHA-256. Registry reads the exact identity; mismatched identity is disabled. Lifecycle state is removed on uninstall.
- `PluginNamespaceStore` uses a dedicated Android Keystore HMAC key, per-plugin namespaces, bounded JSON values/keys/quotas, atomic writes, and uninstall cleanup. Namespace data does not cross plugin IDs.
- `PluginCapabilityDispatcher` handles the current limited navigation metadata and plugin storage capability contract; `PluginHostCapabilityHandler` provides runtime callback handling for storage. Neither is yet connected to a persistent runtime controller or user-facing enable/disable flow.
- Next exact action: create the app-scoped runtime controller; connect verified installed packages to `PluginJavaScriptRuntime`, `PluginPermissionBroker`, lifecycle store, navigation snapshot, and namespace store. Add explicit Enable/Start/Stop/Disable UI and stop sessions on key revocation or uninstall. Keep plugin execution disabled until this end-to-end path passes tests.


## Successful plugin capability/storage validation — 2026-12-23

- Current branch at documentation checkpoint: `0a1f8e54c8e8febd861f63407d5e8e42d9e283b0`.
- Tested source commit: `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac`; follow-on checkpoint commits did not change the tested source tree.
- CI run `51437681730` passed: dependency-free test harness, Android debug APK assembly, lint, and artifact upload.
- Artifact: `extenza-debug-apk`, ID `17706632239`, 2,424,800 bytes, archive digest `sha256:b28f5eb061bcf8128a5208629638e2175ec46f514f7b37dbd9c65360cd606b13`, expiry 2026-12-30.
- The successful batch includes plugin-scoped authenticated storage, dedicated Android Keystore HMAC key, safe storage cleanup on uninstall, origin-only navigation snapshot dispatch, and bounded storage read/write capability handling.
- Important limitation: the dispatcher is not yet connected to `PluginJavaScriptRuntime`; plugins remain disabled. CI is not physical-device validation and does not establish Android Keystore behaviour on the target handset.
- Next exact work: integrate the dispatcher with the sandbox runtime; add an explicit lifecycle controller and host-owned UI contribution mechanism; verify permission checks, publisher revocation, timeout/stop, and recovery before enabling plugins.


## Lifecycle recovery test helper fix — 2026-12-23

- CI run `51438352695` failed in `PluginPackageSignatureSelfTest.equal` at line 192 because the helper called `expected.equals(actual)` when expected was null. The failure occurred at the assertion that uninstall removed lifecycle consent.
- Corrected the test helper to compare null safely. No production code changed in this fix.
- Next: validate the full test/build/lint workflow on the new commit.
