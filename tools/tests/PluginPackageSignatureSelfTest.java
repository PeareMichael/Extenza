package com.extenza.browser.plugins;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.HashMap;
import java.util.Map;

/** Dependency-free tests for signed-package verification and publisher pin states. */
public final class PluginPackageSignatureSelfTest {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair = generator.generateKeyPair();
        String fingerprint = PluginPackageSignatureVerifier.fingerprint(pair.getPublic().getEncoded());
        String manifest = PluginPackageValidatorSelfTest.validManifest();
        String unsigned = manifest.substring(0, manifest.length()-1);
        String unsignedWithSignature = unsigned + ",\"signature\":{\"algorithm\":\"SHA256withECDSA\","
                + "\"keyFingerprint\":\"" + fingerprint + "\",\"publicKey\":\""
                + java.util.Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(pair.getPublic().getEncoded()) + "\",\"value\":\""
                + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[70])
                + "\"}}";
        PluginPackageValidator validator = new PluginPackageValidator();
        PluginPackageValidator.Result placeholder = validator.validate(
                new ByteArrayInputStream(PluginPackageValidatorSelfTest.zip(
                        unsignedWithSignature, PluginPackageValidatorSelfTest.payload())));
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(pair.getPrivate());
        signer.update(placeholder.getSignaturePayload());
        String signedValue = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(signer.sign());
        String signedManifest = unsigned + ",\"signature\":{\"algorithm\":\"SHA256withECDSA\","
                + "\"keyFingerprint\":\"" + fingerprint + "\",\"publicKey\":\""
                + java.util.Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(pair.getPublic().getEncoded()) + "\",\"value\":\""
                + signedValue + "\"}}";
        PluginPackageValidator.Result valid = validator.validate(
                new ByteArrayInputStream(PluginPackageValidatorSelfTest.zip(
                        signedManifest, PluginPackageValidatorSelfTest.payload())));
        PluginPackageValidator.Result unsignedPackage = validator.validate(
                new ByteArrayInputStream(PluginPackageValidatorSelfTest.zip(
                        manifest, PluginPackageValidatorSelfTest.payload())));
        MemoryTrustStore store = new MemoryTrustStore();
        PluginPackageSignatureVerifier verifier = new PluginPackageSignatureVerifier(store);
        equal(PluginPackageSignatureVerifier.Status.PERSONAL_USE_UNSIGNED,
                verifier.verify(unsignedPackage).getStatus(),
                "unsigned package is identified as personal-use only");
        equal(true, verifier.verify(unsignedPackage).isAcceptedForPersonalUse(),
                "unsigned package passes personal-use acceptance");
        equal(false, verifier.verify(unsignedPackage).isVerified(),
                "unsigned package is not reported as cryptographically verified");
        PluginSession unsignedSession = new PluginSession(unsignedPackage, verifier, true);
        equal(false, unsignedSession.isPublisherVerified(),
                "unsigned package is not misreported as publisher-verified");
        equal(true, unsignedSession.isPackageAcceptedForPersonalUse(),
                "personal-use accepted package can create a permission-gated session");
        equal(PluginPackageSignatureVerifier.Status.UNKNOWN_KEY,
                verifier.verify(valid).getStatus(), "unknown key is not trusted");
        File temp = Files.createTempDirectory("extenza-trusted-install").toFile();
        PluginSession verifiedSession;
        try {
            File unsignedArchive = new File(temp, "unsigned.extenza");
            Files.write(unsignedArchive.toPath(), PluginPackageValidatorSelfTest.zip(
                    manifest, PluginPackageValidatorSelfTest.payload()));
            File unsignedRoot = new File(temp, "unsigned-personal-use");
            PluginPackageStore unsignedStore = new PluginPackageStore(unsignedRoot, validator);
            PluginPackageStore.InstalledPlugin unsignedInstalled =
                    unsignedStore.installPersonalUse(unsignedArchive, verifier);
            equal(true, unsignedInstalled.isPackageAccepted(),
                    "unsigned package accepted under explicit personal-use mode");
            PluginPackageRegistry unsignedRegistry =
                    new PluginPackageRegistry(unsignedRoot, validator, verifier);
            PluginPackageRegistry.ScanResult unsignedRecovery = unsignedRegistry.scan();
            equal(1, unsignedRecovery.getInstalled().size(),
                    "unsigned personal-use package survives registry recovery");
            equal(0, unsignedRecovery.getIssues().size(),
                    "unsigned personal-use recovery has no issues");
            equal(true, unsignedRecovery.getInstalled().get(0).isPackageAccepted(),
                    "unsigned package remains accepted for personal use after recovery");
            equal(false, unsignedRecovery.getInstalled().get(0).isPublisherVerified(),
                    "unsigned package is never labelled publisher-verified after recovery");
            equal(false, unsignedRecovery.getInstalled().get(0).getValidatedPackage().hasSignature(),
                    "recovered personal-use package remains unsigned");

            File archive = new File(temp, "signed.extenza");
            Files.write(archive.toPath(), PluginPackageValidatorSelfTest.zip(
                    signedManifest, PluginPackageValidatorSelfTest.payload()));
            PluginPackageStore untrustedStore = new PluginPackageStore(
                    new File(temp, "untrusted"), validator);
            assertions++;
            try {
                untrustedStore.installTrusted(archive, verifier);
                throw new AssertionError("Unknown publisher must not install through trusted path");
            } catch (IOException expected) {
                if (!expected.getMessage().contains("UNKNOWN_KEY")) throw expected;
            }
            assertions++;
            try {
                new PluginSession(valid, verifier, true);
                throw new AssertionError("Unknown publisher must not create a runnable session");
            } catch (IllegalArgumentException expected) { }
            store.enroll("com.example", pair.getPublic().getEncoded(), fingerprint, 1);
            verifiedSession = new PluginSession(valid, verifier, true);
            equal(true, verifiedSession.isPublisherVerified(), "session requires trusted signature");
            File trustedRoot = new File(temp, "trusted");
            PluginPackageStore trustedStore = new PluginPackageStore(trustedRoot, validator);
            PluginPackageStore.InstalledPlugin installed =
                    trustedStore.installTrusted(archive, verifier);
            equal("com.example.reading-tools", installed.getId(), "trusted package admitted");
            equal(false, installed.isEnabled(), "trusted installation still disabled");
            equal(true, installed.isPublisherVerified(), "trusted install marked verified");

            PluginLifecycleStore lifecycle = new MemoryLifecycleStore();
            PluginPackageRegistry trustedRegistry =
                    new PluginPackageRegistry(trustedRoot, validator, verifier, lifecycle);
            PluginPackageRegistry.ScanResult recovered = trustedRegistry.scan();
            equal(1, recovered.getInstalled().size(), "trusted package survives registry recovery");
            equal(0, recovered.getIssues().size(), "trusted recovery has no issues");
            PluginPackageRegistry.InstalledPackage recoveredPackage =
                    recovered.getInstalled().get(0);
            equal(true, recoveredPackage.isPublisherVerified(), "recovered signature remains trusted");
            equal(false, recoveredPackage.isEnabled(), "new package has no enablement consent");
            lifecycle.setEnabled(recoveredPackage.getId(), recoveredPackage.getVersion(),
                    recoveredPackage.getPublisherFingerprint(), recoveredPackage.getArchiveSha256(),
                    true, 2);
            PluginPackageRegistry.ScanResult enabledScan = trustedRegistry.scan();
            equal(true, enabledScan.getInstalled().get(0).isEnabled(),
                    "registry recovers authenticated enablement state");
            assertions++;
            try {
                trustedRegistry.uninstall(installed.getId());
                throw new AssertionError("Enabled plugin must be stopped before uninstall");
            } catch (IOException expected) { }
            lifecycle.setEnabled(recoveredPackage.getId(), recoveredPackage.getVersion(),
                    recoveredPackage.getPublisherFingerprint(), recoveredPackage.getArchiveSha256(),
                    false, 3);
            PluginSession recoveredSession =
                    new PluginSession(recoveredPackage.getValidatedPackage(), verifier, true);
            equal("plugin/main.js", recoveredSession.getEntryPath(), "signed entry path restored");
            String source = new String(PluginPackageValidatorSelfTest.payload().get("plugin/main.js"),
                    StandardCharsets.UTF_8);
            equal(true, recoveredSession.matchesSignedEntry(source), "runtime source matches signed hash");
            equal(false, recoveredSession.matchesSignedEntry(source + "//tampered"),
                    "runtime source substitution rejected");

            PluginPackageRegistry legacyRegistry = new PluginPackageRegistry(trustedRoot);
            equal(0, legacyRegistry.scan().getInstalled().size(),
                    "trusted package is not recovered without trust services");
            trustedRegistry.uninstall(installed.getId());
            equal(0, trustedRegistry.scan().getInstalled().size(),
                    "verified disabled package can be uninstalled");
            equal(null, lifecycle.find(recoveredPackage.getId(), recoveredPackage.getVersion(),
                    recoveredPackage.getPublisherFingerprint(), recoveredPackage.getArchiveSha256()),
                    "uninstall removes lifecycle consent");
            trustedStore.installTrusted(archive, verifier);
            equal(PluginPackageSignatureVerifier.Status.VERIFIED,
                    verifier.verify(valid).getStatus(), "enrolled key verifies signature");
            store.revoke("com.example", fingerprint, 2);
            equal(false, verifiedSession.isPublisherVerified(),
                    "existing session observes publisher-key revocation");
            PluginPackageRegistry revokedRegistry = new PluginPackageRegistry(
                    trustedRoot, validator, verifier, lifecycle);
            PluginPackageRegistry.ScanResult revoked = revokedRegistry.scan();
            equal(0, revoked.getInstalled().size(),
                    "revoked publisher package is not recovered");
            equal(1, revoked.getIssues().size(),
                    "revoked package is reported during recovery");
            assertions++;
            try {
                new PluginSession(valid, verifier, true);
                throw new AssertionError("Revoked publisher must not create a runnable session");
            } catch (IllegalArgumentException expected) { }
            equal(PluginPackageSignatureVerifier.Status.REVOKED_KEY,
                    verifier.verify(valid).getStatus(), "revoked key is rejected");
            String changed = signedManifest.replace("Optional reading utilities", "Changed description");
            PluginPackageValidator.Result tampered = validator.validate(
                    new ByteArrayInputStream(PluginPackageValidatorSelfTest.zip(
                            changed, PluginPackageValidatorSelfTest.payload())));
            equal(PluginPackageSignatureVerifier.Status.REVOKED_KEY,
                    verifier.verify(tampered).getStatus(), "revocation is checked before signature");
            store.keys.clear();
            store.enroll("com.example", pair.getPublic().getEncoded(), fingerprint, 3);
            equal(PluginPackageSignatureVerifier.Status.INVALID_SIGNATURE,
                    verifier.verify(tampered).getStatus(), "manifest tampering invalidates signature");
        } finally {
            deleteTree(temp);
        }
        System.out.println("PluginPackageSignature: " + assertions + " assertions passed");
    }
    private static void deleteTree(File file) throws IOException {
        if (file == null || !file.exists()) return;
        file.setWritable(true, true);
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        if (!file.delete()) throw new IOException("Cannot clean test directory");
    }
    private static final class MemoryLifecycleStore implements PluginLifecycleStore {
        private final Map<String, LifecycleRecord> records = new HashMap<>();
        private String key(String id, String version) { return id + "|" + version; }
        @Override public LifecycleRecord find(String id, String version,
                String fingerprint, String archiveHash) {
            LifecycleRecord record = records.get(key(id, version));
            if (record == null || !record.getPublisherFingerprint().equals(fingerprint)
                    || !record.getArchiveSha256().equals(archiveHash)) return null;
            return record;
        }
        @Override public void setEnabled(String id, String version, String fingerprint,
                String archiveHash, boolean enabled, long changedAt) {
            records.put(key(id, version), new LifecycleRecord(id, version,
                    fingerprint, archiveHash, enabled, changedAt));
        }
        @Override public void remove(String id, String version) { records.remove(key(id, version)); }
        @Override public void removeAllForPlugin(String id) {
            records.entrySet().removeIf(entry -> entry.getValue().getPluginId().equals(id));
        }
        @Override public void disableAllForPublisher(String fingerprint, long changedAt)
                throws java.io.IOException {
            for (Map.Entry<String, LifecycleRecord> entry
                    : new java.util.ArrayList<>(records.entrySet())) {
                LifecycleRecord record = entry.getValue();
                if (record.getPublisherFingerprint().equals(fingerprint) && record.isEnabled()) {
                    if (changedAt < record.getChangedAtEpochMillis()) {
                        throw new java.io.IOException("Lifecycle timestamp cannot move backwards");
                    }
                    records.put(entry.getKey(), new LifecycleRecord(record.getPluginId(),
                            record.getPluginVersion(), record.getPublisherFingerprint(),
                            record.getArchiveSha256(), false, changedAt));
                }
            }
        }
    }

    private static void equal(Object expected,Object actual,String label){
        assertions++;
        if(expected==null ? actual!=null : !expected.equals(actual))
            throw new AssertionError(label+": expected "+expected+" but got "+actual);
    }
    private static final class MemoryTrustStore implements PluginPublisherTrustStore {
        final Map<String,TrustedPublisherKey> keys=new HashMap<>();
        public TrustedPublisherKey find(String p,String f){return keys.get(p+"|"+f);}
        public void enroll(String p,byte[] key,String confirmed,long at)throws java.io.IOException{
            String f=PluginPackageSignatureVerifier.fingerprint(key);
            if(!f.equals(confirmed))throw new java.io.IOException("Fingerprint confirmation mismatch");
            keys.put(p+"|"+f,new TrustedPublisherKey(p,f,key,TrustedPublisherKey.State.ACTIVE));
        }
        public void revoke(String p,String f,long at)throws java.io.IOException{
            TrustedPublisherKey k=find(p,f);if(k==null)throw new java.io.IOException("Unknown key");
            keys.put(p+"|"+f,new TrustedPublisherKey(p,f,k.getX509PublicKey(),TrustedPublisherKey.State.REVOKED));
        }
        public void rotate(String p,String oldFingerprint,byte[] newKey,String confirmed,
                           byte[] authorization,long at)throws java.io.IOException {
            TrustedPublisherKey old=find(p,oldFingerprint);
            if(old==null||old.getState()!=TrustedPublisherKey.State.ACTIVE)
                throw new java.io.IOException("Old key is not active");
            String next=PluginPackageSignatureVerifier.fingerprint(newKey);
            if(!next.equals(confirmed)||keys.containsKey(p+"|"+next))
                throw new java.io.IOException("Replacement fingerprint mismatch or duplicate");
            try {
                PublicKey publicKey=KeyFactory.getInstance("EC")
                        .generatePublic(new X509EncodedKeySpec(old.getX509PublicKey()));
                Signature verifier=Signature.getInstance("SHA256withECDSA");
                verifier.initVerify(publicKey);
                verifier.update(FilePluginPublisherTrustStore.rotationPayload(p,oldFingerprint,next));
                if(!verifier.verify(authorization))throw new java.io.IOException("Invalid rotation proof");
            } catch(java.security.GeneralSecurityException exception) {
                throw new java.io.IOException("Rotation verification failed",exception);
            }
            keys.put(p+"|"+oldFingerprint,new TrustedPublisherKey(p,oldFingerprint,
                    old.getX509PublicKey(),TrustedPublisherKey.State.ROTATED));
            keys.put(p+"|"+next,new TrustedPublisherKey(p,next,newKey,TrustedPublisherKey.State.ACTIVE));
        }
    }
}
