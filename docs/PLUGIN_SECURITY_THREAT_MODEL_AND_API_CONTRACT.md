# EXTENZA — Plugin Security Threat Model and API Contract

**Version:** 0.1  
**Status:** Package validator, capability allowlist, permission broker, authenticated grant store, disabled-only atomic package store, persistent integrity-checked registry/uninstall, P-256 signature parser/verifier foundation, and AndroidX runtime feature probe implemented. Persistent publisher trust integration and plugin runtime execution remain unimplemented; no plugin executes.
**Date:** 2026-12-23  
**Branch:** main

## 1. Purpose and security objectives

This specification defines the trust model, threats, package contract, capability permissions, and host/plugin message protocol. Plugins and websites are untrusted code. The goal is to constrain their authority, contain failures, and preserve an independently usable browser core.

Security objectives:
1. Website JavaScript cannot invoke privileged EXTENZA host functions.
2. Plugins receive no authority unless a specific capability is declared, reviewed, and granted.
3. Native host code authorises every protected operation at execution time.
4. Plugins cannot impersonate one another, expand grants, or bypass revocation.
5. Plugin data is isolated by identity and namespace.
6. Plugin faults cannot disable essential browsing or recovery.
7. Package tampering, path traversal, dependency confusion, downgrade, and interrupted updates are detected or contained.
8. Permission prompts are host-owned, understandable, scoped, and revocable.
9. Diagnostics avoid collecting page contents, credentials, or full browsing histories by default.

## Implementation status — 2026-12-23

The first structural package-validation layer is implemented in the Android Java source:

- StrictJsonParser rejects duplicate object keys, malformed JSON, invalid escapes/Unicode, excessive nesting, excessive node counts, and oversized strings.
- PluginPackageValidator accepts manifest version 1 and the initial extenza-js runtime API version 1 only.
- It checks plugin/publisher IDs, stable semantic versions, API compatibility ranges, capability declarations, dependencies, entry path, exact payload inventory, and SHA-256 hashes.
- ZIP bounds currently enforced: 20 MiB compressed archive, 50 MiB expanded total, 10 MiB per file, 256 entries, 64 KiB manifest, and path depth 8.
- Package paths are ASCII-only and relative. Absolute paths, traversal segments, backslashes, colon, non-NFC paths, case-insensitive collisions, unexpected root paths, duplicate paths, and directory entries are rejected.
- PluginCapabilityRegistry initially supports only browser.navigation.read, storage.plugin.read, and storage.plugin.write. Unknown capability IDs and unsupported versions are rejected.
- PluginSession binds plugin ID/version and declared capabilities from the validated manifest to a host-created session. It requires explicit user trust before creating a session for an unverified publisher.
- PluginPermissionBroker checks session activity, exact capability declaration/version, exact plugin identity/version, grant decision, scope, grant-policy version, granted-at time, expiry, and store availability on every call. It does not cache grants; revocation affects the next protected call.
- FilePluginGrantStore implements app-private persistent grant storage with file locking, strict bounded parsing, owner-only permissions, fsynced temporary writes, atomic replacement, and fail-closed corruption handling. Grant payloads are authenticated with HMAC-SHA-256 via AndroidKeystorePluginGrantIntegrity. Verification never creates a replacement key; missing or invalidated keys fail closed. CI tests use a test authenticator to verify MAC tampering and changed-key rejection; actual Android Keystore provider behaviour still requires device testing. The authenticated store uses schema v2; no v1 migration is provided because the product is still an unreleased prototype. A disabled-only atomic package store now copies the import to bounded app-private staging, validates that exact copy, extracts only manifest-listed payload files, rechecks hashes during extraction, writes an unverified/disabled host record, and atomically publishes the completed package directory. It refuses replacement of an installed plugin ID. A persistent registry enumeration/recovery service and uninstall lifecycle are implemented. The registry validates host-owned install records and exact payload inventories. A P-256 signature metadata parser, deterministic canonical signing payload, fail-closed signature verifier, and trust-store interface are now implemented; persistent publisher key enrollment/revocation integration and runtime execution remain outstanding.
- CI run 51422568699 passed 15 permission-broker assertions, 22 package/capability assertions, 44 URL assertions, Android debug assembly, and lint.
- The validator now parses optional P-256 signature metadata and produces a deterministic canonical payload; PluginPackageSignatureVerifier verifies signatures against a supplied active trusted key. Persistent publisher-key storage and integration with package registry/UI are not yet implemented. The package store/registry do not enable or execute plugin code. A successful result explicitly reports publisher unverified and requires explicit user trust. Do not treat it as an install or execution approval.
- The current package layout is manifest.json plus declared payload files under plugin/. An optional signature object in manifest.json carries SHA256withECDSA, the public-key fingerprint, and a canonical base64url signature. The signature envelope itself is excluded from the deterministic canonical payload; algorithm and key fingerprint are included. Signature verification requires an active publisher key from a host-owned trust store.

