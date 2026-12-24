# EXTENZA V2 Plugin Architecture

**Status:** Proposed V2 architecture baseline; implementation must follow the security gates below.  
**Branch:** `extenza-v2-foundation`  
**Scope:** Android browser plugins distributed through GitHub. V2 is a clean replacement design; legacy plugin code is reference-only.

## 1. Product goals
- Simple plugin discovery, direct GitHub downloads, installation, updates, disable/enable, and removal.
- GitHub registry and user-supplied GitHub links use the same validation pipeline.
- Browser remains fully usable when plugins are disabled or unavailable.
- Main controls: Check for updates, Update all, Download from GitHub link, Installed plugins.
- GitHub hosting is a delivery mechanism, never proof of trust.

## 2. Architecture
1. **Registry Client:** reads a versioned registry index over HTTPS.
2. **GitHub Link Resolver:** resolves supported repository, release, or direct asset URLs to one unambiguous package.
3. **Download Service:** private staging, progress, bounded retries, cleanup of partial files.
4. **Package Verifier:** strict archive/manifest/hash/signature/compatibility/capability validation.
5. **Permission & Install Controller:** presents publisher, trust status, permissions, compatibility and obtains explicit approval.
6. **Plugin Repository:** stores package metadata, versions, source, trust, grants and settings in app-private storage.
7. **Isolated Runtime:** constrained JavaScript plugin execution through a narrow native capability bridge.
8. **Plugin Manager UI:** simple controls and installed-plugin list.

The browser core must not depend on the plugin subsystem to start, browse, or recover.

## 3. User experience and controls
- **Check for updates:** check registry for installed-plugin updates.
- **Update all:** stage and verify compatible updates, request confirmation, report each result.
- **Download from GitHub link:** accept repository/release/direct asset links; show resolved identity and verification result before install.
- **Installed plugins:** show name, version, source, publisher/trust status and enabled state; offer Update, Disable/Enable and Remove.
- Show download progress and actionable errors. Never silently install, grant new capabilities, or delete user data.
- Direct links never bypass validation. Catalogue installs, direct downloads and updates share one pipeline.

### Install/update flow
1. Resolve exactly one supported package asset.
2. Download over HTTPS into private staging.
3. Enforce archive size/count limits; reject path traversal, symlinks, duplicate paths, malformed archives and unexpected files.
4. Validate manifest, hashes, signature, publisher identity, compatibility and capabilities.
5. Present plugin identity, publisher status, version, source, permissions and operation.
6. Obtain explicit approval; new/expanded capabilities require fresh approval.
7. Stage and activate transactionally; preserve settings.
8. If activation fails, restore the previous version where possible.
9. Record provenance and result.

## 4. Package format
Use versioned ZIP-based `.extplugin` bundles:
- `plugin.json`: strict UTF-8 manifest.
- `runtime/main.js`: constrained JavaScript entry point.
- `assets/**`: optional static assets.
- `integrity.json`: canonical file hashes and format metadata.
- `signature.ed25519`: detached signature over canonical manifest and file-hash list.

Required manifest fields: `formatVersion`, immutable reverse-domain `pluginId`, `name`, `version`, `publisherId`, `publisherDisplayName`, `minExtenzaApi`, `maxExtenzaApi`, `minAndroidSdk`, optional `maxAndroidSdk`, `entryPoint`, `requestedCapabilities`, and `settingsSchemaVersion`.

Reject unknown critical fields, duplicate IDs, unsupported formats, missing files, hash/signature errors and invalid identifiers. Initial format excludes executable DEX, native libraries, APK payloads, shell scripts and install-time code.

## 5. Publisher trust and integrity
- Registry entries bind plugin ID, publisher key fingerprint, version, asset and SHA-256 digest.
- Packages use detached Ed25519 signatures checked against publisher public keys.
- Registry key-to-publisher binding must be authenticated by a separately controlled registry signing key or explicit local trust decision. GitHub-hosted JSON alone is not a trust root.
- Store accepted publisher fingerprints locally. Key rotation requires old-key authorization or explicit user re-trust.
- Unknown publishers are labelled **Unverified publisher**; invalid signatures or hashes are blocked.
- Never embed private keys or tokens. GitHub account/repository identity alone never establishes trust.

## 6. Runtime isolation and capabilities
- Initial execution target: JavaScript-only plugins in an isolated JavaScriptEngine environment.
- Never execute plugin code in the browser WebView page context or privileged app process.
- Each plugin has its own runtime and private data namespace.
- Expose no Android Context, arbitrary filesystem, sockets, reflection, class loading, process, shell or unrestricted WebView access.
- Native bridge is typed, allowlisted and validates plugin identity, grants, arguments, sizes and rate limits.
- Candidate initial capabilities: `browser.currentTab.read`, `browser.tabs.open`, `browser.navigation.request`, `storage.plugin.read`, `storage.plugin.write`, `ui.action.register`.
- Exclude cookies, history, page content, clipboard, downloads and external intents until separately threat-modelled and approved.
- Enforce execution-time, memory, message-size and storage quotas. Disable/remove revokes grants and stops runtime.
- JavaScriptEngine availability is not proof of adequate sandboxing. Verify isolation and Android-version behaviour first. If not proven, ship manager/downloader only and keep execution disabled.

