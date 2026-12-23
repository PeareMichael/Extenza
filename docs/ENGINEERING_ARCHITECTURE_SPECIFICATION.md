# EXTENZA — Engineering Architecture Specification

**Version:** 0.2  
**Status:** Initial engineering baseline — subject to implementation validation  
**Date:** 2026-12-23  
**Repository:** PeareMichael/Extenza  
**Branch:** main  
**Authority:** Subordinate to the Master Development Plan and Approved Product Decisions.

## 1. Purpose and scope

This specification translates the approved product direction into implementable system boundaries and engineering constraints. It defines the Android-first architecture, browser-engine selection criteria, plugin trust boundary, capability and permission model, runtime/lifecycle expectations, recovery behaviour, and validation gates.

It does not authorise a public release, paid service, mandatory account, or material product-scope change. Engine and library choices remain evidence-led until a reproducible Android prototype has been built and measured.

## 2. Non-negotiable architecture principles

1. **Core browsing independence:** Search/address input, navigation, rendering, loading/error feedback, and essential recovery must work with no plugins, account, cloud service, or AI service.
2. **Plugin isolation:** A plugin is untrusted by default. It receives no authority merely because it is installed, signed, popular, or supplied by the user.
3. **Broker-enforced authority:** Protected operations are mediated by a central capability/permission broker. UI checks alone are never security enforcement.
4. **Narrow interfaces:** Plugins interact with the browser through documented, versioned interfaces; no unrestricted access to internal browser objects.
5. **Failure containment:** Plugin crashes, hangs, malformed messages, and failed updates must not disable core browsing or corrupt unrelated plugin data.
6. **Local-first operation:** Core browsing and initial local plugin execution must not require an account or remote backend.
7. **Replaceable engine boundary:** Rendering-engine-specific types must not leak into browser domain logic or plugin APIs.
8. **Observable state:** Installation, permission, lifecycle, update, and recovery transitions must be explicit and diagnosable.
9. **Least privilege and safe defaults:** Deny protected access unless a capability is declared, granted, and valid for the operation.
10. **Evidence before claims:** Each phase is complete only after its acceptance checks have actually run and the results are recorded.

## 3. Proposed logical architecture

The initial Android application is divided into the following logical modules. They may begin as packages in one Android application module; separate Gradle modules should be introduced only when they improve build isolation, dependency control, or testing.

| Component | Responsibility | Must not own |
|---|---|---|
| App shell / minimal UI | Address/search entry, essential navigation, loading/error state, plugin/permission settings entry | Plugin privileges or engine internals |
| Browser domain | Navigation state, URL policy, history abstraction, browser commands and events | Android View classes or engine-specific objects |
| Rendering adapter | Wrap selected engine; load/stop/reload/back/forward; expose safe navigation and lifecycle events | Plugin permission decisions |
| Navigation/security policy | Scheme validation, external-intent policy, download/SSL/error handling | Plugin execution |
| Plugin package manager | Import, inspect, validate, install, update, rollback, uninstall | Granting permissions implicitly |
| Plugin registry/lifecycle | Installed plugin metadata, state transitions, dependency checks, activation | Direct access to private browser state |
| Capability registry | Defines versioned capability contracts and operation schemas | User consent UI or direct resource access |
| Permission broker | Evaluate grants, scope, revocation, expiry and policy for every protected call | Trusting plugin-supplied permission claims |
| Runtime adapter | Execute supported plugin code in a constrained environment | Bypassing broker or accessing host objects |
| Plugin data service | Namespaced data, quotas, schema versions and cleanup | Other plugins' private data |
| Message/event service | Validated, permission-checked plugin communication | Ambient authority or unbounded event delivery |
| Management UI | Explain permissions, inspect status, enable/disable, update and remove plugins | Security enforcement independent of broker |
| Diagnostics/recovery | Redacted event records, crash-loop detection, quarantine and safe mode | Logging secrets or page contents by default |

### 3.1 Dependency direction

