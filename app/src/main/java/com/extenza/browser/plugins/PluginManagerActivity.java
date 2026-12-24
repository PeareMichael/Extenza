package com.extenza.browser.plugins;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Native plugin creation/import, publisher trust review, permission management,
 * isolated runtime start/stop and package removal UI.
 */
public final class PluginManagerActivity extends Activity {
    private static final int REQUEST_PACKAGE = 7104;
    private static final int REQUEST_EXPORT_PACKAGE = 7105;
    private static final String STATE_PENDING_EXPORT = "extenza.pendingPluginExport";
    private static final int BACKGROUND = Color.rgb(10, 13, 22);
    private static final int SURFACE = Color.rgb(20, 26, 40);
    private static final int ACCENT = Color.rgb(65, 205, 245);
    private static final int RAISED = Color.rgb(27, 35, 53);
    private static final int OUTLINE = Color.rgb(49, 65, 91);
    private static final int MUTED = Color.rgb(137, 151, 174);
    private static final int WARNING = Color.rgb(235, 174, 73);
    public static final String EXTRA_CURRENT_URL = "com.extenza.browser.plugins.CURRENT_URL";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "extenza-plugin-manager");
        thread.setDaemon(true);
        return thread;
    });
    private static final ExecutorService RUNTIME_CALLBACKS = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "extenza-plugin-runtime-callbacks");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, PluginJavaScriptRuntime.RuntimeSession> ACTIVE_SESSIONS =
            new ConcurrentHashMap<>();
    private static final java.util.Set<String> PENDING_STARTS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private PluginPackageValidator validator;
    private PluginPublisherTrustStore publisherTrust;
    private PluginPackageSignatureVerifier signatureVerifier;
    private PluginPackageStore packageStore;
    private PluginPackageRegistry packageRegistry;
    private PluginInstallationCoordinator installationCoordinator;
    private PluginCapabilityRegistry capabilityRegistry;
    private FilePluginGrantStore grantStore;
    private PluginNamespaceStore namespaceStore;
    private FilePluginLifecycleStore lifecycleStore;
    private LinearLayout content;
    private TextView status;
    private volatile String currentUrl;
    private File pendingExportArchive;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        hideSystemNavigationBar();
        currentUrl = getIntent() == null ? null
                : getIntent().getStringExtra(EXTRA_CURRENT_URL);
        restorePendingExport(savedInstanceState);
        try {
            initialiseServices();
            buildUi();
            refresh();
        } catch (Exception exception) {
            buildUi();
            showStatus("Plugin services unavailable: " + safeMessage(exception), true);
        }
    }



    /** Hide the Android navigation bar while EXTENZA is foregrounded. */
    private void hideSystemNavigationBar() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(android.view.WindowInsets.Type.navigationBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemNavigationBar();
    }

    private void restorePendingExport(Bundle state) {
        if (state == null) return;
        String name = state.getString(STATE_PENDING_EXPORT);
        if (name == null || !name.startsWith("extenza-created-plugin-")
                || !name.endsWith(".zip") || name.contains("/") || name.contains("\\\\")) return;
        try {
            File cache = getCacheDir().getCanonicalFile();
            File candidate = new File(cache, name).getCanonicalFile();
            if (cache.equals(candidate.getParentFile()) && candidate.isFile()) {
                pendingExportArchive = candidate;
            }
        } catch (IOException ignored) {
            pendingExportArchive = null;
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (pendingExportArchive != null) {
            try {
                File cache = getCacheDir().getCanonicalFile();
                File archive = pendingExportArchive.getCanonicalFile();
                if (cache.equals(archive.getParentFile()) && archive.isFile()) {
                    outState.putString(STATE_PENDING_EXPORT, archive.getName());
                }
            } catch (IOException ignored) {
                // Never persist a path that cannot be proven to remain inside private cache.
            }
        }
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        if (isFinishing() && pendingExportArchive != null) {
            pendingExportArchive.delete();
            pendingExportArchive = null;
        }
        super.onDestroy();
    }

    private void initialiseServices() throws IOException {
        validator = new PluginPackageValidator();
        capabilityRegistry = new PluginCapabilityRegistry();
        publisherTrust = PluginPublisherTrustStores.create(getApplicationContext());
        signatureVerifier = new PluginPackageSignatureVerifier(publisherTrust);
        File packageRoot = new File(getFilesDir(), "plugins");
        packageStore = new PluginPackageStore(packageRoot, validator);
        AndroidKeystorePluginGrantIntegrity integrity = new AndroidKeystorePluginGrantIntegrity();
        grantStore = new FilePluginGrantStore(new File(getFilesDir(), "plugin-grants"),
                capabilityRegistry, integrity);
        namespaceStore = new PluginNamespaceStore(new File(getFilesDir(), "plugin-data"),
                new AndroidKeystorePluginNamespaceIntegrity());
        lifecycleStore = new FilePluginLifecycleStore(new File(getFilesDir(), "plugin-lifecycle"),
                new AndroidKeystorePluginLifecycleIntegrity());
        packageRegistry = new PluginPackageRegistry(packageRoot, validator, signatureVerifier,
                lifecycleStore);
        installationCoordinator = new PluginInstallationCoordinator(
                validator, signatureVerifier, packageStore);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);
        root.setPadding(dp(16), dp(14), dp(16), dp(12));
        // Keep the bottom action clear if Android system bars temporarily reappear.
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(16) + insets.getSystemWindowInsetLeft(),
                    dp(14) + insets.getSystemWindowInsetTop(),
                    dp(16) + insets.getSystemWindowInsetRight(),
                    Math.max(dp(12), insets.getSystemWindowInsetBottom()));
            return insets;
        });

        TextView heading = text("EXTENZA  /  PLUGINS", 19, Color.WHITE);
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.setLetterSpacing(0.08f);
        root.addView(heading);
        TextView intro = text("Extend your browser with trusted, independently permissioned plugins.",
                13, MUTED);
        intro.setPadding(0, dp(6), 0, dp(10));
        root.addView(intro);

        LinearLayout importActions = new LinearLayout(this);
        importActions.setOrientation(LinearLayout.HORIZONTAL);
        Button importButton = button("Import plugin");
        Button createButton = button("Create plugin");
        importActions.addView(importButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        importActions.addView(createButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        root.addView(importActions);
        importButton.setOnClickListener(view -> choosePackage());
        createButton.setOnClickListener(view -> showPluginCreator());
        Button githubLinkButton = button("Install from GitHub link");
        LinearLayout.LayoutParams githubParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        githubParams.topMargin = dp(6);
        root.addView(githubLinkButton, githubParams);
        githubLinkButton.setOnClickListener(view -> showGitHubInstallDialog());

        status = text("Loading plugin registry…", 12, ACCENT);
        status.setPadding(dp(10), dp(8), dp(10), dp(8));
        status.setBackground(rounded(SURFACE, OUTLINE, 12));
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(4), 0, dp(8));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        Button close = button("Back to browser");
        root.addView(close, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        close.setOnClickListener(view -> finish());
        setContentView(root);
    }

    private void refresh() {
        if (packageRegistry == null) return;
        showStatus("Checking installed packages…", false);
        IO.execute(() -> {
            try {
                PluginPackageRegistry.ScanResult result = packageRegistry.scan();
                runOnUiThread(() -> render(result));
            } catch (Exception exception) {
                runOnUiThread(() -> showStatus(
                        "Could not read plugin registry: " + safeMessage(exception), true));
            }
        });
    }

    private void render(PluginPackageRegistry.ScanResult result) {
        content.removeAllViews();
        for (PluginPackageRegistry.InstalledPackage item : result.getInstalled()) {
            LinearLayout panel = panel();
            String trust = item.isPublisherVerified()
                    ? "Publisher signature verified"
                    : (item.isPackageAccepted()
                        ? "Unsigned · accepted for personal use"
                        : "Unverified · quarantined");
            TextView details = text(item.getName() + "  " + item.getVersion()
                    + "\n" + item.getPublisherName() + " · " + item.getPublisherId()
                    + "\n" + trust + " · " + (item.isEnabled() ? "Enabled" : "Disabled"),
                    14, Color.WHITE);
            panel.addView(details);
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            Button permissions = smallButton("Permissions");
            permissions.setEnabled(item.isPackageAccepted());
            permissions.setOnClickListener(view -> {
                try { showPermissions(item.getValidatedPackage()); }
                catch (RuntimeException exception) {
                    showStatus("Publisher verification is no longer valid", true);
                }
            });
            Button run = smallButton(isRuntimeActive(item) ? "Stop"
                    : (item.isEnabled() ? "Start" : "Enable & run"));
            run.setEnabled(item.isPackageAccepted());
            run.setOnClickListener(view -> {
                if (isRuntimeActive(item)) stopPlugin(item);
                else startPlugin(item);
            });
            actions.addView(permissions, new LinearLayout.LayoutParams(0, dp(42), 1));
            actions.addView(run, new LinearLayout.LayoutParams(0, dp(42), 1));
            panel.addView(actions);

            LinearLayout management = new LinearLayout(this);
            management.setOrientation(LinearLayout.HORIZONTAL);
            Button remove = smallButton("Remove");
            remove.setOnClickListener(view -> confirmRemoval(item.getId()));
            management.addView(remove, new LinearLayout.LayoutParams(0, dp(40), 1));
            if (item.isPublisherVerified() && item.getValidatedPackage() != null
                    && item.getValidatedPackage().hasSignature()
                    && !PluginPackageBuilder.LOCAL_PUBLISHER_ID.equals(item.getPublisherId())) {
                Button revoke = smallButton("Revoke key");
                revoke.setOnClickListener(view -> confirmPublisherRevocation(item));
                management.addView(revoke, new LinearLayout.LayoutParams(0, dp(40), 1));
            }
            panel.addView(management);
            content.addView(panel);
        }
        for (String issue : result.getIssues()) {
            LinearLayout panel = panel();
            panel.addView(text("Quarantined: " + issue, 13, WARNING));
            String id = issue.contains(":") ? issue.substring(0, issue.indexOf(':')) : "";
            if (!id.isEmpty()) {
                Button remove = smallButton("Remove quarantined package");
                remove.setOnClickListener(view -> confirmRemoval(id));
                panel.addView(remove);
            }
            content.addView(panel);
        }
        if (result.getInstalled().isEmpty() && result.getIssues().isEmpty()) {
            content.addView(text("No plugins installed.", 14, Color.LTGRAY));
        }
        showStatus(result.getInstalled().size() + " installed · "
                + result.getIssues().size() + " registry issue(s)", false);
    }

    private void showPluginCreator() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(12), dp(10), dp(12), dp(10));
        EditText id = editor("Plugin ID (for example com.example.myplugin)", "com.example.myplugin", false);
        EditText name = editor("Plugin name", "My Plugin", false);
        EditText version = editor("Version", "1.0.0", false);
        EditText description = editor("Short description", "A plugin created in EXTENZA.", false);
        EditText source = editor("JavaScript source", defaultPluginSource(), true);
        source.setMinLines(9);
        source.setGravity(Gravity.TOP | Gravity.START);
        form.addView(id);
        form.addView(name);
        form.addView(version);
        form.addView(description);
        form.addView(text("JavaScript entry point (main.js)", 12, ACCENT));
        form.addView(source);
        CheckBox navigation = check("Read current page origin", false);
        CheckBox storageRead = check("Read plugin's private storage", false);
        CheckBox storageWrite = check("Write plugin's private storage", false);
        CheckBox toast = check("Show brief status messages", false);
        CheckBox panel = check("Show host-rendered information panels", false);
        form.addView(navigation);
        form.addView(storageRead);
        form.addView(storageWrite);
        form.addView(toast);
        form.addView(panel);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Create a plugin")
                .setView(scroll)
                .setPositiveButton("Build & install", null)
                .setNeutralButton("Build & export", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view ->
                    buildPlugin(id, name, version, description, source, navigation,
                            storageRead, storageWrite, toast, panel, dialog, false));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view ->
                    buildPlugin(id, name, version, description, source, navigation,
                            storageRead, storageWrite, toast, panel, dialog, true));
        });
        dialog.show();
    }

    private void buildPlugin(EditText id, EditText name, EditText version,
                             EditText description, EditText source, CheckBox navigation,
                             CheckBox storageRead, CheckBox storageWrite, CheckBox toast,
                             CheckBox panel, AlertDialog dialog, boolean export) {
        List<PluginPackageBuilder.CapabilitySpec> capabilities = new ArrayList<>();
        if (navigation.isChecked()) capabilities.add(new PluginPackageBuilder.CapabilitySpec(
                "browser.navigation.read", 1, "Read the current page origin for context."));
        if (storageRead.isChecked()) capabilities.add(new PluginPackageBuilder.CapabilitySpec(
                "storage.plugin.read", 1, "Read this plugin's private settings."));
        if (storageWrite.isChecked()) capabilities.add(new PluginPackageBuilder.CapabilitySpec(
                "storage.plugin.write", 1, "Save this plugin's private settings."));
        if (toast.isChecked()) capabilities.add(new PluginPackageBuilder.CapabilitySpec(
                "ui.toast.show", 1, "Show brief status messages while running."));
        if (panel.isChecked()) capabilities.add(new PluginPackageBuilder.CapabilitySpec(
                "ui.panel.show", 1, "Show bounded native information panels."));
        String pluginId = id.getText().toString().trim();
        String pluginName = name.getText().toString().trim();
        String pluginVersion = version.getText().toString().trim();
        String pluginDescription = description.getText().toString().trim();
        String pluginSource = source.getText().toString();
        Button action = dialog.getButton(export ? AlertDialog.BUTTON_NEUTRAL : AlertDialog.BUTTON_POSITIVE);
        action.setEnabled(false);
        showStatus("Building unsigned personal-use plugin…", false);
        IO.execute(() -> {
            File archive = null;
            try {
                PluginPackageBuilder builder = new PluginPackageBuilder(validator, capabilityRegistry);
                PluginPackageBuilder.BuildResult built = builder.build(pluginId,
                        pluginName, pluginVersion, pluginDescription, pluginSource,
                        capabilities, getCacheDir());
                archive = built.getArchive();
                if (export) {
                    File exportArchive = archive;
                    runOnUiThread(() -> {
                        dialog.dismiss();
                        beginPluginPackageExport(exportArchive, pluginId, pluginVersion);
                    });
                    return;
                }
                PluginPackageStore.InstalledPlugin installed =
                        packageStore.installPersonalUse(archive, signatureVerifier);
                archive.delete();
                runOnUiThread(() -> {
                    dialog.dismiss();
                    showStatus("Created and installed " + installed.getName()
                            + " · review its permissions to run", false);
                    refresh();
                    showPermissions(built.getValidatedPackage());
                });
            } catch (Exception exception) {
                if (archive != null) archive.delete();
                runOnUiThread(() -> {
                    if (dialog.isShowing()) {
                        dialog.getButton(export ? AlertDialog.BUTTON_NEUTRAL
                                : AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    }
                    showStatus("Plugin build failed: " + safeMessage(exception), true);
                });
            }
        });
    }

    private void beginPluginPackageExport(File archive, String pluginId, String version) {
        if (pendingExportArchive != null) pendingExportArchive.delete();
        pendingExportArchive = archive;
        String safeId = pluginId.replaceAll("[^A-Za-z0-9._-]", "_");
        String safeVersion = version.replaceAll("[^A-Za-z0-9._-]", "_");
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, safeId + "-" + safeVersion + ".zip");
        try {
            startActivityForResult(intent, REQUEST_EXPORT_PACKAGE);
            showStatus("Choose where to save the plugin ZIP.", false);
        } catch (android.content.ActivityNotFoundException exception) {
            pendingExportArchive = null;
            archive.delete();
            showStatus("No file-saving app is available to export the plugin package.", true);
        }
    }

    private void handlePluginExportResult(int resultCode, Intent data) {
        File archive = pendingExportArchive;
        pendingExportArchive = null;
        if (archive == null) {
            showStatus("The plugin export is no longer available. Build it again.", true);
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            archive.delete();
            showStatus("Plugin export cancelled.", false);
            return;
        }
        Uri destination = data.getData();
        IO.execute(() -> {
            try (InputStream input = new FileInputStream(archive);
                 OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new IOException("Could not open the selected export destination");
                byte[] buffer = new byte[8192];
                long total = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > PluginPackageValidator.MAX_ARCHIVE_BYTES) {
                        throw new IOException("Plugin package exceeds the export size limit");
                    }
                    output.write(buffer, 0, count);
                }
                output.flush();
                if (output instanceof FileOutputStream) ((FileOutputStream) output).getFD().sync();
                archive.delete();
                runOnUiThread(() -> showStatus(
                        "Unsigned plugin ZIP exported. Add it as a GitHub Release asset to install by link.",
                        false));
            } catch (Exception exception) {
                archive.delete();
                runOnUiThread(() -> showStatus(
                        "Plugin export failed: " + safeMessage(exception), true));
            }
        });
    }

    private EditText editor(String hint, String value, boolean multiline) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setText(value);
        edit.setTextColor(Color.WHITE);
        edit.setHintTextColor(MUTED);
        edit.setPadding(dp(12), dp(8), dp(12), dp(8));
        edit.setBackground(rounded(RAISED, OUTLINE, 12));
        edit.setTextSize(13);
        edit.setSingleLine(!multiline);
        if (multiline) edit.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        return edit;
    }

    private CheckBox check(String label, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        box.setTextColor(Color.WHITE);
        box.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        box.setChecked(checked);
        return box;
    }

    private String defaultPluginSource() {
        return "(async () => {\n"
                + "  const page = await extenza.request('browser.navigation.read', 1, {});\n"
                + "  const origin = page.available ? page.origin : 'No page loaded';\n"
                + "  await extenza.request('storage.plugin.write', 1, { key: 'lastOrigin', value: origin });\n"
                + "  await extenza.request('ui.toast.show', 1, { message: 'Plugin ran: ' + origin });\n"
                + "})();\n";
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
        if (requestCode == REQUEST_EXPORT_PACKAGE) {
            handlePluginExportResult(resultCode, data);
            return;
        }
        if (requestCode != REQUEST_PACKAGE || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        showStatus("Validating plugin package…", false);
        IO.execute(() -> inspectPackage(uri));
    }

    private void showGitHubInstallDialog() {
        EditText link = editor("Paste GitHub repository, branch, or release URL",
                "https://github.com/owner/repository/releases/latest", false);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Install plugin from GitHub")
                .setMessage("1. Paste a public GitHub repository, branch, or release link.\n"
                        + "2. Tap Go to fetch and validate the repository source or release ZIP.\n"
                        + "3. Tap Install to complete installation.\n\n"
                        + "Unsigned personal-use packages are accepted only after you confirm installation. Requested permissions remain under your control.")
                .setView(link)
                .setPositiveButton("Go", null)
                .setNegativeButton("Cancel", null)
                .create();
        final File[] stagedArchive = new File[1];
        dialog.setOnCancelListener(ignored -> {
            if (stagedArchive[0] != null) stagedArchive[0].delete();
        });
        dialog.setOnDismissListener(ignored -> {
            if (stagedArchive[0] != null) stagedArchive[0].delete();
        });
        dialog.setOnShowListener(ignored -> {
            Button go = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            go.setOnClickListener(view -> {
                if (stagedArchive[0] != null) {
                    File archive = stagedArchive[0];
                    stagedArchive[0] = null;
                    dialog.dismiss();
                    inspectPackageFile(archive);
                    return;
                }
                String address = link.getText().toString().trim();
                if (address.isEmpty()) {
                    link.setError("Paste a GitHub repository or release link");
                    return;
                }
                go.setEnabled(false);
                showStatus("Fetching and validating GitHub plugin source or release…", false);
                IO.execute(() -> {
                    File archive = null;
                    try {
                        archive = GitHubReleasePackageDownloader.download(address, getCacheDir());
                        PluginInstallationCoordinator.Admission admission =
                                installationCoordinator.inspect(archive);
                        PluginPackageValidator.Result validated = admission.getValidatedPackage();
                        File ready = archive;
                        runOnUiThread(() -> {
                            if (!dialog.isShowing()) {
                                ready.delete();
                                return;
                            }
                            stagedArchive[0] = ready;
                            dialog.setMessage("Plugin found and package checks passed.\n\n"
                                    + "Name: " + validated.getName() + "\n"
                                    + "Version: " + validated.getVersion() + "\n"
                                    + "Publisher: " + validated.getPublisherName() + "\n"
                                    + "Package status: " + (admission.getStatus()
                                            == PluginInstallationCoordinator.AdmissionStatus.TRUSTED
                                            ? "trusted" : "unsigned personal-use package or publisher key review required")
                                    + "\n\nTap Install to continue. The plugin will remain disabled.");
                            link.setEnabled(false);
                            go.setText("Install");
                            go.setEnabled(true);
                            showStatus("GitHub package checked. Ready for installation.", false);
                        });
                    } catch (Exception exception) {
                        if (archive != null) archive.delete();
                        runOnUiThread(() -> {
                            if (dialog.isShowing()) go.setEnabled(true);
                            showStatus("GitHub check blocked: " + safeMessage(exception), true);
                        });
                    }
                });
            });
        });
        dialog.show();
    }

    private void inspectPackage(Uri uri) {
        File archive = null;
        try {
            archive = copyToPrivateCache(uri);
            inspectPackageFile(archive);
        } catch (Exception exception) {
            File failed = archive;
            if (failed != null) failed.delete();
            runOnUiThread(() -> showStatus("Import blocked: " + safeMessage(exception), true));
        }
    }

    private void inspectPackageFile(File archive) {
        try {
            PluginInstallationCoordinator.Admission admission =
                    installationCoordinator.inspect(archive);
            PluginPackageValidator.Result validated = admission.getValidatedPackage();
            if (admission.getStatus()
                    == PluginInstallationCoordinator.AdmissionStatus.TRUSTED) {
                installVerified(archive, validated);
            } else if (admission.getStatus()
                    == PluginInstallationCoordinator.AdmissionStatus.PERSONAL_USE_UNSIGNED) {
                File pendingArchive = archive;
                runOnUiThread(() -> showPersonalUseInstallReview(pendingArchive, validated));
            } else {
                File pendingArchive = archive;
                runOnUiThread(() -> showPublisherFingerprintReview(pendingArchive, validated));
            }
        } catch (Exception exception) {
            archive.delete();
            runOnUiThread(() -> showStatus("Import blocked: " + safeMessage(exception), true));
        }
    }

    private File copyToPrivateCache(Uri uri) throws IOException {
        File target = File.createTempFile("extenza-plugin-import-", ".zip", getCacheDir());
        long total = 0;
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(target)) {
            if (input == null) throw new IOException("Selected file cannot be opened");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > PluginPackageValidator.MAX_ARCHIVE_BYTES) {
                    throw new IOException("Package exceeds the 20 MiB compressed limit");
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
            throw new IOException("Selected package is empty");
        }
        return target;
    }

    private void showPersonalUseInstallReview(File archive,
                                               PluginPackageValidator.Result validated) {
        LinearLayout review = new LinearLayout(this);
        review.setOrientation(LinearLayout.VERTICAL);
        review.setPadding(dp(8), dp(4), dp(8), dp(4));
        review.addView(text("Package: " + validated.getName() + " " + validated.getVersion(),
                14, Color.WHITE));
        review.addView(text("Plugin ID: " + validated.getPluginId(), 12, MUTED));
        review.addView(text("Publisher: " + validated.getPublisherName()
                + " (" + validated.getPublisherId() + ")", 13, Color.LTGRAY));
        review.addView(text("Package signature: not present", 12, WARNING));
        review.addView(text("This personal-use install accepts unsigned plugin code. Only install code from a source you control or have reviewed. The package structure and file hashes are checked, but the publisher is not cryptographically authenticated.",
                13, WARNING));
        review.addView(text("Requested capabilities", 13, ACCENT));
        for (PluginPackageValidator.CapabilityRequest request : validated.getCapabilities()) {
            PluginCapabilityRegistry.Definition definition = capabilityRegistry.find(request.getId());
            String purpose = definition == null ? "Unrecognised capability" : definition.getPurpose();
            String risk = definition == null ? "UNKNOWN RISK" : definition.getRisk().name();
            review.addView(text(request.getId() + " v" + request.getVersion()
                    + " · " + risk + "\\n" + purpose
                    + "\\nRequested reason: " + request.getReason(), 12, Color.WHITE));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(review);
        new AlertDialog.Builder(this)
                .setTitle("Install unsigned personal-use plugin?")
                .setView(scroll)
                .setPositiveButton("Install plugin", (dialog, which) ->
                        IO.execute(() -> installVerified(archive, validated)))
                .setNegativeButton("Cancel", (dialog, which) -> {
                    archive.delete();
                    showStatus("Unsigned plugin was not installed.", false);
                })
                .setOnCancelListener(dialog -> archive.delete())
                .show();
    }

    private void showPublisherFingerprintReview(File archive,
                                                  PluginPackageValidator.Result validated) {
        LinearLayout review = new LinearLayout(this);
        review.setOrientation(LinearLayout.VERTICAL);
        review.setPadding(dp(8), dp(4), dp(8), dp(4));
        review.addView(text("Package: " + validated.getName() + " " + validated.getVersion(),
                14, Color.WHITE));
        review.addView(text("Plugin ID: " + validated.getPluginId(), 12, MUTED));
        review.addView(text("Publisher: " + validated.getPublisherName()
                + " (" + validated.getPublisherId() + ")", 13, Color.LTGRAY));
        review.addView(text("Signature: valid · publisher key not yet trusted", 12, ACCENT));
        review.addView(text("Requested capabilities", 13, ACCENT));
        List<PluginPackageValidator.CapabilityRequest> requested = validated.getCapabilities();
        if (requested.isEmpty()) {
            review.addView(text("No host capabilities requested.", 12, Color.WHITE));
        } else {
            for (PluginPackageValidator.CapabilityRequest request : requested) {
                PluginCapabilityRegistry.Definition definition =
                        capabilityRegistry.find(request.getId());
                String purpose = definition == null
                        ? "Unrecognised capability" : definition.getPurpose();
                String risk = definition == null
                        ? "UNKNOWN RISK" : definition.getRisk().name();
                review.addView(text(request.getId() + " v" + request.getVersion()
                        + " · " + risk + "\n" + purpose
                        + "\nPublisher reason: " + request.getReason(),
                        12, Color.WHITE));
            }
        }
        review.addView(text("SHA-256 public-key fingerprint", 12, ACCENT));
        TextView fingerprint = text(validated.getPublisherKeyFingerprint(), 13, Color.WHITE);
        fingerprint.setTextIsSelectable(true);
        review.addView(fingerprint);
        review.addView(text("Only trust this key if the full fingerprint matches a value published independently by the publisher. EXTENZA cannot verify real-world identity. Trusting it allows this key to sign packages for this publisher.",
                13, WARNING));
        ScrollView reviewScroll = new ScrollView(this);
        reviewScroll.addView(review);
        new AlertDialog.Builder(this)
                .setTitle("Review publisher identity and requested access")
                .setView(reviewScroll)
                .setPositiveButton("Trust key & install", (dialog, which) ->
                        IO.execute(() -> enrollAndInstall(archive, validated)))
                .setNegativeButton("Cancel", (dialog, which) -> {
                    archive.delete();
                    showStatus("Publisher was not trusted; package not installed", false);
                })
                .setOnCancelListener(dialog -> archive.delete())
                .show();
    }

    private void enrollAndInstall(File archive, PluginPackageValidator.Result validated) {
        try {
            publisherTrust.enroll(validated.getPublisherId(), validated.getPublisherPublicKey(),
                    validated.getPublisherKeyFingerprint(), System.currentTimeMillis());
            PluginPackageSignatureVerifier.Result result = signatureVerifier.verify(validated);
            if (!result.isVerified()) throw new IOException("Publisher key enrollment did not verify");
            installVerified(archive, validated);
        } catch (Exception exception) {
            archive.delete();
            runOnUiThread(() -> showStatus("Publisher trust was not saved: "
                    + safeMessage(exception), true));
        }
    }

    private void installVerified(File archive, PluginPackageValidator.Result validated) {
        try {
            PluginPackageStore.InstalledPlugin installed =
                    installationCoordinator.installAccepted(archive);
            archive.delete();
            runOnUiThread(() -> {
                showStatus("Installed " + installed.getName() + " · still disabled", false);
                refresh();
                showPermissions(validated);
            });
        } catch (Exception exception) {
            archive.delete();
            runOnUiThread(() -> showStatus("Install failed: " + safeMessage(exception), true));
        }
    }

    private void showPermissions(PluginPackageValidator.Result validated) {
        if (validated == null || !signatureVerifier.verify(validated).isAcceptedForPersonalUse()) {
            showStatus("Publisher trust is not current; permissions cannot be changed", true);
            return;
        }
        List<PluginPackageValidator.CapabilityRequest> requests = validated.getCapabilities();
        if (requests.isEmpty()) {
            showStatus("No host capabilities requested. Plugin stays disabled until you choose Enable & run.", false);
            return;
        }
        IO.execute(() -> {
            boolean[] checked = new boolean[requests.size()];
            String[] labels = new String[requests.size()];
            try {
                for (int index = 0; index < requests.size(); index++) {
                    PluginPackageValidator.CapabilityRequest request = requests.get(index);
                    PluginCapabilityRegistry.Definition definition =
                            capabilityRegistry.find(request.getId());
                    if (definition == null) throw new IOException("Unknown capability in validated package");
                    PluginGrant existing = grantStore.find(validated.getPluginId(),
                            validated.getVersion(), request.getId(), request.getVersion());
                    checked[index] = existing != null
                            && existing.getDecision() == PluginGrant.Decision.GRANTED;
                    String panelRequirement = "ui.panel.show".equals(request.getId())
                            ? "\nREQUIRED TO DISPLAY THE ADMIN DIAGNOSTICS PANEL" : "";
                    labels[index] = request.getId() + " v" + request.getVersion()
                            + "\n" + definition.getPurpose()
                            + " · " + definition.getRisk().name()
                            + panelRequirement
                            + "\nPublisher reason: " + request.getReason();
                }
                runOnUiThread(() -> showPermissionChoices(validated, requests, labels, checked));
            } catch (Exception exception) {
                runOnUiThread(() -> showStatus("Could not read permission grants: "
                        + safeMessage(exception), true));
            }
        });
    }

    private void showPermissionChoices(PluginPackageValidator.Result validated,
            List<PluginPackageValidator.CapabilityRequest> requests,
            String[] labels, boolean[] checked) {
        new AlertDialog.Builder(this)
                .setTitle("Review plugin capabilities")
                .setMultiChoiceItems(labels, checked,
                        (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Save decisions", (dialog, which) ->
                        IO.execute(() -> savePermissions(validated, requests, checked)))
                .setNegativeButton("Cancel", (dialog, which) ->
                        showStatus("No permission changes made. Plugin remains disabled.", false))
                .show();
    }

    private void savePermissions(PluginPackageValidator.Result validated,
            List<PluginPackageValidator.CapabilityRequest> requests, boolean[] checked) {
        try {
            if (!signatureVerifier.verify(validated).isAcceptedForPersonalUse()) {
                throw new IOException("Publisher trust changed; permission update blocked");
            }
            long now = System.currentTimeMillis();
            for (int index = 0; index < requests.size(); index++) {
                PluginPackageValidator.CapabilityRequest request = requests.get(index);
                PluginCapabilityRegistry.Definition definition =
                        capabilityRegistry.find(request.getId());
                PluginGrant grant = new PluginGrant(validated.getPluginId(),
                        validated.getVersion(), request.getId(), request.getVersion(),
                        definition.getScope(), checked[index]
                                ? PluginGrant.Decision.GRANTED : PluginGrant.Decision.DENIED,
                        now, 0, PluginPermissionBroker.CURRENT_GRANT_POLICY_VERSION);
                grantStore.save(grant);
            }
            boolean panelRequested = false;
            boolean panelGranted = false;
            for (int index = 0; index < requests.size(); index++) {
                if ("ui.panel.show".equals(requests.get(index).getId())) {
                    panelRequested = true;
                    panelGranted = checked[index];
                    break;
                }
            }
            final String permissionStatus = !panelRequested
                    ? "Permission decisions saved. Plugin remains disabled."
                    : (panelGranted
                        ? "Panel permission granted. Tap Enable & run to display the diagnostics panel."
                        : "Panel permission is OFF. Grant ui.panel.show in Permissions to display the diagnostics panel.");
            runOnUiThread(() -> showStatus(permissionStatus, false));
        } catch (Exception exception) {
            runOnUiThread(() -> showStatus("Permission update failed: "
                    + safeMessage(exception), true));
        }
    }

    private String runtimeKey(PluginPackageRegistry.InstalledPackage item) {
        return item.getId() + "|" + item.getVersion();
    }

    private boolean isRuntimeActive(PluginPackageRegistry.InstalledPackage item) {
        String key = runtimeKey(item);
        PluginJavaScriptRuntime.RuntimeSession runtime = ACTIVE_SESSIONS.get(key);
        if (runtime == null) return false;
        if (runtime.isClosed()) {
            ACTIVE_SESSIONS.remove(key, runtime);
            return false;
        }
        return true;
    }

    private boolean hasPermissionDecisions(PluginPackageValidator.Result validated)
            throws IOException {
        long now = System.currentTimeMillis();
        for (PluginPackageValidator.CapabilityRequest request : validated.getCapabilities()) {
            PluginGrant grant = grantStore.find(validated.getPluginId(), validated.getVersion(),
                    request.getId(), request.getVersion());
            if (grant == null
                    || grant.getGrantPolicyVersion() != PluginPermissionBroker.CURRENT_GRANT_POLICY_VERSION
                    || (grant.getExpiresAtEpochMillis() != 0
                    && now >= grant.getExpiresAtEpochMillis())) return false;
        }
        return true;
    }

    private void startPlugin(PluginPackageRegistry.InstalledPackage item) {
        if (!item.isPackageAccepted()) {
            showStatus("Plugin package is not accepted for personal use", true);
            return;
        }
        final PluginPackageValidator.Result validated = item.getValidatedPackage();
        try {
            if (!hasPermissionDecisions(validated)) {
                showPermissions(validated);
                showStatus("Review every requested capability before running; denied capabilities stay unavailable", false);
                return;
            }
        } catch (IOException exception) {
            showStatus("Permission state unavailable: " + safeMessage(exception), true);
            return;
        }
        String key = runtimeKey(item);
        if (isRuntimeActive(item) || !PENDING_STARTS.add(key)) return;
        for (String pending : PENDING_STARTS) {
            if (!pending.equals(key)) {
                PENDING_STARTS.remove(key);
                showStatus("Only one plugin runtime can start at a time.", true);
                return;
            }
        }
        for (Map.Entry<String, PluginJavaScriptRuntime.RuntimeSession> active
                : ACTIVE_SESSIONS.entrySet()) {
            if (!active.getValue().isClosed() && !active.getKey().equals(key)) {
                PENDING_STARTS.remove(key);
                showStatus("Only one plugin runtime can run at a time. Stop the other plugin first.", true);
                return;
            }
        }
        showStatus("Starting isolated plugin runtime…", false);
        IO.execute(() -> {
            try {
                if (!PENDING_STARTS.contains(key)) return;
                String source = readSignedEntry(item);
                PluginSession session = new PluginSession(validated, signatureVerifier, true);
                if (!session.matchesSignedEntry(source)) {
                    throw new SecurityException("Installed entry does not match the validated package");
                }
                if (!PENDING_STARTS.contains(key)) return;
                lifecycleStore.setEnabled(item.getId(), item.getVersion(),
                        item.getPublisherFingerprint(), item.getArchiveSha256(),
                        true, System.currentTimeMillis());
                if (!PENDING_STARTS.contains(key)) {
                    lifecycleStore.setEnabled(item.getId(), item.getVersion(),
                            item.getPublisherFingerprint(), item.getArchiveSha256(),
                            false, System.currentTimeMillis());
                    return;
                }
                PluginPermissionBroker broker = new PluginPermissionBroker(
                        capabilityRegistry, grantStore);
                PluginHostCapabilityHandler handler = new PluginHostCapabilityHandler(
                        namespaceStore, PluginNavigationState::currentUrl, this);
                PluginJavaScriptRuntime.start(getApplicationContext(), session, broker,
                        source, RUNTIME_CALLBACKS, handler)
                        .whenComplete((runtime, failure) -> {
                            boolean stillPending = PENDING_STARTS.remove(key);
                            if (failure != null) {
                                if (stillPending) {
                                    try {
                                        lifecycleStore.setEnabled(item.getId(), item.getVersion(),
                                                item.getPublisherFingerprint(), item.getArchiveSha256(),
                                                false, System.currentTimeMillis());
                                    } catch (IOException ignored) { }
                                }
                                if (stillPending) runOnUiThread(() -> {
                                    showStatus("Plugin runtime failed: " + safeMessage(
                                            failure instanceof Exception ? (Exception) failure
                                                    : new Exception(failure)), true);
                                    refresh();
                                });
                                return;
                            }
                            try {
                                PluginLifecycleStore.LifecycleRecord state = lifecycleStore.find(
                                        item.getId(), item.getVersion(),
                                        item.getPublisherFingerprint(), item.getArchiveSha256());
                                if (!stillPending || state == null || !state.isEnabled()
                                        || !signatureVerifier.verify(validated).isAcceptedForPersonalUse()) {
                                    runtime.close();
                                    return;
                                }
                            } catch (IOException exception) {
                                runtime.close();
                                return;
                            }
                            ACTIVE_SESSIONS.put(key, runtime);
                            runOnUiThread(() -> {
                                showStatus("Plugin running: " + item.getName(), false);
                                refresh();
                            });
                        });
            } catch (Exception exception) {
                PENDING_STARTS.remove(key);
                try {
                    lifecycleStore.setEnabled(item.getId(), item.getVersion(),
                            item.getPublisherFingerprint(), item.getArchiveSha256(),
                            false, System.currentTimeMillis());
                } catch (IOException ignored) { }
                runOnUiThread(() -> showStatus("Plugin start blocked: "
                        + safeMessage(exception), true));
            }
        });
    }

    private String readSignedEntry(PluginPackageRegistry.InstalledPackage item) throws IOException {
        Path base = item.getDirectory().getCanonicalFile().toPath();
        Path entry = base.resolve(item.getEntryPath()).normalize();
        if (!entry.startsWith(base) || Files.isSymbolicLink(entry)
                || !Files.isRegularFile(entry)) {
            throw new IOException("Signed plugin entry path is unsafe");
        }
        Path realBase = base.toRealPath();
        Path realEntry = entry.toRealPath();
        if (!realEntry.startsWith(realBase)) {
            throw new IOException("Signed plugin entry resolved outside its package");
        }
        Path cursor = realBase;
        for (Path segment : realBase.relativize(realEntry)) {
            cursor = cursor.resolve(segment);
            if (Files.isSymbolicLink(cursor)) {
                throw new IOException("Signed plugin entry contains a symbolic link");
            }
        }
        long size = Files.size(realEntry);
        if (size < 1 || size > 512L * 1024L) {
            throw new IOException("Signed plugin entry exceeds runtime limit");
        }
        byte[] bytes = Files.readAllBytes(realEntry);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Signed plugin entry is not valid UTF-8", exception);
        }
    }

    private void stopPlugin(PluginPackageRegistry.InstalledPackage item) {
        String key = runtimeKey(item);
        PENDING_STARTS.remove(key);
        PluginJavaScriptRuntime.RuntimeSession runtime = ACTIVE_SESSIONS.remove(key);
        if (runtime != null) runtime.close();
        IO.execute(() -> {
            try {
                lifecycleStore.setEnabled(item.getId(), item.getVersion(),
                        item.getPublisherFingerprint(), item.getArchiveSha256(),
                        false, System.currentTimeMillis());
                runOnUiThread(() -> {
                    showStatus("Plugin stopped and disabled: " + item.getName(), false);
                    refresh();
                });
            } catch (Exception exception) {
                runOnUiThread(() -> showStatus("Could not persist plugin disable: "
                        + safeMessage(exception), true));
            }
        });
    }

    private void stopRuntimeForPlugin(String pluginId) {
        String prefix = pluginId + "|";
        PENDING_STARTS.removeIf(key -> key.startsWith(prefix));
        for (Map.Entry<String, PluginJavaScriptRuntime.RuntimeSession> entry
                : ACTIVE_SESSIONS.entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                PluginJavaScriptRuntime.RuntimeSession runtime = ACTIVE_SESSIONS.remove(entry.getKey());
                if (runtime != null) runtime.close();
            }
        }
    }

    private void stopAllRuntimeSessions() {
        PENDING_STARTS.clear();
        for (PluginJavaScriptRuntime.RuntimeSession runtime : ACTIVE_SESSIONS.values()) {
            if (runtime != null) runtime.close();
        }
        ACTIVE_SESSIONS.clear();
    }

    private void confirmPublisherRevocation(PluginPackageRegistry.InstalledPackage item) {
        PluginPackageValidator.Result validated = item.getValidatedPackage();
        new AlertDialog.Builder(this)
                .setTitle("Revoke publisher key?")
                .setMessage("This revokes " + validated.getPublisherKeyFingerprint()
                        + " for publisher " + validated.getPublisherId()
                        + ". All packages signed by this key will fail trusted recovery and cannot start.")
                .setPositiveButton("Revoke key", (dialog, which) -> IO.execute(() -> {
                    try {
                        stopAllRuntimeSessions();
                        long revokedAt = System.currentTimeMillis();
                        lifecycleStore.disableAllForPublisher(
                                validated.getPublisherKeyFingerprint(), revokedAt);
                        publisherTrust.revoke(validated.getPublisherId(),
                                validated.getPublisherKeyFingerprint(), revokedAt);
                        runOnUiThread(() -> {
                            showStatus("Publisher key revoked. Signed packages are quarantined.", true);
                            refresh();
                        });
                    } catch (Exception exception) {
                        runOnUiThread(() -> showStatus("Key revocation failed: "
                                + safeMessage(exception), true));
                    }
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmRemoval(String id) {
        new AlertDialog.Builder(this)
                .setTitle("Remove plugin?")
                .setMessage("Remove " + id + " and its installed files? This cannot be undone.")
                .setPositiveButton("Remove", (dialog, which) -> IO.execute(() -> {
                    try {
                        stopRuntimeForPlugin(id);
                        PluginUiPanelState.clear(id);
                        lifecycleStore.removeAllForPlugin(id);
                        // Remove grants first so reinstalling the same ID/version cannot resurrect consent.
                        grantStore.revokeAllForPlugin(id);
                        namespaceStore.clearPlugin(id);
                        packageRegistry.uninstall(id);
                        runOnUiThread(() -> {
                            showStatus("Plugin removed: " + id, false);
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

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(10), dp(10), dp(10), dp(10));
        panel.setBackgroundColor(SURFACE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        panel.setLayoutParams(params);
        return panel;
    }

    private android.graphics.drawable.GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(12);
        button.setMinHeight(dp(48));
        button.setStateListAnimator(null);
        button.setBackground(rounded(RAISED, OUTLINE, 14));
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

    /** Called after the host accepts a bounded plugin panel request. */
    public void onPluginPanelReady(String pluginId) {
        PluginUiPanelState.Panel panel = PluginUiPanelState.get();
        if (panel == null || !pluginId.equals(panel.getPluginId())) {
            showStatus("The plugin requested a panel, but its report is unavailable.", true);
            return;
        }
        showStatus("Diagnostics report ready · returning it to EXTENZA", false);
        Intent result = new Intent();
        result.putExtra("com.extenza.browser.plugins.PANEL_PLUGIN_ID", panel.getPluginId());
        result.putExtra("com.extenza.browser.plugins.PANEL_TITLE", panel.getTitle());
        result.putExtra("com.extenza.browser.plugins.PANEL_MESSAGE", panel.getMessage());
        setResult(RESULT_OK, result);
        new AlertDialog.Builder(this)
                .setTitle(panel.getTitle())
                .setMessage(panel.getMessage())
                .setPositiveButton("Back to browser", (dialog, which) -> finish())
                .show();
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
}
