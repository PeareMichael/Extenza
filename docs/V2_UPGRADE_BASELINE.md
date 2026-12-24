# EXTENZA V2 — Upgrade Baseline

**Branch:** `extenza-v2-foundation`  
**Baseline:** forked from the verified `main` source line.  
**Version line:** Android `versionCode 2`, `versionName 0.2.0`.  
**Purpose:** establish the new browser platform that future EXTENZA work will use. The original `main` branch remains preserved as the historical/reference implementation.

## Product direction

1. Stabilise and modernise the native browser before plugin work resumes.
2. Repair the updater as a first-class feature.
3. Resolve browser security, lifecycle, download, error-recovery, and accessibility issues.
4. Establish repeatable automated tests and physical-device acceptance.
5. Rebuild the plugin platform from a clean specification only after the browser foundation is accepted.

## V2 workstreams

### A. Updater
- Use the official GitHub Releases API for the configured EXTENZA repository.
- Compare release version codes, not lexicographic version-name strings.
- Require a published, non-draft, non-prerelease release unless explicitly selected otherwise.
- Identify exactly one compatible APK asset; reject ambiguous or missing assets.
- Download over HTTPS with visible progress and bounded failure/retry handling.
- Verify the downloaded APK SHA-256 against a trusted release digest before installation.
- Verify package name, version code, and signing-certificate continuity before presenting Android's package installer.
- Hand off installation through Android's supported package-install flow; never attempt silent installation.
- Preserve app data through a same-package, same-signing-identity upgrade.
- Provide manual check and a non-intrusive automatic check; do not interrupt browsing.
- Never embed credentials or signing secrets in the app or repository.

### A2. Simple GitHub plugin controls

Keep the plugin interface deliberately small and retain the existing direct-link download workflow as a required capability in the rebuilt V2 plugin system.

- **Check for plugin updates:** one control checks the configured GitHub plugin registry for updates to installed plugins.
- **Direct plugin download:** provide a link field/action that accepts a GitHub repository, release, or direct package URL, so a user can retrieve a plugin without first browsing a catalogue.
- **Install plugin:** show the retrieved package and its verification result, then let the user explicitly approve installation.
- Show concise download progress and clear success/failure messages; do not add complicated update settings or silent installation.
- Support both registry-discovered packages and user-supplied GitHub links through the same validation and installation pipeline.
- Accept only supported package formats and HTTPS download URLs; validate package structure, integrity, publisher/signature policy, compatibility, and declared capabilities before installation.
- A GitHub link is a download location, not proof that a plugin is trustworthy. Never bypass verification because a link points to GitHub.
- Keep plugin updates separate from EXTENZA browser APK updates. Plugin updates must not require a browser release.

### A3. Plugin management conveniences

Keep these controls simple and make them part of the clean V2 plugin platform:

- **Installed plugins:** show each installed plugin's name, version, source, and current status.
- **Update all:** offer one action to update all compatible installed plugins; show progress and report any failures individually.
- **Remove plugin:** uninstall a selected plugin with confirmation. Explain whether its local settings/data will also be removed; do not silently erase user data.
- **Retry failed downloads:** allow retry and clean up incomplete temporary files safely.
- **Compatibility checks:** block installation or updates when the plugin targets an incompatible EXTENZA/API version, Android version, architecture, or package format.
- **Settings backup/restore:** preserve plugin settings across compatible updates. Make backup/restore explicit and never restore executable code or trust credentials as settings.
- **Publisher trust warnings:** clearly distinguish verified/trusted publishers from unknown or invalid publishers. Unknown publisher status must never be presented as verified.
- **Shared validation pipeline:** catalogue installs, direct GitHub-link downloads, and updates must all use the same package validation, signature/integrity, compatibility, capability and permission checks.
- **Failure safety:** failed updates must leave the previous working plugin version intact where technically possible; stage and validate before replacing it, and provide a recovery path.
- **Least privilege:** plugins receive only explicitly granted capabilities; revoke access when a plugin is disabled or removed.

### B. Browser security and reliability
- Review cleartext HTTP policy without accidentally breaking the documented HTTP/HTTPS browser contract.
- Keep TLS certificate failures fail-closed.
- Review WebView safe defaults, downloads, external intents, file access, renderer recovery, and lifecycle cleanup.
- Keep browsing independent from optional extension/plugin components.
- Add tests for malformed URLs, redirects, download handling, update metadata parsing, and failure states.

### C. Clean plugin restart
- Treat the existing plugin implementation as reference material, not as the V2 plugin architecture.
- Do not carry forward old plugin execution or trust decisions by default.
- Start with a new threat model, capability contract, package format, lifecycle model, permission UX, storage isolation, and developer workflow.
- Keep plugin execution absent/disabled until the new design passes security review and end-to-end tests.
- Do not delete the original implementation from the preserved `main` branch.

## Release and signing constraints
- Keep the application ID `com.extenza.browser` stable for in-place upgrades.
- Every release must have a strictly increasing Android versionCode.
- Future update APKs must be signed with the same authorised release identity as the installed release.
- A versionCode increase alone does not make an APK update-compatible.
- Signing operations and any signing-key arrangement changes require separate explicit user approval.
- Never commit keystores, private keys, passwords, or signing credentials.

## Acceptance gates
- [ ] V2 source builds and lint passes.
- [ ] Updater parses real GitHub release metadata and handles no-update/error cases.
- [ ] Download integrity and package identity are verified.
- [ ] Android installer handoff is verified on the target handset.
- [ ] In-place update preserves user data and app identity.
- [ ] Browser security and regression tests pass.
- [ ] Physical-device browser acceptance passes.
- [ ] New plugin architecture is specified and reviewed.
- [ ] New plugin implementation passes automated and device acceptance.
- [ ] Release signing is separately approved and verified.

## Current honest status
This branch is a new development baseline, not yet a completed V2 APK. The version line has been advanced to 0.2.0 / versionCode 2. Updater implementation, browser fixes, tests, and device acceptance remain work to do.
