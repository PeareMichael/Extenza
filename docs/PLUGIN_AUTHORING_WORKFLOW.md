# EXTENZA plugin authoring workflow

## Agreed development model

Plugins are authored with ChatGPT as the collaborative development workspace and stored/distributed through GitHub. EXTENZA on Android is the installation and execution host; it is not the place where the full plugin source-development process must happen.

This is the intended workflow:

1. **Define the plugin here.** Describe the plugin's purpose, user experience, capabilities, permission reasons, and compatibility needs. ChatGPT helps design the implementation and produces the source files.
2. **Build the source repository.** Keep each plugin in its own GitHub repository with its manifest, source, tests, README, and release notes. Do not put plugin-specific features into the EXTENZA browser core.
3. **Validate against the host contract.** Check the manifest and package inventory, API compatibility, lifecycle callbacks, requested capabilities, permission rationale, and security constraints against the current EXTENZA host API. Add tests for plugin behaviour where practical.
4. **Create an unsigned personal-use package.** Use EXTENZA's in-app Plugin Creator. Build & install and Build & export create a ZIP without generating or using a publisher signing key. The package manifest still inventories every payload file with its exact size and SHA-256 hash.
5. **Keep the source on GitHub.** A public repository with a root `manifest.json` and matching inventoried payload files can be installed directly. A branch-specific URL selects that branch. A release ZIP asset is optional, not required for unsigned personal-use installation.
6. **Install in EXTENZA.** Paste the public repository or branch URL into Plugins → Install from GitHub link. EXTENZA fetches the manifest and listed files, checks their declared sizes and SHA-256 hashes, and assembles the package locally. Confirm the unsigned personal-use install, then review every requested capability before enabling the plugin.

## Security and ownership rules

- ChatGPT-generated source is a development starting point, not proof that a plugin is safe. Review code, test it, and inspect its requested capabilities.
- The personal-use plugin workflow does not create, request, or use publisher signing keys. EXTENZA's own Android APK signing is a separate requirement and is not changed by this plugin setting.
- Unsigned package validation checks ZIP structure, path safety, manifest compatibility, file inventory, sizes, and SHA-256 hashes. Those hashes detect package inconsistency; they do not authenticate who published the code or protect against a malicious repository change.
- Installing unsigned plugin code requires an explicit confirmation. Every requested host capability still requires a separate user decision; plugins remain disabled until the user enables them. No automatic permission grants or activation.
- Previously signed packages remain supported through the existing publisher-verification path when a publisher key is available.
- Keep plugin source repositories separate from the EXTENZA app repository. The app repo contains the host API, package tooling, sample skeleton, and documentation—not every plugin implementation.
- The first Admin Diagnostics plugin remains a minimal starter skeleton. It is a reference for structure and safe extension patterns, not a complete diagnostics product.

## Current host constraints

- Public GitHub repositories/releases are supported by the current link installer. Private-repository authentication and automatic updates are not included.
- Personal-use releases may contain an unsigned EXTENZA plugin ZIP asset. The installer requires a release ZIP asset; a GitHub source-code archive is not itself a valid plugin package.
- The current host API is versioned and narrow: lifecycle callbacks plus explicitly registered, permission-gated capabilities. The current UI contribution is a bounded host-rendered native information panel; arbitrary plugin HTML or custom browser chrome is not part of the contract.
- Only one plugin runtime may run at a time. If AndroidX JavaScriptSandbox requirements are unavailable, plugin execution must fail closed while ordinary browsing continues.

## Repeatable collaboration handoff

For each plugin, keep a small handoff record containing:
- plugin purpose and accepted scope;
- repository and branch;
- current host API compatibility;
- source files and test evidence;
- requested capabilities and permission rationale;
- release tag and signed ZIP asset URL;
- publisher fingerprint and any device-specific trust/installation notes.

Do not claim a plugin is published, signed, installable, or tested on a device until the corresponding GitHub or device evidence has been checked.