Remaining security gates: physical-device verification of Android Keystore HMAC and key-loss recovery; persistent publisher-key enrollment, rotation, revocation, and recovery; package-registry integration of signature state; serialized JavaScriptSandbox sessions and bounded MessagePort broker; plugin lifecycle/UI; and full hostile-package/broker/isolation tests. CI run 51429757115 is pending for the new signature verifier and runtime feature probe. The current tests are engineering checks, not an independent security audit.

## Runtime selection — preferred Android sandbox

**Decision:** Use AndroidX JavaScriptEngine as the preferred first plugin runtime, pinned to stable `androidx.javascriptengine:javascriptengine:1.1.1`. This is a provisional engineering selection pending dependency/build validation and real-device verification; it is not permission to execute plugins yet.

Rationale and mandatory constraints:

- AndroidX JavaScriptSandbox runs JavaScript in an isolated process and documents that evaluated code cannot access app data unless the host explicitly passes it. Use the application context and pass only bounded plugin source and explicit message data.
- Stable 1.1.1 is preferred over the newer 1.2.0-alpha01. The alpha adds APIs for multiple concurrent shared/dedicated sandboxes, but EXTENZA should not depend on an alpha runtime for its first security boundary.
- The stable API supports only one JavaScriptSandbox process per app at a time. Therefore the initial runtime must serialize plugin execution: one plugin sandbox/session at a time, with the sandbox closed between plugin sessions. Do not run mutually untrusted plugins concurrently in separate isolates and assume strong isolation; AndroidX documents only a moderate boundary between isolates in the same sandbox process.
- Require runtime support checks before enabling plugins. At minimum require sandbox support, isolate heap-limit support, isolate termination support, and message-port support. If a required feature is missing, fail closed and leave plugins disabled while ordinary browsing continues.
- Set a conservative per-plugin heap limit using IsolateStartupParameters. Enforce a host-side execution deadline; if it expires, terminate the isolate/sandbox when the termination feature is available, quarantine that plugin session, and keep browser core alive.
- Use a MessagePort as the only plugin-to-host communication channel. Messages are untrusted and must be size-bounded, schema-validated, rate-limited, correlated to the host-created session, and authorized by PluginPermissionBroker on every operation.
- Do not pass Android Context/Activity, browser objects, cookies, page content, arbitrary file descriptors, filesystem paths, network clients, credentials, or raw native objects into the sandbox. Do not provide a network/filesystem API by default.
- API 26+ support is conditional on the installed WebView implementation supporting JavaScriptSandbox. Unsupported devices must retain core browsing but must not enable plugin execution. This needs device verification, including the user's target Android device.
- A compromised sandbox must not be able to change host permissions, write grants, install/update packages, or access browser session state directly.

