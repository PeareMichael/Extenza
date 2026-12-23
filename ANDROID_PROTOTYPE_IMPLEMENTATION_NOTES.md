
## Plugin creator signed export and Activity recreation — CI accepted — 2026-12-23

- Plugin creator now offers **Build & install** and **Build & export**. Export creates the same signed ZIP using the device-local Android Keystore publisher identity and writes it through Android's document picker.
- Export is bounded by the package archive size limit; filename components are sanitised; cancel, missing document provider, and I/O failures are reported and temporary files cleaned.
- Pending export is saved across Activity recreation using only the filename. Restore canonicalises the path and requires the file to remain directly inside private app cache.
- CI run 51455125370 (#162) passed all dependency-free tests, Android debug assembly, lint, and artifact upload at commit bcb90f8e847f614f5f4482da4b609a3d5de0e07a.
- Artifact ext​enza-debug-apk ID 17715165771, ZIP SHA-256 5bc0fa16d0791e1c20ac5528a6f6b5181c12f18fb21200c333aa2cb0f15fc2bc. Debug candidate only.
- The GitHub release downloader redirect policy and lifecycle contract are both part of the standard test runner and passed in this CI run. Earlier note saying a matching CI run was unverified is superseded by this result.
- Physical-device export/import and plugin execution are still unverified. Production signing and final APK are outstanding.

## Host-dispatched plugin lifecycle v1 — CI accepted — 2026-12-23

- Plugin entry points may define optional async callbacks on globalThis.extenzaPlugin.
- Host invokes onStart after the signed entry point has loaded. On Stop, a dedicated serial executor invokes onStop with a two-second deadline, then closes the port, isolate, and sandbox. Callback failures/timeouts do not prevent termination. Stop callbacks must not rely on host capability requests.
- Admin Diagnostics sample now uses this host-dispatched contract rather than self-starting; manifest payload size and SHA-256 were refreshed and read back.
- PluginLifecycleContractSelfTest adds eight dependency-free contract assertions.
- CI run 51453749658 (#157) passed all dependency-free tests, Android compilation, debug assembly, lint, and APK artifact upload at source commit d3078274c58420d90cfd915c6bf8388dd0c23920.
- Artifact ext​enza-debug-apk ID 17714092162, ZIP SHA-256 801eeebea0f8d25444d4804dc66efb4884cdb9383d0aea0644ea328711c434a6. Debug candidate only; physical-device acceptance remains outstanding.

## GitHub release downloader hardening — CI accepted — 2026-12-23

- GitHubReleasePackageDownloader disables automatic HTTP redirects and follows a maximum of five hops manually.
- Each destination is checked before connection: HTTPS only; GitHub, api.github.com, release-assets.githubusercontent.com, objects.githubusercontent.com, or GitHubusercontent subdomains; no user-info, non-standard port, or fragment.
- GitHubHttpsRedirectPolicySelfTest adds 19 dependency-free assertions covering trusted destinations, spoofed hosts, scheme and authority tricks, and relative/absolute redirects.
- CI run 51453110317 (#151) passed the complete dependency-free suite, Android debug assembly, lint, and APK artifact upload on source commit 3f08b600646104914b47be2cb54fbcafa634798b.
- Artifact ext​enza-debug-apk ID 17712862377, ZIP SHA-256 65f980bb7be51d6dfdbae50e877859121bd31ca1bc6b6ec6d498ed48df298bf2. This is a debug candidate only, not final release evidence.
# EXTENZA — Android Browser Implementation and Verification Notes

**Status:** Native Android browser prototype implemented; automated build and static/unit validation passing. Physical-device and production-release acceptance remain open.
**Last verified:** 2026-12-23

## Implemented browser baseline

- Native Android application written in Java with platform Android Views.
- Browser engine isolated behind the engine-neutral `BrowserEngine` contract.
- Android System WebView is the current renderer implementation.
- Search/address input with URL resolution, Go, Back, Forward, Reload and Stop controls.
- Dark EXTENZA visual shell with brand mark and transport status.
- HTTP and HTTPS navigation only; non-web schemes are rejected.
- HTTPS is identified as secure transport; HTTP is visibly labelled not secure.
- TLS certificate errors are cancelled; there is no proceed/ignore path.
- WebView file/content access and file-origin cross-access are disabled.
- Mixed content is blocked; Safe Browsing enabled where supported; third-party cookies disabled.
- No privileged JavaScript bridge is registered for websites.
- Web geolocation and media permission requests are denied by default.
- Pop-up windows are blocked and reported; file chooser requests are safely declined.
- Download requests are routed through Android DownloadManager, restricted to HTTP(S), with sanitised filenames and visible completion notifications.
- Renderer-process exit recreates the engine and attempts to restore the last allowed URL.
- Plugin management is separate from browser core. Plugin packages are validated and signature-checked, publisher trust is reviewed, capabilities require explicit user permission, and plugins execute in the isolated JavaScriptSandbox runtime.
- GitHub link installer supports public repositories/releases and sends downloaded ZIP packages through the existing package validation and trust flow.

## Automated verification

The current GitHub Actions workflow on app-source commit `a8d4a5c1e0df0275983ab006906e8355a0e63df9` passed run `51451091344` (#140):
- Dependency-free Java self-test suite, including address resolution, package validation/build/store, signature verification, permission broker, UI panel contract, grant/lifecycle/publisher trust stores, namespace and navigation state.
- Android `:app:assembleDebug`.
- Android `:app:lintDebug`.
- Debug APK artifact upload.

The debug artifact is a test candidate only. It is not a production-signed release and has not been accepted on the target handset.

## Known boundaries and remaining acceptance

1. System WebView remains the chosen provisional engine; its provider version and behaviour must be recorded on the target device.
2. Browser tabs, history, bookmarks, settings, private sessions, popup windows and file upload are intentionally not part of the minimal first browser scope.
3. Download handling is implemented but must be exercised on the target device, including denied/failed downloads, large files, duplicate filenames and Android notification/storage behaviour.
4. Plugin host v1 exposes a narrow permission-gated native information panel, not arbitrary plugin HTML or custom browser chrome. The Admin Diagnostics sample is a starter skeleton. The host dispatches optional async `onStart/onStop` callbacks through the version-1 `globalThis.extenzaPlugin` contract. Stop callbacks are best-effort and bounded before sandbox closure.
5. CI does not prove real-device behaviour. Target Samsung Galaxy A14 acceptance must cover install/launch, navigation, HTTPS/TLS failures, HTTP warning, downloads, offline/error recovery, renderer recovery, plugin build/sign/trust/permission/run/stop/remove, and Keystore persistence/invalidations.
6. Release signing is not configured in the repository. A production signing identity must be controlled by the user, stored securely, and never committed to Git.
7. Final release packaging must include a signed APK, verify package identity/version/signature, and preserve a checksum and build provenance.

## Next sequence

1. Add/extend automated regression coverage for any code changes before final build.
2. Complete target Samsung handset acceptance and record evidence.
3. Resolve any device findings.
4. Configure secure release signing without exposing credentials.
5. Build and inspect the signed release APK; publish the download only after verification.


## GitHub release downloader hardening — 2026-12-23

- Redirect handling is manual and bounded to five hops. Automatic HTTP redirect following is disabled.
- Each destination is parsed and checked before connecting: HTTPS only, explicit GitHub/API/release-asset hosts or GitHubusercontent subdomains, no user-info, no non-standard port, and no fragment.
- Added dependency-free regression tests for trusted hosts, lookalike domains, invalid schemes, URL credential/port/fragment tricks, and relative/absolute redirect resolution. Nineteen assertions passed locally on Java 17.
- The regression test is included in the standard dependency-free test runner. A matching GitHub Actions Android build/lint run has not yet been verified.
