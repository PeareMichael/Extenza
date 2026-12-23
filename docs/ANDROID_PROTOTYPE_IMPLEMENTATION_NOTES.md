# EXTENZA — Android and Plugin Foundation Implementation Notes

**Status:** Native Android browser with replaceable rendering adapter, tested navigation policy, explicit site-safe defaults, structural plugin package validation, capability allowlist, and broker core; CI verified  
**Date:** 2026-12-23

## Android application baseline

- Native Java/platform-Views Android app; no separate web-first app and no hybrid shell.
- Android Gradle Plugin 9.5.0, Gradle 9.6.0, JDK 17.
- Compile/target SDK 36; min API 26.
- Android System WebView is the provisional renderer behind BrowserEngine; final renderer selection remains evidence-led.
- Search endpoint DuckDuckGo is provisional.
- No account, cloud service, analytics, paid service, or plugin runtime dependency.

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
- PluginGrantStore is currently an interface only. There is no persistent production grant store, management UI, package registry, atomic installer, publisher signature policy, or runtime.

## Build and verification evidence

- Gradle Wrapper 9.6.0; official distribution SHA-256 is pinned.
- CI run 51422568699 passed:
  - 44 URL/navigation assertions.
  - 22 package/capability assertions.
  - 15 permission-broker assertions.
  - :app:assembleDebug.
  - :app:lintDebug.
- Successful run: https://github.com/PeareMichael/Extenza/actions/runs/51422568699
- Debug artifact: extenza-debug-apk, ID 17700698649, 899,450 bytes; expires 2026-12-30.
- ZIP artifact digest: sha256:84f8095162ff2d4f70cebfc99e0f8bfd99e5339019894c38dbb55884d3f47506. This is the archive digest, not the extracted APK digest.

## Remaining implementation and verification

1. Implement a persistent, integrity-protected PluginGrantStore with atomic writes and fail-closed recovery.
2. Implement the native plugin registry and disabled-only atomic package installation.
3. Define publisher signature/trust, key enrolment, revocation, and recovery.
4. Resolve dependencies and implement plugin lifecycle, disable/quarantine, and safe-mode recovery.
5. Select and prove an isolated JavaScript runtime and resource limits before enabling execution.
6. Complete browser downloads, site permission UX, accessibility, lifecycle, and security acceptance coverage.
7. Defer real-device and performance validation until the integrated acceptance gate; no device testing has been performed.

The current code is an engineering prototype, not a release-ready browser, security audit, or enabled plugin platform.
