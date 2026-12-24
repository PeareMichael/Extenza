# EXTENZA — Master Development Plan
**Version:** 2.5  
**Status:** Authoritative master plan  
**Repository:** `PeareMichael/Extenza`  
**Branch:** `main`  
**Last updated:** 2026-12-24
**Approved product decisions:** [APPROVED_PRODUCT_DECISIONS.md](APPROVED_PRODUCT_DECISIONS.md)

> This document is the authoritative technical development baseline for EXTENZA and must be read together with [APPROVED_PRODUCT_DECISIONS.md](APPROVED_PRODUCT_DECISIONS.md), which records the product owner's approved decisions. The approved decisions supplement and take precedence over any conflicting draft assumptions in this plan. Any future change to scope, architecture, security posture, or release criteria must be recorded as an explicit project decision rather than silently changing this plan.

## 1. Product identity

- **Name:** EXTENZA
- **Tagline:** “A smarter browser that expands with limitless possibilities.”
- **Visual identity:** Futuristic DNA double-helix logo in electric blue, cyan, and purple; premium dark aesthetic.
- **Initial platform:** Android.
- **Product character:** Lightweight, deliberately minimal, independently functioning browser whose capabilities expand through plugins.

## 2. Product vision and guiding principles

EXTENZA provides dependable internet access through a small browser foundation and an extensible plugin platform. Users should be able to install or create plugins that add the capabilities and interfaces they choose, without requiring the browser core to be rewritten for each new feature.

The product is governed by these principles:

1. **Browser first, plugin expansion second.** The base browser must be useful on its own.
2. **Minimal core.** Keep the browser focused on search/address input, webpage rendering, and essential navigation and security.
3. **Plugin-first extensibility.** Tabs, tab management, custom navigation, menus, panels, themes, AI, automation, research, cloud services, and other expanded capabilities belong in plugins, not in the basic browser by default.
4. **Independent operation.** The browser must not require a plugin, cloud account, AI service, or external backend to provide its core browsing function.
5. **Universal capability model.** The plugin engine should support varied plugin purposes through stable capability interfaces, rather than being hard-coded for a single plugin category.
6. **Security by design.** Plugins receive only explicitly granted permissions and cannot bypass the security broker.
7. **Modular evolution.** New capabilities should be addable without destabilising or replacing the browser foundation.
8. **Transparent user control.** Users can inspect, grant, deny, revoke, disable, remove, and update plugins.
9. **Evidence-led completion.** A feature is not complete merely because it is planned or implemented; it must pass its defined acceptance tests.

## 3. Initial release scope

### 3.1 Minimal independent browser

The initial browser must provide:

- Search and address input.
- URL validation and navigation.
- Webpage rendering.
- Essential back, forward, reload, and stop navigation.
- Loading and navigation state.
- Basic error and offline handling.
- Safe handling of external links and unsupported URL schemes.
- Essential privacy and security controls.
- A clear, usable Android interface consistent with the approved EXTENZA visual identity.

The browser must remain functional when all plugins are disabled or removed.

### 3.2 Explicitly plugin-provided capabilities

Do not build the following as mandatory features of the basic browser. Provide extension points so plugins can supply them:

- Tabs and tab management.
- Custom navigation layouts and controls.
- Menus, toolbars, panels, and dashboards.
- Themes and interface customisation.
- AI assistants and AI-driven features.
- Automation and workflows.
- Research, summarisation, and productivity tools.
- Cloud-connected features and synchronisation.
- Plugin marketplaces, studios, and other advanced creation/distribution tools.

A minimal native interface required to operate the browser, manage plugins, and control permissions is permitted; it must not turn the browser core into a feature-heavy application.

## 4. High-level architecture

Keep the system separated into independently testable layers:

1. **Browser Core:** Android application shell, address/search handling, rendering engine adapter, navigation, lifecycle, and essential browser security.
2. **Plugin Framework / Engine:** Provider-agnostic package admission and validation, activation, lifecycle, dependency resolution, execution coordination, updates, rollback, and removal.
3. **Plugin API / Capability Registry:** Versioned contracts through which plugins request and expose capabilities.
4. **Permission Broker:** Central authority for permission requests, user consent, enforcement, revocation, and audit records.
5. **Runtime Adapters:** Controlled execution environments for supported plugin technologies.
6. **Storage and Data Services:** Namespaced plugin data, secure secrets handling, quotas, backup/export, and migration support.
7. **Messaging and Workflow Services:** Permission-checked plugin-to-plugin communication, events, queues, and workflow orchestration.
8. **Management UI:** Plugin installation and status, permission review, enable/disable, update, diagnostics, and removal.
9. **Optional Cloud Services:** Remote execution, synchronisation, distribution, or other cloud capabilities; never a dependency for basic browsing.
10. **Plugin Installation System:** Replaceable source adapters (local ZIP, GitHub releases, and future catalogue/marketplace or other providers) that obtain candidate packages and hand them to the Plugin Framework through a stable contract. This layer does not own trust, permissions, or package admission.