## 7. Permissions
Capabilities are default-deny. Explain each in plain language; grant only after explicit approval. Updates requesting new capabilities require renewed approval. Users can review/revoke grants. Plugins must fail safely when optional grants are denied.

## 8. Storage, settings and lifecycle
- Store packages, metadata and settings in app-private storage, namespaced by immutable plugin ID.
- Keep settings separate from executable packages and trust credentials.
- Backup/restore validated settings only; never restore executable code, signatures or trust keys as settings.
- Migrate settings through bounded, versioned migrations; preserve recoverable copy until activation succeeds.
- On removal, ask whether to retain or delete settings/data.
- Clean incomplete downloads and abandoned staging without touching active versions.

## 9. Compatibility and updates
- Check package format, EXTENZA plugin API, Android SDK and runtime compatibility.
- Compare numeric semantic versions; reject downgrades unless explicitly selected through a supported rollback.
- Plugin updates are independent of browser APK updates.
- Update all skips incompatible/untrusted packages and reports each; never weaken verification.
- Failed activation leaves previous version active where possible.
- Record version, digest, publisher fingerprint, source URL and granted capabilities.

## 10. GitHub distribution contract
Registry is a versioned JSON index in a configured GitHub repository. Each entry includes plugin ID, version, compatibility, publisher fingerprint, SHA-256, release asset and notes.

Direct-link support accepts GitHub repository URLs, GitHub release URLs, and direct HTTPS GitHub release-asset URLs. Reject ambiguous assets, drafts, unsupported prereleases by default, URL shorteners, non-HTTPS URLs and redirects outside approved GitHub asset delivery hosts. All sources use the same verifier.

## 11. Threats and mitigations
| Threat | Mitigation |
|---|---|
| Malicious plugin | Isolated runtime, least privilege, quotas |
| Tampered download | Hash and publisher signature |
| Registry compromise | Authenticated registry signing key and publisher binding |
| GitHub account compromise | Package signatures; GitHub identity is not trust |
| ZIP traversal/resource exhaustion | Strict archive validation and resource limits |
| Cross-plugin data theft | Separate runtime and storage |
| Permission escalation | Re-consent for new capabilities |
| Failed update | Stage, verify, transactional activation and rollback |
| Malicious direct URL | Strict HTTPS parsing, host/redirect allowlist, shared verifier |
| Runtime abuse | Time, memory, message and storage quotas |

## 12. Delivery phases and acceptance gates

### Phase 0 — Design/security review
- [ ] Confirm registry signing-key model and publisher onboarding/rotation.
- [ ] Finalise manifest schema and package format.
- [ ] Threat-model JavaScriptEngine and capability bridge on supported Android versions.
- [ ] Finalise initial capability allowlist, archive limits and rollback rules.

