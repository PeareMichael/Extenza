# EXTENZA plugin authoring workflow

## Agreed development model

Plugins are authored with ChatGPT as the collaborative development workspace and stored/distributed through GitHub. EXTENZA on Android is the installation and execution host; it is not the place where the full plugin source-development process must happen.

This is the intended workflow:

1. **Define the plugin here.** Describe the plugin's purpose, user experience, capabilities, permission reasons, and compatibility needs. ChatGPT helps design the implementation and produces the source files.
2. **Build the source repository.** Keep each plugin in its own GitHub repository with its manifest, source, tests, README, and release notes. Do not put plugin-specific features into the EXTENZA browser core.
3. **Validate against the host contract.** Check the manifest and package inventory, API compatibility, lifecycle callbacks, requested capabilities, permission rationale, and security constraints against the current EXTENZA host API. Add tests for plugin behaviour where practical.
4. **Create a signed package.** Use EXTENZA's in-app Plugin Creator / Android Keystore publisher identity to build and sign the package. ChatGPT must not invent, copy, or receive private signing keys.
5. **Publish through GitHub.** Attach the signed ZIP package as an asset on a public GitHub Release in that plugin's repository. GitHub source-code ZIP archives are not installable EXTENZA packages.
6. **Install in EXTENZA.** Paste the public repository, release, or direct release-asset link into Plugins → Install from GitHub link. Review the publisher fingerprint, trust decision, and every requested capability before enabling the plugin.

## Security and ownership rules

- ChatGPT-generated source is a development starting point, not proof that a plugin is safe. Review code, test it, and inspect its requested capabilities.
- Signing keys remain under the publisher's control on the device/secure environment that creates them. Never commit keystores, private keys, passwords, or signing secrets to GitHub or paste them into ChatGPT.
- A signature proves package integrity and possession of a signing key; it does not certify the publisher's real-world identity or guarantee benign code.
- EXTENZA must retain explicit publisher trust and per-capability user approval. No silent trust, automatic activation, or automatic permission grants.
- Keep plugin source repositories separate from the EXTENZA app repository. The app repo contains the host API, package tooling, sample skeleton, and documentation—not every plugin implementation.
- The first Admin Diagnostics plugin remains a minimal starter skeleton. It is a reference for structure and safe extension patterns, not a complete diagnostics product.

## Current host constraints

- Public GitHub repositories/releases are supported by the current link installer. Private-repository authentication and automatic updates are not included.
- Installable releases must contain a signed EXTENZA plugin ZIP asset.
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
