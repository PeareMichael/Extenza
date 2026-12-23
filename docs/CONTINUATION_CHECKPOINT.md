# EXTENZA — Continuation Checkpoint

**Current source commit:** ae98b3bdd37641a94a0d7a927338e49a3886e91f on main
**Latest verified CI:** run 51440399077 passed dependency-free tests, Android debug APK assembly, lint, and artifact upload.
**Artifact:** ext​enza-debug-apk, ID 17708405966, 2,430,008 bytes, digest sha256:7c5445ee603dd7dff501a3ee0bee3b617d066635b869a42f44d05d8afa275854.

> This current status supersedes the older dated checkpoint entries below. Those entries are retained as development history.

## Current verified state

- Native Android browser core: search/address, HTTP(S) rendering, essential navigation, TLS failure blocking, safe defaults, renderer recovery, and HTTP(S) download support.
- Signed plugin package validation, P-256 signature verification, first-use publisher fingerprint confirmation, authenticated publisher trust, key rotation and revocation.
- Native Plugins manager supports import, permission grant/deny review, enable/run, stop/disable, publisher revocation, and uninstall.
- Isolated JavaScriptSandbox runtime is connected to the manager and permission broker. Startup rechecks the signed entry bytes, publisher trust, lifecycle identity, and capability decisions.
- Authenticated lifecycle records bind plugin ID/version to publisher fingerprint and archive SHA-256. Publisher-key revocation stops pending/active plugin sessions and disables every lifecycle record bound to that key.
- Per-plugin HMAC-authenticated JSON storage has strict quotas and is cleared on uninstall.
- Current host capabilities: browser.navigation.read, storage.plugin.read, and storage.plugin.write. Navigation reveals only the successfully loaded HTTP(S) origin and secure-transport status.
- CI run 51440399077 passed tests, :app:assembleDebug, :app:lintDebug, and artifact upload.
- No physical-device runtime test, Android Keystore invalidation test, independent security audit, or production release build has occurred.

## Next exact work

1. Add a constrained, host-rendered plugin UI contribution capability (plain-text panels first; no arbitrary HTML or native code).
2. Add an on-device-friendly plugin package builder/signing workflow and a sample plugin demonstrating navigation, storage, and UI contribution.
3. Add end-to-end tests for import → trust → permission review → run → stop → revoke → uninstall, including pending-start cancellation and recovery.
4. Complete physical Android acceptance and prepare the final installable APK.

Keep all plugin execution behind signature verification, explicit permission decisions, and the isolated runtime. Do not enable unknown capabilities or expose arbitrary website JavaScript to the host bridge.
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