Define interfaces between these layers before allowing implementation details to become tightly coupled. The browser and plugin engine must be independently testable and have clear failure boundaries.

### 4.1 Native Android application implementation model

EXTENZA will be built directly as an Android application. Do not build a separate web app first, and do not use a hybrid web-interface/native-shell architecture for the browser application.

- The Android application is the product from the first implementation milestone. Its native application structure owns lifecycle, address/search entry, essential navigation, rendering-engine integration, platform permissions, downloads, external-intent policy, and browser security.
- Use a suitable native Android UI toolkit for the browser shell and essential controls. Select the toolkit and build stack through practical compatibility, maintainability, accessibility, and device-performance evaluation.
- Keep the browser domain engine-neutral behind a rendering adapter so WebView and GeckoView can be evaluated without coupling the rest of the app to one engine.
- HTML, CSS, and JavaScript/TypeScript remain valid technologies for website content and the separately isolated plugin ecosystem where appropriate; they are not the primary browser-app UI architecture and do not imply a web-first build.
- Keep arbitrary website content, trusted application UI, and each plugin execution context strictly separated. Never expose privileged native APIs to arbitrary websites.
- Future desktop or web editions may reuse suitable domain logic and plugin contracts, but each requires its own platform shell, adapters, and security review. They are not part of the initial Android build.

This route avoids building a separate web product and later converting it. Prioritise a working, independently functioning Android browser before expanding the plugin ecosystem.

## 5. Universal plugin engine

The plugin engine is a foundational priority and must be designed before broad plugin feature development.

### 5.1 Plugin package and manifest

Define a documented, versioned package format and manifest containing, at minimum:

- Stable plugin identifier and version.
- Display name, description, publisher identity, and entry point.
- Declared runtime and supported API versions.
- Requested capabilities and permissions, with reasons.
- Dependencies and compatible version ranges.
- Required resources and declared limits.
- Data schema/version and migration metadata.
- Integrity/signature metadata.
- Compatibility declarations and lifecycle hooks.

Reject malformed, incompatible, or invalidly signed packages according to the applicable trust policy. Do not silently grant undeclared permissions.

### 5.2 Lifecycle management

Support a controlled lifecycle:

- Discover/import.
- Validate and inspect.
- Resolve dependencies and compatibility.
- Present permissions to the user.
- Install into an isolated namespace.
- Enable and initialise.
- Run, pause, and resume where supported.
- Update with migration checks.
- Roll back to a known-good version where possible.
- Disable, uninstall, and clean up plugin-owned resources.

Lifecycle transitions must be explicit, observable, and recoverable after interruption or application restart.

### 5.3 Capability-based API

Expose documented capabilities through stable, versioned APIs. Plugins should declare what they need and receive only the granted interfaces. Avoid unrestricted access to internal browser objects or application internals.

The API should support future expansion while maintaining compatibility guarantees, deprecation periods, and migration guidance.

### 5.4 Runtime strategy

Prioritise a practical, secure first runtime, while preserving an adapter architecture for future runtimes:

- **First implementation target:** JavaScript/TypeScript with HTML/CSS for plugin logic and user interfaces.
- **Future adapter targets:** WebAssembly, Python, native Android components, and controlled cloud/remote execution where justified.
- Do not promise that every language can run in every environment. Each runtime must have a defined threat model, supported capability set, resource limits, compatibility contract, and acceptance tests.
- Runtime adapters must not weaken the permission broker or sandbox boundaries.

### 5.5 Plugin communication and composition

Provide a permission-checked messaging model for plugins to communicate and compose functionality. Include:

- Explicit message contracts and schemas.
- Publisher/plugin identity on messages.
- Capability and permission checks on every protected operation.
- Event subscriptions and controlled event delivery.
- Queue limits, timeouts, cancellation, and failure handling.
- Protection against loops, message floods, and privilege escalation.
- Auditable records for security-relevant actions.

One plugin must not inherit another plugin's permissions merely by communicating with it.

## 6. Security, privacy, and permissions

Security is a release-blocking requirement, not an optional later enhancement.

### 6.1 Isolation and least privilege

