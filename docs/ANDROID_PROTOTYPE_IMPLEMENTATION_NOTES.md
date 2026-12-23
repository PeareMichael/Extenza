# EXTENZA — Android and Plugin Foundation Implementation Notes

**Status:** Native Android browser with strict package validation, host-owned permission broker, HMAC-authenticated persistent grants, and provisional AndroidX isolated-runtime selection; CI passed  
**Date:** 2026-12-23

## Android application baseline

- Native Java/platform-Views Android app; no separate web-first app and no hybrid shell.
- Android Gradle Plugin 9.5.0, Gradle 9.6.0, JDK 17.
- Compile/target SDK 36; minimum API 26.
- Android System WebView is the provisional renderer behind BrowserEngine; final renderer selection remains evidence-led.
- Search endpoint DuckDuckGo is provisional.
- No account, cloud service, analytics, paid service, or plugin runtime dependency has been added.

## Browser architecture and current behaviour

- BrowserEngine is the engine-neutral interface for view attachment, navigation, lifecycle, and recovery.
- WebViewBrowserEngine contains WebView-specific construction, settings, cookie policy, callbacks, TLS cancellation, and renderer handling.
- MainActivity uses BrowserEngine and does not directly depend on WebView APIs.
- AddressInputResolver is pure Java and supplies the shared HTTP(S) validation policy for address input, navigation, and HTTPS identification.
- URL input coverage includes HTTP(S), search text, IDNs, bracketed IPv6, host/port input, invalid authorities, unsupported schemes, credentials, and invalid ports.
- The dependency-free URL test harness passes 44 assertions.
- The browser status line labels HTTPS as secure transport and unencrypted HTTP as "Not secure · HTTP" in amber.
- TLS certificate errors are cancelled; unsupported schemes are blocked.
- File/content access and file-origin cross-access are disabled; mixed content is blocked; Safe Browsing is enabled where supported; third-party cookies are disabled.
- No privileged JavaScript bridge is registered for ordinary websites.
- Popups are blocked, file chooser requests are cancelled, WebView device permissions are denied, and geolocation prompts are denied.
- Downloads and user-controlled site permission grants are not implemented.

## Plugin package validation

- StrictJsonParser rejects duplicate JSON keys, malformed syntax, invalid escapes/Unicode, excessive nesting, node count, and string size.
- PluginPackageValidator checks ZIP signature, manifest v1 schema, reverse-domain IDs, stable semantic versions, runtime/API compatibility, dependencies, capability declarations, entry path, exact payload inventory, and SHA-256 hashes.
- Current archive limits: 20 MiB compressed, 50 MiB expanded, 10 MiB per payload file, 256 entries, 64 KiB manifest, and path depth 8.
- Package paths are ASCII-only, relative, and traversal/collision checked. Directory entries and unexpected root files are rejected.
- The current package layout is manifest.json plus declared payload files under plugin/.
- The dependency-free package/capability test harness passes 22 assertions.
- Successful validation is structural only. Publisher signatures are not verified; no package is extracted, installed, or executed. The result reports the publisher unverified and requires explicit user trust.

## Capability registry and permission broker

- PluginCapabilityRegistry initially supports only browser.navigation.read, storage.plugin.read, and storage.plugin.write. Unknown capability IDs and unsupported versions are rejected.
- PluginSession binds validated plugin identity/version and declared capabilities to a host-created session. Unverified publishers require explicit trust before session creation.
- PluginPermissionBroker checks active session state, exact manifest declaration, capability version, plugin identity/version, grant decision, scope, grant-policy version, granted-at timestamp, expiry, and grant-store availability on every operation.
- Grant lookups are not cached; revocation is enforced on the next protected call.
- The broker accepts only a host-verified user-gesture signal; plugin-supplied JSON must never be treated as proof of a gesture.
- The dependency-free broker harness passes 15 assertions covering exact grants, undeclared/unknown capabilities, denied/missing/expired grants, malformed scopes/policy/timestamps, inactive sessions, storage failure, revocation, and explicit trust.

