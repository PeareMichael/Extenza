# EXTENZA — Five-Phase Completion Roadmap

**Status:** Active execution roadmap, created from the repository audit on 2026-12-24  
**Repository:** `PeareMichael/Extenza`  
**Baseline branch:** `main` at `d9f3a0ef02f5cd50690bdeeb8bbc808a94cc3660`  
**Roadmap branch:** `roadmap/five-phase-first-apk`  
**Product scope:** Personal-use Android browser first; extensible plugin platform; advanced ecosystem later.

> This roadmap reorganises delivery work; it does not replace or silently change approved product decisions, security rules, or the long-term architecture. It is the execution companion to the Master Development Plan. Phase 1 is deliberately the first usable personal APK, not a long preliminary architecture phase.

## 1. Product outcome and priority

**First delivery goal:** provide the owner with a complete, installable personal-use EXTENZA Android APK that can browse the web and install, enable, run, and display real results from the basic Admin Diagnostics plugin.

The first deliverable is not considered complete merely because source compiles, unit tests pass, or an APK is assembled. It must pass the end-to-end acceptance checks in Section 4 on the target Android device.

### Non-negotiable delivery constraints

- Android is the first and only initial app platform. Do not build a separate web app or hybrid browser shell.
- Keep core browsing independently usable with plugins disabled or removed.
- Preserve the approved premium dark/cyan visual identity and existing working behaviour.
- The initial browser stays deliberately minimal; enhanced tabs, custom navigation, AI, automation, marketplace and other advanced features remain plugin/roadmap capabilities.
- Use the user's retained, user-controlled APK signing identity for the personal-use deliverable. Do not generate or substitute a disposable key. Never request the private key or passwords in chat or commit them.
- Obtain explicit approval before each APK signing operation and before any change to the signing-key arrangement.
- Do not hand over debug APKs. CI may run tests, compilation and lint, but must not publish APK artifacts contrary to the approved product decision.
- No public release, store submission, paid service, or external commitment without explicit approval.
- Unsigned personal-use plugin admission, if retained, must be a separate, clearly labelled explicit acceptance path. Never describe an unsigned publisher as cryptographically verified. Signed third-party packages retain signature and publisher-trust verification.
- No feature is marked complete without test evidence and repository read-back.

## 2. Five phases at a glance

| Phase | Outcome | Exit milestone |
|---|---|---|
| 1. First usable APK | Working personal browser + installable/runnable Admin Diagnostics | Owner installs and uses the signed personal APK; diagnostics produces real results |
| 2. Browser completion | Finish and harden the agreed core browser experience | Standalone browser acceptance suite passes |
| 3. Plugin foundation and template | Reliable reusable plugin platform and completed starter template | Independent sample plugin builds, installs, runs, recovers and uninstalls |
| 4. Developer and distribution tools | Easier plugin creation, testing, packaging and controlled distribution | A developer can follow documented workflow end to end |
| 5. Advanced ecosystem | Optional advanced platform capabilities | Each advanced capability has its own security, compatibility and operational gate |

Phases are sequential gates, but work already implemented may be reused. Do not redo completed work; verify it against the current acceptance criteria first.

## 3. Phase plans, sections and tasks

# Phase 1 — First usable personal-use APK

**Priority:** Immediate  
**Primary milestone:** M1 — Working EXTENZA APK with basic Admin Diagnostics  
**Definition:** The owner can install and use EXTENZA on the target Android handset, install the diagnostics plugin through the agreed installer route, approve its permissions, run it, and see a real diagnostic report in EXTENZA.

### Section 1A — Establish a trustworthy source baseline

- [ ] Reconcile `main`, the current diagnostics test branch, and the two open draft installer pull requests. Identify which changes are unique, overlapping, stale, or conflicting.
- [ ] Keep `main` unchanged while the installer branches are reviewed; do not merge draft pull requests just to make the roadmap appear complete.
- [ ] Select one supported personal-use install route for the first delivery: GitHub release package, direct repository package, or local package import. Prefer the simplest reliable route that is actually implemented and tested.
- [ ] Ensure every route hands the package to the same validator, compatibility checks, trust/unsigned acceptance policy, and permission review.
- [ ] Reconcile documentation that currently disagrees about signed-only versus explicitly accepted unsigned personal-use packages.
- [ ] Confirm the Admin Diagnostics release asset and source revision match the package being tested; the v0.1.0 release ZIP exists, but its existence alone does not prove installation works.