Official references:
- AndroidX JavaScriptEngine release notes: https://developer.android.com/jetpack/androidx/releases/javascriptengine
- JavaScriptSandbox API: https://developer.android.com/reference/androidx/javascriptengine/JavaScriptSandbox
- JavaScriptIsolate API: https://developer.android.com/reference/androidx/javascriptengine/JavaScriptIsolate
- IsolateStartupParameters API: https://developer.android.com/reference/androidx/javascriptengine/IsolateStartupParameters

The JavaScriptSandbox and JavaScriptIsolate APIs provide the process/isolate boundary, heap settings, feature detection, and message-port primitives. EXTENZA now includes the AndroidX JavaScriptEngine 1.1.1 dependency and a runtime feature probe that requires heap-limit, isolate-termination, and MessagePort support, then closes the sandbox. It does not create an isolate or execute code. The dependency and probe are committed; CI run 51429287260 is pending. Actual session/runtime integration, API compatibility, timeout enforcement, device verification, and adversarial isolation tests remain outstanding. Do not claim a plugin runtime is operational until those checks pass.

CI run 51424805101 passed 44 URL assertions, 22 package/capability assertions, 15 permission-broker assertions, 11 persistent-store/integrity assertions, Android debug assembly, and lint. The persistent-store test exposed and helped correct a directory-permission issue: the app-private grant directory must retain owner execute/traversal permission while all permissions for other principals are removed. The test now passes.

## Publisher signature and local trust policy — accepted engineering baseline

The following policy is the implementation target for the first signed package format. It is a local trust model, not a claim that a publisher is a verified real-world entity.

- **Signature algorithm:** ECDSA P-256 with SHA-256 (`SHA256withECDSA`). Public keys are X.509 SubjectPublicKeyInfo DER. The key fingerprint is lowercase SHA-256 of the DER bytes.
- **Canonical signed content:** A domain-separated, versioned deterministic representation of plugin ID/version, claimed publisher ID, entry path, runtime and API compatibility, requested capabilities and reasons, dependencies, data schema version, and a path-sorted file inventory containing each path, byte length, and SHA-256. The signature envelope is excluded; the algorithm and key fingerprint are bound into the signed payload.
- **Meaning:** A valid signature proves possession of the signing key and integrity of the signed package. It does not certify the publisher's real-world identity or prove that code is safe.
- **First-use trust:** Explicit local trust-on-first-use. Before pinning a key, the host must show plugin ID, claimed publisher name/ID, fingerprint, signature status, and all requested capabilities. The user must confirm the exact fingerprint. No silent trust or network CA is assumed.
- **States:** Unsigned/invalid; signed but unknown key; trusted key/signature valid; revoked key. Neither unsigned/invalid nor unknown-key packages can execute. Unknown-key packages may only be retained disabled pending explicit trust.
- **Publisher binding:** A key is pinned to one publisher ID. A different key cannot silently take over that publisher ID or an existing plugin ID.
- **Rotation:** The currently trusted key signs a domain-separated rotation statement binding publisher ID, old fingerprint, and new fingerprint. Require explicit user confirmation, then atomically install the new pin and retain a revocation record for the old key. Never auto-reset or fall back.
- **Revocation:** Persistent host-owned tombstone. Reject new sessions, invalidate current sessions, and reject associated grants. Revoked keys cannot be re-enrolled without an explicit recovery flow.
- **Updates:** Remain disabled until signed update support exists. Require a trusted signature, same publisher binding or approved rotation, no downgrade, atomic replacement, and renewed consent when capabilities or material permissions change. Do not silently carry grants across a permission expansion.
- **Recovery:** Missing/invalid HMAC keys, corrupted records, or ambiguous trust data fail closed. Recovery is explicit, disables affected plugins, and never recreates trust silently.
- **No certification:** This does not create a marketplace, remote auto-update service, certificate authority, or publisher certification programme.

## 2. Assets and impact

