package com.extenza.browser.plugins;

import android.content.Context;
import androidx.javascriptengine.IsolateStartupParameters;
import androidx.javascriptengine.JavaScriptIsolate;
import androidx.javascriptengine.JavaScriptSandbox;
import androidx.javascriptengine.Message;
import androidx.javascriptengine.MessagePort;
import com.google.common.util.concurrent.ListenableFuture;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * One-plugin-at-a-time JavaScript runtime. The sandbox process is closed when
 * the session ends because isolates in one sandbox share a process security
 * boundary. No plugin receives an Android Context or Java object.
 */
public final class PluginJavaScriptRuntime {
    private static final int MAX_SOURCE_BYTES = 512 * 1024;
    private static final int MAX_MESSAGE_CHARS = 16 * 1024;
    private static final int MAX_RESULT_CHARS = 16 * 1024;
    private static final long HEAP_LIMIT_BYTES = 16L * 1024L * 1024L;
    private static final long SESSION_LIMIT_MINUTES = 30;
    private static final String PORT_NAME = "extenza-host-v1";
    private static final AtomicBoolean SESSION_ACTIVE = new AtomicBoolean(false);
    private static final ExecutorService STARTER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "extenza-plugin-runtime-start");
        thread.setDaemon(true);
        return thread;
    });
    private static final ExecutorService STOPPER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "extenza-plugin-runtime-stop");
        thread.setDaemon(true);
        return thread;
    });
    private static final String START_LIFECYCLE =
            "(async()=>{const p=globalThis.extenzaPlugin;"
            + "if(p&&typeof p.onStart==='function'){await p.onStart();}})()";
    private static final String STOP_LIFECYCLE =
            "(async()=>{const p=globalThis.extenzaPlugin;"
            + "if(p&&typeof p.onStop==='function'){await p.onStop();}})()";

    private static final ScheduledExecutorService WATCHDOG =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "extenza-plugin-runtime-watchdog");
                thread.setDaemon(true);
                return thread;
            });

    private static final String BOOTSTRAP =
            "(async function(){"
            + "const p=await android.getNamedPort('" + PORT_NAME + "');"
            + "const waiting=new Map();let next=0;"
            + "p.onmessage=e=>{let m;try{m=JSON.parse(e.data)}catch(_){return;}"
            + "if(!m||m.protocol!==1||m.type!=='response'||typeof m.id!=='string')return;"
            + "const w=waiting.get(m.id);if(!w)return;waiting.delete(m.id);"
            + "if(m.ok===true)w.resolve(m.result);else w.reject(new Error(String(m.error||'request-denied')));};"
            + "const api=Object.freeze({request:(capability,version,payload)=>{"
            + "if(typeof capability!=='string'||!Number.isInteger(version)||version<1)"
            + "return Promise.reject(new TypeError('Invalid capability request'));"
            + "const id=String(++next);return new Promise((resolve,reject)=>{"
            + "waiting.set(id,{resolve,reject});"
            + "p.postMessage(JSON.stringify({protocol:1,type:'request',id:id,"
            + "capability:capability,capabilityVersion:version,payload:payload||{}}));});}});"
            + "Object.defineProperty(globalThis,'extenza',{value:api,writable:false,configurable:false});"
            + "})();";

    private PluginJavaScriptRuntime() { }

    public static CompletableFuture<RuntimeSession> start(
            Context context, PluginSession pluginSession, PluginPermissionBroker permissionBroker,
            String pluginSource, Executor callbackExecutor, CapabilityHandler capabilityHandler) {
        CompletableFuture<RuntimeSession> result = new CompletableFuture<>();
        if (context == null || pluginSession == null || permissionBroker == null
                || pluginSource == null || callbackExecutor == null || capabilityHandler == null) {
            result.completeExceptionally(new IllegalArgumentException("Runtime inputs are required"));
            return result;
        }
        if (!pluginSession.isPublisherVerified()) {
            result.completeExceptionally(new SecurityException("A currently trusted publisher signature is required"));
            return result;
        }
        if (!pluginSession.isActive()) {
            result.completeExceptionally(new SecurityException("Plugin session is not active"));
            return result;
        }
        if (!matchesSignedEntry(pluginSession, pluginSource)) {
            result.completeExceptionally(new SecurityException(
                    "Runtime source does not match the signed package entry point"));
            return result;
        }
        if (pluginSource.isEmpty()
                || pluginSource.getBytes(StandardCharsets.UTF_8).length > MAX_SOURCE_BYTES) {
            result.completeExceptionally(new IllegalArgumentException("Plugin entry point is empty or too large"));
            return result;
        }
        if (!SESSION_ACTIVE.compareAndSet(false, true)) {
            result.completeExceptionally(new IllegalStateException("Only one plugin runtime may be active"));
            return result;
        }

        Context appContext = context.getApplicationContext();
        if (appContext == null) appContext = context;
        final Context safeContext = appContext;
        STARTER.execute(() -> {
            JavaScriptSandbox sandbox = null;
            JavaScriptIsolate isolate = null;
            MessagePort port = null;
            RuntimeSession runtime = null;
            try {
                ListenableFuture<JavaScriptSandbox> pending =
                        JavaScriptSandbox.createConnectedInstanceAsync(safeContext);
                sandbox = pending.get(10, TimeUnit.SECONDS);
                requireFeatures(sandbox);

                IsolateStartupParameters parameters = new IsolateStartupParameters();
                parameters.setMaxHeapSizeBytes(HEAP_LIMIT_BYTES);
                parameters.setMaxEvaluationReturnSizeBytes(64 * 1024);
                isolate = sandbox.createIsolate(parameters);

                AtomicReference<RuntimeSession> holder = new AtomicReference<>();
                MessagePort messagePort = isolate.createMessageChannel(PORT_NAME,
                        callbackExecutor, message -> {
                            RuntimeSession active = holder.get();
                            if (active != null) active.onMessage(message);
                        });
                port = messagePort;
                runtime = new RuntimeSession(pluginSession, permissionBroker, capabilityHandler,
                        sandbox, isolate, messagePort);
                holder.set(runtime);
                RuntimeSession terminationTarget = runtime;
                isolate.addOnTerminatedCallback(callbackExecutor, ignored -> terminationTarget.close());

                isolate.evaluateJavaScriptAsync(BOOTSTRAP).get(10, TimeUnit.SECONDS);
                isolate.evaluateJavaScriptAsync(pluginSource).get(10, TimeUnit.SECONDS);
                // Lifecycle callbacks are host-dispatched only after signed entry evaluation.
                isolate.evaluateJavaScriptAsync(START_LIFECYCLE).get(10, TimeUnit.SECONDS);

                runtime.startExpiry();
                if (!result.complete(runtime)) runtime.close();
                sandbox = null;
                isolate = null;
                port = null;
                runtime = null;
            } catch (Throwable failure) {
                if (runtime != null) runtime.close();
                else {
                    closeQuietly(port);
                    closeQuietly(isolate);
                    closeQuietly(sandbox);
                    SESSION_ACTIVE.set(false);
                    pluginSession.stop();
                }
                Throwable cause = failure;
                if (failure instanceof ExecutionException && failure.getCause() != null) {
                    cause = failure.getCause();
                }
                result.completeExceptionally(cause);
            }
        });
        return result;
    }

    private static boolean matchesSignedEntry(PluginSession session, String source) {
        if (session == null || source == null || source.isEmpty()) return false;
        return session.matchesSignedEntry(source);
    }

    private static void requireFeatures(JavaScriptSandbox sandbox) {
        String[] required = {
                JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE,
                JavaScriptSandbox.JS_FEATURE_ISOLATE_TERMINATION,
                JavaScriptSandbox.JS_FEATURE_MESSAGE_PORTS,
                JavaScriptSandbox.JS_FEATURE_PROMISE_RETURN,
                JavaScriptSandbox.JS_FEATURE_EVALUATE_WITHOUT_TRANSACTION_LIMIT
        };
        for (String feature : required) {
            if (!sandbox.isFeatureSupported(feature)) {
                throw new IllegalStateException("Required JavaScriptSandbox feature unavailable: " + feature);
            }
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) return;
        try { closeable.close(); } catch (Exception ignored) { }
    }

    public interface CapabilityHandler {
        void handle(PluginSession session, String capabilityId, Map<String, Object> payload,
                    CapabilityResultCallback callback);
    }

    public interface CapabilityResultCallback {
        void onResult(Map<String, Object> result);
        void onError(String safeErrorCode);
    }

    public static final class RuntimeSession implements AutoCloseable {
        private final PluginSession pluginSession;
        private final PluginPermissionBroker permissionBroker;
        private final CapabilityHandler capabilityHandler;
        private final JavaScriptSandbox sandbox;
        private final JavaScriptIsolate isolate;
        private final MessagePort port;
        private final AtomicBoolean closed = new AtomicBoolean(false);
        private long rateWindowStart;
        private int rateWindowCount;
        private final Set<String> outstandingRequests =
                java.util.concurrent.ConcurrentHashMap.newKeySet();
        private final java.util.concurrent.ConcurrentHashMap<String, ScheduledFuture<?>>
                requestTimeouts = new java.util.concurrent.ConcurrentHashMap<>();
        private ScheduledFuture<?> expiry;

        RuntimeSession(PluginSession session, PluginPermissionBroker broker,
                       CapabilityHandler handler, JavaScriptSandbox sandbox,
                       JavaScriptIsolate isolate, MessagePort port) {
            pluginSession = session;
            permissionBroker = broker;
            capabilityHandler = handler;
            this.sandbox = sandbox;
            this.isolate = isolate;
            this.port = port;
        }

        void startExpiry() {
            expiry = WATCHDOG.schedule(this::close, SESSION_LIMIT_MINUTES, TimeUnit.MINUTES);
        }

        void onMessage(Message message) {
            if (closed.get()) return;
            if (!pluginSession.isPublisherVerified()) {
                close();
                return;
            }
            if (message == null || message.getType() != Message.TYPE_STRING) return;
            String raw;
            try { raw = message.getString(); }
            catch (RuntimeException exception) { return; }
            if (raw == null || raw.length() > MAX_MESSAGE_CHARS) return;
            if (!allowRate()) return;

            final Map<String, Object> request;
            try {
                Object parsed = StrictJsonParser.parse(raw);
                if (!(parsed instanceof Map)) return;
                request = stringMap((Map<?, ?>) parsed);
            } catch (Exception exception) {
                return;
            }
            String id = string(request.get("id"), 64);
            if (!validId(id) || !exactKeys(request)) {
                sendError(id == null ? "" : id, "invalid-request");
                return;
            }
            if (!integer(request.get("protocol"), 1, 1)
                    || !"request".equals(request.get("type"))) {
                sendError(id, "unsupported-protocol");
                return;
            }
            String capability = string(request.get("capability"), 128);
            int version = integerValue(request.get("capabilityVersion"));
            Object payloadValue = request.get("payload");
            if (!validCapability(capability) || version < 1 || version > 1000
                    || !(payloadValue instanceof Map)) {
                sendError(id, "invalid-request");
                return;
            }
            PluginPermissionBroker.AuthorizationResult authorization =
                    permissionBroker.authorize(pluginSession, capability, version,
                            false, System.currentTimeMillis());
            if (!authorization.isAllowed()) {
                sendError(id, authorization.getCode().name().toLowerCase(java.util.Locale.ROOT));
                return;
            }
            Map<String, Object> payload = Collections.unmodifiableMap(
                    stringMap((Map<?, ?>) payloadValue));
            if (!outstandingRequests.add(id)) {
                sendError(id, "duplicate-request-id");
                return;
            }
            AtomicBoolean answered = new AtomicBoolean(false);
            ScheduledFuture<?> timeout = WATCHDOG.schedule(() -> {
                if (answered.compareAndSet(false, true)) {
                    finishRequest(id);
                    close();
                }
            }, 15, TimeUnit.SECONDS);
            requestTimeouts.put(id, timeout);
            try {
                capabilityHandler.handle(pluginSession, capability, payload,
                        new CapabilityResultCallback() {
                            @Override public void onResult(Map<String, Object> value) {
                                if (!answered.compareAndSet(false, true)) return;
                                finishRequest(id);
                                if (closed.get()) return;
                                try {
                                    Map<String, Object> response = new LinkedHashMap<>();
                                    response.put("protocol", 1);
                                    response.put("type", "response");
                                    response.put("id", id);
                                    response.put("ok", true);
                                    response.put("result", value == null
                                            ? Collections.emptyMap() : value);
                                    send(response);
                                } catch (RuntimeException exception) {
                                    sendError(id, "invalid-host-response");
                                }
                            }
                            @Override public void onError(String safeErrorCode) {
                                if (!answered.compareAndSet(false, true)) return;
                                finishRequest(id);
                                if (closed.get()) return;
                                sendError(id, safeErrorCode == null ? "operation-failed" : safeErrorCode);
                            }
                        });
            } catch (RuntimeException exception) {
                if (answered.compareAndSet(false, true)) {
                    finishRequest(id);
                    sendError(id, "operation-failed");
                }
            }
        }

        private void finishRequest(String id) {
            outstandingRequests.remove(id);
            ScheduledFuture<?> timeout = requestTimeouts.remove(id);
            if (timeout != null) timeout.cancel(false);
        }

        private boolean allowRate() {
            synchronized (this) {
                long now = System.currentTimeMillis();
                if (now - rateWindowStart >= 60_000L || now < rateWindowStart) {
                    rateWindowStart = now;
                    rateWindowCount = 0;
                }
                return ++rateWindowCount <= 60;
            }
        }

        private boolean exactKeys(Map<String, Object> request) {
            Set<String> expected = new HashSet<>();
            Collections.addAll(expected, "protocol", "type", "id",
                    "capability", "capabilityVersion", "payload");
            return request.keySet().equals(expected);
        }

        private void sendError(String id, String code) {
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("protocol", 1);
            response.put("type", "response");
            response.put("id", id);
            response.put("ok", false);
            response.put("error", safeCode(code));
            send(response);
        }

        private void send(Map<String, Object> response) {
            if (closed.get()) return;
            try {
                String encoded = encodeJson(response);
                if (encoded.length() > MAX_RESULT_CHARS) {
                    encoded = "{\"protocol\":1,\"type\":\"response\",\"id\":\"\","
                            + "\"ok\":false,\"error\":\"response-too-large\"}";
                }
                port.postMessage(Message.createStringMessage(encoded));
            } catch (RuntimeException ignored) { }
        }

        public boolean isClosed() { return closed.get(); }

        @Override public void close() {
            if (!closed.compareAndSet(false, true)) return;
            if (expiry != null) expiry.cancel(false);
            for (ScheduledFuture<?> timeout : requestTimeouts.values()) timeout.cancel(false);
            requestTimeouts.clear();
            outstandingRequests.clear();
            STOPPER.execute(() -> {
                try {
                    // Stop callbacks are best-effort, bounded, and cannot use host capabilities.
                    isolate.evaluateJavaScriptAsync(STOP_LIFECYCLE).get(2, TimeUnit.SECONDS);
                } catch (Throwable ignored) {
                    // The sandbox may already be terminated or the callback may exceed its deadline.
                } finally {
                    pluginSession.stop();
                    closeQuietly(port);
                    closeQuietly(isolate);
                    closeQuietly(sandbox);
                    SESSION_ACTIVE.set(false);
                }
            });
        }
    }

    private static Map<String, Object> stringMap(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (!(entry.getKey() instanceof String)) throw new IllegalArgumentException("Non-string key");
            result.put((String) entry.getKey(), entry.getValue());
        }
        return result;
    }

    private static String string(Object value, int max) {
        return value instanceof String && ((String) value).length() <= max
                ? (String) value : null;
    }

    private static boolean validId(String value) {
        return value != null && value.matches("^[A-Za-z0-9_-]{1,64}$");
    }

    private static boolean validCapability(String value) {
        return value != null && value.matches("^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9_-]*)+$");
    }

    private static boolean integer(Object value, int minimum, int maximum) {
        int parsed = integerValue(value);
        return parsed >= minimum && parsed <= maximum;
    }

    private static int integerValue(Object value) {
        if (!(value instanceof BigDecimal)) return -1;
        try { return ((BigDecimal) value).intValueExact(); }
        catch (ArithmeticException exception) { return -1; }
    }

    private static String safeCode(String code) {
        if (code == null || !code.matches("^[a-z0-9_-]{1,64}$")) return "operation-failed";
        return code;
    }

    private static String encodeJson(Object value) {
        StringBuilder out = new StringBuilder();
        appendJson(out, value, 0);
        return out.toString();
    }

    private static void appendJson(StringBuilder out, Object value, int depth) {
        if (depth > 8 || out.length() > MAX_RESULT_CHARS) {
            throw new IllegalArgumentException("JSON response exceeds bounds");
        }
        if (value == null) { out.append("null"); return; }
        if (value instanceof String) { appendString(out, (String) value); return; }
        if (value instanceof Boolean) { out.append(value); return; }
        if (value instanceof Number) {
            String number = value.toString();
            if (!number.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) {
                throw new IllegalArgumentException("Invalid numeric result");
            }
            out.append(number); return;
        }
        if (value instanceof Map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!(entry.getKey() instanceof String)) throw new IllegalArgumentException("Invalid result key");
                if (!first) out.append(',');
                first = false;
                appendString(out, (String) entry.getKey());
                out.append(':');
                appendJson(out, entry.getValue(), depth + 1);
                if (out.length() > MAX_RESULT_CHARS) throw new IllegalArgumentException("Response too large");
            }
            out.append('}');
            return;
        }
        if (value instanceof List) {
            out.append('[');
            boolean first = true;
            for (Object item : (List<?>) value) {
                if (!first) out.append(',');
                first = false;
                appendJson(out, item, depth + 1);
                if (out.length() > MAX_RESULT_CHARS) throw new IllegalArgumentException("Response too large");
            }
            out.append(']');
            return;
        }
        throw new IllegalArgumentException("Unsupported result value");
    }

    private static void appendString(StringBuilder out, String value) {
        if (value.length() > 8192) throw new IllegalArgumentException("String too large");
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else if (Character.isHighSurrogate(c)) {
                        if (i + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(i + 1))) {
                            throw new IllegalArgumentException("Invalid Unicode");
                        }
                        out.append(c).append(value.charAt(++i));
                    } else if (Character.isLowSurrogate(c)) {
                        throw new IllegalArgumentException("Invalid Unicode");
                    } else out.append(c);
            }
        }
        out.append('"');
    }
}