**Acceptance:** one documented installer path is selected; all relevant code is on the intended development branch; no draft branch or release is assumed integrated without verification.

### Section 1B — Reproducible Android build and CI policy

- [x] Gradle Wrapper and distribution checksum are present in the audited main tree.
- [ ] Keep CI reproducible and use the checked-in wrapper.
- [ ] Align CI with the approved no-debug-artifact policy: run source tests, release Java compilation and lint; do not assemble/upload debug APK artifacts as deliverables.
- [ ] Confirm the application ID, version, min/target SDK, manifest permissions and release build configuration.
- [ ] Confirm the build does not require secrets for ordinary source validation.
- [ ] Document the exact local release-build command without exposing signing secrets.

**Acceptance:** CI proves source tests, release compilation and release lint pass, while producing no APK handoff artifact.

### Section 1C — Minimum independent browser

Verify and fix only what is required for safe, usable first delivery:

- [ ] Search/address input and URL resolution.
- [ ] HTTP and HTTPS page loading.
- [ ] Back, forward, reload and stop controls.
- [ ] Loading state, navigation errors and offline handling.
- [ ] TLS certificate failures are rejected safely.
- [ ] Unsupported URL schemes and external intents are handled safely.
- [ ] Downloads behave correctly and do not expose arbitrary local files.
- [ ] WebView safe defaults, mixed-content policy, Safe Browsing and renderer recovery are verified on device.
- [ ] Essential accessibility, touch targets, layout and system-bar insets are checked.
- [ ] Browser remains usable if the plugin runtime fails, is disabled or is unavailable.

**Acceptance:** ordinary browsing and essential navigation work on the target handset without any plugin installed.

### Section 1D — Minimum plugin install and trust journey

- [ ] Installer accepts the chosen supported GitHub/release/package input.
- [ ] Correct package is selected; malformed, tampered, ambiguous or incompatible packages are rejected with actionable errors.
- [ ] Plugin identity, version, compatibility and requested capabilities are shown before admission.
- [ ] Signed publisher verification is accurate; if an unsigned personal-use path is used, it requires a distinct explicit warning and acceptance.
- [ ] New installs remain disabled until the owner explicitly enables them.
- [ ] Capability grants are explicit, persisted, enforced at call time and revocable.
- [ ] Installation interruption/failure leaves no partial active plugin and does not damage existing data.
- [ ] Duplicate IDs, downgrade/replacement and conflicting versions are handled safely.

**Acceptance:** Admin Diagnostics installs through the chosen path, is clearly identified, remains disabled until enabled, and receives only the approved capability.

### Section 1E — Runtime and diagnostics execution

- [ ] Confirm JavaScriptSandbox support and required features on the target Android version/device.
- [ ] Verify the host bridge is available to the plugin and unavailable to ordinary websites.
- [ ] Verify lifecycle start/stop, capability request/response, timeout and failure handling.
- [ ] Verify the permission broker authorises every protected call and rejects missing/revoked grants.
- [ ] Verify runtime failure cannot crash or disable core browsing.
- [ ] Verify the four Admin Diagnostics checks report truthful results: host bridge, plugin identity, lifecycle and requested capability scope.
- [ ] Do not claim to measure the exact host API version while the host does not expose it; report that limitation honestly.
- [ ] Replace the current Plugin-Manager-context-only AlertDialog presentation with a simple host-owned diagnostics surface reachable from the browser experience. Keep content bounded plain text or approved native UI; do not inject plugin HTML or privileged JavaScript into the open-web page.
- [ ] Make it possible to reopen the diagnostics report after the first display, or clearly document the first milestone's simple invocation model.