- UI calls browser-domain and management use cases.
- Browser domain depends on interfaces, not on a concrete rendering engine.
- Rendering adapter implements the browser engine interface.
- Plugin runtime can call only host-provided capability interfaces.
- Capability interfaces delegate protected operations to the permission broker.
- Permission broker delegates approved operations to narrowly scoped host services.
- Plugin management, runtime and messaging do not receive raw Android context, unrestricted filesystem access, unrestricted WebView/GeckoView references, or browser-private storage handles.
- No plugin-to-plugin direct object references are permitted.

A plugin must never be able to instantiate or retrieve the broker's internal enforcement objects, replace the broker, or call host services outside the mediated interface.

### 3.2 Core browser interface

The engine-neutral browser domain should expose a small interface conceptually equivalent to:

- load(uri)
- stop()
- reload()
- goBack() / canGoBack()
- goForward() / canGoForward()
- currentNavigationState()
- observeNavigationEvents(listener)
- clearOrCloseSession() where supported and explicitly invoked

Navigation events should be immutable, typed values such as started, redirected, committed, progress changed, completed, failed, title changed, and renderer/process gone. Engine-specific objects, JavaScript bridges, raw request interceptors, and internal settings are not exposed to plugins.

## 3.3 Hybrid web-technology interface and native browser shell

The approved implementation route is hybrid, not a browser-only website and not a web page pretending to be a full browser.

**Web technology layer**
- Use HTML, CSS, and JavaScript/TypeScript for the interface where this improves iteration speed and future reuse.
- Reuse web UI components for plugin interfaces and future developer tooling where appropriate.
- A browser-based prototype may validate layout, interaction, and visual design, but must be labelled as a UI prototype only.
- Web technologies are a presentation/runtime choice, not a security boundary. They do not grant authority to inspect or control arbitrary websites.

**Native Android host**
- The Android app is the actual browser product and owns application lifecycle, address/search entry, essential navigation, external-intent policy, TLS/certificate decisions, downloads and platform integration, rendering-engine adapter, plugin management, and permission enforcement.
- The browser engine loads arbitrary HTTP(S) websites inside the host app. Website content remains untrusted and receives no privileged native bridge.
- Keep a minimal native recovery path available if the web-based interface layer fails, is unavailable, or is being updated. At minimum, the user must be able to return to a safe browser state and reach essential navigation/recovery controls.
- Avoid coupling the browser domain or plugin API to a particular UI framework.

**Plugin compatibility**
- HTML/CSS/JavaScript/TypeScript plugins remain compatible with this direction. They are separately packaged and executed in a deliberately isolated plugin runtime, not simply injected into the current website or granted access to the browser's page context.
- Plugins communicate with native host services through narrow, versioned, schema-validated, permission-checked messages.
- Same-language compatibility does not imply same-origin access, unrestricted cross-site scripting, native authority, or automatic access to page contents.
- Keep website JavaScript, EXTENZA interface code, and each plugin's execution context distinct. Never share privileged JavaScript globals between mutually untrusted parties.
- Future desktop shells may reuse portable web UI and plugin components, but require their own platform adapter and security review.

This decision improves interface development speed and cross-platform reuse while preserving the capabilities and security properties that require a real browser application.
## 4. Browser rendering-engine evaluation

### 4.1 Candidates

**Android System WebView**
- Advantages: built into the Android platform ecosystem, familiar Android APIs, no need to bundle an entire independent browser engine, and updates are generally delivered through the device's WebView provider.
- Constraints: engine version/provider varies by device; it is a web-content embedder rather than a complete browser framework; advanced browser-oriented APIs and control may be more limited. Chromium's architecture documentation states that WebView browser code shares the embedding app process, while renderer code is sandboxed.
- Best fit: smallest initial footprint and a deliberately simple browser if the available WebView API meets the required web compatibility and security tests.

**Mozilla GeckoView**
- Advantages: Mozilla explicitly positions it for apps and browsers; it is self-contained and bundled, giving the application a more predictable engine version; it exposes Gecko through an embedder API and supports modern web standards.
- Constraints: bundled engine increases application size and update responsibility; version/channel management and Android compatibility must be maintained; real-device memory, startup, and APK-size impact must be measured.
- Best fit: a browser product needing more direct engine control and a predictable bundled engine, provided its resource and maintenance costs are acceptable.