| Asset | Examples | Protection |
|---|---|---|
| Browser session | Cookies, active page, authentication state, history | No plugin access by default |
| User secrets | Passwords, autofill, tokens, payment data | Never expose to plugin runtime or logs |
| Device resources | Files, clipboard, camera, microphone, location | No default access; narrow grants only |
| Browser integrity | Navigation, TLS decisions, downloads, settings | Host-controlled policy |
| Plugin grants | Capability, scope, version, expiry | Host-owned, integrity-protected, revocable |
| Plugin packages | Manifest, code, assets, dependencies | Validation, hashes, signature policy |
| Plugin data | Namespaced records and files | Per-plugin isolation and quotas |
| Host API | Capability methods and message channel | Native enforcement and schema validation |
| Recovery controls | Disable, quarantine, safe mode | Outside plugin control |

Impact labels: Critical = credential/session theft or host-enforcement compromise; High = sensitive data disclosure or silent security changes; Medium = plugin data disclosure, resource exhaustion or reversible disruption; Low = isolated cosmetic failure. These are internal severity labels, not formal CVSS scores.

## 3. Trust boundaries

- **TB-1 Internet to renderer:** Sites, scripts, frames, redirects, downloads, and metadata are untrusted. HTTPS protects transport, not the trustworthiness of content.
- **TB-2 renderer to native host:** Ordinary web content receives no plugin-management, filesystem, permission, account, device, or privileged native API.
- **TB-3 package source to package manager:** Imported archives, manifests, signatures, dependencies, and metadata are untrusted until validated.
- **TB-4 plugin runtime to broker:** Treat plugin code as adversarial. It may send malformed, replayed, reordered, oversized, or deceptive requests.
- **TB-5 plugin A to plugin B:** Plugins are mutually untrusted; no direct object references, shared privileged globals, or implicit message authority.
- **TB-6 host to Android OS:** Only native host code accesses Android permissions, intents, files, services, and exported components.
- **TB-7 storage/update:** Staging, active package files, grants, plugin data, and browser data have distinct integrity and ownership requirements.

## 4. Attacker assumptions

An attacker may control a website, iframe, redirect, download, or script; publish a malicious plugin or compromised update; supply malformed or hostile archives; exploit a plugin dependency; forge messages or identities; spoof permission UI; exploit runtime/renderer faults; interrupt installation or revocation; attempt downgrade; or exhaust CPU, memory, storage, queues, and network resources.

A fully compromised Android OS or rooted device controlling the app sandbox is outside this initial threat model. This limitation must be disclosed, not used to excuse avoidable application weaknesses.

## 5. Threat register