**Acceptance:** after enabling Admin Diagnostics, the owner can open/use its interface from EXTENZA and see real, correctly attributed diagnostic results. A dialog visible only while the Plugin Manager Activity is active is not sufficient if it cannot be accessed from the browser experience.

### Section 1F — Device validation and personal APK handoff

- [ ] Run browser-only smoke tests on the target Samsung Galaxy A14 4G / Android 15 device.
- [ ] Run the complete install → trust/unsigned acceptance → permission review → enable → run → display report → stop → restart → uninstall sequence.
- [ ] Test force-close/relaunch and a normal device restart.
- [ ] Record device model, Android version, WebView provider/version, test date, exact app commit and plugin version.
- [ ] Fix release-blocking defects and repeat the affected tests.
- [ ] Confirm the user's retained signing identity is available under the user's control. Do not ask for or receive the key material in chat.
- [ ] Obtain explicit approval immediately before the signing operation; sign locally/through the approved secure process.
- [ ] Verify APK signature, certificate continuity, package identity, version and SHA-256.
- [ ] Deliver only the complete personal-use APK; no debug APK.

**Phase 1 exit gate — M1:** the signed personal-use APK installs and launches on the target device; basic browsing works; Admin Diagnostics installs through the chosen route, receives explicit permission, runs in the sandbox, displays its real report within EXTENZA, stops/restarts cleanly, and uninstalls without damaging the browser. All evidence is recorded. Any missing device or signing approval is an explicit blocker, not a passed test.

## Phase 2 — Complete and harden the core browser

**Milestone M2:** standalone browser acceptance passes and the browser remains useful without plugins.

- [ ] Audit the agreed minimal browser scope against the master plan; do not add feature-heavy extras.
- [ ] Finish navigation, loading, stop, error, offline and renderer recovery behaviour.
- [ ] Finish safe download handling and file/content URI restrictions.
- [ ] Complete privacy/security settings that are required for the core browser.
- [ ] Complete URL parsing, scheme validation and insecure-HTTP visibility.
- [ ] Verify data persistence and restore behaviour for core browser state.
- [ ] Complete accessibility, screen sizing, touch target and orientation checks.
- [ ] Measure startup, page-load responsiveness, memory use and stability on the target handset.
- [ ] Verify the app behaves correctly with plugins absent, disabled, quarantined or incompatible.
- [ ] Fix only defects that affect the agreed core browser scope.

**Phase 2 exit gate:** repeatable standalone browser functional, security, accessibility and stability tests pass on the target Android baseline. No plugin is required for core browsing.

## Phase 3 — Complete the plugin system and reusable template

**Milestone M3:** the plugin foundation is documented, tested and reusable beyond Admin Diagnostics.

### Installer and package contract
- [ ] One manifest schema, package layout, identity/version rules and API compatibility policy.
- [ ] One provider-agnostic package admission pipeline; GitHub remains the first source adapter.
- [ ] Clear download, inspect, trust, permission, install and result states.
- [ ] Safe duplicate, downgrade, replacement, rollback and interrupted-install handling.

### Security, permissions and runtime
- [ ] Finish permission grant, denial, revocation and re-consent on permission expansion.
- [ ] Verify signed and explicitly accepted unsigned personal-use trust states remain distinct.
- [ ] Verify runtime isolation, resource limits, timeouts, lifecycle and crash containment.
- [ ] Ensure website JavaScript cannot call plugin host capabilities.
- [ ] Verify plugin data namespace isolation and uninstall cleanup.
- [ ] Verify updates preserve data safely and can roll back.

### Browser integration and management
- [ ] Consistent host-owned plugin UI contribution contract.
- [ ] Install, enable, disable, start, stop, restart, update and uninstall.
- [ ] Clear plugin status and actionable errors.
- [ ] Ensure queued plugin UI/actions are suppressed after stop, revocation or uninstall.

