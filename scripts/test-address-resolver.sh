#!/usr/bin/env bash
set -euo pipefail

# Includes strict HTTPS redirect-policy regression coverage for GitHub plugin downloads.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TEMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TEMP_DIR"' EXIT

javac -encoding UTF-8 -d "$TEMP_DIR" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/AddressInputResolver.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/GitHubHttpsRedirectPolicy.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginLifecycleContract.java" \
  "$ROOT_DIR/tools/tests/PluginLifecycleContractSelfTest.java" \
  "$ROOT_DIR/tools/tests/GitHubHttpsRedirectPolicySelfTest.java" \
  "$ROOT_DIR/tools/tests/AddressInputResolverSelfTest.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/StrictJsonParser.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginPackageValidator.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginPackageStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginPackageRegistry.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginPublisherTrustStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginPackageSignatureVerifier.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginCapabilityRegistry.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginUiPanelContract.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginUiPanelState.java" \
  "$ROOT_DIR/tools/tests/PluginUiPanelStateSelfTest.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginSession.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginGrant.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginGrantStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginGrantIntegrity.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginNamespaceStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginNavigationState.java" \
  "$ROOT_DIR/tools/tests/PluginNamespaceStoreSelfTest.java" \
  "$ROOT_DIR/tools/tests/PluginNavigationStateSelfTest.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/FilePluginGrantStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginLifecycleStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/FilePluginLifecycleStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/FilePluginPublisherTrustStore.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginPermissionBroker.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginCapabilityDispatcher.java" \
  "$ROOT_DIR/app/src/main/java/com/extenza/browser/plugins/PluginPackageBuilder.java" \
  "$ROOT_DIR/tools/tests/PluginPackageValidatorSelfTest.java" \
  "$ROOT_DIR/tools/tests/PluginPackageStoreSelfTest.java" \
  "$ROOT_DIR/tools/tests/PluginPackageSignatureSelfTest.java" \
  "$ROOT_DIR/tools/tests/PluginPackageBuilderSelfTest.java" \
  "$ROOT_DIR/tools/tests/PluginPermissionBrokerSelfTest.java" \
  "$ROOT_DIR/tools/tests/PluginUiPanelContractSelfTest.java" \
  "$ROOT_DIR/tools/tests/FilePluginGrantStoreSelfTest.java" \
  "$ROOT_DIR/tools/tests/FilePluginLifecycleStoreSelfTest.java" \
  "$ROOT_DIR/tools/tests/FilePluginPublisherTrustStoreSelfTest.java"

java -cp "$TEMP_DIR" com.extenza.browser.AddressInputResolverSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.GitHubHttpsRedirectPolicySelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginLifecycleContractSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginPackageValidatorSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginPackageStoreSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginPackageSignatureSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginPackageBuilderSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginPermissionBrokerSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginUiPanelContractSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginUiPanelStateSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.FilePluginGrantStoreSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginNamespaceStoreSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginNavigationStateSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.FilePluginLifecycleStoreSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.FilePluginPublisherTrustStoreSelfTest
java -cp "$TEMP_DIR" com.extenza.browser.plugins.PluginNamespaceStoreSelfTest
