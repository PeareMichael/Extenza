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
- [x] Bounded private-staging downloader and acquisition coordinator; download results remain non-installable pending package/publisher verification.
- [x] Bounded private-staging downloader with progress callbacks, redirect allowlist, retry-ready failure handling, cleanup and SHA-256 comparison (caller must supply authenticated metadata).
- [ ] Publisher-signature verification and trust lifecycle (Ed25519 verifier now uses Bouncy Castle's lightweight implementation for the app's minSdk range; explicit-user-approved key model and app-private trust store are implemented. Approval UI, authenticated registry binding and full compatibility/test verification remain pending).
- [ ] Installed-plugin inventory and settings storage (disabled-only V2 archive store with atomic install, archive digest records, scan-time revalidation, publisher trust rechecks, quarantine on trust loss and explicit uninstall is now implemented in source; AndroidX store test sources added; current CI validation pending).
- [ ] Compatibility and permissions review UI.
- [ ] Automated tests for source-link, manifest, archive traversal and tampered file contents (test sources added; execution pending).\n- [ ] End-to-end tests for ambiguous release assets and download redirect failures.

### Phase 2 — Install/update lifecycle
- [ ] Explicit install, update, update-all, disable, enable and remove.
- [ ] Transactional update and rollback.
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
This document is the design and implementation status record. Phase 1 acquisition, archive validation, Ed25519 verification and local trust-storage foundations have source implementations; automated test execution and full compatibility are not yet verified. Registry client, V2 user-facing trust/permission UI, V2 installed-package repository and install lifecycle remain incomplete. The current `PluginManagerActivity` still routes GitHub-downloaded V2 `.extplugin` archives into the older `manifest.json`/ECDSA package validator, while the V2 archive validator expects `plugin.json`/Ed25519. That format mismatch must be resolved before GitHub installation can work end-to-end. A hard execution gate is now enforced in the current manager; plugins cannot start until the V2 format, trust flow, runtime isolation and compatibility gates are accepted.


## 15. Implementation checkpoint

- Added `plugins/v2/PluginSourceLink.java`: classifies HTTPS GitHub repository, release-tag and `.extplugin` release-asset links; rejects other hosts/schemes and defines an exact release-asset redirect host allowlist.
- Added `plugins/v2/GitHubPluginReleaseResolver.java`: retrieves official GitHub release metadata, rejects draft/prerelease releases by default, requires exactly one matching `.extplugin` asset, and requires GitHub's SHA-256 asset digest.
- Added `plugins/v2/PluginDownloadService.java`: downloads the resolved asset over HTTPS, applies a strict redirect allowlist and 50 MiB limit, reports progress, removes incomplete files, and compares the completed file against the supplied SHA-256 digest.\n- Added `plugins/v2/PluginAcquisitionService.java`: coordinates link parsing, official release resolution, download and final size/digest checks; it explicitly marks returned files as not installable until package and publisher verification are complete.
- Added `plugins/v2/PluginManifestValidator.java`: validates manifest schema, compatibility ranges, fixed entry point and initial capability allowlist.\n- Added `plugins/v2/TrustedPublisherKey.java`, `plugins/v2/PluginSignatureVerifier.java` and `plugins/v2/PluginPublisherTrustStore.java`: bind an explicitly user-approved publisher ID to a 32-byte Ed25519 public key, derive its SHA-256 fingerprint, persist accepted keys in app-private storage, refuse silent key replacement, support explicit re-trust/revocation, and verify the archive's canonical detached signature using Bouncy Castle's lightweight API. No package-supplied key is trusted.\n- Added `PluginV2PackageStore.java`: disabled-only atomic installation of an archive only after an already trusted Ed25519 publisher key verifies it; stores the original archive and a bounded install record, revalidates package identity/hash/signature on every scan, quarantines trust loss/revocation, refuses in-place overwrite, and supports explicit version removal. Added `PluginV2PackageStoreTest.java` sources for trusted install, unknown publisher rejection and revocation quarantine.\n- Added `PluginSignatureVerifierTest.java` and `PluginPublisherTrustStoreTest.java` sources for valid signature, wrong-key, publisher-ID mismatch, trust persistence, revocation and key replacement. All four plugin instrumentation test classes were migrated from the unavailable legacy `android.test.AndroidTestCase` to AndroidX JUnit4. The first CI run failed at test compilation because of the legacy test API; the AndroidX migration is committed but a fresh CI run is still required.
- Added `plugins/v2/PluginArchiveValidator.java`: bounded ZIP extraction, path-traversal/duplicate/unsupported-file checks, UTF-8 metadata validation, manifest compatibility validation, per-file SHA-256 verification, and canonical signature-payload construction. It deliberately reports packages as untrusted and non-installable until publisher signature verification exists.
- Added Android instrumentation test sources for accepted/rejected links, redirect policy, manifest validation, unknown capabilities, incompatible API, archive traversal, tampered file contents and the untrusted/non-installable status. GitHub Actions run `51656916569` failed during instrumentation-test compilation because the legacy Android test framework classes were unavailable. The test runner and test classes were migrated to AndroidX JUnit4; a new run was triggered by the fix and is pending. A further hard execution gate was added to the current plugin manager so unverified plugin code cannot start.
- Digest verification is not publisher authentication. Publisher trust approval UI and the V2 manager integration are not implemented. A disabled-only V2 package store now exists in source, but its CI validation and UI integration are pending. Registry catalogue, updates/rollback, settings, permission UI and runtime integration remain incomplete. The Ed25519 verifier uses Bouncy Castle's lightweight API to avoid dependence on platform JCA Ed25519 support; minSdk/device compatibility still requires CI and device verification. V2 plugin execution remains disabled and nothing is wired into the browser UI yet.