- Run plugins in the strongest practical isolation supported by the selected runtime and Android platform.
- Use separate plugin namespaces for files, settings, caches, and databases.
- Enforce least privilege and deny access by default.
- Mediate access to browser data, navigation, network, device features, storage, and inter-plugin services through explicit capabilities.
- Treat plugin input, remote content, package metadata, and inter-plugin messages as untrusted.

### 6.2 Consent and revocation

- Explain permissions in understandable language and show why each is requested.
- Obtain explicit user consent before granting sensitive capabilities.
- Allow permissions to be reviewed and revoked.
- Enforce revocation at the broker/runtime boundary, not only in the UI.
- Ensure disabling or removing a plugin prevents further execution and access.

### 6.3 Package trust and supply-chain controls

- Verify package integrity and signatures where applicable.
- Establish publisher identity and trust indicators.
- Validate manifests, dependencies, and package contents.
- Provide a pathway for scanning and risk assessment without treating automated scanning as a guarantee of safety.
- Make installation source and update origin visible.
- Prevent silent replacement or downgrade to an untrusted package.

### 6.4 Data and secrets

- Keep plugin data isolated and namespaced.
- Protect credentials and secrets using Android-appropriate secure storage.
- Never expose browser credentials or sensitive user data by default.
- Define retention, deletion, export, and backup behaviour.
- Minimise telemetry; make optional data collection transparent and consent-based.

### 6.5 Runtime protections and recovery

- Apply resource, storage, network, and execution limits.
- Detect repeated crashes and prevent endless restart loops.
- Provide plugin disable/quarantine and safe recovery paths.
- Maintain security-relevant audit events without logging secrets.
- Provide an emergency mechanism to disable a faulty or harmful plugin.
- AI-generated or AI-operated plugins receive no special authority and cannot bypass permissions or user consent.

## 7. Compatibility, updates, and resilience

- Version all public plugin APIs and the package manifest.
- Define semantic compatibility rules and supported version ranges.
- Preserve backward compatibility where practical; document breaking changes and migration paths.
- Validate dependencies before installation or update.
- Stage updates so a failed update does not corrupt the last working installation.
- Support rollback where technically safe.
- Handle process death, device restart, low storage, network loss, and interrupted installation.
- Keep browser core failures isolated from plugin failures.
- Maintain clear diagnostics and actionable error messages.

## 8. Browser integration

The plugin engine must integrate with the browser through explicit, narrow interfaces. It must not require the browser to expose unrestricted internal state.

Plugins may, subject to permissions and supported APIs, contribute browser controls, navigation experiences, panels, themes, workflows, and other features. The browser must retain a minimal usable fallback interface if plugins fail, conflict, or are all disabled.

The rendering engine should sit behind an adapter boundary where practical, allowing future evaluation or replacement without entangling it with plugin APIs.

## 9. Local, cloud, and hybrid execution

- **Local-first:** Core browsing and the first plugin runtime should work locally.
- **Cloud optional:** Cloud execution or services may extend capabilities but must not be required for basic browsing.
- **Hybrid by design:** Where a plugin uses both local and remote components, clearly identify which data leaves the device and obtain any required consent.
- Define authentication, transport security, service availability, data handling, and failure behaviour before enabling remote execution.
- Do not make paid infrastructure or a mandatory subscription a prerequisite for the initial browser foundation.

## 10. User experience and accessibility

- Follow the approved premium dark visual direction and EXTENZA identity.
- Keep the initial browser interface intentionally simple and fast.
- Make search/address input and essential navigation obvious.
- Make plugin state, permissions, compatibility, and errors understandable.
- Support Android accessibility services, scalable text, adequate contrast, and accessible touch targets.
- Avoid blocking the browser while plugins initialise or perform background work.
- Ensure plugin UI contributions cannot impersonate system/security prompts or conceal permission decisions.

## 11. Developer experience and future creation tools

Design the plugin platform so future developer tools can be added without changing its security model. Later capabilities may include:

- Plugin templates and documented SDKs.
- Local development, testing, packaging, signing, and diagnostics.
- Visual plugin creation tools.
- AI-assisted plugin generation and repair, always subject to review, testing, permissions, and user approval.
- Plugin catalogue/marketplace and publisher workflows.
- Cloud-assisted build or execution services.

These are later roadmap capabilities, not prerequisites for the first independently functioning browser release.

## 12. Development roadmap and stage gates

### Phase 0 — Specification and architecture freeze
- Finalise browser-core boundaries and plugin-first scope.
- Specify package manifest, capability model, permission broker, runtime adapter contract, and threat model.
- Define API versioning, lifecycle, compatibility, and test strategy.
- Record unresolved decisions explicitly.
- **Exit gate:** Reviewed specifications, architecture diagrams, threat model, and measurable acceptance criteria exist.