| ID | Threat | Required mitigation | Verification |
|---|---|---|---|
| T-01 | Website invokes native methods | No privileged bridge in open-web browser context | Hostile page cannot call native capability |
| T-02 | Plugin XSS abuses plugin bridge | Isolated plugin context; broker treats all requests as untrusted | Inject script; verify no privilege escalation |
| T-03 | Plugin forges another plugin ID | Identity bound to native runtime instance; ignore supplied ID | Alter all message identity fields |
| T-04 | Undeclared/denied capability call | Broker checks declaration, grant, state, scope every call | Deny missing, expired, revoked, wrong-scope grants |
| T-05 | Update silently broadens permissions | Fresh consent for added or broader capabilities | Update with extra scope remains disabled |
| T-06 | Cached grant survives revocation | Revocation generation/handle invalidation; check every call | Revoke while running; next call denied |
| T-07 | Cross-plugin data access | Native per-plugin namespaces; no arbitrary paths | Plugin A cannot read/write Plugin B |
| T-08 | Archive traversal or zip bomb | Strict parser, path normalisation, entry/size/ratio/time limits | Fuzz hostile archives |
| T-09 | Package tampered after validation | Per-file hashes, package digest, signature policy, staged immutable install | Change one byte; install rejected |
| T-10 | Signature mistaken for safety | Signature proves origin/integrity only; runtime restrictions remain | Signed malicious sample remains constrained |
| T-11 | Dependency confusion | Exact IDs, source identity, version constraints, graph validation | Same-name dependency cannot replace trusted ID |
| T-12 | Downgrade to vulnerable version | Persist accepted security version; explicit rollback policy | Attempt lower version |
| T-13 | Replay/confused deputy | Session-bound request IDs, operation-level authorization | Replay old privileged request |
| T-14 | Message flood/oversize | Schema, size, queue, rate and concurrency limits | Flood without blocking core UI |
| T-15 | Fake permission prompt | Host-owned native prompts, trusted visual distinction | Plugin cannot grant permission via its own UI |
| T-16 | Plugin crash/hang | Isolated execution, timeout, watchdog, safe mode | Kill/hang plugin; browser continues |
| T-17 | Interrupted update corrupts install | Atomic staging/switch; retain prior working version | Interrupt each update stage |
| T-18 | Intent/deep-link unsafe scheme | Parse and validate URI and scheme; explicit external handoff | Fuzz encoded and nested schemes |
| T-19 | TLS bypass | Never auto-proceed on certificate errors | Invalid certificate never silently loads |
| T-20 | Local file access from remote page | Explicitly disable file and file-origin access | Attempt file/content URI access |
| T-21 | Network exfiltration | No default network capability; broker constraints | Plugin without grant cannot use host network API |
| T-22 | Sensitive diagnostics leak | Redaction and bounded retention | Inspect logs after secret fixture |
| T-23 | Storage exhaustion | Per-plugin quotas and cleanup | Fill quota; other plugins/core remain operational |
| T-24 | Migration corrupts data | Staged migration, validation, rollback | Fail migration at every stage |
| T-25 | Plugin disables core controls | Essential controls host-owned and non-overridable | Plugin crash/overlay/flood cannot remove recovery |

## 6. Security architecture rules

### 6.1 Open-web browser context

- Ordinary website content never receives the plugin bridge or permission broker API.
- Do not register legacy addJavascriptInterface for privileged functionality on the open-web browsing WebView.
- JavaScript may be required for websites, but it must not confer native privileges.
- Explicitly disable file access and file-origin cross-access; do not rely only on Android version defaults.
- Never bypass TLS/certificate errors.
- Validate schemes and external intents before dispatch.
- Keep Safe Browsing enabled where supported.
- Do not place privileged local content and arbitrary remote websites in a shared origin/context.
- Treat titles, favicons, URLs, redirect targets, download names, and page messages as hostile UI/log input.

### 6.2 Plugin runtime

A WebView-based plugin UI is not automatically a secure sandbox. Each plugin needs a distinct isolated execution context. A shared origin for multiple plugins is not an acceptable identity boundary. Navigation away from the plugin's trusted context must close its channel before loading untrusted remote content.

Never expose Android Context, Activity, Service, raw WebView/GeckoView, arbitrary filesystem paths, unrestricted network clients, browser cookies, passwords, history, autofill, secrets, broker internals, signing keys, reflection, class loading, process execution, or unrestricted IPC.

Bind identity to the native runtime instance, not message fields. If the chosen runtime cannot provide a defensible isolation boundary and resource limits, reduce capabilities or choose a different runtime. Permission-dialog wording cannot compensate for inadequate isolation.

### 6.3 Native permission broker

The broker owns plugin identity and grants. It validates every request and response schema, lifecycle state, API compatibility, capability declaration, user grant, scope, quotas, rate limits, and required user gesture. It fails closed if grant storage or policy evaluation is unavailable. It performs protected operations only after authorisation, returns minimum necessary data, and invalidates outstanding handles on revocation/disablement.

## 7. Package format and manifest

Use a ZIP-based archive with a strict manifest and bounded layout. Example:

    manifest.json
    plugin/main.js
    plugin/ui/index.html
    plugin/ui/styles.css
    plugin/assets/...
    integrity/hashes.json
    integrity/signature.sig

