# EXTENZA — Decision Log

Record material project decisions here. The master plan remains authoritative; this log captures dated decisions and their rationale.

## 2026-12-23 — Approve EXTENZA product direction

- **Decision:** EXTENZA is a complete, plugin-powered browser platform, Android-first, with a modern, polished, simple experience and the previously approved DNA/electric-blue/cyan/purple premium-dark identity.
- **Architecture:** Core browsing and local plugins work locally; cloud is optional. Evaluate browser rendering engines before selection. Enhanced tabs and custom navigation are plugins, while essential core navigation remains available as a safe fallback.
- **Ecosystem:** User-created and third-party plugins; JavaScript/TypeScript first; controlled inter-plugin APIs; manual installation initially; catalogue later; optional AI plugins; advanced safeguarded automation; future visual Plugin Studio, SDK, and AI-assisted creation.
- **Privacy and accounts:** Privacy-first/minimal collection. Core browsing requires no account. Optional accounts and sync may be considered later.
- **Deferred:** Monetisation and open-source/publication decisions remain open. Additional runtimes and non-Android platforms are future evaluations, not initial build targets.
- **Delegation:** Routine technical, architectural, sequencing, implementation, testing, documentation, and repair decisions are delegated within scope. Approval gates remain for spending, credentials/security-sensitive access, legal commitments, public release/deployment, destructive or materially irreversible actions, major scope changes, and significant unresolved security risks.
- **Rationale:** Establish a complete long-term platform direction while protecting a small, independent, secure browser foundation and avoiding premature commitments.
- **Authoritative detail:** docs/APPROVED_PRODUCT_DECISIONS.md.
- **Status:** Approved by the product owner.

## 2026-12-23 — Establish autonomous development workflow

- **Decision:** Use an evidence-led, highly automated development workflow with delegated routine technical decisions.
- **Rationale:** Reduce repeated user input while preserving traceability, quality, and control over consequential actions.
- **Approved scope:** Repository inspection, planning, routine technical choices, documentation, in-scope implementation, testing, safe repair, and progress reporting.
- **Approval gates:** Spending, credentials/security-sensitive access, legal commitments, public release/deployment, destructive or materially irreversible actions, material scope changes, and significant unresolved security risks.
- **Automation approach:** Establish repository records first; configure CI only after the actual Android stack and build commands are selected; treat scheduled CI as distinct from an always-running autonomous coding agent.
- **Status:** Operating baseline recorded in docs/AUTONOMOUS_DEVELOPMENT_WORKFLOW.md.

## 2026-12-23 — Establish initial engineering architecture baseline

- **Decision:** Adopt a layered Android architecture with an engine-neutral browser domain, rendering adapter, isolated plugin lifecycle/runtime, versioned capability registry, central permission broker, namespaced plugin data, validated messaging, and safe recovery mode.
- **Rationale:** Preserve an independently functioning minimal browser while enabling a secure, extensible plugin platform without exposing privileged browser internals.
- **Engine evaluation:** Prototype Android System WebView first for minimum footprint; retain GeckoView as the browser-oriented alternative if WebView fails required compatibility, control, or security acceptance tests. Do not build a custom Chromium fork for the initial release.
- **Status:** Initial specification recorded in docs/ENGINEERING_ARCHITECTURE_SPECIFICATION.md. This is an engineering baseline, not proof of implementation or final engine selection.

## 2026-12-23 — Establish plugin threat model and API contract baseline

