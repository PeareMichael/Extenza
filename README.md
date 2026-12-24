# EXTENZA

**A smarter browser that expands with limitless possibilities.**

EXTENZA is a native Android browser with a deliberately small browsing core and a separately managed plugin system.

## Current browser features

- Search/address input and HTTP(S) webpage rendering.
- Back, forward, reload, stop, and browser error handling.
- Safe Browsing where supported; TLS certificate failures are blocked.
- File/content access and mixed content are disabled; third-party cookies are disabled.
- HTTP(S) downloads use Android DownloadManager without forwarding browser cookies.
- Plugins are managed through a dedicated native Plugins screen.

## Plugin system

The current implementation includes:

- Bounded .extenza package validation and app-private atomic installation.
- Unsigned personal-use plugin packages that require no publisher signing key, plus optional P-256 ECDSA/SHA-256 publisher signatures for signed third-party packages.
- Per-plugin capability grants with explicit grant/deny decisions and runtime checks.
- An isolated AndroidX JavaScriptSandbox runtime with bounded resources and MessagePort communication.
- Authenticated plugin enablement state bound to the exact publisher fingerprint and package archive hash.
- HMAC-protected per-plugin JSON storage with strict quotas and uninstall cleanup.
- Host capabilities currently implemented: browser.navigation.read, storage.plugin.read, storage.plugin.write, ui.toast.show, and ui.panel.show. The panel capability displays bounded plain text in a host-owned native dialog, attributes it to the calling plugin, and never loads plugin HTML or browser-page content.
- Navigation access is limited to the successfully loaded HTTP(S) origin and secure-transport status; it does not disclose paths, query strings, fragments, page content, cookies, or credentials.

Only one plugin runtime is active at a time. Unsigned personal-use packages require an explicit install confirmation and reviewed capability decisions before they can be started. Signed third-party packages continue through publisher signature verification and trust review. Denied capabilities remain unavailable.

**Current completion gate:** deliver a refined, installable Android browser that is ready for plugin development and plugin installation from day one. This includes a consistent polished browser and Plugins manager UI, secure signed-package import/build, publisher trust and revocation, per-plugin permissions, isolated runtime, a documented and implemented host-rendered plugin UI contract, and a working sample plugin. Physical-device acceptance, Android Keystore behavior, and production release packaging must also pass before final handoff.

## Install a plugin from GitHub

Open **Plugins → Install from GitHub link** and paste one of these public GitHub links:

- A repository URL (uses its latest published release).
- A release URL (uses that specific tagged release).
- A direct GitHub release asset URL for the plugin ZIP.

EXTENZA fetches repository files or a release ZIP over HTTPS, validates the package manifest, paths, file inventory and SHA-256 payload hashes, and keeps the plugin disabled after installation. Unsigned personal-use packages need no publisher key or signature, but require an explicit install confirmation. Signed packages still require publisher signature verification and first-use fingerprint trust. Every plugin requires separate capability permission decisions before it can run.

The link installer currently supports **public GitHub repositories only**. Private-repository authentication and automatic updates are not included. Direct repository installation requires a root `manifest.json` whose file inventory points to the plugin payload files. Generic GitHub source-code archive ZIPs are not treated as installable packages.

## Build

Requirements: JDK 17, Android SDK 36, and an Android-capable Gradle environment.

~~~sh
./gradlew --no-daemon :app:assembleDebug
~~~

The project includes its Gradle Wrapper. CI also runs the dependency-free security tests and Android lint.

## Latest verified CI build

- Workflow run: https://github.com/PeareMichael/Extenza/actions/runs/51447946369
- Result: dependency-free tests (including the native panel contract tests), :app:assembleDebug, :app:lintDebug, and debug APK artifact upload passed.
- Artifact: ext​enza-debug-apk, ID 17711782103, ZIP size 2,446,500 bytes.
- ZIP digest: sha256:a807f7d10217fb9d6284f52ffaa22ffb3b98c6b295d460455044b451378dddbb.
- Extracted APK: 2,483,360 bytes; SHA-256 72d599c38341349c53bdb6e072046dd94fd6bac22bb033509dbae3f145013c1a.
- This is an installable debug candidate for device acceptance, not a production-signed release.

## Plugin development workflow

Plugins are developed collaboratively with ChatGPT and maintained in separate GitHub repositories. For personal use, EXTENZA can package a branch's manifest and inventoried files directly; signed GitHub Release ZIP assets remain supported for publishers who want cryptographic signing. See [docs/PLUGIN_AUTHORING_WORKFLOW.md](docs/PLUGIN_AUTHORING_WORKFLOW.md) for the repeatable workflow and security boundaries.

## Security and project records

- Current project status: docs/PROJECT_STATUS.md
- Current continuation checkpoint: docs/CONTINUATION_CHECKPOINT.md
- Plugin security threat model and API contract: PLUGIN_SECURITY_THREAT_MODEL_AND_API_CONTRACT.md

CI success is not a substitute for physical-device testing, Android Keystore key-loss testing, or an independent security review.