### Phase 1 — Independent Android browser foundation
- Create the Android project and minimal application shell.
- Implement search/address input, navigation, rendering, loading/error states, and essential security.
- Establish the rendering adapter boundary.
- Verify the browser works with no plugins installed.
- **Exit gate:** Browser core passes its standalone functional and security checks.

### Phase 2 — Universal plugin engine foundation
- Implement manifest parsing and package validation.
- Implement plugin registry, lifecycle, dependency checks, and isolated storage.
- Implement the first JavaScript/TypeScript runtime adapter.
- Implement capability registry and permission broker.
- Add enable/disable, uninstall, diagnostics, and recovery.
- **Exit gate:** A sample plugin can be installed, permissioned, run, disabled, updated, and removed without compromising browser operation.

### Phase 3 — Browser/plugin integration
- Connect plugins through narrow, versioned browser APIs.
- Add permission-checked UI contributions and plugin messaging.
- Verify plugin crashes and incompatibilities do not take down core browsing.
- **Exit gate:** Independent browser and plugin engine operate together with isolation and recovery demonstrated.

### Phase 4 — Plugin developer foundation
- Publish API and package documentation.
- Add templates, sample plugins, validation tools, and local developer workflow.
- Add automated compatibility and security checks.
- **Exit gate:** An external developer can build, validate, install, and debug a plugin using documented tools.

### Phase 5 — Advanced runtimes and composition
- Evaluate and add further runtime adapters only when their security and maintenance costs are justified.
- Expand messaging, events, queues, and workflow composition.
- **Exit gate:** Each added runtime/capability has a documented threat model and passes its own acceptance suite.

### Phase 6 — Creation, cloud, and distribution ecosystem
- Consider visual Plugin Studio, AI-assisted creation, cloud/hybrid capabilities, catalogue/marketplace, and publisher systems.
- Keep each capability optional and independently deployable.
- **Exit gate:** Privacy, security, operational, moderation, support, and cost controls are demonstrated before public availability.

## 13. Testing and acceptance criteria

The following are minimum acceptance conditions. Each must have repeatable test evidence before the corresponding stage is declared complete.

1. The browser launches and operates without any plugin installed.
2. Search and direct URL navigation work correctly.
3. Webpages render and essential navigation controls behave correctly.
4. Invalid URLs, unsupported schemes, offline conditions, and navigation failures are handled safely.
5. A valid plugin package can be discovered and validated.
6. Invalid, malformed, incompatible, or tampered packages are rejected.
7. A plugin cannot access a protected capability without a grant.
8. Permission requests are understandable, explicit, and recorded.
9. Revoking a permission prevents subsequent protected access.
10. Plugin storage is isolated from other plugins and browser-private data.
11. A plugin can be enabled, disabled, and uninstalled without breaking core browsing.
12. A plugin crash or hang is contained and recoverable.
13. Dependency and API-version incompatibilities are detected before activation.
14. Updates and migrations fail safely, preserving a recoverable working state.
15. Plugin-to-plugin communication is authenticated, schema-checked, permission-checked, and resource-limited.
16. Runtime resource limits and failure handling are enforced.
17. Security-relevant events are auditable without exposing secrets.
18. The browser remains usable when a plugin is disabled, unavailable, or incompatible.
19. Accessibility and interface checks pass for the supported Android baseline.
20. Local core operation does not depend on cloud availability.
21. Optional remote features disclose relevant data flows and fail safely when offline.
22. Automated tests cover critical browser, package, lifecycle, permission, isolation, update, and recovery paths.
23. Release builds are reproducible and versioned, with documented signing and distribution procedures.
24. No release-blocking security or data-loss defect remains open.

## 14. Definition of done

A feature or phase is complete only when:

- Its scope and behaviour are documented.
- Its interfaces and permission requirements are specified.
- Implementation is present in the intended repository branch.
- Automated and relevant manual tests have been executed.
- Results and failures are recorded accurately.
- Security, privacy, accessibility, compatibility, and recovery impacts are assessed.
- Acceptance criteria are met with evidence.
- Documentation and decision records are updated.
- The result is verified from the repository after saving.

A planned feature, generated code, successful build, or passing isolated test is not by itself proof that the entire product or phase is complete.

## 15. Governance and change control