Illustrative manifest v1:

    {
      "manifestVersion": 1,
      "id": "com.example.reading-tools",
      "version": "1.2.0",
      "name": "Reading Tools",
      "description": "Optional reading utilities.",
      "publisher": {
        "id": "com.example",
        "displayName": "Example Publisher"
      },
      "entry": "plugin/main.js",
      "runtime": {
        "name": "extenza-js",
        "apiVersion": "1"
      },
      "apiCompatibility": {
        "minimum": "1.0.0",
        "maximumExclusive": "2.0.0"
      },
      "requestedCapabilities": [
        {
          "id": "browser.navigation.read",
          "version": 1,
          "reason": "Read limited current navigation metadata."
        },
        {
          "id": "storage.plugin.read",
          "version": 1,
          "reason": "Read this plugin's own settings."
        }
      ],
      "dependencies": [],
      "files": [
        {
          "path": "plugin/main.js",
          "size": 2400,
          "sha256": "REPLACE_WITH_64_LOWERCASE_HEX_CHARACTERS"
        }
      ],
      "dataSchemaVersion": 1
    }

Validation requirements:
- Reject path traversal, absolute paths, duplicate normalised paths, symlinks, case/Unicode collisions, unsupported compression, malformed manifests, excessive nesting, oversized archives, decompression bombs, and parser timeouts.
- Apply hard limits to compressed bytes, expanded bytes, individual files, entry count, nesting, manifest size, and parsing time.
- IDs use strict reverse-domain syntax and canonical comparison.
- Versions use semantic versioning; build metadata cannot bypass downgrade policy.
- Every executable file is declared and included in the integrity inventory.
- Hashes cover exact file bytes; signature canonicalisation must be separately specified.
- Validate all dependencies and API compatibility before activation.
- Install into app-private staging and commit atomically; never execute from import location.
- Publisher identity is not inferred from display name, icon, plugin ID, or website.
- No remote executable dependencies or self-update bypass in the first implementation.
- Signature proves publisher/integrity under the selected key policy, not that code is safe.

## 8. Versioned host/plugin protocol

Use a strict JSON envelope. Illustrative request:

    {
      "protocol": "extenza.plugin",
      "protocolVersion": 1,
      "requestId": "session-bound-unique-id",
      "type": "request",
      "method": "browser.navigation.read",
      "params": {},
      "deadlineMs": 3000
    }

Illustrative response:

    {
      "protocol": "extenza.plugin",
      "protocolVersion": 1,
      "requestId": "same-request-id",
      "type": "response",
      "ok": true,
      "result": {
        "url": "https://example.org/article"
      }
    }

Illustrative denial:

    {
      "protocol": "extenza.plugin",
      "protocolVersion": 1,
      "requestId": "same-request-id",
      "type": "response",
      "ok": false,
      "error": {
        "code": "PERMISSION_DENIED",
        "message": "The requested capability has not been granted."
      }
    }

Protocol rules:
- Do not accept pluginId as authority; identity comes from native runtime/channel binding.
- Request IDs are unique per session; reject duplicates, stale sessions, replay, and responses after cancellation.
- Unsupported protocol versions fail closed.
- Method must map to a registered capability operation, never reflection or arbitrary method names.
- Validate and bound all params by schema, type, length, nesting, and byte size.
- Deadline is bounded by host policy.
- Return only minimum necessary data; errors contain stable codes, no secrets or stack traces.
- Unknown fields are rejected for security-sensitive operations unless explicitly allowed.
- Host rate limits apply regardless of plugin-provided values.

## 9. Initial capability catalogue

