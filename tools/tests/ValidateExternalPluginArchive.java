package com.extenza.browser.plugins;

import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Executes the host structural validator against a byte-identical personal archive. */
public final class ValidateExternalPluginArchive {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: archive expected-sha256");
        String archive = args[0];
        String expected = args[1].toLowerCase(Locale.ROOT);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(archive)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        StringBuilder hex = new StringBuilder();
        for (byte value : digest.digest()) {
            hex.append(Character.forDigit((value >>> 4) & 15, 16));
            hex.append(Character.forDigit(value & 15, 16));
        }
        if (!expected.equals(hex.toString())) {
            throw new AssertionError("Exact archive SHA-256 mismatch: " + hex);
        }
        PluginPackageValidator.Result result;
        try (FileInputStream input = new FileInputStream(archive)) {
            result = new PluginPackageValidator().validate(input);
        }
        if (!"com.extenza.admin-diagnostics".equals(result.getPluginId())
                || !"0.1.0".equals(result.getVersion())
                || !"com.extenza.samples".equals(result.getPublisherId())
                || !"plugin/main.js".equals(result.getEntryPath())
                || result.getFileCount() != 2
                || result.getCapabilityCount() != 1
                || result.getDependencyCount() != 0
                || result.hasSignature()
                || result.isPublisherVerified()
                || !result.requiresExplicitUserTrust()) {
            throw new AssertionError("Validated package metadata or unsigned trust boundary differs");
        }
        if (!"ui.panel.show".equals(result.getCapabilities().get(0).getId())
                || result.getCapabilities().get(0).getVersion() != 1) {
            throw new AssertionError("Unexpected capability request");
        }
        System.out.println("HOST_VALIDATOR=PASS");
        System.out.println("ARCHIVE_SHA256=" + hex);
        System.out.println("PLUGIN_ID=" + result.getPluginId());
        System.out.println("VERSION=" + result.getVersion());
        System.out.println("PUBLISHER_ID=" + result.getPublisherId());
        System.out.println("ENTRY=" + result.getEntryPath());
        System.out.println("FILES=" + result.getFileCount());
        System.out.println("CAPABILITIES=" + result.getCapabilityCount());
        System.out.println("SIGNED=" + result.hasSignature());
        System.out.println("PUBLISHER_VERIFIED=" + result.isPublisherVerified());
        System.out.println("EXPLICIT_TRUST_REQUIRED=" + result.requiresExplicitUserTrust());
    }
}