## Persistent permission grants

- FilePluginGrantStore stores grants under an app-private directory, uses process/file locking, strict bounded JSON parsing, owner-only file permissions, fsynced temporary writes, and atomic replacement.
- The store rejects unknown fields, duplicate records, unsupported capabilities/scopes/policies, malformed timestamps, corrupt JSON, and oversized state.
- Payloads are authenticated with HMAC-SHA-256 using AndroidKeystorePluginGrantIntegrity and the Android Keystore provider. Verification never creates a replacement key; missing or invalidated keys fail closed.
- The authenticated envelope is schema v2. No migration from the earlier unauthenticated prototype schema is implemented because EXTENZA is not released and has no user grant data.
- Dependency-free persistence/integrity tests pass 11 assertions, including reload, cross-instance revocation, corruption, explicit reset, duplicate keys, unsupported capability records, altered MAC rejection, and changed-key rejection.
- The test authenticator is a JDK HMAC implementation. CI compiles the Android Keystore implementation, but actual AndroidKeyStore provider behaviour and key-loss recovery still require physical-device testing.
- There is no plugin management UI or package installer/registry yet.

## Runtime selection — provisional

- Preferred first runtime: stable AndroidX JavaScriptEngine 1.1.1, using JavaScriptSandbox and JavaScriptIsolate.
- The library provides an isolated process and only exposes app data explicitly passed by the host. Use a MessagePort as the only plugin-to-host communication path.
- Stable 1.1.1 allows one sandbox process per app at a time. The initial runtime will serialize plugin sessions: one plugin per sandbox process/session, close the sandbox before starting another plugin. Separate isolates in the same sandbox are not treated as a strong mutual security boundary.
- Require runtime support, isolate heap-limit, isolate termination, MessagePort, and file-descriptor evaluation features before enabling plugins. Unsupported devices retain browser functionality but keep plugins disabled.
- Enforce a host-side execution deadline and conservative heap/output limits. Terminate and quarantine a timed-out plugin; do not allow it to block browser UI or recovery.
- Do not pass Android Context/Activity, browser objects, cookies, page contents, credentials, arbitrary filesystem paths, network clients, or raw native objects to plugin code.
- This is a provisional engineering selection, not an integrated runtime. No plugin code may execute yet.

## Build and verification evidence

- Gradle Wrapper 9.6.0; official distribution SHA-256 is pinned.
- CI run 51424805101 passed:
  - 44 URL/navigation assertions.
  - 22 package/capability assertions.
  - 15 permission-broker assertions.
  - 11 persistent-grant/integrity assertions.
  - :app:assembleDebug.
  - :app:lintDebug.
- Successful run: https://github.com/PeareMichael/Extenza/actions/runs/51424805101
- Debug artifact: extenza-debug-apk, ID 17699599761, 908,626 bytes; expires 2026-12-30.
- ZIP artifact digest: sha256:d93588a1ecdfef147e9587677ac9ae6515a8e39963bbffd870578864b88f97d3. This is the archive digest, not the extracted APK digest.
- No real-device installation, Android Keystore operation, browser functional/security test, or performance measurement is verified.

## Remaining work

1. Verify Android Keystore HMAC and key-loss recovery on a physical device.
2. Implement a disabled-only atomic package store/registry with bounded staging, revalidation, package digest verification, and safe removal.
3. Define publisher signing/trust, key enrolment, revocation, rollback, and recovery policy.
4. Integrate AndroidX JavaScriptSandbox with strict feature checks, serialized sessions, bounded MessagePort protocol, heap limits, timeout/termination, and broker mediation.
5. Add a sample plugin and verify import, trust review, capability grants, execution, disable, update, revocation, and removal.
6. Implement safe downloads and user-controlled site permission grants/revocation.
7. Complete browser lifecycle, security, accessibility, real-device, and performance acceptance.

Plugin execution remains disabled until the runtime, package lifecycle, trust policy, and end-to-end security checks are verified.
