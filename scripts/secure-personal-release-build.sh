#!/usr/bin/env bash
set -euo pipefail
umask 077

REPO_URL="https://github.com/PeareMichael/Extenza.git"
BRANCH="phase1/m1-plugin-integration-ui"
WORK_DIR="${EXTENZA_WORK_DIR:-$HOME/Extenza}"
KEY_DIR="$HOME/.extenza-signing"
KEYSTORE="$KEY_DIR/extenza-personal-release.p12"
KEY_ALIAS="extenza-personal-release"
OUTPUT_DIR="$HOME/EXTENZA-output"
OUTPUT_APK="$OUTPUT_DIR/EXTENZA-0.1.0-release.apk"

fail() { printf '\nERROR: %s\n' "$*" >&2; exit 1; }

command -v git >/dev/null || fail "Git is required."
command -v java >/dev/null || fail "JDK 17 is required."
command -v keytool >/dev/null || fail "JDK keytool is required."
command -v sha256sum >/dev/null || fail "sha256sum is required."

JAVA_VERSION="$(java -version 2>&1 | head -n 1)"
printf 'Java: %s\n' "$JAVA_VERSION"
java -version 2>&1 | grep -Eq '"17([."+-]|$)' || fail "Use JDK 17 for this project."

SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
[ -n "$SDK" ] && [ -d "$SDK" ] || fail "Set ANDROID_SDK_ROOT (or ANDROID_HOME) to an installed Android SDK 36 directory."
export ANDROID_SDK_ROOT="$SDK"
export ANDROID_HOME="$SDK"

[ -d "$SDK/platforms/android-36" ] || fail "Android SDK Platform 36 is missing."
APKSIGNER="$(find "$SDK/build-tools" -type f -name apksigner 2>/dev/null | sort -V | tail -n 1)"
[ -n "$APKSIGNER" ] && [ -x "$APKSIGNER" ] || fail "Android SDK build-tools with apksigner are required."

mkdir -p "$KEY_DIR" "$OUTPUT_DIR"
chmod 700 "$KEY_DIR" "$OUTPUT_DIR"

if [ -d "$WORK_DIR/.git" ]; then
  git -C "$WORK_DIR" fetch origin "$BRANCH"
  git -C "$WORK_DIR" checkout "$BRANCH"
  git -C "$WORK_DIR" pull --ff-only origin "$BRANCH"
else
  [ ! -e "$WORK_DIR" ] || fail "$WORK_DIR exists but is not a Git checkout. Set EXTENZA_WORK_DIR to another path."
  git clone --branch "$BRANCH" --single-branch "$REPO_URL" "$WORK_DIR"
fi

CURRENT_BRANCH="$(git -C "$WORK_DIR" branch --show-current)"
[ "$CURRENT_BRANCH" = "$BRANCH" ] || fail "Unexpected branch: $CURRENT_BRANCH"
[ -z "$(git -C "$WORK_DIR" status --porcelain)" ] || fail "Working tree is not clean. Preserve your changes and use a clean checkout before building."

printf '\nThis script creates or reuses ONE personal-use signing identity.\n'
printf 'Keystore location: %s\n' "$KEYSTORE"
printf 'The keystore stays outside the Git repository.\n'
printf 'Back up this file securely; future updates must use this same key.\n\n'

if [ ! -f "$KEYSTORE" ]; then
  printf 'Creating the new temporary signing identity now.\n'
  read -rsp "Choose a strong keystore password (16+ characters): " STORE_PASS
  printf '\n'
  read -rsp "Confirm password: " STORE_PASS_CONFIRM
  printf '\n'
  [ "$STORE_PASS" = "$STORE_PASS_CONFIRM" ] || fail "Passwords did not match."
  [ "${#STORE_PASS}" -ge 16 ] || fail "Use at least 16 characters."
  export EXTENZA_RELEASE_STORE_PASSWORD="$STORE_PASS"
  export EXTENZA_RELEASE_KEY_PASSWORD="$STORE_PASS"
  export EXTENZA_RELEASE_STORE_FILE="$KEYSTORE"
  export EXTENZA_RELEASE_KEY_ALIAS="$KEY_ALIAS"

  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storetype PKCS12 \
    -alias "$KEY_ALIAS" \
    -keyalg RSA -keysize 3072 -validity 10000 \
    -dname "CN=EXTENZA Personal Use" -noprompt \
    -storepass:env EXTENZA_RELEASE_STORE_PASSWORD \
    -keypass:env EXTENZA_RELEASE_KEY_PASSWORD
  chmod 600 "$KEYSTORE"
else
  printf 'Existing keystore found; reusing it to preserve Android update compatibility.\n'
  read -rsp "Enter the existing keystore password: " STORE_PASS
  printf '\n'
  export EXTENZA_RELEASE_STORE_PASSWORD="$STORE_PASS"
  export EXTENZA_RELEASE_KEY_PASSWORD="$STORE_PASS"
  export EXTENZA_RELEASE_STORE_FILE="$KEYSTORE"
  export EXTENZA_RELEASE_KEY_ALIAS="$KEY_ALIAS"
  keytool -list -keystore "$KEYSTORE" -storetype PKCS12 \
    -alias "$KEY_ALIAS" \
    -storepass:env EXTENZA_RELEASE_STORE_PASSWORD >/dev/null
fi

cd "$WORK_DIR"
./gradlew --no-daemon :app:verifyReleaseSigningConfiguration :app:assembleRelease

APK="$WORK_DIR/app/build/outputs/apk/release/app-release.apk"
[ -s "$APK" ] || fail "Release APK was not produced."
"$APKSIGNER" verify --verbose --print-certs "$APK"
cp "$APK" "$OUTPUT_APK"
chmod 600 "$OUTPUT_APK"

printf '\nSUCCESS: release APK built and signature verification passed.\n'
printf 'APK: %s\n' "$OUTPUT_APK"
printf 'SHA-256: '
sha256sum "$OUTPUT_APK"
printf '\nKeystore retained at: %s\n' "$KEYSTORE"
printf 'Do not delete, regenerate, upload publicly, or commit this keystore.\n'
printf 'Keep a second encrypted backup under your control for future updates.\n'
