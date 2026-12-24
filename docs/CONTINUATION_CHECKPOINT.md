# EXTENZA — Continuation Checkpoint

**Active branch:** `extenza-v2-foundation` (the historical `main` branch remains untouched).
**Latest verified source checkpoint:** `3a8d2727d52d618b4265de9b039d24f3ef3f87af`.
**Latest CI validation:** run `51657405279` passed the source test script, Android instrumentation test-source compilation, `:app:assembleDebug`, and `:app:lintDebug`.
**Previous failure:** run `51656916569` failed during Android instrumentation-test compilation because tests extended the unavailable legacy `android.test.AndroidTestCase`. The tests and runner were migrated to AndroidX JUnit4; the current CI run is the validation attempt.
**Signing:** No APK signing has been performed or authorised by this continuation.

## Current branch state

- Browser core: native Android shell, HTTP(S) navigation/search, essential navigation controls, TLS certificate failures blocked, renderer recovery, and HTTP(S) downloads. Browser updater and full browser acceptance remain outstanding.
- V2 plugin acquisition: GitHub repository/release/direct asset resolution, bounded private download, SHA-256 comparison, manifest compatibility validation, bounded ZIP extraction, and per-file integrity validation are implemented as source.
- V2 publisher trust: Ed25519 verification using Bouncy Castle, explicit-approval publisher-key model, app-private trust storage, fingerprint checks, revocation, and explicit key replacement are implemented as source.
- AndroidX JUnit4 instrumentation tests covering link/manifest validation, archive integrity/traversal, Ed25519 signatures, and publisher trust persistence/revocation/key replacement compile successfully. The workflow compiles these tests but does not execute them on an emulator/device.
- The existing `PluginManagerActivity` is still based on the earlier `manifest.json`/P-256 ECDSA package format. Its GitHub download path currently hands the new V2 `.extplugin` archive to that older validator, which expects a different package schema. This integration mismatch is a known blocker; the V2 package manager/store/trust UI must be connected before GitHub installs can work end-to-end.
- A fail-closed hard gate now prevents plugin execution in the current manager until V2 package-format integration, trust/permission handling, runtime isolation, compatibility and acceptance tests are complete. Existing runtime code is not evidence of accepted V2 runtime security.
- V2 plugins remain non-installable; no claim is made that the complete plugin platform is finished.
- No final APK has been built, signed or device-verified.

## Next exact work

1. Confirm run `51657405279` completes. Fix any remaining compilation, test, build or lint failures and rerun until green.
2. Resolve the package-format mismatch by connecting the manager to the V2 `plugin.json`/Ed25519 validator and trust flow. Build a V2 installed-package store and disabled-only install lifecycle; do not reuse the old ECDSA validator for V2 archives.
3. Add user-facing publisher fingerprint review, permission review, installed inventory, update/rollback, enable/disable and removal with data-retention consent. Keep execution disabled until the runtime and adversarial tests pass.
4. Implement the browser GitHub Releases updater: versionCode comparison, release notes, APK download, SHA-256 verification, package/signature continuity checks and Android installer handoff with user confirmation.
5. Run CI, compatibility tests and physical-device acceptance on the target Android device where available. Only then prepare the final production APK. Signing still requires a separate explicit approval for that exact operation.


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
