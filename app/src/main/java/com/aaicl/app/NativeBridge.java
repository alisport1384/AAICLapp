package com.aaicl.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * JavaScript <-> Java bridge. Every call is asynchronous: JS passes a request id
 * and receives the result through window.__aaiclNativeResolve(id, payload).
 */
public final class NativeBridge {

    public interface Host {
        void launchDocumentPicker(int requestCode);

        void launchImagePicker(int requestCode);

        void launchSaveBackupPicker(int requestCode);

        void requestMicrophonePermission();
    }

    public static final int REQUEST_PICK_DOCUMENT = 4101;
    public static final int REQUEST_SAVE_BACKUP = 4103;
    public static final int REQUEST_PICK_IMAGE = 4102;

    private final Activity activity;
    private final WebView webView;
    private final WorkspaceStore store;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final ExecutorService single = Executors.newSingleThreadExecutor();
    private final ExecutorService http = Executors.newFixedThreadPool(4);

    private TextToSpeech tts;
    private boolean ttsReady;
    private boolean ttsInitDone;
    private String lastUtteranceId = "";

    public NativeBridge(Activity activity, WebView webView, WorkspaceStore store, Host host) {
        this.activity = activity;
        this.webView = webView;
        this.store = store;
        this.host = host;
        initTts();
    }

