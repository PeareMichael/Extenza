# EXTENZA — Master Development Plan
**Version:** 2.3  
**Status:** Authoritative master plan  
**Repository:** `PeareMichael/Extenza`  
**Branch:** `main`  
**Last updated:** 2026-12-23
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
2. **Plugin Engine:** Discovery, installation, validation, activation, lifecycle, dependency resolution, execution coordination, updates, rollback, and removal.
3. **Plugin API / Capability Registry:** Versioned contracts through which plugins request and expose capabilities.
4. **Permission Broker:** Central authority for permission requests, user consent, enforcement, revocation, and audit records.
5. **Runtime Adapters:** Controlled execution environments for supported plugin technologies.
6. **Storage and Data Services:** Namespaced plugin data, secure secrets handling, quotas, backup/export, and migration support.
7. **Messaging and Workflow Services:** Permission-checked plugin-to-plugin communication, events, queues, and workflow orchestration.
8. **Management UI:** Plugin installation and status, permission review, enable/disable, update, diagnostics, and removal.
9. **Optional Cloud Services:** Remote execution, synchronisation, distribution, or other cloud capabilities; never a dependency for basic browsing.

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

The detailed, task-level execution sequence is maintained in [docs/EXTENZA_COMPLETION_ROADMAP.md](EXTENZA_COMPLETION_ROADMAP.md). That roadmap reorganises delivery into five measurable phases without changing approved product direction or the architecture defined in this document.

### Phase 1 — First usable personal-use APK
- Deliver a working Android browser APK for the owner's personal use.
- Verify minimum independent browsing and essential navigation on the target device.
- Integrate the agreed installer path, explicit package trust/acceptance and permission review.
- Install, enable and run the basic Admin Diagnostics plugin in the isolated runtime.
- Display its real diagnostic report through a host-owned interface accessible from the browser experience.
- Complete end-to-end device acceptance and the approved user-controlled APK signing/handoff.
- **Exit gate:** the owner installs and uses the personal APK; browsing works; Admin Diagnostics installs, runs, displays truthful results, stops/restarts and uninstalls cleanly.

### Phase 2 — Complete and harden the core browser
- Finish the agreed minimal browser behaviour, security, error/offline handling, downloads, accessibility and device stability.
- Preserve the independently usable browser when plugins are absent or fail.
- **Exit gate:** standalone browser acceptance passes on the supported Android baseline.

### Phase 3 — Complete plugin foundation and reusable template
- Reconcile and complete the installer/package contract, permissions, runtime, lifecycle, UI integration, recovery and plugin management.
- Finish the reusable developer template, tests and documentation.
- Validate the contract with Admin Diagnostics and a second independent sample plugin.
- **Exit gate:** both samples can be built, validated, installed, permissioned, run, stopped, recovered and removed without affecting browsing.

### Phase 4 — Developer experience and controlled distribution
- Add developer tooling, validation/test workflow, documentation, import/export, controlled release/update checks and later catalogue/discovery controls.
- **Exit gate:** an independent developer can follow the documented workflow end to end without bypassing trust or permission controls.

### Phase 5 — Advanced plugin ecosystem
- Consider visual Plugin Studio, advanced security analysis, controlled inter-plugin composition, additional runtimes, optional AI/cloud capabilities and mature marketplace operations.
- **Exit gate:** each advanced capability has its own security, privacy, compatibility, resource and operational acceptance evidence.

Phases are sequential delivery gates, not a requirement to redo already implemented work. Existing implementation must be revalidated against the current phase acceptance criteria. Phase 1 is the immediate priority; Phase 5 is not a prerequisite for a useful personal browser.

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