**Embedding/building Chromium independently**
- Advantages: potentially greater control over Chromium integration.
- Constraints: very high build, update, security-patching, compatibility, and maintenance burden; not proportionate to the first minimal browser milestone.
- Decision: reject as an initial implementation path unless a later, evidenced requirement cannot be met by supported embedder options.

**Custom Tabs / external browser handoff**
- Not a replacement for an in-app rendering engine. It is a possible future external-navigation integration, not the EXTENZA browser core.

### 4.2 Evaluation criteria and proof

Evaluate candidates against the same small prototype and test pages:

1. Correct rendering of common modern sites and core HTML/CSS/JavaScript features.
2. HTTPS, certificate-error handling, safe navigation and supported URL-scheme behaviour.
3. Safe Browsing / threat-warning availability and behaviour.
4. Renderer crash/process-death recovery and lifecycle handling.
5. Back/forward/reload/stop behaviour and redirect reporting.
6. File upload, downloads, media, permissions and popup handling policy.
7. Accessibility, text scaling and input behaviour.
8. Startup time, memory use, scrolling responsiveness and thermal impact on a representative low-to-mid-range Android device.
9. Incremental APK/install size and update size.
10. Dependency health, release cadence, API stability, licensing, support and vulnerability response.
11. Ability to keep engine-specific APIs behind the adapter.
12. Compatibility with the selected minimum Android version.

Record measured results, test device/OS, engine version, test procedure, and known limitations. Do not select based on marketing claims alone.

### 4.3 Provisional decision rule

Start with Android System WebView as the minimum-footprint prototype candidate, but do **not** finalise it until the prototype passes the browser acceptance suite. If WebView's browser-control, compatibility, or security limitations materially block the approved browser requirements, evaluate GeckoView as the preferred browser-oriented alternative. Do not build a custom Chromium fork for the initial release.

The final engine decision requires a decision-log entry supported by prototype results and an explicit review of app size, memory, security, update ownership, and maintenance cost.

### 4.4 Security constraints for either engine

- Enable supported Safe Browsing protections and do not disable them to make a test pass.
- Disable file/content access and JavaScript interfaces unless a narrowly justified feature requires them.
- Never expose a privileged JavaScript bridge to arbitrary web content.
- Treat every website as untrusted and keep website JavaScript authority separate from plugin authority.
- Validate navigation destinations and explicitly handle non-HTTP(S) schemes.
- Do not bypass TLS/certificate errors.
- Handle SSL, authentication, permission, file chooser, download, popup, and external-intent callbacks with explicit safe policy.
- Avoid loading local privileged content in the same origin/context as untrusted websites.
- Keep cookies, cache, history and private browsing policy explicit; do not silently share them with plugins.
- Handle renderer termination without crashing the application or losing the ability to navigate to a safe page.

## 5. Plugin package and manifest contract

The first package format should be a documented ZIP-based archive with a strict manifest and bounded file layout. The exact extension is a naming choice, not a trust guarantee.

Required manifest fields:
- manifestVersion
- id (stable reverse-domain identifier)
- version (semantic version)
- name, description
- publisher and publisher identity metadata
- entry (relative path inside package)
- runtime and runtime version
- api compatibility range
- requestedCapabilities (capability identifier, version and reason)
- dependencies (plugin IDs and compatible version ranges)
- files (path, size and cryptographic digest)
- dataSchemaVersion
- lifecycle declarations, if supported
- integrity / signature metadata where the trust model requires it

Validation rules:
- Reject path traversal, absolute paths, duplicate paths, symlinks, oversized archives, decompression bombs, invalid encodings, malformed manifests and unknown mandatory fields.
- Enforce per-file and total uncompressed size limits.
- Reject undeclared executable entry points and undeclared capabilities.
- Validate all dependency constraints before activation.
- Verify every listed digest and package signature where applicable.
- Treat a valid signature as publisher/integrity evidence, not proof that code is safe.
- Install into an app-private, plugin-specific directory using atomic staging and commit.
- Never execute a plugin directly from an untrusted import location.
- Preserve the prior working version until an update has passed validation and activation checks.

## 6. Capability and permission model

### 6.1 Capability design