### Official reusable plugin template
- [ ] Minimal source and manifest structure.
- [ ] Working entry point and lifecycle hooks.
- [ ] Capability declaration and safe permission request examples.
- [ ] Host-rendered panel example.
- [ ] Error handling, bounded results and privacy guidance.
- [ ] Unit tests, package validation and reproducible packaging.
- [ ] Developer README and compatibility guidance.
- [ ] Build a second independent sample plugin to prove the contract is not hard-coded for Admin Diagnostics.

**Phase 3 exit gate:** two distinct sample plugins can be built from the documented template, validated, installed, permissioned, run, stopped, recovered and removed without affecting browsing.

## Phase 4 — Developer experience and controlled distribution

**Milestone M4:** a developer can create, test, package and distribute a plugin through documented, repeatable steps.

- [ ] Local plugin development/test harness.
- [ ] Template generator or starter repository workflow.
- [ ] Manifest and package validator usable before installation.
- [ ] Clear API reference, examples and troubleshooting guide.
- [ ] Version compatibility and deprecation process.
- [ ] Import/export of plugin packages and permitted plugin data.
- [ ] Controlled release and update-check workflow.
- [ ] Plugin catalogue/discovery only after security and moderation requirements are defined.
- [ ] Publisher/source metadata and package provenance display.
- [ ] No silent updates; updates that add capabilities require renewed user consent.

**Phase 4 exit gate:** a developer unfamiliar with EXTENZA can follow the documentation to create, validate, test, package and install a sample plugin; distribution does not bypass trust or permission checks.

## Phase 5 — Advanced plugin ecosystem

**Milestone M5:** optional advanced capabilities are delivered only when their value, safety and maintenance burden are justified.

- [ ] Visual plugin builder / Plugin Studio.
- [ ] Advanced security and package behaviour analysis.
- [ ] Permission-checked plugin-to-plugin messaging and event composition.
- [ ] Advanced backup, restore and migration.
- [ ] Additional runtime adapters (for example WebAssembly or Python) only after separate threat-model and support evaluation.
- [ ] Optional AI-assisted plugin authoring.
- [ ] Optional cloud/hybrid features with explicit data-flow disclosure and consent.
- [ ] Mature marketplace/catalogue controls, publisher governance and abuse reporting.
- [ ] Performance, resource and compatibility optimisation at ecosystem scale.

**Phase 5 exit gate:** each advanced feature has its own scope, security review, privacy assessment, compatibility tests, resource limits and operational plan. Phase 5 is not a prerequisite for a useful personal browser.

## 4. Milestone 1 end-to-end acceptance checklist

All items below must pass on the target device. CI success alone cannot satisfy these checks.

1. Install the personal-use APK and launch EXTENZA.
2. Search for and open a website over HTTPS.
3. Navigate back, forward, reload and stop.
4. Confirm TLS failures and unsupported schemes are handled safely.
5. Open Plugins and install Admin Diagnostics through the selected supported package route.
6. Inspect package identity and requested capability.
7. Explicitly accept the package trust state and grant only the requested panel capability.
8. Enable and start the plugin.
9. Open the diagnostics interface from the EXTENZA browser experience.
10. See the four checks with truthful pass/warning/fail states and plugin attribution.
11. Confirm the host bridge is not exposed to normal web pages.
12. Stop and restart the plugin; verify the browser remains responsive.
13. Force-close/reopen EXTENZA and verify expected plugin state/recovery.
14. Uninstall the plugin and verify its grants/data are cleaned up without affecting browsing.
15. Verify APK signature and certificate continuity using the retained user-controlled signing identity.
16. Record commit, build, APK digest, device details, plugin release/tag and test evidence.

## 5. Progress model and governance

Every task uses one status only:

- **Not started** — no implementation work verified.
- **In progress** — implementation underway.
- **Implemented, unverified** — code exists, but required tests have not passed.
- **Verified** — acceptance evidence exists for the stated environment.
- **Blocked** — a dependency, missing evidence, user approval or genuine technical issue prevents progress.
- **Deferred** — deliberately assigned to a later phase.

Each task record should contain: task ID, phase/section, scope, dependencies, acceptance test, implementation branch/commit, test evidence, status and next action.