| Method | Purpose | Initial policy |
|---|---|---|
| browser.navigation.read | Read limited current navigation metadata | Explicit grant; no cookies, headers, form values or DOM |
| browser.navigation.request | Request navigation to a URL | User gesture; host validates scheme/destination |
| storage.plugin.read | Read caller's own data | Own namespace only |
| storage.plugin.write | Write caller's own data | Schema and quota enforced |
| messaging.publish | Publish typed event | Topic allowlist and rate limit |
| messaging.subscribe | Subscribe to approved topic | Explicit scope and data minimisation |
| browser.ui.contribute | Request constrained UI contribution | Host controls placement and trusted chrome |
| network.request | Constrained network request | Defer until origins/methods/limits are defined |

Not in initial capabilities: cookies, passwords, autofill, full history, arbitrary DOM, arbitrary script execution in websites, unrestricted files/downloads, clipboard, contacts, location, camera, microphone, arbitrary Android intents, shell/process execution, arbitrary filesystem access, or plugin install/update authority.

For the first plugin prototype, limit implementation to read-only navigation metadata and plugin-owned storage until broker and isolation tests pass.

## 10. Permission lifecycle and grant record

1. Import to non-executable staging.
2. Validate manifest, paths, hashes, dependencies, compatibility, and signature metadata.
3. Present publisher identity status, capabilities, plain-language purpose, scope, and risk.
4. Default every capability to denied; permit install disabled.
5. Store exact grant bound to plugin identity/version/capability/scope.
6. Authorise every protected call again at runtime.
7. Require fresh consent for new or broader capabilities after update.
8. Revoke immediately for subsequent calls and invalidate active handles.
9. Disable stops execution and denies calls.
10. Uninstall removes executable files and follows a clear data-retention/deletion choice.

Illustrative host-owned grant:

    {
      "pluginId": "com.example.reading-tools",
      "pluginVersion": "1.2.0",
      "capabilityId": "browser.navigation.read",
      "capabilityVersion": 1,
      "scope": {
        "type": "current-session"
      },
      "decision": "granted",
      "grantedAt": "host-generated timestamp",
      "expiresAt": null,
      "grantPolicyVersion": 1
    }

The record is stored in host-private storage and is never writable by plugin code. If grant storage is corrupt or unavailable, protected capabilities are denied until repaired. Prompt UI is native and host-owned; publisher labels and plugin text are untrusted display data and must be escaped.

## 11. Resource and availability controls

Before third-party plugins are enabled, define and test conservative hard limits for package sizes, expanded bytes, file count, nesting, manifest size/depth, plugin storage, message size/depth, queue depth, concurrent calls, request rate, network bytes, execution time, lifecycle callbacks, crash restarts, and UI contribution count/size.

Exceeding a limit returns a typed error, creates a redacted diagnostic, and does not block the browser UI thread. Tune limits against low-memory Android devices, not desktop assumptions.

## 12. Lifecycle state machine

Native registry owns transitions:
- imported → validating
- validating → awaiting_permission or rejected
- awaiting_permission → installed_disabled or rejected
- installed_disabled → enabled or uninstalled
- enabled → starting or disabled
- starting → running or failed
- running → stopping, quarantined, or failed
- stopping → disabled
- disabled → enabled or uninstalled
- running → updating only after controlled stop
- updating → installed_disabled after atomic commit, or restore prior version
- failed → disabled or quarantined
- quarantined → disabled only after recovery review

Only a validated, compatible, enabled plugin may start. State changes are atomic. Crash loops trigger quarantine. Safe mode disables all plugins while preserving essential browsing and recovery controls.

## 13. Required security verification

All tests below are **required and not yet run**. Use controlled local fixtures only.

Package tests:
- Valid package staging and install.
- Invalid JSON, duplicate keys, unsupported manifest version, invalid IDs/versions, missing entry.
- Absolute paths, traversal, encoded traversal, backslashes, Unicode/case collisions, duplicate paths and symlinks.
- Oversized archives, zip bombs, excessive entries/nesting, parser timeout.
- Modified hashes, invalid signatures, missing files, dependency cycles/conflicts, wrong identity, downgrade.
- Interrupted staging leaves no executable partial install.

