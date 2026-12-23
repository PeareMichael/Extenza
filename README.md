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
- P-256 ECDSA/SHA-256 signed packages, publisher fingerprint review, trust enrollment, key rotation, and revocation.
- Per-plugin capability grants with explicit grant/deny decisions and runtime checks.
- An isolated AndroidX JavaScriptSandbox runtime with bounded resources and MessagePort communication.
- Authenticated plugin enablement state bound to the exact publisher fingerprint and package archive hash.
- HMAC-protected per-plugin JSON storage with strict quotas and uninstall cleanup.
- Host capabilities currently implemented: browser.navigation.read, storage.plugin.read, and storage.plugin.write.
- Navigation access is limited to the successfully loaded HTTP(S) origin and secure-transport status; it does not disclose paths, query strings, fragments, page content, cookies, or credentials.

Only one plugin runtime is active at a time. A plugin must have a valid publisher signature and reviewed capability decisions before it can be started. Denied capabilities remain unavailable.

**Not yet complete:** a constrained host-rendered plugin UI contribution API, the developer package/signing tool, a sample end-to-end plugin, full on-device acceptance, and release packaging. The current runtime path has passed CI build/test/lint, but it has not yet been validated on a physical Android device.

## Build

Requirements: JDK 17, Android SDK 36, and an Android-capable Gradle environment.

~~~sh
./gradlew --no-daemon :app:assembleDebug
~~~

The project includes its Gradle Wrapper. CI also runs the dependency-free security tests and Android lint.

## Latest verified CI build

- Workflow run: https://github.com/PeareMichael/Extenza/actions/runs/51440399077
- Result: dependency-free tests, :app:assembleDebug, :app:lintDebug, and debug APK artifact upload passed.
- Artifact: ext​enza-debug-apk, ID 17708405966, size 2,430,008 bytes.
- Archive digest: sha256:7c5445ee603dd7dff501a3ee0bee3b617d066635b869a42f44d05d8afa275854.

Download the APK from the workflow run's Artifacts section. It is a debug build, not a production release.

## Security and project records

- Current project status: docs/PROJECT_STATUS.md
- Current continuation checkpoint: docs/CONTINUATION_CHECKPOINT.md
- Plugin security threat model and API contract: PLUGIN_SECURITY_THREAT_MODEL_AND_API_CONTRACT.md

CI success is not a substitute for physical-device testing, Android Keystore key-loss testing, or an independent security review.