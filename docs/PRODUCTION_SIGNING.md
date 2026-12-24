# EXTENZA personal-use APK signing

EXTENZA's current handoff is a personal-use APK for the project owner, not a public release. A locally generated personal signing key is sufficient; a permanent production identity, Play Store setup, and public release are not required. Keep the keystore and passwords outside the repository.

## Required Gradle values

Provide all four values locally as Gradle properties in the user's private Gradle home `~/.gradle/gradle.properties`, or as environment variables for the release build:

- `EXTENZA_RELEASE_STORE_FILE`: absolute or project-relative path to the keystore file.
- `EXTENZA_RELEASE_STORE_PASSWORD`: keystore password.
- `EXTENZA_RELEASE_KEY_ALIAS`: alias of the release key.
- `EXTENZA_RELEASE_KEY_PASSWORD`: password for the selected key.

Do not put these values in the repository, commit them to project-level `gradle.properties`, paste them into chat, or expose them in CI logs. Keep an encrypted backup of the keystore and its passwords in a separate secure location. Losing the key can prevent Android from accepting future APK updates as updates to the existing installation.

## Creating the signing identity

Create the keystore on a trusted computer using the JDK's interactive `keytool` prompt, which asks for passwords without putting them in the command line:

```sh
keytool -genkeypair -v -keystore extenza-release.jks -alias extenza-release -keyalg RSA -keysize 3072 -validity 10000
```

Store the resulting file outside the Git working tree. Choose strong unique passwords and keep the keystore and passwords backed up securely. The example alias and filename are suggestions, not secrets.

## Release build guard

The Android release build reads the four values from Gradle properties first, then environment variables. The `packageRelease` task depends on `verifyReleaseSigningConfiguration`, which fails if a value is missing or the keystore file cannot be found. Supply a personal-use keystore for the APK build; this does not make the APK a public or Play Store release. Debug builds do not require signing material.

After a signed release is built, verify the APK with Android SDK `apksigner verify --verbose --print-certs` and record its SHA-256 digest. Do not mark the release complete until signature verification and APK integrity checks succeed.

This configuration does not create a signing key or sign an APK by itself. Generate a personal-use key locally or in an approved private build environment, retain it securely if future in-place updates are wanted, and never expose it in chat, repository files, or public build artifacts.
