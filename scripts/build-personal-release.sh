#!/usr/bin/env bash
set -Eeuo pipefail

# EXTENZA personal-use release build.
# The signing key is generated and retained outside the repository.
# Never commit the keystore or passwords.

REPO_ROOT="$(git rev-parse --show-toplevel 2>/dev/null)" || {
  echo "Run this script from inside a cloned EXTENZA repository." >&2
  exit 1
}
cd "$REPO_ROOT"

EXPECTED_BRANCH="phase1/m1-plugin-integration-ui"
ACTUAL_BRANCH="$(git branch --show-current)"
if [[ "$ACTUAL_BRANCH" != "$EXPECTED_BRANCH" ]]; then
  echo "Wrong branch: expected $EXPECTED_BRANCH, found $ACTUAL_BRANCH" >&2
  exit 1
fi
if [[ -n "$(git status --porcelain)" ]]; then
  echo "Working tree is not clean. Commit or safely set aside local changes first." >&2
  exit 1
fi

command -v java >/dev/null || { echo "JDK 17 is required." >&2; exit 1; }
command -v keytool >/dev/null || { echo "keytool is required." >&2; exit 1; }
command -v apksigner >/dev/null || { echo "Android SDK build-tools apksigner is required." >&2; exit 1; }
command -v sha256sum >/dev/null || { echo "sha256sum is required." >&2; exit 1; }
java -version 2>&1 | grep -q 'version "17\.' || {
  echo "JDK 17 is required; select JDK 17 and retry." >&2
  exit 1
}
[[ -x "./gradlew" ]] || { echo "Gradle wrapper is missing or not executable." >&2; exit 1; }
[[ -n "${ANDROID_HOME:-}${ANDROID_SDK_ROOT:-}" ]] || {
  echo "Set ANDROID_HOME or ANDROID_SDK_ROOT to an Android SDK containing API 36." >&2
  exit 1
}

SIGNING_DIR="${HOME}/.extenza-signing"
KEYSTORE="${SIGNING_DIR}/extenza-personal-release.p12"
KEY_ALIAS="extenza-personal-release"
OUTPUT_DIR="${HOME}/EXTENZA-output"
mkdir -p "$SIGNING_DIR" "$OUTPUT_DIR"
chmod 700 "$SIGNING_DIR" "$OUTPUT_DIR"
umask 077

if [[ ! -f "$KEYSTORE" ]]; then
  echo "A new personal-use signing key will be created locally."
  read -r -s -p "Create a keystore password (minimum 16 characters): " STORE_PASS
  echo
  if (( ${#STORE_PASS} < 16 )); then
    echo "Password must be at least 16 characters." >&2
    exit 1
  fi
  export EXTENZA_KEY_PASSWORD="$STORE_PASS"
  keytool -genkeypair -noprompt \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 3072 -validity 10000 \
    -storetype PKCS12 -keystore "$KEYSTORE" \
    -dname "CN=EXTENZA Personal Use, OU=Local Signing, O=Personal, C=GB" \
    -storepass:env EXTENZA_KEY_PASSWORD -keypass:env EXTENZA_KEY_PASSWORD
  chmod 600 "$KEYSTORE"
else
  echo "Existing local key found; it will be reused to preserve update compatibility."
  read -r -s -p "Enter the existing keystore password: " STORE_PASS
  echo
  export EXTENZA_KEY_PASSWORD="$STORE_PASS"
  keytool -list -keystore "$KEYSTORE" -storetype PKCS12 \
    -storepass:env EXTENZA_KEY_PASSWORD -alias "$KEY_ALIAS" >/dev/null
fi

export EXTENZA_RELEASE_STORE_FILE="$KEYSTORE"
export EXTENZA_RELEASE_STORE_PASSWORD="$STORE_PASS"
export EXTENZA_RELEASE_KEY_ALIAS="$KEY_ALIAS"
export EXTENZA_RELEASE_KEY_PASSWORD="$STORE_PASS"

./gradlew --no-daemon :app:verifyReleaseSigningConfiguration :app:assembleRelease

UNSIGNED_APK="app/build/outputs/apk/release/app-release-unsigned.apk"
if [[ ! -f "$UNSIGNED_APK" ]]; then
  echo "Expected release APK not found: $UNSIGNED_APK" >&2
  exit 1
fi

SIGNED_APK="$OUTPUT_DIR/EXTENZA-0.1.0-release.apk"
printf '%s\n%s\n' "$STORE_PASS" "$STORE_PASS" | apksigner sign \
  --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass stdin --key-pass stdin \
  --out "$SIGNED_APK" "$UNSIGNED_APK"
chmod 600 "$SIGNED_APK"

apksigner verify --verbose --print-certs "$SIGNED_APK"
echo "SHA-256:"
sha256sum "$SIGNED_APK"
echo
echo "Signed APK: $SIGNED_APK"
echo "Private keystore retained at: $KEYSTORE"
echo "Back up the keystore and password securely. Never delete or regenerate this key if you need compatible future updates."