A capability represents one narrow host operation or data scope, not a broad statement such as "full browser access". Example future capability families may include:
- browser.navigation.read
- browser.navigation.request
- browser.ui.contribute
- storage.plugin.read
- storage.plugin.write
- network.request with explicit destination/method constraints
- messaging.publish / messaging.subscribe
- downloads.request
- device.notification.request

These are examples for API design; no sensitive capability is granted by default. Each capability must define:
- Stable identifier and version.
- Exact operation set and data schema.
- Data sensitivity and risk tier.
- Scope (plugin-owned, current page, origin, session, or user-approved global scope).
- Whether user consent is required and when.
- Runtime enforcement point.
- Revocation behaviour.
- Audit event requirements.
- Tests proving both allowed and denied cases.

### 6.2 Permission lifecycle

1. Package declares requested capabilities.
2. Validator rejects undeclared/unknown mandatory requirements and resolves API compatibility.
3. Management UI presents plain-language purpose, data access, risk, and scope.
4. User grants or denies each request; default is deny.
5. Broker stores the grant against plugin identity, plugin version or compatible version range, capability, and scope.
6. Every operation is checked by the broker at call time; cached UI state is not authoritative.
7. Revocation invalidates active handles/tokens and prevents subsequent operations.
8. Disable/uninstall removes execution ability and invalidates grants according to documented retention policy.

Permission grants must not silently widen after an update. New or materially broader permissions require fresh consent. A plugin cannot grant permissions to itself or another plugin.

### 6.3 Permission decision algorithm

For every protected operation, the broker must verify:
- Caller identity maps to an installed and currently enabled plugin.
- Plugin is not quarantined, disabled, expired, or in an invalid lifecycle state.
- Requested capability is declared and supported at the requested API version.
- A valid user grant exists for this capability and requested scope.
- Operation parameters satisfy schema, origin, size, rate, and policy restrictions.
- The grant has not been revoked or invalidated.
- Required user gesture or confirmation is present for sensitive actions.

Failure returns a typed denial and does not perform a partial operation. The broker must be fail-closed if grant storage or policy evaluation is unavailable.

## 7. Runtime isolation and plugin execution

- First plugin language target: JavaScript/TypeScript with HTML/CSS.
- Runtime adapter must expose only a deliberately constructed host API object.
- Do not inject raw Android context, Activity, WebView, engine session, filesystem paths, network clients, secrets, or unrestricted reflection into plugin code.
- Use a separate, origin-isolated execution context per plugin where supported; never place mutually untrusted plugins in the same privileged JavaScript global.
- Prefer a sandboxed WebView/renderer context with no privileged bridge for plugin UI, plus a narrow message channel to a native broker. Evaluate stronger process isolation where feasible.
- Plugin UI content must not be able to impersonate trusted Android permission/security prompts.
- Apply execution timeouts, message size limits, storage quotas, network policy, and crash-loop controls.
- If the runtime cannot provide a defensible isolation boundary for a requested capability, do not expose that capability to the runtime.
- Runtime adapter versions are explicit and tested; unsupported runtimes are rejected, not silently substituted.
- WebAssembly, Python, native plugins, and remote execution remain future evaluations, each requiring an independent threat model and approval if they change scope/cost.

## 8. Messaging and event security

- All messages use versioned schemas and bounded payload sizes.
- The host authenticates the sending plugin and validates the recipient, topic, schema, and capability.
- Every protected action triggered by a message is re-authorised by the broker.
- Messages never transfer permissions or authority.
- Support cancellation, timeouts, rate limits, bounded queues, backpressure and dead-letter/error reporting.
- Prevent recursive event loops and uncontrolled fan-out.
- Do not include cookies, passwords, page form contents, or other sensitive data in events unless an explicit, narrowly scoped capability and user consent authorise the exact flow.
- Audit security-relevant decisions with redaction.

## 9. Lifecycle, updates and recovery

Use explicit states: imported, validating, awaiting_permission, installed_disabled, enabled, starting, running, stopping, disabled, updating, quarantined, failed, and uninstalled.