- This plan is the authoritative baseline until the user explicitly approves a revision.
- Preserve the minimal independent browser and plugin-first architecture unless the user changes that direction.
- Routine technical implementation choices may be made in service of the approved scope; material scope changes and new product commitments require user approval.
- Never silently add paid services, mandatory accounts, subscriptions, public release, or external commitments.
- Record decisions with date, rationale, affected sections, status, and evidence.
- Keep implementation progress, blockers, test results, and approvals traceable to exact repository paths, branches, and commits.
- Never claim a change is saved or verified until it has been read back from GitHub.

## 16. Initial implementation priority

The first practical build sequence is:

1. Freeze and review the hybrid architecture and security specifications.
2. Build and iterate the interface using HTML/CSS/JavaScript, while keeping a native Android shell as the product host.
3. Build the smallest useful standalone Android browser surface with address/search, HTTP(S) rendering, essential navigation, safe scheme/TLS policy, and renderer recovery.
4. Build the independent plugin engine and first secure runtime; do not confuse web UI prototyping with a secure plugin runtime.
5. Connect plugins to browser capabilities through versioned, permission-checked APIs, keeping arbitrary website content outside the privileged boundary.
6. Prove isolation, permissions, failure containment, and recovery.
7. Only then expand developer tooling and advanced plugin capabilities.

This sequence preserves the approved vision while reducing the risk of building a large feature set on an unproven foundation.

## 17. Replaceable plugin installation architecture

### 17.1 Architectural rule

Keep the **Plugin Framework** independent from the **Plugin Installation System**. Connect them through a small, stable, versioned interface. Plugins and the framework must not depend on a particular download provider or installation UI. A future installer can be added, replaced, or removed without changing plugin packages or the framework's security model.

### 17.2 Planned installation sources

Plan for these interchangeable sources/adapters:

- **Local ZIP import:** user-selected package files.
- **GitHub releases:** release assets and supported direct package links.
- **Catalogue/marketplace:** a future browsable source and distribution catalogue.
- **Other distribution providers:** compatible hosting, cloud-storage, or repository services added later through adapters.

The list describes planned extensibility, not a requirement to implement every source now. Keep manual installation and explicit user control as the initial operating model. Do not introduce automatic updates or silent installation as part of this decision.

### 17.3 Version 1 user workflow

The first user-facing installer is a simple GitHub link flow built into the EXTENZA browser app's Plugin Manager, not bundled inside plugins. The intended interaction is **Paste link → Go → Install**:

1. The user pastes a public GitHub repository or release URL.
2. **Go** resolves the latest published release (or the explicitly linked tag/direct asset), downloads its ZIP, and checks package structure, compatibility, and signature state. It then presents the package and publisher details before installation.
3. **Install** submits the staged package to the shared framework admission path. A new publisher key or requested capabilities still require explicit user review; installation never silently trusts a publisher or grants access.
4. On success, the plugin appears in Plugin Manager and remains disabled until the user enables it.

The first version supports public GitHub releases containing a suitable signed EXTENZA plugin ZIP. Private repositories, arbitrary source-code repositories without a release ZIP, automatic updates, and marketplace browsing are not implied. The GitHub source adapter must remain replaceable and must not own security decisions.

### 17.4 Security ownership and handoff

Installation-source adapters are responsible only for obtaining a candidate package and handing it to the framework through the agreed interface. The framework remains the sole authority for package admission and installation, including archive/path/size checks, manifest and compatibility validation, integrity and signature verification, publisher trust review, permission consent, safe staging/registration, and disabled-by-default installation. No source adapter may grant trust, permissions, or bypass framework checks.

### 17.5 Practical implementation sequence

1. Define the minimal package handoff/admission contract before implementation details become coupled.
2. Implement the framework-owned admission path and core package/security rules.
3. Deliver the simple GitHub **Paste link → Go → Install** workflow in Plugin Manager, reusing the existing release downloader and common admission gate.
4. Adapt and verify local ZIP import through the same admission path; avoid rewriting working functionality unnecessarily.
5. Add a marketplace/catalogue and other providers only when justified, using the same interface.

This sequence is simpler and safer than building a complete standalone installer before the framework admission API exists. The interface can be specified first, but the installer should remain a thin adapter around the framework rather than duplicating framework responsibilities.

### 17.6 Acceptance criteria

- The framework can admit a package without knowing which source supplied it.
- Local ZIP and GitHub sources use the same validation, signature, trust, and permission gates.
- Adding or replacing a source adapter requires no plugin package-format change and no weakening of framework security.
- Failed, interrupted, malformed, incompatible, or untrusted packages are rejected safely and leave existing installed plugins intact.
- Marketplace and additional providers remain future optional capabilities, with no paid service or public release implied.