### Phase 1 — Safe management foundation (plugin execution disabled)
- [ ] Registry client and strict schema parser (not started).
- [x] Direct GitHub source-link classifier with HTTPS/path validation and a release-asset redirect host allowlist.
- [x] Official GitHub release resolver requiring one unambiguous `.extplugin` asset and GitHub SHA-256 asset metadata.
- [x] Bounded private-staging downloader and acquisition coordinator with progress callbacks, redirect allowlist, cleanup, size limits and SHA-256 comparison. Download integrity alone never establishes publisher trust.
- [x] Ed25519 publisher-signature verification using Bouncy Castle, app-private publisher-key trust, explicit fingerprint review, revocation tombstones and explicit re-trust of the exact revoked key. Unknown publisher flow requires the user to supply the raw public key and compare its SHA-256 fingerprint with an independent publisher source. Authenticated registry key binding and signed key rotation remain pending.
- [x] Disabled-only V2 package store and manager UI: atomic install, bounded archive/record storage, scan-time archive/signature revalidation, quarantine on trust loss/revocation, installed inventory, explicit package removal, and no runtime execution. Settings storage and migration remain pending.
- [ ] Compatibility and permissions review UI.
- [x] AndroidX JUnit4 test sources cover link/manifest validation, duplicate JSON keys, archive traversal/case collisions/tampering, Ed25519 signatures, trust-store revocation/re-trust and package-store install/quarantine. Run \`51657786383\` passed source tests, Android test-source compilation, debug assembly and lint for the store batch; integrated-manager run 51658674010 attempt 2 passed; SemVer/package-store integration is under CI run 51660582652. Instrumentation tests are compiled, not executed on an emulator/device.
- [ ] End-to-end tests for ambiguous release assets and download redirect failures.

### Phase 2 — Install/update lifecycle
- [x] Explicit publisher trust review and install confirmation; V2 packages install disabled only.
- [x] Installed inventory, package removal, publisher revocation and explicit re-trust of the exact revoked key.
- [ ] Update, update-all, enable/disable state, transactional replacement and rollback.
- [ ] Settings backup/restore and migration.
- [ ] Device tests for storage, process death, network failure and recovery.

### Phase 3 — Runtime (only after security gate)
- [ ] Isolated JavaScript runtime verified on supported devices.
- [ ] Narrow capability bridge with default-deny grants and quotas.
- [ ] Per-plugin isolation and revocation tests.
- [ ] Malicious-plugin and resource-exhaustion tests.
- [ ] End-to-end plugin install/update/disable/remove acceptance.

## 13. Explicit non-goals for initial V2
- No arbitrary native-code plugins, APK installation through plugin manager, shell scripts or unrestricted WebView injection.
- No silent plugin installation or permission grants.
- No assumption that any GitHub repository is trusted.
- No deletion of the preserved legacy implementation from `main`.
- No plugin execution until runtime isolation and bridge security are verified.

## 14. Current status

The V2 package flow is now connected to the browser's Plugins entry point through `PluginV2ManagerActivity`. The V2 manager accepts local `.extplugin` archives and GitHub repository/release/direct-asset links, validates the V2 `plugin.json` format, verifies file hashes and Ed25519 publisher signatures, presents a publisher-key fingerprint review flow, and installs only after explicit confirmation. Installed packages are stored disabled, revalidated on every scan, quarantined when trust is missing/revoked/changed, and removable with confirmation. Publisher revocation is persisted as a tombstone; re-trusting the exact revoked key requires a separate explicit confirmation. Different-key replacement remains blocked pending a signed rotation workflow.

The previous `PluginManagerActivity` and its P-256 ECDSA package format remain in the repository as legacy/reference code and are no longer the browser's Plugins entry point. Its runtime start path is hard-gated off. The V2 manager exposes no execution controls; all plugin code remains disabled.

The latest completed validation for the V2 manager, strict metadata parsing, trust lifecycle and archive hardening is run `51658674010` attempt 2, passed. The current SemVer/package-store integration is being validated by run `51660582652`. Earlier runs `51657405279` and `51657786383` passed source tests, Android instrumentation test-source compilation, debug assembly and lint for their respective earlier checkpoints. AndroidX instrumentation tests have been compiled but not run on a device. Registry catalogue, plugin updates/update-all, rollback, settings storage/migration, permission grant lifecycle, runtime integration/adversarial testing, browser updater and physical-device compatibility remain incomplete. Do not claim V2 is finished or enable execution.

## 15. Implementation checkpoint

- Added `plugins/v2/PluginSourceLink.java`, `GitHubPluginReleaseResolver.java`, `PluginDownloadService.java` and `PluginAcquisitionService.java`: classify supported HTTPS GitHub sources, resolve one unambiguous release asset, download into private staging with redirect/size bounds, and compare the download with GitHub SHA-256 metadata.
- Added `plugins/v2/PluginManifestValidator.java` and `PluginArchiveValidator.java`: strict bounded JSON validation (including duplicate-key rejection), Android/API compatibility checks, ZIP path depth/ traversal/case-collision checks, bounded extraction, integrity inventory validation and canonical signature-payload construction.
- Exposed the bounded strict JSON parser for V2 metadata so duplicate keys and ambiguous JSON are rejected before `org.json` reads fields.
- Added `TrustedPublisherKey.java`, `PluginSignatureVerifier.java` and `PluginPublisherTrustStore.java`: Ed25519 verification via Bouncy Castle lightweight APIs, raw-key SHA-256 fingerprints, explicit approval, app-private storage, revocation tombstones, and explicit re-trust of the exact revoked key. Different-key replacement remains blocked until an old-key-authorised rotation workflow exists.
- Added `PluginV2PackageStore.java`: disabled-only atomic installation after trusted signature verification, original archive and bounded record storage, revalidation on every scan, quarantine on trust loss/revocation, no in-place overwrite and explicit version removal.
- Added `PluginV2ManagerActivity.java` and routed the browser Plugins entry point to it. It supports GitHub/local package intake, unknown-publisher raw-key entry, cryptographic signature verification before trust, exact fingerprint confirmation, explicit install-disabled confirmation, installed inventory, publisher revocation/re-trust and removal. It does not execute plugins or grant requested capabilities.
- Added AndroidX JUnit4 instrumentation tests for source links, manifest compatibility/duplicate keys, archive integrity/traversal/case collisions, signature verification, trust-store revocation/re-trust, and package-store install/quarantine. Run `51657786383` passed source tests, Android test-source compilation, debug assembly and lint for the package-store batch. V2 manager/hardening run `51658674010` attempt 2 passed. The SemVer comparator, manifest and package-store integration is under CI run `51660582652`. Instrumentation tests are compiled but not executed on an emulator/device.
- The older `PluginManagerActivity` still contains the P-256 ECDSA package flow; it is no longer launched by the browser and its plugin execution path has a hard false gate. The V2 manager/store do not depend on that legacy package schema.
- Remaining Phase 1/2 work: authenticated registry index, publisher key rotation, compatibility/permission grant UI, settings storage/migration, update/update-all and rollback. Remaining Phase 3 work: a V2 runtime adapter, adversarial isolation tests and device verification. Browser GitHub Releases APK updater and full browser acceptance also remain outstanding.