Required invariants:
- Only a validated, compatible, installed, enabled plugin may start.
- State changes are persisted atomically.
- Interrupted installation/update leaves either the old valid installation or no active installation, never a half-written executable package.
- A plugin crash is isolated; repeated crashes trigger quarantine or disablement.
- A plugin timeout must not block the browser UI thread.
- Disable/revoke must stop or invalidate active execution and protected operations.
- Uninstall removes plugin-owned files/data according to an explicit user-visible retention policy and cannot delete another plugin's data.
- Migration runs against staged data and commits only after validation; failed migration restores the previous data/version.
- Safe mode starts the browser with plugins disabled and provides access to recovery/management controls.
- Core browsing must remain available during plugin registry, runtime, or update failures.

## 10. Data and privacy boundaries

- Browser-private data and plugin-owned data use separate storage abstractions and namespaces.
- A plugin sees only its own data unless a separately consented capability permits a narrowly defined exchange.
- No default access to cookies, browsing history, passwords, autofill, downloads, clipboard, contacts, location, microphone, camera or files.
- Secrets are never stored in ordinary plugin storage or exposed to plugin JavaScript.
- Data export, deletion, backup, retention and migration semantics must be documented before implementation.
- Optional remote features disclose what data leaves the device, destination/purpose, and retention where known; local core browsing remains usable if remote services are offline.
- Diagnostic logs must redact URLs/query strings and payloads when they may contain sensitive data.

## 11. Testing strategy and exit gates

### Architecture and engine prototype
- Unit tests for URL parsing, scheme policy, navigation state and error mapping.
- Instrumentation tests for load/back/forward/reload/stop, redirects, offline state and renderer death.
- Security tests for unsafe schemes, TLS errors, file access, JavaScript bridge exposure, external intents and Safe Browsing behaviour.
- Representative compatibility pages and accessibility checks.
- Record startup, memory and package-size measurements on a documented device/OS.

### Plugin package and permission tests
- Valid package acceptance; malformed/tampered/oversized/path-traversal package rejection.
- Dependency/API incompatibility rejection before activation.
- Undeclared capability denial.
- Deny-by-default and grant scope enforcement.
- Revocation prevents next protected operation and invalidates active handles.
- Plugin A cannot read Plugin B's data.
- Website JavaScript cannot invoke privileged plugin APIs.
- One plugin cannot obtain another plugin's grants by messaging.
- Crash, hang, queue flood and malformed message containment.
- Interrupted install/update and failed migration recovery.
- Safe mode and browser core operation with all plugins disabled.

### Phase exit gates
- **Phase 0:** Architecture, threat model, package/API/permission contracts, engine decision evidence, and measurable tests reviewed.
- **Phase 1:** Reproducible Android build; standalone browser works with no plugins; browser functional/security tests pass.
- **Phase 2:** Sample plugin lifecycle works; deny/grant/revoke/isolation/recovery tests pass.
- **Phase 3:** Plugin integration cannot take down core browsing; compatibility and failure-containment tests pass.

Tests not run must be marked **not run** with a reason. A passing unit suite does not prove security or release readiness.

## 12. Open engineering decisions

The following are intentionally unresolved until evidence is available:
- Final rendering engine and minimum Android API level.
- Exact division between web-based interface components and native Android controls, including UI bridge design and recovery fallback.
- Native Android host toolkit and exact Gradle/module structure.
- Exact plugin archive extension and publisher/signature trust policy.
- Concrete JS runtime implementation and strongest feasible isolation mode.
- Initial capability catalogue and sensitive capability confirmation UX.
- Data retention/export policy details.
- CI workflow and dependency versions after the Android project exists.

Routine choices may be made by the implementation lead within approved scope. Any choice that materially changes privacy, security, scope, cost, or external commitments must be documented and, where required by the approved governance rules, brought to the user.

## 13. Reference material

- Android WebView management and Safe Browsing guidance: https://developer.android.com/develop/ui/views/layout/webapps/managing-webview
- Chromium WebView architecture: https://github.com/chromium/chromium/blob/main/android_webview/docs/architecture.md
- Mozilla GeckoView overview: https://mozilla.github.io/geckoview/
- GeckoView architecture: https://source.firefox.dev/docs/mobile/android/geckoview/contributor/geckoview-architecture.html
- GeckoView quick start: https://source.firefox.dev/docs/mobile/android/geckoview/consumer/geckoview-quick-start.html

External documentation is reference material, not a substitute for prototype measurements or security testing.