Broker tests:
- Deny missing, denied, expired, revoked, wrong-version, wrong-scope, undeclared, unknown capability.
- Forged plugin ID cannot alter native caller identity.
- Plugin cannot grant itself or another plugin access.
- Broker fails closed when grant storage unavailable.
- Revocation blocks next operation and invalidates handles.
- New/broader update permission requires fresh consent.
- Sensitive operation without user gesture denied.
- Invalid types, oversized values, nested payloads and schema violations rejected.

Isolation/messaging tests:
- Website JavaScript cannot invoke plugin/native privileged APIs.
- Cross-origin iframe cannot access plugin bridge.
- Plugin A cannot read/write Plugin B namespace or obtain its grants.
- Replay, duplicate IDs, stale sessions, out-of-order and post-cancel messages rejected safely.
- Flooding and slow consumers do not block core UI.
- Plugin UI cannot issue native permission grants or suppress trusted security UI.

Runtime/recovery tests:
- Infinite loop, memory pressure, exception, renderer death and repeated crash cause bounded failure/quarantine.
- Browser core works with all plugins disabled or runtime unavailable.
- Revoke/disable/uninstall stops protected operations.
- Interrupted update and failed migration restore previous known-good version/data.
- Safe mode remains reachable after crash loops.
- Logs contain no fixture passwords, cookies, tokens, form values or sensitive full URLs.

Browser tests:
- Unsafe schemes and intent injection rejected or explicitly handed off.
- TLS failures never auto-proceed.
- Remote pages cannot access local file/content resources.
- File chooser, downloads, popups, permissions and external intents follow host policy.
- Safe Browsing remains enabled where supported.
- Renderer termination returns to usable recovery state.

Passing these tests is not proof that no vulnerabilities exist and is not an independent security audit.

## 14. Supply-chain safeguards

Manual installation remains the initial approved model. This document does not authorise a marketplace, remote auto-update, remote code execution service, or publisher certification programme. Before public third-party distribution, define signature format, publisher key enrolment, revocation, key rotation, recovery, vulnerability response, provenance, and release review. Signatures are not safety certification. Pin dependencies by identity and compatible version; never silently replace them.

## 15. Open decisions before implementation

1. Concrete JavaScript runtime and isolation boundary.
2. Whether plugin UI and logic share a runtime.
3. Final schema validation and canonical JSON/signature scheme.
4. Hard archive/runtime quotas based on low-end-device testing.
5. Publisher key enrolment, trust-on-first-install, revocation, and recovery.
6. User-gesture semantics for navigation, downloads, UI contributions, and external actions.
7. Whether network capability is deferred beyond first plugin milestone.

No unresolved item authorises scope expansion. Use conservative local-prototype defaults. Sensitive capabilities and public third-party distribution require separate security review and applicable approval.

## 16. References

- Android Developers — JavaScript bridge: https://developer.android.com/develop/ui/views/layout/webapps/native-api-access-jsbridge
- Android Developers — insecure WebView native bridges: https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges
- Android Developers — cross-app scripting: https://developer.android.com/privacy-and-security/risks/cross-app-scripting
- Android Developers — unsafe file inclusion: https://developer.android.com/privacy-and-security/risks/webview-unsafe-file-inclusion
- OWASP MASVS Platform Interaction: https://mas.owasp.org/MASVS/09-MASVS-PLATFORM/
- OWASP MASTG WebViews: https://mas.owasp.org/MASTG/knowledge/android/MASVS-PLATFORM/MASTG-KNOW-0018/
- OWASP MASWE-0033 — Sensitive Native Functionality Exposed in WebViews: https://mas.owasp.org/MASWE/MASVS-PLATFORM/MASWE-0033/
- OWASP MASWE-0035 — WebViews Loading Untrusted Content: https://mas.owasp.org/MASWE/MASVS-PLATFORM/MASWE-0035/

This document is an engineering design baseline, not implementation evidence or an independent audit.
