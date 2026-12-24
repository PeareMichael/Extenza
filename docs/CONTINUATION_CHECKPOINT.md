
## Plugin developer package export and recreation safety — CI accepted (2026-12-23)

- Added a second action to the native plugin creator: **Build & export** signs the package using the device-local Android Keystore identity and saves the signed ZIP through Android's document picker. **Build & install** remains the local install path.
- Export flow applies a bounded archive-size check, sanitises the suggested filename, handles cancellation and missing document providers, and removes the temporary archive after completion/failure.
- Pending export state now survives Android Activity recreation. Only the generated archive filename is saved; restoration canonicalises the candidate and requires it to be a regular file directly inside EXTENZA's private cache. Finishing the Activity cleans up a pending archive.
- CI run 51455125370 (#162) passed all dependency-free tests (including 44 URL resolver, 19 GitHub redirect, 8 lifecycle, 26 package validator, 15 package store, 27 signature, 11 builder, 17 permission broker, 12 UI panel, 14 grant store, 5 navigation, 20 lifecycle-store and 14 publisher-trust assertions), Android debug assembly, lint, and debug artifact upload on commit bcb90f8e847f614f5f4482da4b609a3d5de0e07a.
- Artifact ext​enza-debug-apk ID 17715165771, ZIP size 2,454,809 bytes, SHA-256 5bc0fa16d0791e1c20ac5528a6f6b5181c12f18fb21200c333aa2cb0f15fc2bc. Debug candidate only; not production-signed or device-accepted.
- The signed ZIP can be uploaded by the user as an asset on a public GitHub Release and installed using the existing GitHub-link flow. Publisher identity remains device-local; a different device must independently review the publisher fingerprint and explicitly approve trust and permissions.

**Next exact action:** perform source-level review of plugin lifecycle shutdown, async export result handling, and trust/permission UX; add missing regression coverage. Then complete end-to-end device acceptance on the Samsung handset and production signing handoff. PR #1 remains draft/open/unmerged; main remains unchanged.

## Host-dispatched plugin lifecycle v1 — CI accepted (2026-12-23)

- Added a versioned host-owned lifecycle contract: plugin entry points may define optional async callbacks on the plain object globalThis.extenzaPlugin.
- The isolated runtime invokes onStart only after the signed entry point has loaded. A failed or timed-out start fails closed.
- Stop marks the session closed immediately, then dispatches optional onStop on a dedicated serial stopper executor with a two-second deadline before closing the MessagePort, isolate, and sandbox. Callback failure/timeout cannot prevent sandbox termination. Stop callbacks must not depend on host capability requests.
- Updated the separate Admin Diagnostics starter to expose globalThis.extenzaPlugin, removed its self-start call, and documented the host-dispatched lifecycle. Updated the manifest's main.js byte size and SHA-256; read-back confirmed 2,599 bytes and digest c132e413e5e0df00bf5ad2df3020501d9b371edbe8d59b7712dd866ee2ce22a2.
- Added PluginLifecycleContract and eight dependency-free assertions. The standard self-test runner now executes both lifecycle and GitHub redirect contract tests.
- CI run 51453749658 (#157) passed all self-tests, including eight lifecycle and 19 redirect assertions, Android Java compilation, :app:assembleDebug, :app:lintDebug, and debug APK artifact upload on source commit d3078274c58420d90cfd915c6bf8388dd0c23920.
- Artifact ext​enza-debug-apk ID 17714092162, ZIP size 2,452,221 bytes, SHA-256 801eeebea0f8d25444d4804dc66efb4884cdb9383d0aea0644ea328711c434a6. Debug test artifact only; not final release or device acceptance.
- The lifecycle callback protocol is build- and contract-test-validated but not yet exercised on a physical Android device. The sample's actual build/sign/trust/permission/run/stop/uninstall path remains unverified on the target handset.

**Next exact action:** continue validating plugin developer packaging and manager/runtime failure paths; then perform the target-device acceptance sequence and release-signing handoff. PR #1 remains draft/open/unmerged and main remains unchanged.

## GitHub release redirect hardening — CI accepted (2026-12-23)

- Implemented manual, bounded HTTPS redirect handling in GitHubReleasePackageDownloader. Automatic redirect following is disabled; each redirect destination is checked before connecting against the explicit GitHub release/API asset host allowlist and GitHubusercontent subdomains. The chain is limited to five hops.
- Rejected HTTP destinations, untrusted lookalike domains, user-info, non-standard ports, fragments, malformed locations, and excessive redirects.
- Added GitHubHttpsRedirectPolicy and 19 dependency-free regression assertions; wired them into scripts/test-address-resolver.sh.
- CI run 51453110317 (#151) passed on app-source commit 3f08b600646104914b47be2cb54fbcafa634798b: all dependency-free self-tests (including all 19 redirect-policy assertions), :app:assembleDebug, :app:lintDebug, and debug APK artifact upload.
- Artifact ext​enza-debug-apk ID 17712862377, ZIP size 2,451,541 bytes, SHA-256 65f980bb7be51d6dfdbae50e877859121bd31ca1bc6b6ec6d498ed48df298bf2. This is a CI debug candidate only; it is not a production-signed release or physical-device-accepted build.
- CI initially caught one stale call to the removed redirect validator; the call was removed and the corrected source passed run #151. The failed run was not treated as acceptance.
- PR #1 remains draft/open/unmerged; main remains unchanged.

**Next exact action:** continue implementation of the host/sample lifecycle and developer package workflow, then complete target-device browser/plugin/Keystore acceptance. Production signing and final APK remain gated on user-controlled signing material and acceptance evidence.

## GitHub release redirect hardening — 2026-12-23

- Added a strict HTTPS destination policy for public GitHub release downloads. Every URL in the redirect chain is checked before a request is made; only GitHub's explicit release/API asset hosts and GitHubusercontent subdomains are accepted.
- Disabled automatic HttpURLConnection redirect following. The downloader now resolves redirects itself, validates each hop, and stops after five redirects. It rejects HTTP, untrusted hosts, user-info URLs, non-standard ports, fragments, malformed locations, and excessive redirect chains.
- Added dependency-free regression coverage for accepted GitHub hosts, spoofed lookalike domains, non-HTTPS URLs, user-info/port/fragment tricks, absolute and relative redirects. The 19 assertions passed in a local Java 17 run.
- Updated scripts/test-address-resolver.sh so the redirect-policy regression test is part of the standard CI self-test suite.
- Source files read back from the feature branch after commit: GitHubReleasePackageDownloader.java, GitHubHttpsRedirectPolicy.java, GitHubHttpsRedirectPolicySelfTest.java, and the updated test runner.
- No GitHub Actions run was returned for this change at the time of this checkpoint; Android compile/lint and the full workflow remain unverified for this batch. Do not mark it CI-passed until a matching run completes.
- PR #1 remains draft/open/unmerged. main has not been changed. Existing browser/plugin/device acceptance and production-signing gates remain open.

**Next exact action:** obtain a CI run for the redirect-hardening source batch; then continue with the end-to-end Admin Diagnostics plugin build/sign/install/trust/permission/run/stop/uninstall path and target-device acceptance.
## GitHub-link installer implementation — 2026-12-23

- Feature branch: feature/github-link-plugin-install; draft PR: https://github.com/PeareMichael/Extenza/pull/1.
- Added Plugins → Install from GitHub link. It accepts a public repository URL (latest release), a tagged/latest release URL, or a direct GitHub release asset URL.
- The installer downloads only .zip release assets, enforces HTTPS and a 20 MiB compressed-size ceiling, uses bounded timeouts, and rejects redirects outside GitHub's trusted HTTPS asset hosts.
- Downloaded packages enter the existing signed-package validation and publisher fingerprint review flow. They remain disabled until the user explicitly reviews and saves permissions. No silent publisher trust or execution.
- Public GitHub repositories only. Private-repository authentication and automatic updates are not part of this change.
- README now documents the supported links and release-asset format.
- Validation: CI run 51450200120 passed all dependency-free tests, Android debug assembly, lint, and APK artifact upload at app-source commit 7d2a718a8f6a80822553e2d00b4416cc97a373c6. Artifact ext​enza-debug-apk ID 17712666996, ZIP size 2,451,123 bytes, SHA-256 b8108e86363a57ef027aee0ed6f442c5a5065494554f622340a4b0165db3d8d7. This remains a debug candidate, not a production-signed or device-accepted release.
- Still required before final handoff: successful CI build/test/lint, end-to-end sample plugin build/sign/install/trust/permission/run/stop/uninstall, target-device browser and plugin-runtime acceptance, and final APK production/verification. Do not mark finished or claim a release APK until these pass.

# EXTENZA — Continuation Checkpoint

**Current branch:** feature/github-link-plugin-install (draft PR #1; main unchanged). **Latest app-source commit tested by CI:** 7d2a718a8f6a80822553e2d00b4416cc97a373c6.
**Latest CI:** run 51447946369 (#128) passed dependency-free tests, Android debug APK assembly, lint, and artifact upload. This includes the dedicated native panel contract tests.
**Debug artifact:** ext​enza-debug-apk, ID 17711782103, ZIP size 2,446,500 bytes, archive SHA-256 a807f7d10217fb9d6284f52ffaa22ffb3b98c6b295d460455044b451378dddbb.
**Extracted APK:** 2,483,360 bytes; SHA-256 72d599c38341349c53bdb6e072046dd94fd6bac22bb033509dbae3f145013c1a. It is an installable debug candidate for device acceptance, not a production-signed release.
**Current priority:** complete end-to-end sample plugin validation and target-device acceptance before declaring the final plugin-ready handoff.

## Current verified state
- Native Android browser core includes search/address, HTTP(S) rendering, essential navigation, TLS certificate rejection, safe WebView defaults, renderer recovery, and HTTP(S) downloads.
- BrowserEngine keeps the browser shell separate from the WebView adapter.
- The main screen and Plugins manager use the approved premium dark/cyan refinement; physical-device visual acceptance remains pending.
- Signed package validation, publisher trust/revocation, explicit capability grants, isolated AndroidX JavaScriptSandbox execution, authenticated lifecycle state, and per-plugin authenticated storage are integrated.
- Five capabilities are registered: navigation-origin read, plugin storage read/write, toast, and the constrained native information panel.
- `ui.panel.show` accepts only a strict two-field text payload, is permission-gated and rate-limited, and renders in host-owned native UI with the calling plugin ID shown in trusted chrome. It does not load HTML or inject the open-web WebView.
- The in-app plugin creator can build and sign a plugin with the device's Android Keystore, install it locally, and present permission decisions.
- The separate Admin Diagnostics starter repository demonstrates the panel request and documents the in-app build/install steps. It contains no private signing key or pre-signed archive.
- The dependency-free panel contract tests cover exact payload fields, text lengths, and control-character rejection. The test runner is executable (mode 100755).
- CI run 51447946369 (#128) passed tests, Android assembly, lint, and artifact upload. This does not prove physical-device behavior.

## Next exact work
1. On the target Android device, use Plugins → Create plugin to build the Admin Diagnostics starter from the sample repository's `plugin/main.js`, enable navigation-origin and panel capabilities, review grants, and run it. Verify that the panel identifies the plugin; then stop and uninstall it.
2. Complete physical-device acceptance: launch, address/search, HTTP/HTTPS, back/forward/reload/stop, offline/failure handling, downloads, TLS rejection, renderer recovery, accessibility/layout, JavaScriptSandbox support, and Android Keystore behavior.
3. Fix only defects found by acceptance, then produce and inspect the final versioned APK.
4. Keep the final artifact clearly labelled as debug or release-signed. Do not claim device acceptance or production signing without evidence, and do not publish publicly without approval.

Plugins remain optional. Ordinary browsing must work if the plugin runtime is unavailable, disabled, or removed.

## Authenticated lifecycle and plugin data foundations — 2026-12-23

- Source commit `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac` passed CI run `51437681730`: dependency-free tests, Android debug APK assembly, lint, and artifact upload.
- Artifact `extenza-debug-apk`, ID `17706632239`, size 2,424,800 bytes, archive digest `sha256:b28f5eb061bcf8128a5208629638e2175ec46f514f7b37dbd9c65360cd606b13`.
- `FilePluginLifecycleStore` uses a dedicated Android Keystore HMAC key and binds enablement to plugin ID/version, publisher fingerprint, and signed archive SHA-256. Registry reads the exact identity; mismatched identity is disabled. Lifecycle state is removed on uninstall.
- `PluginNamespaceStore` uses a dedicated Android Keystore HMAC key, per-plugin namespaces, bounded JSON values/keys/quotas, atomic writes, and uninstall cleanup. Namespace data does not cross plugin IDs.
- `PluginCapabilityDispatcher` handles the current limited navigation metadata and plugin storage capability contract; `PluginHostCapabilityHandler` provides runtime callback handling for storage. Neither is yet connected to a persistent runtime controller or user-facing enable/disable flow.
- Next exact action: create the app-scoped runtime controller; connect verified installed packages to `PluginJavaScriptRuntime`, `PluginPermissionBroker`, lifecycle store, navigation snapshot, and namespace store. Add explicit Enable/Start/Stop/Disable UI and stop sessions on key revocation or uninstall. Keep plugin execution disabled until this end-to-end path passes tests.


## Successful plugin capability/storage validation — 2026-12-23

- Current branch at documentation checkpoint: `0a1f8e54c8e8febd861f63407d5e8e42d9e283b0`.
- Tested source commit: `cf3b3c5d06d8d1bd9f673742825882d1e8aedbac`; follow-on checkpoint commits did not change the tested source tree.
- CI run `51437681730` passed: dependency-free test harness, Android debug APK assembly, lint, and artifact upload.
- Artifact: `extenza-debug-apk`, ID `17706632239`, 2,424,800 bytes, archive digest `sha256:b28f5eb061bcf8128a5208629638e2175ec46f514f7b37dbd9c65360cd606b13`, expiry 2026-12-30.
- The successful batch includes plugin-scoped authenticated storage, dedicated Android Keystore HMAC key, safe storage cleanup on uninstall, origin-only navigation snapshot dispatch, and bounded storage read/write capability handling.
- Important limitation: the dispatcher is not yet connected to `PluginJavaScriptRuntime`; plugins remain disabled. CI is not physical-device validation and does not establish Android Keystore behaviour on the target handset.
- Next exact work: integrate the dispatcher with the sandbox runtime; add an explicit lifecycle controller and host-owned UI contribution mechanism; verify permission checks, publisher revocation, timeout/stop, and recovery before enabling plugins.


## Lifecycle recovery test helper fix — 2026-12-23

- CI run `51438352695` failed in `PluginPackageSignatureSelfTest.equal` at line 192 because the helper called `expected.equals(actual)` when expected was null. The failure occurred at the assertion that uninstall removed lifecycle consent.
- Corrected the test helper to compare null safely. No production code changed in this fix.
- Next: validate the full test/build/lint workflow on the new commit.


## Browser visual refinement — 2026-12-23

- User feedback: the working browser needs a more professional, refined, futuristic appearance.
- Applied a focused native-Android UI polish in `app/src/main/java/com/extenza/browser/MainActivity.java`: deeper midnight palette, more deliberate spacing, EXTENZA brand tagline, rounded outlined address surface, compact icon-led navigation controls with accessibility descriptions, refined status chip, and a framed dark WebView surface.
- Updated `app/src/main/res/values/styles.xml` to align Android system bars and theme accent with the updated palette.
- Scope is presentation only. Browser engine, URL policy, navigation callbacks, downloads, renderer recovery, plugin manager entry point, and plugin architecture were not intentionally changed.
- Source commits: MainActivity `41a56c08824a56ee0dd3be8cae339426a9a5e549`; theme `19549a01b373200559bb3095008198f6a01d5bcf`.
- Validation: CI/build result not yet checked at this checkpoint. Do not claim the visual update is build-verified until the push workflow result is inspected. Physical-device appearance still requires user/device acceptance.
- Next: inspect CI for the theme commit, fix any build/lint regression, then proceed with remaining browser acceptance gates.


## Refined browser APK handoff — 2026-12-23

- User approved a more professional, refined futuristic appearance. The main Android browser screen now uses the deeper midnight palette, refined spacing, EXTENZA brand line, rounded outlined address/search surface, icon-led navigation controls, status chip, and framed WebView surface. Android system theme colours match.
- Theme lint issue found on API 26 compatibility was corrected by removing the API 27-only navigation-bar theme attribute; minimum SDK remains 26.
- Final source commit: `7a08eed73dc39d3faef14cb95ada6f8c11ff26fe`.
- CI run `51444465192` passed dependency-free test suite, `:app:assembleDebug`, `:app:lintDebug`, and APK artifact upload.
- Artifact `extenza-debug-apk`, ID `17707779315`, ZIP SHA-256 `fe780443fcf876e804d670d9f35ac179a5a660e1720595ae89a665ff08f35e30`.
- Extracted APK: `app-debug.apk`, 2,480,536 bytes, SHA-256 `22761461427152ce9b88ff7dc941a7c179713aa08bc46a6d8a081c65e5ccb468`.
- Verified APK archive integrity and saved persistent copy to Library at `/EXTENZA/EXTENZA-0.1.0-debug.apk`.
- This is a CI-generated, debug-signed installable APK (application ID `com.extenza.browser.debug`), not a production-signed release. No production signing key or public release was created.
- Physical-device appearance, navigation, download, offline, and Android Keystore acceptance have not been performed by CI and remain unverified.
- The separate minimal Admin Diagnostics sample-plugin skeleton has since been created and verified; see the later checkpoint below. Keep it separate from browser core and retain the outstanding device acceptance checks.


## Admin Diagnostics sample-plugin framework verification — 2026-12-23

- Located the dedicated sample repository: https://github.com/PeareMichael/-Adim-diagnostics-plugin (default branch `main`); GitHub confirms write access.
- Latest recorded sample framework commit: `5212ae535807746f44695250b80664d6d354e6fa` (`Add Admin Diagnostics plugin framework files`).
- Read back and verified `README.md`, `manifest.json`, `plugin/main.js`, and `plugin/ui/README.md`.
- Independently recomputed the exact UTF-8 byte sizes and SHA-256 digests for both payload files; they match the manifest declarations (main.js: 1,849 bytes; UI placeholder README: 527 bytes).
- Scope matches the approved minimal starter: manifest/capability declarations, isolated runtime entry point, example storage/navigation calls, lifecycle method convention, and a clearly inactive UI placeholder. It is not a full diagnostics suite.
- Important integration boundary: current EXTENZA runtime does not dispatch formal plugin lifecycle callbacks or render plugin HTML/UI contributions. The sample README correctly documents these limitations. No private signing key or fabricated publisher signature is present; package is not yet a trusted installable plugin.
- Next: keep sample separate from browser core; complete the versioned host-owned plugin UI contribution/lifecycle contract and developer package/signing workflow, then package and validate the sample against the real host. Physical-device browser and Android Keystore acceptance remain outstanding. Do not claim the sample is installable or device-validated yet.


## Final plugin-ready handoff target — confirmed 2026-12-23

User confirmed that the first handoff must be both visually refined and ready to install/use plugins immediately. Do not call the browser finished or hand over the final APK until the complete target is met:
- Consistent polished native appearance across browser and Plugins manager.
- Signed plugin package import/build, publisher trust/review/revocation, explicit capability decisions, isolated runtime, safe stop/disable/uninstall and recovery.
- Implemented, versioned, host-rendered plugin UI contribution contract with a safe extension surface (no arbitrary plugin HTML/JS in the open-web WebView).
- Separate Admin Diagnostics starter plugin successfully packaged, installed, trusted, permission-reviewed, started, stopped, and removed through the actual host.
- Automated tests/build/lint plus physical Android acceptance, including browser navigation/download/offline/renderer recovery and Android Keystore behavior.
- Final installable APK generated and saved for user download only after acceptance.

### Plugins manager visual refinement — 2026-12-23
- Updated native Plugins manager palette to match the browser's midnight surfaces and cyan accent.
- Added rounded outlined cards, status surface, editor surfaces, consistent control sizing, and matching checkbox tint.
- Source commit 5b2cf4f415be798952c28733ca8c08b6057b3fca.
- CI validation for this change is pending; do not mark it passed yet.
- Plugin UI contribution contract and real sample package end-to-end validation remain the next major implementation work.


## Latest branch build read-back — 2026-12-23

- App-code commit covered by CI: `1e0f0521ba14f1b0e5da4368e74b9bcb68033ca0`. Subsequent branch commits in this checkpoint are documentation/PR-record updates only. PR #1 remains draft/open and unmerged; `main` remains unchanged.
- Verified latest-head GitHub Actions run: [51450544418](https://github.com/PeareMichael/Extenza/actions/runs/51450544418), run #137, completed successfully. The single job completed dependency-free tests, Android debug assembly, lint, and debug artifact upload.
- Latest artifact: `extenza-debug-apk`, ID `17711567460`, ZIP size 2,451,121 bytes, SHA-256 `4d27f1a787293bf3196855581df1a5645591ae1a1046f87efb1dc8465862da80`. Archive was downloaded and inspected; it contains `app-debug.apk` (2,487,924 bytes). This is a debug-signed install candidate only, not a final release or device-accepted build.
- No physical Samsung Galaxy A14 acceptance has been performed. No production signing identity/keystore has been supplied or configured.
- Next exact work: finish the real sample plugin end-to-end acceptance path and automated coverage; then target-device browser/plugin runtime validation; resolve any findings; only then prepare and verify the final handoff APK. Do not claim completion based on CI alone.


## Continuation verification — 2026-12-23 22:17 UTC

- Re-read draft PR #1. Current head: `a8d4a5c1e0df0275983ab006906e8355a0e63df9`; PR remains open, draft, unmerged, targeting `main`. No merge or main-branch write was performed.
- Current-head CI run `51451091344` (#140) completed successfully on that exact head. Its job passed the dependency-free test script, Android `:app:assembleDebug`, `:app:lintDebug`, and debug APK artifact upload.
- Artifact: `extenza-debug-apk`, ID `17710729185`, 2,451,121-byte ZIP, digest `sha256:acf79b77e7efd87f6cf982cc90d4d85e6f190ce43c5a492d46317abd0b076c0a`. This is a debug-signed candidate only, not the final production release APK and not physical-device accepted.
- Re-read the Admin Diagnostics sample repository. It remains the approved minimal skeleton. The current host supports the narrow, permission-gated `ui.panel.show` native dialog; it does not expose arbitrary plugin HTML or custom browser chrome. Host-dispatched optional async `onStart/onStop` callbacks are now implemented through the version-1 `globalThis.extenzaPlugin` contract; Stop callbacks are best-effort and bounded before sandbox closure.
- Current target still requires actual target-device acceptance (Samsung Galaxy A14), including plugin build/sign/trust/permission/run/stop/remove, browser navigation/download/TLS/offline/recovery, and Android Keystore behaviour. These cannot be certified from CI.
- Release signing is not configured in `app/build.gradle.kts`; no production keystore was supplied. Do not claim a production-signed APK. Before a distributable release, configure a user-controlled signing identity safely; never commit keystore material or passwords.
- Next: strengthen automated plugin-contract/package-path coverage where it can run in CI without weakening the sandbox; then complete the target-device acceptance and produce a signed, inspected release APK. Keep PR #1 unmerged unless explicitly approved.


## Continuation — implementation audit and documentation refresh (2026-12-23)

- Audited the current Android browser shell, WebView engine adapter, manifest, GitHub release downloader, and test runner on the feature branch.
- Confirmed the browser already implements HTTP(S)-only navigation, visible HTTP insecurity indication, TLS error cancellation, restricted WebView file/content access, disabled website privileged bridge, blocked popups, declined file chooser, denied web permissions by default, DownloadManager handoff, and renderer recovery. These were missing from an older implementation-notes document, not missing from the source.
- Confirmed the dependency-free test script compiles and runs the package builder/validator/signature, permission broker, UI panel, grant/lifecycle/publisher trust, namespace and navigation self-tests in addition to address resolution. There is no Android instrumentation/device test source set yet.
- Refreshed `ANDROID_PROTOTYPE_IMPLEMENTATION_NOTES.md` to reflect actual implemented browser functions, current CI evidence, intentional scope boundaries and remaining device/release gates. The update was read back successfully; documentation commit `a8051e93354476c5e3db1ce45a4da38bebeb0279`.
- No app source was changed in this continuation and no new CI run was triggered. The last app-source commit remains `a8d4a5c1e0df0275983ab006906e8355a0e63df9`, whose CI run `51451091344` passed. Latest branch head after documentation updates: `a8051e93354476c5e3db1ce45a4da38bebeb0279`.
- Still open: Samsung Galaxy A14 real-device acceptance, plugin end-to-end UI flow on that device, Keystore persistence/behaviour, and user-controlled production signing followed by signed APK verification. No final release APK exists yet.
- PR #1 remains draft, open and unmerged. Keep `main` unchanged until review/approval.


## Plugin authoring workflow decision — 2026-12-23

- Accepted workflow: develop plugin source collaboratively in ChatGPT; keep each plugin's source in its own GitHub repository; publish the EXTENZA-signed ZIP as a GitHub Release asset; install through EXTENZA's GitHub-link installer.
- ChatGPT is the collaborative authoring workspace, not a signing authority. Private keys and keystore passwords remain under the user's/publisher's control and must never be committed or pasted into chat.
- EXTENZA retains explicit publisher fingerprint trust and per-capability permission review. No silent trust, auto-install, auto-activation, or automatic permission grants.
- Added docs/PLUGIN_AUTHORING_WORKFLOW.md and linked it from README.
- This records the intended ecosystem workflow; it does not claim plugins are automatically created, signed, published, or tested by ChatGPT.


## Runtime shutdown race hardening — CI accepted — 2026-12-23

- Source commits: 0b5b80da5f2cccf0c3b5e643ed1cbfc77708b912, 906abf51d1e1caf25bb3ef69555df79f04c9676a, and 2bec8f7f72a199a2c5393db1b7b07b979593dbde.
- RuntimeSession.close now marks the PluginSession stopped immediately before dispatching the bounded host-dispatched onStop callback. This prevents further broker authorization while shutdown is pending.
- Queued host-rendered plugin panels and toast notifications re-check the host session's active state on the main thread and suppress stale UI after stop/revocation. The main-thread check does not perform signature-store I/O.
- Read-back verified both changed Java files on feature/github-link-plugin-install.
- CI run 51456289482 (#165) passed dependency-free tests, Android debug assembly, lint, and debug artifact upload on source commit 2bec8f7f72a199a2c5393db1b7b07b979593dbde.
- Artifact ext​enza-debug-apk ID 17714207303, ZIP size 2,454,934 bytes, SHA-256 63a0ac7a66313e52844863836326914fbe2fbe7f8f4891db063c9f45f5efb74f. Debug-only candidate; not a production-signed or device-accepted release.
- PR #1 remains draft/open/unmerged; main remains unchanged.

**Next exact action:** continue source-level review of package install/trust and capability dispatch failure paths, adding focused regression coverage where useful. Then complete the target-device browser and plugin acceptance sequence. PR #1 remains draft/open/unmerged; main remains unchanged.


## Publisher first-use review UX — validation pending — 2026-12-23

- Source commits: 3329ccc97b6e24edea31b91fcf7d794ce6cf6224 and 85ecd48592e3409aae2008dd7fed6beb8be7bc74.
- First-use publisher trust review now displays plugin ID, package identity, valid-signature/untrusted-key status, and every requested capability with its host purpose, risk classification, and publisher-provided reason before the user trusts the key.
- The review is scrollable for longer capability lists. The zero-capability status now accurately explains that the plugin remains disabled until the user explicitly chooses Enable & run.
- Read-back confirmed the updated PluginManagerActivity source on feature/github-link-plugin-install.
- CI run #165 (51456289482) passed the prior shutdown-race source batch at 2bec8f7f72a199a2c5393db1b7b07b979593dbde. No matching workflow run has yet been returned for the later publisher-review UI commits; do not treat those later changes as CI-accepted until verified.

**Next exact action:** obtain a successful CI run for latest source commit 85ecd48592e3409aae2008dd7fed6beb8be7bc74; then continue source review and device acceptance. PR #1 remains draft/open/unmerged; main remains unchanged.


## Storage capability stop-race hardening — validation pending — 2026-12-23

- Source commits: 561a9560c0d69e3329c23f424b56bb26907fe67e, 5d53f499a0741d54c69278160d5bc9bdd81878ea, and e25d1722b9fbe39ce6a9e06ead86c3a349b47d46.
- Activation, disable, stop and quarantine transitions now share the session monitor. Latest source commit is e25d1722b9fbe39ce6a9e06ead86c3a349b47d46.
- Source review found a narrow race: a storage read/write could pass the handler's initial active-session check, then overlap a concurrent plugin stop before the storage operation completed.
- PluginSession disable/stop/quarantine transitions are now synchronized. Host plugin storage reads/writes re-check active state while holding the same session monitor, so stop waits for an already-running storage operation and no new operation starts after stop has completed.
- Read-back verified both changed Java files on feature/github-link-plugin-install.
- CI run #169 (51456950264) for 5d53f499a0741d54c69278160d5bc9bdd81878ea was cancelled when the branch advanced; its test/build step did not complete, so it provides no acceptance evidence. CI run #170 (51457035468) passed dependency-free tests, Android debug assembly, lint and artifact upload for source commit e25d1722b9fbe39ce6a9e06ead86c3a349b47d46.
- Debug APK artifact: ext​enza-debug-apk, artifact ID 17715781197, 2,455,389 bytes, SHA-256 446c3b028347f207542bf7a7c791bc631a5b897b97861f3bdf6c17d2f00c2969. This is an installable debug candidate for initial user testing, not a production release.. Do not mark the latest source as CI-accepted until #170 completes successfully.
- Previous publisher-review source commit 85ecd48592e3409aae2008dd7fed6beb8be7bc74 passed CI run #168 (51456665960): dependency-free tests, Android assembly, lint and debug artifact upload. Artifact 17715341016, 2,455,296 bytes, SHA-256 c105b1c6d516ecd5ac4f8d376d8175340c11f45134514a9c3173327e96a19125. Debug-only, not a production release.

**Next exact action:** begin target-device acceptance with the debug candidate, including browser navigation/security/download/recovery and Admin Diagnostics plugin install/trust/permissions/lifecycle/storage. Then fix findings and complete production signing/release validation. PR #1 remains draft/open/unmerged; main remains unchanged.

# EXTENZA — Master development checklist (user-approved, 2026-12-23)

**Current goal:** Get the complete Android app ready to download, install and install plugins. No Play Store launch for now.

## Browser app
- [x] Premium EXTENZA design
- [x] Native Android browser
- [x] Search and address bar
- [x] Back, forward, reload and stop
- [x] HTTPS and browser security foundations
- [x] Downloads and renderer recovery

## Plugin installation readiness
- [x] Plugin manager
- [x] GitHub-link installation
- [x] Signed plugin package validation
- [x] Publisher trust and permissions
- [x] Plugin runtime and lifecycle foundations
- [ ] Final plugin integration diagnostics — **deferred until after APK delivery**

## Personal APK build and delivery
- [ ] Final source and security review
- [ ] Release build configuration
- [ ] Build the complete personal-use APK with a locally generated signing key
- [ ] Verify APK signature and integrity
- [ ] Deliver download link

## After APK delivery
- [ ] Admin Diagnostics plugin checks
- [ ] Plugin installation end-to-end validation
- [ ] Fix any issues discovered

## Future — not part of current goal
- [ ] Google Play Store preparation
- [ ] Store listing and publication

## Continuation rules
- This is the exact user-approved checklist and sequence. Preserve its headings, order, and wording; update completion only when supported by evidence.
- The immediate deliverable is a directly downloadable and installable full personal-use Android APK. Sign it locally with a generated personal-use key; no permanent production signing identity or public release setup is required. Retain that key securely if future in-place app updates are wanted. Google Play Store readiness is explicitly out of scope.
- The existing GitHub-link plugin installation capability is included in the delivered app. Do not silently install or trust plugins; publisher trust and permission decisions remain explicit.
- Do not delay APK delivery for Admin Diagnostics or plugin integration diagnostics. Perform those after the user receives the APK.
- Do not give the user a debug APK as the final deliverable.
- Never commit keystores, passwords, or signing secrets. The personal-use APK can be signed with a locally generated key; keep the key private and retain it for future updates.
- Last verified source checkpoint: `feature/github-link-plugin-install` at `e25d1722b9fbe39ce6a9e06ead86c3a349b47d46`; CI run #170 passed dependency-free tests, Android debug assembly, lint, and artifact upload. This is not production-signing or device-acceptance evidence.
- PR #1 remains draft/open/unmerged; `main` remains unchanged.

## Production release preparation resumed — 2026-12-23

- Added guarded production signing configuration in `app/build.gradle.kts`. Release signing reads four owner-controlled values from Gradle properties or environment variables: `EXTENZA_RELEASE_STORE_FILE`, `EXTENZA_RELEASE_STORE_PASSWORD`, `EXTENZA_RELEASE_KEY_ALIAS`, and `EXTENZA_RELEASE_KEY_PASSWORD`.
- The `packageRelease` task now depends on `verifyReleaseSigningConfiguration`, which fails when required values are missing or the keystore file does not exist. Debug builds remain independent of production signing.
- Added `docs/PRODUCTION_SIGNING.md` documenting secure key creation, private storage, backups, configuration, and post-build signature verification. No keystore, password, or signing secret was created or committed.
- **Signing is still unconfigured** until the project owner supplies/creates their private keystore and credentials in their local secure environment. Do not ask for or accept passwords in chat.
- CI validation is required for this Gradle change; do not mark release configuration validated until the matching workflow passes. The existing #170 result predates this change.
- Immediate next action: inspect the branch workflow result for this change, fix any Gradle or lint issues, then continue release-critical source review. Keep the user-approved master checklist above authoritative; diagnostics remain deferred until after APK delivery and Play Store work remains out of scope.


## Production signing configuration CI verification — 2026-12-23

- Current source branch head: `d870ebee89d88b12ad6f6482530cb3bbe7ed818c`.
- CI run #175 (`51458905841`) completed successfully on this exact head. Dependency-free tests, Android debug assembly, lint, and debug artifact upload all passed. This validates that the production-signing Gradle configuration does not break the normal build; it does not validate a signed release build.
- Debug artifact `extenza-debug-apk`, ID `17714838844`, size 2,455,389 bytes. Debug-only; do not deliver as the requested production APK.
- The release signing guard and `docs/PRODUCTION_SIGNING.md` are present on the branch. The owner-controlled keystore and credentials are still not configured; no signing secrets or keystore are stored in GitHub.
- Physical-device acceptance and independent security review remain unverified. These limitations must be reported honestly, but optional Admin Diagnostics/plugin integration checks remain deferred until after APK delivery as the master checklist specifies.
- Next release-critical action: continue source/security review and prepare a safe production-signed release build path. The master checklist above remains unchanged and authoritative; do not perform Play Store preparation or merge PR #1.


### Local signing-material exclusion — 2026-12-23

- Added ignore rules for `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `keystore.properties`, and `signing.properties` to reduce accidental signing-secret commits.
- Read back the updated `.gitignore` on `feature/github-link-plugin-install`; tracked-file tree inspection at source commit `5cdddf6e45150ad28501c391fb04ea1b9a30f2c1` found no tracked keystore or signing-property files.
- This is a repository hygiene safeguard, not a substitute for keeping the keystore outside the working tree and passwords in private local Gradle properties.
- Latest app-source CI evidence remains run #175 (`51458905841`) on app-source commit `d870ebee89d88b12ad6f6482530cb3bbe7ed818c`; the later commits are documentation/repository-hygiene changes only.


## Release signing guard — CI verified (2026-12-23)

- Workflow change commit: `17c41fe381b8e6d805aab1b4eb5085c2ff27b28e`.
- CI run #179 (`51459396525`) completed successfully on this workflow commit. Dependency-free tests, Android debug assembly, lint, and the dedicated unsigned-production-build guard all passed. The guard confirmed that `:app:assembleRelease` fails with the expected `Production release signing is not configured.` message when owner signing values are empty.
- Debug artifact `extenza-debug-apk`, ID `17714958365`, archive size 2,455,390 bytes, SHA-256 `4577591c0c3202da8ecbb846224535f54f739842a9e817355a028c8a80783c69`. Debug-only; not the requested production APK and must not be delivered as final.
- The release-signing guard is now CI-verified. A signed release has not been built: the project owner must create and retain a private signing keystore and supply its values locally. No signing key or password is stored in GitHub or chat.
- Admin Diagnostics and final plugin integration checks remain deferred until after APK delivery per the user's master checklist. Physical-device acceptance has not been performed.
- Next exact action: finish release-critical source review without triggering another CI run; then request the owner-controlled signing setup only when ready to produce the final APK. Use one meaningful final validation build after the signing identity is configured.


## Personal-use APK decision and resumed continuation — 2026-12-23

- User confirmed the immediate deliverable is the complete Android browser APK for their own use only; no public distribution or Play Store work is requested.
- The active checklist removes the separate permanent production-signing-identity setup step. Build the complete release variant and sign it for personal installation using a temporary, locally generated build key. Do not publish a release or expose the signing key. Because the temporary key is not retained, a future differently signed update may require uninstall/reinstall; disclose this at handoff unless a secure owner-held key workflow is later chosen.
- The exact active checklist is the **Personal APK build and delivery** section above. Plugin integration diagnostics and Admin Diagnostics remain deferred until after APK delivery. The Future section remains out of scope.
- Current feature branch head after checklist updates: `fcd91cd649c940ed603b634b9a819df49db3d0fe`; PR #1 remains draft/open/unmerged and `main` remains unchanged.
- Read-back confirmed the personal-use checklist and updated delivery requirement in both `docs/CONTINUATION_CHECKPOINT.md` and `docs/PROJECT_STATUS.md`.
- CI run #180 (`51459901264`) succeeded on superseded head `f1be2d55d93d587d9129487f7b47fa26d01c5b49`. Run #181 (`51460429856`) was in progress on `fcd91cd649c940ed603b634b9a819df49db3d0fe` at checkpoint inspection; do not claim its result until read back.
- Source review resumed: Android navigation input policy, WebView hardening, download policy, GitHub release redirect allowlist/downloader, plugin archive bounds and validation, manifest, and release signing configuration inspected. No physical-device acceptance has been performed. Continue the remaining source/security review and adapt the release build to a temporary personal-use signing key; avoid unnecessary CI runs.
- Exact next action: inspect remaining plugin package signature/runtime and lifecycle paths plus download URL validation; then implement the minimal personal-use release signing/build workflow and perform one meaningful final build, APK signature/integrity verification, and delivery. Do not merge PR #1 or publish a public release.


## Continuation verification — 2026-12-23 (run #182)

- Re-read current PR #1: open, draft, unmerged; feature branch `feature/github-link-plugin-install`; latest inspected head before this documentation update was `a5f3806a63013c896716632b9b44763968ea8861`. `main` remains unchanged.
- Repository visibility is currently public. Do not upload the user's personal APK or personal signing material as a GitHub Actions artifact while this remains public. Changing repository visibility requires the user's explicit approval.
- GitHub Actions run #182 (`51460692095`) completed successfully on `a5f3806a63013c896716632b9b44763968ea8861`. The job passed the dependency-free test script (address resolver, redirect policy, package validation/store/signatures, permission broker, lifecycle, grant/namespace/trust stores and related tests), Android `:app:assembleDebug`, `:app:lintDebug`, and the check that an unsigned release build is blocked. This is not a signed release APK and not physical-device validation.
- Source review reconfirmed: navigation is HTTP(S)-only; WebView file/content access and mixed content are disabled; TLS errors cancel; no privileged JavaScript bridge is exposed; website media/geolocation permissions and file chooser requests are denied; popups are blocked; plugin packages are bounded and hash-inventoried; publisher signatures and trust are separate gates; plugin runtime feature checks fail closed.
- Release build currently requires all four local signing values and checks that the keystore exists. This is technically reusable for a personal-use key, but the current docs and error text still say “production”; align those labels and the final build procedure with the user's personal-use-only decision before handoff.
- Exact next action: complete remaining source-level review; then align the signing guide/build configuration for a personal-use key. Before creating or uploading a personal APK, obtain explicit approval to make the currently public repository private, or use another genuinely private delivery route. Do not change repository visibility without approval, do not upload a personal APK/key to this public repository, do not merge PR #1, and do not start another CI run unless the completed release workflow needs a final meaningful validation.


## Personal signing guide alignment — 2026-12-23

- Updated `docs/PRODUCTION_SIGNING.md` to describe a personal-use APK signing key, explicitly state that a permanent production identity, Play Store setup, and public release are not required, and explain secure key retention for future in-place updates.
- Read-back verified the guide at blob `f96c7477f72570fa74546d4e48cbcc1136b8f382` on `feature/github-link-plugin-install`.
- Latest PR #1 head at this checkpoint: `8940a4a393134e48c8459994d9d8160f9a44aa7d`. PR remains open/draft/unmerged; `main` unchanged.
- Remaining release blocker is a private delivery route for the personal APK: the repository is public, so do not upload the user's APK or signing material as an Actions artifact. Obtain explicit approval before changing repository visibility or use another private delivery mechanism.


## Personal APK build pipeline prepared — 2026-12-23

- User explicitly confirmed the repository may remain public and accepted proceeding with a publicly accessible GitHub Actions artifact for the personal-use APK. The repository visibility remains public; no visibility change was made.
- Added shared HTTP(S) URL-policy validation before downloads are passed to Android DownloadManager in `MainActivity.enqueueDownload` (blob `30983bc475669074955c0c5e76acb3f51b4cc95f`).
- Updated the release signing guard messages to personal-use APK terminology (blob `2132794948a697213f63ceda3bcac2ac3e78c8e4`).
- Updated `.github/workflows/android-build.yml` to generate a random temporary JKS key on the runner, build the signed release APK, verify it with `apksigner`, calculate SHA-256, and upload `extenza-personal-use-apk` as a seven-day Actions artifact. The ephemeral key/passwords are masked and are not uploaded or committed. Because the key is not retained, a future APK update signed with a different key may require uninstall/reinstall.
- Workflow read-back verified at blob `4d0c5b6419eca27e827b762e46bb62d4572db7fd`; shell line continuations and output formatting were corrected and read back.
- Final pipeline validation is running as Actions run #188 (`51461578776`) on feature head `b141abe806a60ab5203e30205e31bd7c3bb6fd83`. Do not claim success or deliver the APK until the run completes successfully, the signed APK artifact exists, and signature/integrity evidence is read back.
- Repository remains public by user's explicit choice. Anyone with repository read access may access public workflow artifacts. No APK artifact is available yet.
- PR #1 remains open, draft, unmerged; `main` remains unchanged. Admin Diagnostics and final plugin integration checks remain deferred until after APK delivery.
- Exact next action: monitor run #188; inspect failed step logs if it fails and fix the pipeline, or download the release artifact and independently verify APK bytes/signature and SHA-256 if it succeeds. Then deliver the APK download link.

## Unsigned package recovery and Admin Diagnostics handoff — CI accepted (2026-12-24)

- Active branch `feature/simple-plugin-install-flow` is read-back verified at commit `5e9979e83ea50e54509ac11b3f081eef2c292d6c`. GitHub Actions run `51493653994` completed successfully against that exact head: resolver/plugin regression suite, release Java source compilation, and release lint passed. The workflow explicitly confirmed no APK signing or packaging occurred.
- Unsigned install records retain the source archive with recorded byte count and SHA-256. Registry recovery selects the unsigned archive only for format 4 records, verifies archive identity/size/hash, reruns the host package validator, compares manifest identity and file inventory, and restores an unverified package. Signed records continue through current publisher-signature verification; revocation remains fail-closed. Legacy unsigned format-2 records without a retained source archive remain quarantined.
- Runtime admission now accepts only a structurally revalidated unsigned session with explicit unsigned admission, or a currently trusted signed session. Both paths bind entry source to the validated SHA-256 inventory. Capability requests remain host-owned: the permission broker requires an active session, declared supported capability, and an explicit unexpired grant; install alone does not enable or grant anything.
- Regression coverage for unsigned admission, registry recovery, disabled-by-default installation, runtime admission and entry hash binding is included in `PluginPackageStoreSelfTest` and the standard self-test runner. CI run `51493653994` passed.
- Admin Diagnostics branch `work/v0.1-diagnostics-starter` is read-back verified at `47c0abb76bddec1172a5ac7d1b1bcea1d7e75e47`. Its four commits after the successful plugin CI commit `b2dcf456322842831b166b6901171f2bfcd3ca3e` modify documentation only; the plugin source and manifest tested by CI are unchanged. That CI run passed the automated test and manifest/payload-inventory jobs.
- Personal-use ZIP: `Admin-Diagnostics-0.1.0-unsigned.extenza.zip`, 3,394 bytes, SHA-256 `adab07e10ef7e35b49800c0f32b9988e2757d086cc57b702e14a1ecc203cbbe4`. Archive integrity is clean. Its three entries are exactly `manifest.json`, `plugin/main.js`, and `plugin/ui/README.md`; both payload sizes and SHA-256 values match the manifest and read-back plugin source. Manifest fields, plugin/publisher IDs, API range, `extenza-js` v1 runtime, `ui.panel.show` v1 capability, safe paths, entry point, and size/entry bounds were checked against the current host validator rules.
- **Validation boundary:** the current host CI validates the host regression fixtures, not this separately prepared ZIP. A direct invocation of the Android host validator against this exact local ZIP has not yet been executed. Treat the package as integrity-checked and statically compatible, not as host-validator-execution-certified or device-install-tested.
- The ZIP remains unsigned and is a personal download only; no GitHub Release asset or public plugin release was created. No merge, APK build/package, signing, publisher-key enrolment, or device installation was performed.

**Next exact action:** run the exact ZIP through the host validator in a controlled local/CI fixture without publishing the package; then prepare the non-debug personal-use host APK. Any APK signing operation still requires separate explicit user approval. Target-device installation and runtime acceptance remain the user's test step.

## Admin Diagnostics exact ZIP and non-debug unsigned host build — verified (2026-12-24)

- Isolated validation branch: `test/admin-diagnostics-exact-zip-validator`; latest tested commit `5196ab0c0caeb2c6b95be6bfa35b9785b5dcbdca`. This branch remains separate from the feature branch and has not been merged.
- Exact Admin Diagnostics personal ZIP reconstructed in the CI runner's temporary directory from plugin source branch `work/v0.1-diagnostics-starter`. The reconstructed archive SHA-256 exactly matched the existing personal download: `adab07e10ef7e35b49800c0f32b9988e2757d086cc57b702e14a1ecc203cbbe4`. No ZIP artifact was uploaded or committed.
- Host `PluginPackageValidator` source compiled and executed against those byte-identical ZIP bytes. Result: `HOST_VALIDATOR=PASS`; plugin ID `com.extenza.admin-diagnostics`, version `0.1.0`, publisher `com.extenza.samples`, entry `plugin/main.js`, two payload files, one capability, zero dependencies. It is unsigned, publisher authenticity is unverified, and explicit user trust remains required. The test-only signature helper supplies the same SHA-256 fingerprint routine needed for compilation; the unsigned archive never enters signature-verification code.
- The full existing self-test suite, release Java compilation and release lint passed in run `51495241629`.
- Added a dedicated non-debug `personalUnsigned` build type with `isDebuggable=false` and `signingConfig=null`. The complete APK task `:app:assemblePersonalUnsigned` passed. APK package identity was confirmed as `com.extenza.browser`; no signature metadata was present. Evidence from CI: APK size `1,889,982` bytes; SHA-256 `1e2a8e60b5e589e4d220a39345cb7c05a8df7467e81aed8e17cacd71519b8b69`.
- The APK existed only in the ephemeral GitHub Actions runner workspace. No artifact or release asset was uploaded, and no APK signing occurred. Therefore a private APK download handoff is **not yet complete**; the repository is public and the build was deliberately not uploaded there. The unsigned APK also cannot be installed on Android until separately signed. No signing action has been initiated or approved.
- Workflow run `51495241629` completed successfully against the exact branch head `5196ab0c0caeb2c6b95be6bfa35b9785b5dcbdca`. Link: https://github.com/PeareMichael/Extenza/actions/runs/51495241629

**Next:** establish a private transfer destination or a local build route that keeps the APK and ZIP private, then deliver the APK without signing. If an installable signed APK is later wanted, obtain a separate explicit signing approval first.
