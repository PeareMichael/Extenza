package com.extenza.browser.plugins.v2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * V2 plugin manager. It supports validated, publisher-trusted, disabled-only
 * package installation. Plugin execution is deliberately not exposed here.
 */
public final class PluginV2ManagerActivity extends Activity {
    private static final int REQUEST_PACKAGE = 7204;
    private static final int BACKGROUND = Color.rgb(10, 13, 22);
    private static final int SURFACE = Color.rgb(20, 26, 40);
    private static final int RAISED = Color.rgb(27, 35, 53);
    private static final int OUTLINE = Color.rgb(49, 65, 91);
    private static final int ACCENT = Color.rgb(65, 205, 245);
    private static final int MUTED = Color.rgb(137, 151, 174);
    private static final int WARNING = Color.rgb(235, 174, 73);
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "extenza-v2-plugin-manager");
        thread.setDaemon(true);
        return thread;
    });

    private PluginV2PackageStore store;
    private PluginArchiveValidator archiveValidator;
    private PluginSignatureVerifier signatureVerifier;
    private PluginAcquisitionService acquisition;
    private EditText githubLink;
    private TextView status;
    private LinearLayout installedList;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        try {
            store = new PluginV2PackageStore(getApplicationContext(),
                    new File(getFilesDir(), "plugins-v2"));
            archiveValidator = new PluginArchiveValidator();
            signatureVerifier = new PluginSignatureVerifier();
            acquisition = new PluginAcquisitionService();
            buildUi();
            refresh();
        } catch (Exception exception) {
            buildUi();
            showStatus("V2 plugin services unavailable: " + safeMessage(exception), true);
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);
        root.setPadding(dp(16), dp(14), dp(16), dp(12));

        TextView heading = text("EXTENZA  /  PLUGINS V2", 19, Color.WHITE);
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.setLetterSpacing(0.08f);
        root.addView(heading);
        TextView intro = text("Install signed plugins from GitHub or a local package. Every package is checked before it is stored.",
                13, MUTED);
        intro.setPadding(0, dp(6), 0, dp(8));
        root.addView(intro);

        TextView safety = text("Execution is locked until runtime isolation and compatibility acceptance is complete.",
                12, WARNING);
        safety.setPadding(dp(10), dp(8), dp(10), dp(8));
        safety.setBackground(rounded(SURFACE, OUTLINE, 12));
        root.addView(safety);

        githubLink = editor("GitHub repository, release, or .extplugin URL");
        root.addView(githubLink);
        Button download = button("Download from GitHub link");
        root.addView(download, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));
        download.setOnClickListener(view -> downloadFromGitHub(githubLink.getText().toString()));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button importButton = button("Import local package");
        Button refreshButton = button("Refresh installed");
        actions.addView(importButton, new LinearLayout.LayoutParams(0, dp(46), 1));
        actions.addView(refreshButton, new LinearLayout.LayoutParams(0, dp(46), 1));
        root.addView(actions);
        importButton.setOnClickListener(view -> choosePackage());
        refreshButton.setOnClickListener(view -> refresh());

        status = text("Checking V2 package store…", 12, ACCENT);
        status.setPadding(dp(10), dp(8), dp(10), dp(8));
        status.setBackground(rounded(SURFACE, OUTLINE, 12));
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        installedList = new LinearLayout(this);
        installedList.setOrientation(LinearLayout.VERTICAL);
        installedList.setPadding(0, dp(8), 0, dp(8));
        scroll.addView(installedList);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        Button back = button("Back to browser");
        root.addView(back, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        back.setOnClickListener(view -> finish());
        setContentView(root);
    }

    private EditText editor(String hint) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setTextColor(Color.WHITE);
        edit.setHintTextColor(MUTED);
        edit.setSingleLine(true);
        edit.setTextSize(13);
        edit.setPadding(dp(12), dp(8), dp(12), dp(8));
        edit.setBackground(rounded(RAISED, OUTLINE, 12));
        return edit;
    }

    private void downloadFromGitHub(String rawLink) {
        if (rawLink == null || rawLink.trim().isEmpty()) {
            showStatus("Enter a GitHub plugin link first.", true);
            return;
        }
        showStatus("Resolving GitHub release…", false);
        IO.execute(() -> {
            File archive = null;
            try {
                PluginAcquisitionService.DownloadedPackage downloaded =
                        acquisition.downloadFromGitHubLink(rawLink.trim(),
                                new File(getCacheDir(), "v2-plugin-downloads"),
                                (received, total) -> runOnUiThread(() -> {
                                    String progress = total > 0
                                            ? (received * 100 / total) + "%"
                                            : received / 1024 + " KiB";
                                    showStatus("Downloading and checking SHA-256… " + progress, false);
                                }));
                archive = downloaded.getFile();
                File ready = archive;
                runOnUiThread(() -> reviewArchive(ready));
            } catch (Exception exception) {
                if (archive != null) archive.delete();
                runOnUiThread(() -> showStatus("GitHub package blocked: "
                        + safeMessage(exception), true));
            }
        });
    }

    private void choosePackage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_PACKAGE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PACKAGE || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        showStatus("Copying package into private staging…", false);
        IO.execute(() -> {
            try {
                File archive = copyToPrivateCache(uri);
                runOnUiThread(() -> reviewArchive(archive));
            } catch (Exception exception) {
                runOnUiThread(() -> showStatus("Package import blocked: "
                        + safeMessage(exception), true));
            }
        });
    }

    /** Takes ownership of archive and deletes it after trust/install review. */
    private void reviewArchive(File archive) {
        showStatus("Validating V2 manifest, archive paths and file hashes…", false);
        IO.execute(() -> {
            ReviewOutcome outcome;
            PluginArchiveValidator.ValidatedArchive validated = null;
            try {
                validated = archiveValidator.validateAndExtract(archive,
                        new File(getCacheDir(), "v2-plugin-validation"),
                        1, Build.VERSION.SDK_INT);
                PluginManifestValidator.Manifest manifest = validated.getManifest();
                TrustedPublisherKey trusted = PluginPublisherTrustStore.findTrustedPublisher(
                        getApplicationContext(), manifest.getPublisherId());
                if (trusted != null) {
                    PluginSignatureVerifier.VerificationResult verification =
                            signatureVerifier.verify(validated, trusted);
                    if (!verification.isVerified()) {
                        throw new IOException("Publisher signature rejected: " + verification.getMessage());
                    }
                }
                outcome = new ReviewOutcome(manifest, trusted, null);
            } catch (Exception exception) {
                outcome = new ReviewOutcome(null, null, safeMessage(exception));
            } finally {
                if (validated != null) validated.discard();
            }
            ReviewOutcome ready = outcome;
            runOnUiThread(() -> {
                if (ready.error != null) {
                    archive.delete();
                    showStatus("Package rejected: " + ready.error, true);
                } else if (ready.trusted == null) {
                    showPublisherKeyEntry(archive, ready.manifest);
                } else {
                    showInstallConfirmation(archive, ready.manifest,
                            ready.trusted.getFingerprint());
                }
            });
        });
    }

    private void showPublisherKeyEntry(File archive, PluginManifestValidator.Manifest manifest) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(8), dp(4), dp(8), dp(4));
        form.addView(text("Publisher: " + manifest.getPublisherName()
                + " (" + manifest.getPublisherId() + ")", 13, Color.WHITE));
        form.addView(text("This package does not contain a trusted public key. Paste the publisher's raw 32-byte Ed25519 key as Base64.", 12, MUTED));
        EditText keyInput = editor("Base64 Ed25519 public key");
        form.addView(keyInput);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Review unknown publisher")
                .setView(form)
                .setPositiveButton("Review fingerprint", null)
                .setNegativeButton("Cancel", (d, which) -> archive.delete())
                .setOnCancelListener(d -> archive.delete())
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    try {
                        byte[] rawKey = Base64.decode(keyInput.getText().toString().trim(), Base64.DEFAULT);
                        TrustedPublisherKey candidate = TrustedPublisherKey.candidateForFingerprintReview(
                                manifest.getPublisherId(), rawKey);
                        dialog.dismiss();
                        verifyCandidateSignature(archive, manifest, candidate);
                    } catch (RuntimeException exception) {
                        showStatus("Invalid publisher key: enter exactly 32 Base64-decoded bytes.", true);
                    }
                }));
        dialog.show();
    }

    private void verifyCandidateSignature(File archive,
            PluginManifestValidator.Manifest manifest, TrustedPublisherKey candidate) {
        showStatus("Verifying the package signature against the supplied publisher key…", false);
        IO.execute(() -> {
            PluginArchiveValidator.ValidatedArchive validated = null;
            String failure = null;
            try {
                validated = archiveValidator.validateAndExtract(archive,
                        new File(getCacheDir(), "v2-plugin-validation"),
                        1, Build.VERSION.SDK_INT);
                PluginSignatureVerifier.VerificationResult result =
                        signatureVerifier.verify(validated, candidate);
                if (!result.isVerified()) throw new IOException(result.getMessage());
            } catch (Exception exception) {
                failure = safeMessage(exception);
            } finally {
                if (validated != null) validated.discard();
            }
            String error = failure;
            runOnUiThread(() -> {
                if (error != null) {
                    archive.delete();
                    showStatus("Publisher key rejected: " + error, true);
                } else {
                    showFingerprintConfirmation(archive, manifest, candidate);
                }
            });
        });
    }

    private void showFingerprintConfirmation(File archive,
            PluginManifestValidator.Manifest manifest, TrustedPublisherKey candidate) {
        String message = "Plugin: " + manifest.getName() + " " + manifest.getVersion()
                + "\nPublisher: " + manifest.getPublisherName() + " (" + manifest.getPublisherId() + ")"
                + "\n\nEd25519 public-key SHA-256 fingerprint:\n"
                + candidate.getFingerprint()
                + "\n\nCompare this exact fingerprint with a copy published independently by the plugin author. A GitHub repository or download link alone does not establish trust.";
        new AlertDialog.Builder(this)
                .setTitle("Confirm publisher fingerprint")
                .setMessage(message)
                .setPositiveButton("Trust this publisher key", (dialog, which) -> IO.execute(() -> {
                    boolean saved = PluginPublisherTrustStore.trustAfterExplicitApproval(
                            getApplicationContext(), candidate);
                    if (!saved) {
                        boolean wasRevoked = PluginPublisherTrustStore.isPublisherKeyRevoked(
                                getApplicationContext(), candidate.getPublisherId(), candidate.getFingerprint());
                        if (wasRevoked) {
                            runOnUiThread(() -> showExplicitRetrustConfirmation(archive, manifest, candidate));
                        } else {
                            archive.delete();
                            runOnUiThread(() -> showStatus(
                                    "A different key is already trusted for this publisher. Silent key replacement is blocked.", true));
                        }
                        return;
                    }
                    runOnUiThread(() -> showInstallConfirmation(
                            archive, manifest, candidate.getFingerprint()));
                }))
                .setNegativeButton("Cancel", (dialog, which) -> archive.delete())
                .setOnCancelListener(dialog -> archive.delete())
                .show();
    }

    private void showExplicitRetrustConfirmation(File archive,
            PluginManifestValidator.Manifest manifest, TrustedPublisherKey candidate) {
        new AlertDialog.Builder(this)
                .setTitle("Publisher key was revoked")
                .setMessage("This exact fingerprint was previously revoked for "
                        + manifest.getPublisherId()
                        + ". Re-trusting it restores trust for packages signed by this key. Continue only if you have independently re-checked the publisher.")
                .setPositiveButton("Explicitly re-trust key", (dialog, which) -> IO.execute(() -> {
                    boolean restored = PluginPublisherTrustStore.replaceAfterExplicitReTrust(
                            getApplicationContext(), candidate);
                    if (!restored) {
                        archive.delete();
                        runOnUiThread(() -> showStatus("Publisher re-trust could not be saved.", true));
                        return;
                    }
                    runOnUiThread(() -> showInstallConfirmation(
                            archive, manifest, candidate.getFingerprint()));
                }))
                .setNegativeButton("Cancel", (dialog, which) -> archive.delete())
                .setOnCancelListener(dialog -> archive.delete())
                .show();
    }

    private void showInstallConfirmation(File archive,
            PluginManifestValidator.Manifest manifest, String fingerprint) {
        StringBuilder details = new StringBuilder();
        details.append("Plugin: ").append(manifest.getName()).append(" ")
                .append(manifest.getVersion())
                .append("\nPublisher: ").append(manifest.getPublisherName())
                .append("\nPublisher ID: ").append(manifest.getPublisherId())
                .append("\nKey fingerprint: ").append(fingerprint)
                .append("\n\nRequested capabilities (not granted):");
        if (manifest.getCapabilities().isEmpty()) details.append("\n• None");
        for (String capability : manifest.getCapabilities()) {
            details.append("\n• ").append(capability);
        }
        details.append("\n\nThe package will be installed disabled. No plugin code will execute and no capabilities will be granted.");
        new AlertDialog.Builder(this)
                .setTitle("Install verified plugin?")
                .setMessage(details.toString())
                .setPositiveButton("Install disabled", (dialog, which) -> IO.execute(() -> {
                    try {
                        PluginV2PackageStore.InstalledPackage installed = store.installVerified(archive);
                        runOnUiThread(() -> {
                            showStatus("Installed disabled: " + installed.getManifest().getName(), false);
                            refresh();
                        });
                    } catch (Exception exception) {
                        runOnUiThread(() -> showStatus("Installation blocked: "
                                + safeMessage(exception), true));
                    } finally {
                        archive.delete();
                    }
                }))
                .setNegativeButton("Cancel", (dialog, which) -> archive.delete())
                .setOnCancelListener(dialog -> archive.delete())
                .show();
    }

    private void refresh() {
        if (store == null || installedList == null) return;
        showStatus("Revalidating installed V2 packages and publisher trust…", false);
        IO.execute(() -> {
            try {
                PluginV2PackageStore.ScanResult result = store.scan();
                runOnUiThread(() -> render(result));
            } catch (Exception exception) {
                runOnUiThread(() -> showStatus("Could not scan V2 packages: "
                        + safeMessage(exception), true));
            }
        });
    }

    private void render(PluginV2PackageStore.ScanResult result) {
        installedList.removeAllViews();
        for (PluginV2PackageStore.InstalledPackage item : result.getInstalled()) {
            PluginManifestValidator.Manifest manifest = item.getManifest();
            LinearLayout panel = panel();
            panel.addView(text(manifest.getName() + "  " + manifest.getVersion(),
                    14, Color.WHITE));
            panel.addView(text(manifest.getPublisherName() + " · " + manifest.getPublisherId(),
                    12, MUTED));
            panel.addView(text(item.getStatus(), 12,
                    item.isPublisherVerified() ? ACCENT : WARNING));
            panel.addView(text(item.isSelectedForRollback()
                    ? "Selected version · remains disabled"
                    : "Installed version · remains disabled", 11, item.isSelectedForRollback() ? ACCENT : MUTED));
            if (item.isPublisherVerified() && !item.isSelectedForRollback()) {
                Button rollback = smallButton("Select as rollback version");
                rollback.setOnClickListener(view -> confirmRollback(manifest.getId(), manifest.getVersion()));
                panel.addView(rollback, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(40)));
            }
            panel.addView(text("Requested: " + (manifest.getCapabilities().isEmpty()
                    ? "No capabilities" : android.text.TextUtils.join(", ", manifest.getCapabilities())),
                    11, MUTED));
            if (item.isPublisherVerified()) {
                Button revoke = smallButton("Revoke publisher key");
                revoke.setOnClickListener(view -> confirmPublisherRevocation(manifest.getPublisherId()));
                panel.addView(revoke, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(40)));
            }
            Button remove = smallButton("Remove package");
            remove.setOnClickListener(view -> confirmRemoval(manifest.getId(), manifest.getVersion()));
            panel.addView(remove, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(40)));
            installedList.addView(panel);
        }
        for (String issue : result.getIssues()) {
            LinearLayout panel = panel();
            panel.addView(text("Quarantined / invalid: " + issue, 12, WARNING));
            installedList.addView(panel);
        }
        if (result.getInstalled().isEmpty() && result.getIssues().isEmpty()) {
            installedList.addView(text("No V2 plugins installed.", 14, MUTED));
        }
        showStatus(result.getInstalled().size() + " package version(s) · "
                + result.getIssues().size() + " issue(s) · execution disabled", false);
    }

    private void confirmPublisherRevocation(String publisherId) {
        new AlertDialog.Builder(this)
                .setTitle("Revoke publisher key?")
                .setMessage("Revoke the currently trusted key for " + publisherId
                        + "? Every installed package from this publisher will be quarantined. Re-trust requires a separate explicit recovery confirmation.")
                .setPositiveButton("Revoke key", (dialog, which) -> IO.execute(() -> {
                    boolean revoked = PluginPublisherTrustStore.revokePublisher(
                            getApplicationContext(), publisherId);
                    runOnUiThread(() -> {
                        showStatus(revoked ? "Publisher key revoked; matching packages are quarantined."
                                : "No active trusted key was found for this publisher.", !revoked);
                        refresh();
                    });
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmRollback(String pluginId, String version) {
        new AlertDialog.Builder(this)
                .setTitle("Select rollback version?")
                .setMessage("Select " + pluginId + " " + version
                        + " as the preferred installed package version? This changes only the stored version pin. It does not enable or execute the plugin.")
                .setPositiveButton("Select version", (dialog, which) -> IO.execute(() -> {
                    try {
                        store.selectVersion(pluginId, version);
                        runOnUiThread(() -> {
                            showStatus("Rollback version selected; plugin remains disabled.", false);
                            refresh();
                        });
                    } catch (Exception exception) {
                        runOnUiThread(() -> showStatus("Rollback selection blocked: "
                                + safeMessage(exception), true));
                    }
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmRemoval(String pluginId, String version) {
        new AlertDialog.Builder(this)
                .setTitle("Remove plugin package?")
                .setMessage("Remove " + pluginId + " version " + version
                        + " from this device? This removes the stored package archive.")
                .setPositiveButton("Remove", (dialog, which) -> IO.execute(() -> {
                    try {
                        store.uninstall(pluginId, version);
                        runOnUiThread(() -> {
                            showStatus("Package removed.", false);
                            refresh();
                        });
                    } catch (Exception exception) {
                        runOnUiThread(() -> showStatus("Removal failed: "
                                + safeMessage(exception), true));
                    }
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private File copyToPrivateCache(Uri uri) throws IOException {
        File target = File.createTempFile("extenza-v2-import-", ".extplugin", getCacheDir());
        long total = 0;
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(target, false)) {
            if (input == null) throw new IOException("Selected package cannot be opened.");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > PluginDownloadService.MAX_PACKAGE_BYTES) {
                    throw new IOException("Package exceeds the 50 MiB compressed limit.");
                }
                output.write(buffer, 0, read);
            }
            output.flush();
            output.getFD().sync();
        } catch (IOException exception) {
            target.delete();
            throw exception;
        }
        if (total == 0) {
            target.delete();
            throw new IOException("Selected package is empty.");
        }
        return target;
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(10), dp(10), dp(10), dp(10));
        panel.setBackground(rounded(SURFACE, OUTLINE, 12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        panel.setLayoutParams(params);
        return panel;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(12);
        button.setMinHeight(dp(44));
        button.setStateListAnimator(null);
        button.setBackground(rounded(RAISED, OUTLINE, 12));
        return button;
    }

    private Button smallButton(String label) {
        Button button = button(label);
        button.setTextSize(11);
        return button;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private android.graphics.drawable.GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable();
        drawable.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private void showStatus(String value, boolean error) {
        if (status != null) {
            status.setText(value);
            status.setTextColor(error ? WARNING : ACCENT);
        }
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.trim().isEmpty()) return exception.getClass().getSimpleName();
        return message.length() > 180 ? message.substring(0, 180) : message;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class ReviewOutcome {
        final PluginManifestValidator.Manifest manifest;
        final TrustedPublisherKey trusted;
        final String error;
        ReviewOutcome(PluginManifestValidator.Manifest manifest,
                TrustedPublisherKey trusted, String error) {
            this.manifest = manifest;
            this.trusted = trusted;
            this.error = error;
        }
    }
}