A phase is complete only when every required task is verified or explicitly accepted as not applicable, its exit gate passes, documentation is read back from GitHub, and no release-blocking defect remains.

Routine technical decisions are delegated within the approved scope. Stop for explicit approval before signing, changing signing arrangements, publishing/releasing, spending, handling credentials, destructive actions, material scope changes or accepting a significant unresolved security risk.

## 6. Audited baseline and known gaps (2026-12-24)

### Confirmed repository facts
- Stable `main` at audit start: `d9f3a0ef02f5cd50690bdeeb8bbc808a94cc3660`.
- Existing native browser source includes address/search, HTTP(S) rendering, essential navigation, TLS rejection, safe WebView defaults, renderer recovery and HTTP(S) downloads.
- BrowserEngine and WebViewBrowserEngine exist; Gradle Wrapper and distribution checksum are present.
- Plugin source includes package validation, publisher trust/signature code, permission broker, isolated AndroidX JavaScriptSandbox runtime, lifecycle state, plugin-scoped storage and host capability handlers.
- Main-branch CI run `51447946369` passed dependency-free tests, Android debug assembly, lint and debug artifact upload at source commit `1f7ca34ab9e5dac792d3babe07663da890231d52`. This is source/CI evidence, not device acceptance.
- Admin Diagnostics v0.1.0 release exists with `Admin-Diagnostics-plugin.zip` (3,394 bytes; GitHub release asset digest `sha256:b6710c1937bc6c6623c68ad445aad07081811a1bbeadc166a4ed3a51c3443f9c`). The plugin README on the source branch still says no release ZIP exists, so that documentation is stale. The asset's existence does not prove the host installs or runs it.
- The plugin source declares four baseline checks and requests only `ui.panel.show` v1.
- The current host panel handler uses a native Android AlertDialog. It is not a persistent panel embedded in the browser screen. The browser currently launches the Plugin Manager as a separate Activity.
- Two installer-related pull requests are open and draft, neither merged: PR #1 (`feature/github-link-plugin-install`, head `4840ff58731e177ebf6545f6ab11225878b9830e`) adds the GitHub release ZIP downloader, shared installation coordinator, lifecycle contract and CI change that removes APK packaging/artifact upload; PR #2 (`feature/personal-unsigned-plugin-install`, head `46f2758504c9cc6dfec5bcc1c95a3f1c5fdb2d8b`) is based on PR #1 and adds an explicit unsigned personal-use admission path plus direct repository/branch source installation. PR #2 removes EXTENZA's local plugin-publisher signing implementation but retains verification for signed third-party packages; this is distinct from, and does not change, the user's APK signing identity. PR #2 CI run `51482698545` passed dependency-free tests, release Java compilation and release lint. These changes remain draft candidates, not integrated main-branch functionality.
- The current main-branch CI workflow uploads a debug APK artifact, conflicting with approved product decision 23. PR #1/PR #2 change CI to tests, release compilation and lint without APK packaging. Separately, test branch `test/admin-diagnostics-exact-zip-validator` ran `51503375904` and uploaded an unsigned personal APK artifact; this also conflicts with the approved no-APK-artifact policy and the unsigned APK is not a usable personal deliverable. Do not hand over or rely on that artifact.
- The current status/checkpoint records contain stale historical sections. This roadmap and the new top-level status/checkpoint entries supersede stale progress statements; retain historical logs for traceability.

### Initial status classification
- **Implemented, CI-verified:** Gradle wrapper/checksum; core browser source; plugin package/security/runtime foundations; Admin Diagnostics source and release asset; selected dependency-free tests and Android compilation/lint on recorded commits.
- **Implemented, device-unverified:** browser navigation/security behaviour; JavaScriptSandbox availability and runtime; Android Keystore persistence; plugin panel display; install/permission/run/stop/uninstall journey.
- **Outstanding:** reconcile installer branches and personal-use package trust model; correct CI artifact policy; provide browser-accessible diagnostics UI; run device acceptance; complete personal APK signing/handoff using the retained user-controlled key after explicit approval.
- **Not included in Phase 1:** marketplace, automatic background updates, visual builder, advanced runtimes, cloud services, broad plugin-to-plugin communication.

