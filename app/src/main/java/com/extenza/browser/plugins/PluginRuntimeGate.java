package com.extenza.browser.plugins;

import android.content.Context;
import androidx.javascriptengine.JavaScriptSandbox;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * Probes whether the installed WebView implementation provides every runtime
 * primitive required by EXTENZA. This class does not evaluate plugin code,
 * create an isolate, grant permissions, or enable any plugin.
 */
public final class PluginRuntimeGate {
    private PluginRuntimeGate() { }

    public static boolean isSandboxAvailableOnDevice() {
        return JavaScriptSandbox.isSupported();
    }

    public static CompletableFuture<RuntimeStatus> inspect(Context context) {
        if (context == null) {
            CompletableFuture<RuntimeStatus> failed = new CompletableFuture<>();
            failed.completeExceptionally(new IllegalArgumentException("Context is required"));
            return failed;
        }
        if (!JavaScriptSandbox.isSupported()) {
            return CompletableFuture.completedFuture(
                    new RuntimeStatus(false, Collections.singletonList("sandbox-unavailable")));
        }

        CompletableFuture<RuntimeStatus> result = new CompletableFuture<>();
        final com.google.common.util.concurrent.ListenableFuture<JavaScriptSandbox> pending;
        try {
            pending = JavaScriptSandbox.createConnectedInstanceAsync(
                    context.getApplicationContext());
        } catch (RuntimeException exception) {
            result.complete(new RuntimeStatus(false,
                    Collections.singletonList("sandbox-connection-failed")));
            return result;
        }

        pending.addListener(() -> {
            JavaScriptSandbox sandbox = null;
            try {
                sandbox = pending.get();
                List<String> missing = new ArrayList<>();
                require(sandbox, JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE,
                        "isolate-heap-limit", missing);
                require(sandbox, JavaScriptSandbox.JS_FEATURE_ISOLATE_TERMINATION,
                        "isolate-termination", missing);
                require(sandbox, JavaScriptSandbox.JS_FEATURE_MESSAGE_PORTS,
                        "message-ports", missing);
                require(sandbox, JavaScriptSandbox.JS_FEATURE_PROMISE_RETURN,
                        "promise-return", missing);
                require(sandbox, JavaScriptSandbox.JS_FEATURE_EVALUATE_WITHOUT_TRANSACTION_LIMIT,
                        "bounded-evaluation-results", missing);
                result.complete(new RuntimeStatus(missing.isEmpty(), missing));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                result.complete(new RuntimeStatus(false,
                        Collections.singletonList("sandbox-probe-interrupted")));
            } catch (ExecutionException | RuntimeException exception) {
                result.complete(new RuntimeStatus(false,
                        Collections.singletonList("sandbox-probe-failed")));
            } finally {
                if (sandbox != null) {
                    try { sandbox.close(); } catch (RuntimeException ignored) { }
                }
            }
        }, Runnable::run);
        return result;
    }

    private static void require(JavaScriptSandbox sandbox, String feature,
                                String label, List<String> missing) {
        if (!sandbox.isFeatureSupported(feature)) missing.add(label);
    }

    public static final class RuntimeStatus {
        private final boolean ready;
        private final List<String> missingFeatures;

        RuntimeStatus(boolean ready, List<String> missingFeatures) {
            this.ready = ready;
            this.missingFeatures = Collections.unmodifiableList(
                    new ArrayList<>(missingFeatures));
        }

        /** True only when every mandatory sandbox feature is present. */
        public boolean isReady() { return ready; }

        public List<String> getMissingFeatures() { return missingFeatures; }
    }
}
