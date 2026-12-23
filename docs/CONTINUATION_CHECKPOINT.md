# EXTENZA — Continuation Checkpoint

**Last updated:** 2026-12-23  
**Repository:** PeareMichael/Extenza  
**Branch:** main  
**Latest repository HEAD:** 7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa
**Latest source implementation:** 7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa
**Status:** Native Android browser prototype; persistent publisher trust, trusted-signature package admission, isolated JavaScript runtime, signed entry-point matching, and restart-time publisher re-attestation are committed. Latest consolidated CI run `51434664455` passed tests, debug APK assembly, lint, and artifact upload.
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


## Latest runtime hardening checkpoint — 2026-12-23

- Added one-plugin-at-a-time isolated JavaScript runtime using AndroidX JavaScriptEngine 1.1.1, a 16 MiB heap limit, bounded source and MessagePort messages, strict request schema validation, host-side permission-broker authorization, per-minute request rate limiting, 15-second capability deadlines, and a 30-minute maximum session lifetime.
- Runtime requires a PluginSession whose publisher signature was verified against an active enrolled key. It now checks that the supplied entry source matches the signed inventory hash and terminates the sandbox on a timed-out capability request.
- The manifest runtime uses a classic JavaScript entry script (not ES-module exports); the test fixture has been changed accordingly.
- Latest source commit `dc6ea30819d515fef4b0dd0eff636a40e3817314`; CI run `51433238330` is pending/in progress.
- CI artifact: `extenza-debug-apk`, ID `17703149374`, 2,393,482 bytes, archive digest `sha256:960ea87bd761c75af16b230a0fc2893a44ef5ef53d774fae8d33d0592ca070e0`.
- Next exact action: verify CI run 51434042144 for registry re-attestation and recovery tests. If green, build the native package import and exact-fingerprint publisher trust-confirmation UI; then add explicit capability-grant UI and connect it to the verified runtime.


## Latest registry re-attestation checkpoint — 2026-12-23

- Latest source commit: `73cd0159cf4c19368d85002e4c00cef1a52afde0` (main).
- Trusted installs retain the original signed archive and a format-3 host record containing archive size and SHA-256. Registry recovery validates the archive again, checks the current publisher trust pin, and compares the signed file inventory to the installed files. Registry recovery without trust services fails closed for signed packages.
- Revoked signed packages are excluded from trusted recovery; disabled packages can still be removed without requiring a currently valid signature.
- `PluginSession` stores the validated signed manifest and verifier; `isPublisherVerified()` rechecks the live trust pin, so existing sessions observe revocation. Runtime checks trust before processing each message and validates entry source against signed file hash.
- CI run `51433603275` failed on a stale test assertion after trusted installs began reporting verified at admission. The expectation and registry-recovery tests were updated in commits `05a15477f11553dbe515f056f0fb4f5cdc554572` and `73cd0159cf4c19368d85002e4c00cef1a52afde0`.
- Latest CI run `51434042144` is pending/in progress against `73cd0159cf4c19368d85002e4c00cef1a52afde0`.
- Next exact action: verify the latest CI run, then implement native publisher fingerprint confirmation and plugin permission management UI. Keep execution disabled until the user has explicitly trusted the publisher and granted the requested capabilities.


## Latest browser download implementation — 2026-12-23

- Source commit: `7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa`.
- Extended the engine-neutral download callback with URL, user-agent, content disposition, MIME type, and content length.
- Connected WebView download events to Android DownloadManager. Downloads are saved to the public Downloads collection with completion notifications; only HTTP(S) URLs are accepted.
- Filenames are sanitized and bounded. Website cookies are deliberately not copied into DownloadManager request headers, avoiding the risk of credentials being forwarded across redirects; authenticated downloads may therefore require a future safer same-origin transfer design.
- CI run `51434664455` passed dependency-free tests, Android debug APK assembly, lint, and artifact upload on source commit `7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa`. Device validation is still pending.
- Artifact: `extenza-debug-apk`, ID `17705033002`, 2,396,977 bytes, archive digest `sha256:e9c58fde8b99fd03982f0038a142b3c3d029f702438531f19fa580b7d84d5f57`.
- Next action: make signed package imports self-contained by embedding and validating the publisher public key, then implement native publisher fingerprint review, capability permission UI, and end-to-end runtime integration.


## Latest consolidated validation — 2026-12-23

- CI run `51434664455` passed all dependency-free test harnesses, `:app:assembleDebug`, `:app:lintDebug`, and APK artifact upload on source commit `7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa`.
- Artifact `extenza-debug-apk`, ID `17705033002`, size 2,396,977 bytes, archive digest `sha256:e9c58fde8b99fd03982f0038a142b3c3d029f702438531f19fa580b7d84d5f57`.
- Browser downloads now use Android DownloadManager for HTTP(S), sanitize filenames, and do not forward website cookies to the download request. Device behaviour and authenticated-download compatibility remain untested.
- Latest source implementation is 7b4bd98b8f97b78caf8ec0940b7485c4ad4b23fa; docs-only commits may advance main HEAD after it.
- Next exact action: add an embedded publisher public key to the signed package format so a valid unknown-key signature can be verified before the user explicitly confirms its fingerprint. Then build the native plugin import/trust/permission manager UI. No plugin is currently user-enabled or device-tested.