## 7. Immediate next actions

1. Use PR #2's stacked branch as the leading installer candidate after focused code review; preserve the signed third-party path and explicit unsigned personal-use warning/acceptance.
2. Keep the PR #1/PR #2 CI policy (tests, release compilation and lint only) and reject the test-branch workflow that uploads an unsigned APK artifact.
3. Fix the Admin Diagnostics UI access path so it can be opened from the browser experience, not only from the Plugin Manager Activity.
4. Complete the first end-to-end host/plugin validation on the target Android device.
5. Resolve only defects exposed by those tests, then prepare the personal APK handoff subject to explicit signing approval.


## Phase 1 implementation log — 2026-12-24

### Installer branch review
- PR #1 `feature/github-link-plugin-install` adds the GitHub release ZIP downloader, bounded trusted redirects, source-independent installation coordinator, lifecycle contract, and CI that runs tests/release compilation/lint without APK packaging.
- PR #2 `feature/personal-unsigned-plugin-install` is stacked on PR #1. It adds direct repository/branch source packaging with manifest inventory and per-file SHA-256 checks, explicit unsigned personal-use acceptance, and removes EXTENZA's local plugin-publisher signing implementation. Signed third-party package verification and publisher fingerprint trust remain supported.
- PR #2 CI run `51482698545` passed its tests, release compilation and lint. Both PRs remain draft and unmerged. Phase 1 work is isolated on `phase1/m1-plugin-integration-ui`, based on PR #2 head `46f2758504c9cc6dfec5bcc1c95a3f1c5fdb2d8b`.

### Browser plugin report integration
- Replaced the transient manager-only AlertDialog presentation with a host-owned report state. The validated plain-text panel is rendered natively in MainActivity when the user returns from Plugins.
- Plugin Manager displays a clear "report ready" status; the browser panel can be dismissed. Removing the plugin clears its report.
- No plugin HTML, script, or custom view is injected into web content.
- Added `PluginUiPanelStateSelfTest` and added explicit package-recovery assertions that unsigned personal-use packages remain accepted but are not reported as publisher-verified.

### CI and verification
- The Phase 1 branch CI workflow runs dependency-free security/contract tests, `:app:compileReleaseJavaWithJavac` and `:app:lintRelease`. It asserts that no APK output directory was produced.
- CI run `51507167379` passed the initial UI integration at commit `0753f2b73f4bff95d564acb6bd8eef88c791fcd5`.
- CI run `51507408493` was started for commit `34f2d5ad3b2ce5b7cb9a7121146cab4142b2d570`; final result must be read back before acceptance.
- No APK was packaged or signed, no release was published, no draft PR merged, and `main` remains unchanged.
- Physical-device acceptance on the Samsung Galaxy A14 / Android 15 remains outstanding. Milestone M1 is not complete until that test and the separately approved personal-use APK handoff succeed.


### Phase 1 source gate result
- CI run `51507408493` completed successfully for source commit `34f2d5ad3b2ce5b7cb9a7121146cab4142b2d570`.
- Passed: 44 address resolver assertions; 19 HTTPS redirect-policy assertions; 8 lifecycle contract assertions; 26 package validator assertions; 15 package store assertions; 38 signature/trust assertions; 13 package builder assertions; 17 permission broker assertions; 12 panel contract assertions; panel state regression; grant/lifecycle/namespace/navigation/trust store tests; Android release Java compilation; Android release lint.
- Final CI step confirmed no APK signing or packaging was performed and no APK output directory was produced.
- Stable `main` remains unchanged at `d9f3a0ef02f5cd50690bdeeb8bbc808a94cc3660`. PR #1 and PR #2 remain open draft PRs; neither has been merged.
- **Current gate:** source-level validation passes. Physical-device installation/runtime/UI acceptance remains blocked until a personal-use APK can be built and signed using the retained user-controlled signing identity, following separate explicit approval. No debug or unsigned APK handoff is permitted.
