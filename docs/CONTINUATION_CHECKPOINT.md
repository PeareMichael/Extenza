# EXTENZA — Continuation Checkpoint

**Last updated:** 2026-12-23  
**Repository:** PeareMichael/Extenza  
**Branch:** main  
**Latest repository HEAD:** 99c1ba79d65b56e16c7a72510fc274e8e85007a8  
**Latest source implementation:** 99c1ba79d65b56e16c7a72510fc274e8e85007a8  
**Status:** Native Android browser prototype; plugin package validation, disabled-only installation, persistent integrity-checked registry and uninstall are implemented. The package registry CI run passed tests, debug APK assembly, lint, and artifact upload. A new CI run for the AndroidX runtime dependency and feature probe is currently in progress.  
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
- Browser prototype provides address/search input, HTTP(S) loading, back/forward/reload, TLS-error cancellation, non-HTTP(S) navigation blocking, disabled file/content access, mixed-content blocking, Safe Browsing where supported, no privileged JavaScript bridge, and renderer recovery.
- Strict JSON and plugin package validation enforce manifest/runtime/API constraints, capability allowlisting, dependency metadata, entry path, exact file inventory, SHA-256 hashes, and bounded ZIP extraction inputs.
- Host-created plugin sessions and a native permission broker enforce declared capability/version, active session, grant identity/scope/policy version, expiry, and host-verified gesture requirements.
- Persistent plugin grants use app-private atomic storage and HMAC-SHA-256 integrity through Android Keystore. Real-device provider/key-loss behaviour remains to be checked.
- Disabled-only package store copies imports into bounded private staging, validates the staged copy, extracts only manifest-listed payload files, rechecks sizes and hashes, writes a host-owned installation record, and atomically publishes the package. Replacement is disabled.
- Persistent package registry reconstructs installed packages from host-owned records and verifies exact payload inventory, sizes, and SHA-256 hashes. Tampered packages are reported and not recovered as valid installed packages.
- Uninstall atomically moves a verified package out of the live registry and removes it. Installed package files remain read-only during normal operation.
- All installed plugins remain disabled and publisher-unverified. No plugin JavaScript is executed.
- Added AndroidX JavaScriptEngine 1.1.1 and a fail-closed PluginRuntimeGate probe. It checks sandbox availability and mandatory heap-limit, termination, and MessagePort features, then closes the sandbox. It does not create an isolate or execute plugin code; runtime integration remains incomplete.

## Latest validation evidence

- Latest repository HEAD before this documentation update: `99c1ba79d65b56e16c7a72510fc274e8e85007a8`.
- Source implementation commit: `ba2952ba60d7c63965f682e78d5ac3c71ae2e7cd`.
- GitHub Actions run **51428308845** completed successfully on source commit `ba2952ba60d7c63965f682e78d5ac3c71ae2e7cd`.
- Completed steps: checkout, JDK 17 setup, Android SDK 36 setup, Gradle setup, dependency-free test harnesses, `:app:assembleDebug`, `:app:lintDebug`, and debug APK artifact upload.
- Artifact: `extenza-debug-apk`, artifact ID `17702604499`, SHA-256 `35312038cacc8a57e20877c8425a4a7892aa97678463e1a96e30f555664fa284`. The artifact is temporary and expires 2026-12-30.
- Workflow: https://github.com/PeareMichael/Extenza/actions/runs/51428308845
- This is CI evidence only. No physical-device installation, real Android Keystore validation, JavaScriptSandbox execution integration, plugin execution, final release APK, or independent security audit has been completed.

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

1. Verify CI run `51429287260`; fix any actual dependency/API/compiler issue before further runtime work.
2. Implement the signed package envelope, canonical signature payload, P-256 verification, and persistent publisher-key pin/revocation store. Keep all packages disabled until the trust and runtime gates are complete.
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