- **Decision:** Treat all website content and plugin code as untrusted. Keep privileged native APIs out of the open-web browsing context. Bind plugin identity to a native runtime instance, mediate every protected operation through a fail-closed permission broker, deny capabilities by default, isolate plugin data, require renewed consent for broader update permissions, and preserve core browsing through plugin faults.
- **Rationale:** Reduce risks from malicious websites/plugins, bridge abuse, privilege escalation, cross-plugin access, package tampering, replay, resource exhaustion, and interrupted updates.
- **Implementation constraint:** A WebView-based plugin UI is not automatically a secure sandbox. Do not enable third-party plugin execution until the selected runtime isolation boundary and broker have passed their security tests.
- **Initial capability scope:** Prototype only read-only navigation metadata and plugin-owned storage. Defer network and sensitive device capabilities until separately justified and tested.
- **Status:** Design baseline recorded in docs/PLUGIN_SECURITY_THREAT_MODEL_AND_API_CONTRACT.md. No security tests have yet run; signature/publisher trust policy and runtime implementation remain open.

## 2026-12-23 — Approve hybrid web-technology interface and native Android browser shell

- **Decision:** Build EXTENZA using a hybrid architecture: HTML/CSS/JavaScript/TypeScript for the interface and suitable plugin UI components, hosted by a real Android browser application that owns browser navigation, rendering-engine integration, platform lifecycle, security policy, and permission enforcement.
- **Browser behaviour:** Users can enter search terms or website addresses in EXTENZA and load arbitrary supported HTTP(S) websites inside its own Android app. A normal website opened in Chrome or another browser is not a substitute for the browser product.
- **Plugin compatibility:** Plugins remain supported. They are separately packaged and run in an isolated runtime, communicating with host capabilities through versioned, permission-checked APIs. They are not injected into arbitrary website contexts and do not gain unrestricted access to web pages or native services.
- **Prototype allowance:** A web/PWA prototype may accelerate interface design, but it does not prove browser-engine behaviour, native security, plugin isolation, or Android product completion.
- **Rationale:** Improve development speed and future interface reuse without sacrificing real browser functionality, plugin independence, or the approved security model.
- **Status:** Approved by the product owner; implementation and validation pending.

## 2026-12-23 — Supersede hybrid route; build the Android app directly

- **Decision:** Build EXTENZA directly as an Android application. Do not build a separate web app first and do not use a hybrid web-interface/native-shell architecture for the browser.
- **Implementation direction:** Use a native Android UI for the browser shell and essential controls. Keep the browser engine behind an adapter. HTML/CSS/JavaScript/TypeScript remain available for web content and the isolated plugin ecosystem where appropriate; this does not make the app hybrid or web-first.
- **Future platforms:** Desktop and web editions may be considered later, with their own platform shells and security review. They are not initial targets.
- **Rationale:** The immediate objective is the actual Android browser. Building a separate web app first would introduce conversion and integration work without delivering the required Android browser sooner.
- **Supersedes:** The earlier 2026-12-23 hybrid-interface/native-shell decision in this log. That earlier entry is retained as audit history but is no longer current or approved.
- **Status:** Current approved implementation direction; implementation and validation pending.


## 2026-12-24 — Establish five-phase EXTENZA completion roadmap

- **Decision:** Organise remaining EXTENZA delivery into five measurable phases, with Phase 1/Milestone M1 delivering a working personal-use Android APK that can install, enable and run the basic Admin Diagnostics plugin and display real results inside the EXTENZA browser experience.
- **Phases:** (1) first usable personal APK; (2) complete and harden core browser; (3) complete plugin foundation and reusable template; (4) developer experience and controlled distribution; (5) advanced plugin ecosystem.
- **Rationale:** Prioritise a real usable deliverable, make progress measurable, reuse existing implementation, and defer advanced ecosystem work until the foundations are proven.
- **Constraints preserved:** Android-first native browser; minimal independent core; explicit plugin trust and permission review; no debug APK handoff; retained user-controlled APK signing identity; explicit approval before signing, changing signing arrangements, or publishing.
- **Authority:** Detailed tasks, dependencies, statuses and acceptance tests are in [docs/EXTENZA_COMPLETION_ROADMAP.md](EXTENZA_COMPLETION_ROADMAP.md). This changes delivery sequencing, not approved product scope.
- **Status:** Saved and read back successfully on `roadmap/five-phase-first-apk`; verified commit is recorded in the continuation checkpoint.