    public void shutdown() {
        io.shutdownNow();
        single.shutdownNow();
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {
                // releasing a broken engine must not crash the app
            }
            tts = null;
        }
    }

    // ------------------------------------------------------------------ TTS

    private void initTts() {
        try {
            tts = new TextToSpeech(activity, status -> {
                ttsInitDone = true;
                ttsReady = status == TextToSpeech.SUCCESS;
                if (ttsReady && tts != null) {
                    tts.setLanguage(new Locale("fa", "IR"));
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {
                            emitTtsState("start", utteranceId);
                        }

                        @Override
                        public void onDone(String utteranceId) {
                            emitTtsState("done", utteranceId);
                        }

                        @Override
                        @SuppressWarnings("deprecation")
                        public void onError(String utteranceId) {
                            emitTtsState("error", utteranceId);
                        }
                    });
                }
            });
        } catch (Exception e) {
            ttsReady = false;
            ttsInitDone = true;
        }
    }

    /**
     * Enumerates installed TTS voices. The nested Voice type is not present in
     * every compile-time android.jar, so this goes through reflection and
     * degrades to an empty list instead of failing to compile.
     */
    private JSONArray ttsVoices() {
        JSONArray rows = new JSONArray();
        if (tts == null || !ttsReady) return rows;
        for (Object voice : rawVoices()) {
            try {
                Class<?> type = voice.getClass();
                Object locale = type.getMethod("getLocale").invoke(voice);
                String name = String.valueOf(type.getMethod("getName").invoke(voice));
                String tag = locale instanceof Locale ? ((Locale) locale).toLanguageTag() : "";
                String language = locale instanceof Locale ? ((Locale) locale).getLanguage() : "";
                boolean network = Boolean.TRUE.equals(type.getMethod("isNetworkConnectionRequired").invoke(voice));
                JSONObject row = new JSONObject();
                row.put("name", name);
                row.put("locale", tag);
                row.put("language", language);
                row.put("farsi", "fa".equals(language));
                row.put("network", network);
                rows.put(row);
            } catch (Throwable ignored) {
                // a voice we cannot describe is skipped
            }
        }
        return rows;
    }

    private java.util.List<Object> rawVoices() {
        java.util.List<Object> out = new java.util.ArrayList<>();
        if (tts == null) return out;
        try {
            Object result = tts.getClass().getMethod("getVoices").invoke(tts);
            if (result instanceof Iterable) {
                for (Object voice : (Iterable<?>) result) {
                    if (voice != null) out.add(voice);
                }
            }
        } catch (Throwable ignored) {
            // engine without getVoices: the default voice is used
        }
        return out;
    }

    /** Applies a voice chosen in the UI. Returns false when it is unavailable. */
    private boolean applyVoice(String voiceName) {
        if (voiceName == null || voiceName.isEmpty()) return false;
        for (Object voice : rawVoices()) {
            try {
                if (!voiceName.equals(String.valueOf(voice.getClass().getMethod("getName").invoke(voice)))) continue;
                tts.getClass().getMethod("setVoice", voice.getClass()).invoke(tts, voice);
                return true;
            } catch (Throwable ignored) {
                // keep looking for a usable match
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ JS interface

    @JavascriptInterface
    public void call(final String requestId, final String method, final String paramsJson) {
        if (requestId == null || method == null) return;
        JSONObject params;
        try {
            params = paramsJson == null || paramsJson.trim().isEmpty() ? new JSONObject() : new JSONObject(paramsJson);
        } catch (Exception e) {
            params = new JSONObject();
        }
        final JSONObject p = params;
        if (method.startsWith("tts.") || method.startsWith("device.") || method.startsWith("mic.") || method.startsWith("pick.") || method.equals("share.text") || method.equals("open.url")) {
            main.post(() -> handleFast(requestId, method, p));
            return;
        }
        if (method.startsWith("http.")) {
            http.execute(() -> {
                JSONObject result;
                try {
                    result = handleHttp(method, p);
                } catch (Exception e) {
                    result = error(e);
                }
                respond(requestId, result);
            });
            return;
        }
        io.execute(() -> {
            JSONObject result;
            try {
                result = handleBlocking(method, p);
            } catch (Exception e) {
                result = error(e);
            }
            respond(requestId, result);
        });
    }

    private void emitPickCancelled(String kind) {
        try {
            emitEvent("pick", new JSONObject().put("kind", kind).put("cancelled", true));
        } catch (Exception ignored) {
            // picker dismissed; nothing else to report
        }
    }

    private void emitTtsState(String state, String utteranceId) {
        try {
            emitEvent("tts", new JSONObject().put("state", state).put("id", utteranceId));
        } catch (Exception ignored) {
            // progress events are best effort
        }
    }

    private void emitSimpleEvent(String name, String key, Object value) {
        try {
            emitEvent(name, new JSONObject().put(key, value));
        } catch (Exception ignored) {
            // best effort
        }
    }

    /** Lets the host activity hand results back to JS. */
    public void onMicrophonePermissionResult(boolean granted) {
        emitSimpleEvent("microphone", "granted", granted);
    }

    public void onDocumentPicked(Uri uri) {
        if (uri == null) {
            emitPickCancelled("document");
            return;
        }
        io.execute(() -> {
            JSONObject payload = new JSONObject();
            try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IllegalStateException("فایل قابل خواندن نیست.");
                String text = WorkspaceStore.readText(in, WorkspaceStore.MAX_TRANSFER_BYTES);
                payload.put("kind", "document");
                payload.put("name", "backup.json");
                payload.put("content", text);
            } catch (Exception e) {
                payload = error(e);
                try {
                    payload.put("kind", "document");
                } catch (Exception ignored) {
                    // best effort
                }
            }
            emitEvent("pick", payload);
        });
    }

    public void onImagePicked(Uri uri) {
        if (uri == null) {
            emitPickCancelled("image");
            return;
        }
        io.execute(() -> {
            JSONObject payload = new JSONObject();
            try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IllegalStateException("تصویر قابل خواندن نیست.");
                byte[] bytes = readLimited(in, 3 * 1024 * 1024);
                String mime = activity.getContentResolver().getType(uri);
                if (mime == null || !mime.startsWith("image/")) mime = "image/jpeg";
                if (!mime.equals("image/jpeg") && !mime.equals("image/png") && !mime.equals("image/webp")) {
                    throw new IllegalStateException("فقط JPG، PNG یا WebP پذیرفته می‌شود.");
                }
                String base64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                payload.put("kind", "image");
                payload.put("mime", mime);
                payload.put("bytes", bytes.length);
                payload.put("dataUrl", "data:" + mime + ";base64," + base64);
            } catch (Exception e) {
                payload = error(e);
                try {
                    payload.put("kind", "image");
                } catch (Exception ignored) {
                    // best effort
                }
            }
            emitEvent("pick", payload);
        });
    }

    private static byte[] readLimited(InputStream in, int max) throws Exception {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[16 * 1024];
        int total = 0;
        int read;
        while ((read = in.read(chunk)) != -1) {
            total += read;
            if (total > max) throw new IllegalStateException("حجم فایل بیش از حد مجاز است.");
            buffer.write(chunk, 0, read);
        }
        return buffer.toByteArray();
    }

    // ------------------------------------------------------------------ handlers

    private void handleFast(final String requestId, final String method, final JSONObject p) {
        JSONObject result;
        try {
            switch (method) {
                case "tts.isReady": {
                    result = new JSONObject();
                    result.put("ready", ttsReady);
                    result.put("initializing", !ttsInitDone);
                    break;
                }
                case "tts.voices": {
                    result = new JSONObject();
                    result.put("ready", ttsReady);
                    result.put("voices", ttsVoices());
                    break;
                }
                case "tts.speak": {
                    result = new JSONObject();
                    String text = p.optString("text", "").trim();
                    if (text.isEmpty()) {
                        result.put("ok", false);
                        result.put("error", "متنی برای خواندن نیست.");
                        break;
                    }
                    if (!ttsReady || tts == null) {
                        result.put("ok", false);
                        result.put("error", "موتور صوتی دستگاه آماده نیست.");
                        break;
                    }
                    String voiceName = p.optString("voice", "");
                    if (!voiceName.isEmpty()) applyVoice(voiceName);
                    float rate = (float) Math.max(0.5, Math.min(2.0, p.optDouble("rate", 1.0)));
                    float pitch = (float) Math.max(0.5, Math.min(2.0, p.optDouble("pitch", 1.0)));
                    tts.setSpeechRate(rate);
                    tts.setPitch(pitch);
                    lastUtteranceId = "u" + System.currentTimeMillis();
                    int status = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, lastUtteranceId);
                    result.put("ok", status == TextToSpeech.SUCCESS);
                    if (status != TextToSpeech.SUCCESS) result.put("error", "خواندن متن ممکن نشد.");
                    break;
                }
                case "tts.stop": {
                    if (tts != null) tts.stop();
                    result = new JSONObject().put("ok", true);
                    break;
                }
                case "device.info": {
                    result = deviceInfo();
                    break;
                }
                case "device.clipboard": {
                    String text = p.optString("text", "");
                    ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("AAICL", text));
                    result = new JSONObject().put("ok", clipboard != null);
                    break;
                }
                case "device.haptic":
                    result = new JSONObject().put("ok", true);
                    break;
                case "mic.request": {
                    host.requestMicrophonePermission();
                    result = new JSONObject().put("requested", true);
                    break;
                }
                case "pick.document": {
                    host.launchDocumentPicker(REQUEST_PICK_DOCUMENT);
                    result = new JSONObject().put("requested", true);
                    break;
                }
                case "pick.image": {
                    host.launchImagePicker(REQUEST_PICK_IMAGE);
                    result = new JSONObject().put("requested", true);
                    break;
                }
                case "share.text": {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, p.optString("text", ""));
                    activity.startActivity(Intent.createChooser(send, "اشتراک‌گذاری"));
                    result = new JSONObject().put("ok", true);
                    break;
                }
                case "open.url": {
                    String url = p.optString("url", "");
                    if (!url.startsWith("https://")) throw new IllegalArgumentException("فقط نشانی HTTPS مجاز است.");
                    activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    result = new JSONObject().put("ok", true);
                    break;
                }
                default:
                    result = new JSONObject().put("error", "متد ناشناخته: " + method);
            }
        } catch (Exception e) {
            result = error(e);
        }
        respond(requestId, result);
    }

    private JSONObject handleBlocking(String method, JSONObject p) throws Exception {
        switch (method) {
            case "http.request":
            case "http.get":
            case "http.post":
                return handleHttp(method, p);
            case "app.ping":
                return new JSONObject().put("ok", true).put("pong", System.currentTimeMillis());
            case "store.list":
                return new JSONObject().put("clones", store.listClones());
            case "store.create":
                return new JSONObject().put("clone", store.createClone(p.optString("name", "فضای من"), p.optString("prompt", "")));
            case "store.read":
                return new JSONObject().put("clone", store.readMeta(p.getString("id")));
            case "store.update":
                return new JSONObject().put("clone", store.updateClone(
                        p.getString("id"),
                        p.has("name") ? p.getString("name") : null,
                        p.has("prompt") ? p.getString("prompt") : null));
            case "store.save":
                store.saveMessages(p.getString("id"), p.optJSONArray("messages"));
                return new JSONObject().put("ok", true);
            case "store.delete": {
                store.deleteClone(p.getString("id"));
                return new JSONObject().put("ok", true);
            }
            case "fs.list":
                return new JSONObject().put("entries", store.listDir(p.getString("id"), p.optString("path", ""), p.optInt("depth", 2)));
            case "fs.read": {
                String content = store.readFile(p.getString("id"), p.optString("path", ""), p.optInt("maxBytes", WorkspaceStore.MAX_FILE_BYTES));
                return new JSONObject().put("content", content);
            }
            case "fs.write":
                return store.writeFile(p.getString("id"), p.optString("path", ""), p.optString("content", ""), p.optBoolean("append", false));
            case "fs.writeBinary": {
                byte[] bytes;
                try {
                    bytes = Base64.decode(p.optString("base64", ""), Base64.DEFAULT);
                } catch (Exception e) {
                    throw new IllegalArgumentException("دادهٔ تصویری معتبر نیست.");
                }
                return store.writeBytes(p.getString("id"), p.optString("path", ""), bytes);
            }
            case "fs.readBinary": {
                byte[] bytes = store.readBytes(p.getString("id"), p.optString("path", ""));
                String mime = p.optString("mime", "image/jpeg");
                return new JSONObject().put("dataUrl", "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP));
            }
            case "fs.mkdir":
                return store.makeDir(p.getString("id"), p.optString("path", ""));
            case "fs.delete":
                return store.deletePath(p.getString("id"), p.optString("path", ""));
            case "fs.move":
                return store.movePath(p.getString("id"), p.optString("from", ""), p.optString("to", ""));
            case "fs.search":
                return new JSONObject().put("hits", store.search(p.getString("id"), p.optString("query", "")));
            case "fs.stats": {
                WorkspaceStore.Stats stats = store.stats(p.getString("id"));
                return new JSONObject().put("files", stats.files).put("folders", stats.folders).put("bytes", stats.bytes);
            }
            case "backup.export":
                return new JSONObject().put("json", store.exportAll());
            case "backup.import":
                return store.importAll(p.optString("json", ""));
            case "storage.info":
                return storageInfo();
            case "backup.saveFile": {
                pendingBackup = p.optString("json", "");
                if (host == null) return new JSONObject().put("error", "ذخیره‌سازی فایل در این محیط ممکن نیست.");
                host.launchSaveBackupPicker(REQUEST_SAVE_BACKUP);
                return new JSONObject().put("requested", true);
            }
            default:
                return new JSONObject().put("error", "متد ناشناخته: " + method);
        }
    }

    /** Device storage numbers plus the space the app itself uses. */
    private JSONObject storageInfo() {
        JSONObject info = new JSONObject();
        try {
            java.io.File dir = activity.getFilesDir();
            android.os.StatFs stat = new android.os.StatFs(dir.getPath());
            long free = stat.getAvailableBytes();
            long total = stat.getTotalBytes();
            info.put("freeBytes", free);
            info.put("totalBytes", total);
            info.put("filesDir", dir.getAbsolutePath());
        } catch (Exception ignored) {
            // storage numbers are informational only
        }
        try {
            info.put("spaces", store.listClones().length());
            info.put("appBytes", store.totalBytes());
        } catch (Exception ignored) {
            // remaining fields are informational only
        }
        return info;
    }

    private String pendingBackup = "";

    /** Writes the pending backup JSON to a file the user picked. */
    public void onBackupSaved(Uri uri) {
        if (uri == null) {
            emitSimpleEvent("backup", "cancelled", true);
            return;
        }
        final String json = pendingBackup;
        pendingBackup = "";
        io.execute(() -> {
            JSONObject payload = new JSONObject();
            try (java.io.OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IllegalStateException("فایل برای نوشتن باز نشد.");
                out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.flush();
                payload.put("ok", true);
                payload.put("bytes", json.length());
                payload.put("name", String.valueOf(uri.getLastPathSegment()));
            } catch (Exception e) {
                payload = error(e);
                try {
                    payload.put("ok", false);
                } catch (Exception ignored) {
                    // best effort
                }
            }
            emitEvent("backup", payload);
        });
    }

    private JSONObject deviceInfo() {
        JSONObject info = new JSONObject();
        try {
            PackageInfo pkg = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            info.put("versionName", pkg.versionName == null ? "" : pkg.versionName);
            info.put("versionCode", Build.VERSION.SDK_INT >= 28 ? pkg.getLongVersionCode() : pkg.versionCode);
        } catch (Exception ignored) {
            // version info is optional
        }
        try {
            List<String> abis = new ArrayList<>();
            if (Build.VERSION.SDK_INT >= 21) {
                for (String abi : Build.SUPPORTED_ABIS) abis.add(abi);
            }
            info.put("abis", new JSONArray(abis));
        } catch (Exception ignored) {
            // ABIs are informational only
        }
        try {
            info.put("sdk", Build.VERSION.SDK_INT);
            info.put("manufacturer", Build.MANUFACTURER == null ? "" : Build.MANUFACTURER);
            info.put("model", Build.MODEL == null ? "" : Build.MODEL);
            info.put("package", activity.getPackageName());
            info.put("ttsReady", ttsReady);
        } catch (Exception ignored) {
            // remaining fields are informational only
        }
        return info;
    }

    // ------------------------------------------------------------------ native HTTP
    // Requests made from the WebView are subject to CORS. The service answers the
    // image endpoints without an Access-Control-Allow-Origin header, so the browser
    // drops those responses before the page can read them. A native request is not
    // subject to CORS, so the app performs its API calls here and returns the body.
    private static final int HTTP_CONNECT_TIMEOUT_MS = 20000;
    private static final int HTTP_READ_TIMEOUT_MS = 300000;
    private static final int HTTP_MAX_BYTES = 24 * 1024 * 1024;

    private JSONObject handleHttp(String method, JSONObject p) throws Exception {
        String url = p.optString("url", "");
        String verb = p.optString("method", "GET").toUpperCase(Locale.ROOT);
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return new JSONObject().put("error", "نشانی درخواست معتبر نیست.");
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod(verb);
            conn.setConnectTimeout(HTTP_CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(HTTP_READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "application/json");
            JSONObject headers = p.optJSONObject("headers");
            if (headers != null) {
                Iterator<String> keys = headers.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    conn.setRequestProperty(key, headers.optString(key, ""));
                }
            }
            String body = p.optString("body", "");
            byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
            if (p.has("bodyBase64") && !p.optString("bodyBase64", "").isEmpty()) {
                bodyBytes = Base64.decode(p.optString("bodyBase64", ""), Base64.DEFAULT);
            }
            if (!"GET".equals(verb) && !"HEAD".equals(verb)) {
                conn.setDoOutput(true);
            }
            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String text = "";
            if (stream != null) {
                try (InputStream in = stream) {
                    text = readBody(in, HTTP_MAX_BYTES);
                }
            }
            JSONObject out = new JSONObject();
            out.put("status", status);
            out.put("ok", status >= 200 && status < 300);
            out.put("text", text);
            return out;
        } catch (Exception e) {
            JSONObject out = error(e);
            out.put("status", 0);
            out.put("ok", false);
            return out;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readBody(InputStream in, int maxBytes) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        while ((read = in.read(chunk)) > 0) {
            if (buffer.size() + read > maxBytes) throw new IllegalStateException("پاسخ سرویس بیش از حد بزرگ است.");
            buffer.write(chunk, 0, read);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ plumbing

    private static JSONObject error(Exception e) {
        JSONObject result = new JSONObject();
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) message = e.getClass().getSimpleName();
        try {
            result.put("error", message);
        } catch (Exception ignored) {
            // cannot happen for a fresh object
        }
        return result;
    }

    private void respond(String requestId, JSONObject payload) {
        final String script = "window.__aaiclNativeResolve && window.__aaiclNativeResolve("
                + JSONObject.quote(requestId) + "," + payload.toString() + ");";
        main.post(() -> {
            try {
                webView.evaluateJavascript(script, null);
            } catch (Exception ignored) {
                // the page may be gone
            }
        });
    }

    public void emitEvent(String name, JSONObject payload) {
        final String script = "window.__aaiclNativeEvent && window.__aaiclNativeEvent("
                + JSONObject.quote(name) + "," + payload.toString() + ");";
        main.post(() -> {
            try {
                webView.evaluateJavascript(script, null);
            } catch (Exception ignored) {
                // the page may be gone
            }
        });
    }

    public ExecutorService background() {
        return single;
    }
}
