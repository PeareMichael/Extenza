# Simple Plugin Installation — Implementation Checkpoint

Branch: `feature/simple-plugin-install-flow`
Base: `feature/github-link-plugin-install`

## User-facing target

The user should be able to paste a GitHub repository/release URL, tap **Go**, review the plugin identity and requested capabilities, then tap **Install**. No manual ZIP handling, publisher-key fingerprint copying, or publisher-key enrolment should be required. A newly installed plugin remains disabled until the user explicitly enables it and grants capabilities.

## Verified starting point

- `GitHubReleasePackageDownloader` already resolves public GitHub repository/release URLs and downloads a bounded ZIP release asset.
- `PluginManagerActivity.showGitHubInstallDialog()` already implements a Go-to-Install two-stage dialog, but its preview currently assumes a signed package.
- `PluginInstallationCoordinator.inspect()` currently rejects unsigned packages and classifies signed packages as trusted or unknown publisher.
- `PluginPackageStore.install()` already supports unsigned packages, extracts them atomically, verifies each payload file's SHA-256 and writes a disabled install record.
- `PluginPackageRegistry` currently recovers unsigned format-2 records as unverified, but does not expose a validated package for the runtime/permission UI. Its full app constructor also couples validator, signature verifier and lifecycle store.
- `PluginSession` already has a non-publisher-verified constructor guarded by an explicit trust boolean and records the entry's size/SHA-256.
- `PluginJavaScriptRuntime` currently blocks every unverified session, so the existing unsigned session constructor is not yet an end-to-end route.
- `PluginPackageStoreSelfTest` already covers unsigned atomic install, disabled-by-default state, registry recovery, tamper detection, and duplicate/invalid package rejection.

## Required implementation sequence

1. **Admission model**
   - Extend the coordinator's admission statuses to distinguish a structurally valid unsigned package from a signed package whose publisher key is unknown.
   - Keep signed-package verification for signed packages; do not silently ignore a present but invalid signature.
   - Add an explicit unsigned install method that routes to `PluginPackageStore.install()`.
2. **Registry recovery**
   - Make the registry re-validate unsigned installed package contents from the stored inventory and expose the validated manifest only after all record, path, size and SHA-256 checks pass.
   - Preserve the current signed-package attestation/revocation path for any existing signed installs.
   - Keep all new installs disabled by default and persist enablement only through the existing lifecycle controls.
3. **Runtime and permission boundary**
   - Permit runtime sessions for structurally validated unsigned packages only after an explicit user install/enable decision.
   - Continue checking entry source against the validated SHA-256 inventory before execution.
   - Continue enforcing declared capabilities, user grants, runtime lifecycle state, and permission broker checks for every host operation.
   - Do not allow unverified packages to obtain implicit grants or bypass capability review.
4. **UI**
   - Replace publisher fingerprint enrolment with a clear source/package review for unsigned packages.
   - Show plugin name, version, repository/source, and each requested capability with its risk/purpose.
   - Keep the explicit **Install** confirmation and disabled-by-default state.
   - Remove publisher-signing wording from the plugin creator and import status where the new unsigned package path applies.
5. **Tests and docs**
   - Add coordinator, registry, runtime and UI-flow tests for unsigned packages.
   - Add negative tests for malformed archives, path traversal, changed payloads, invalid signatures, unknown capabilities and disabled plugins.
   - Document the security trade-off: unsigned plugin packages do not provide publisher authenticity; HTTPS GitHub transport, structural validation, SHA-256 payload integrity, capability review, and user-controlled enablement remain.
   - Do not publish a public GitHub release or merge the branch without explicit approval.

## Security constraints

- Maximum compressed archive size remains 20 MiB; retain all existing ZIP entry, path, file-size and expanded-size bounds.
- Retain SHA-256 checks for every extracted file and recheck the runtime entry before execution.
- Reject a package that declares signature material but has a malformed or invalid signature; do not downgrade it to unsigned.
- Only accept GitHub HTTPS URLs and trusted HTTPS redirects under the existing downloader policy.
- Do not add credentials, private browsing data, or sensitive diagnostic collection to plugins.
- New installs remain disabled until the user enables them; capability grants remain separate and least-privilege.
- APK signing is separate from plugin package signing. Do not sign an APK or publish a release as part of this branch work without the required explicit approval.

## Evidence at checkpoint

The branch currently points to the base commit inherited from `feature/github-link-plugin-install`; this document records the inspected starting state and does not claim that the implementation or tests are complete.
