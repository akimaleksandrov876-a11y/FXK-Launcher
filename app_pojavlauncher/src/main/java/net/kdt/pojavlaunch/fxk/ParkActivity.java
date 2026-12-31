package net.kdt.pojavlaunch.fxk;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.annotation.Keep;

import com.fxk.park.MobileModel;
import com.fxk.park.MobilePark;
import com.google.gson.Gson;

import net.kdt.pojavlaunch.Architecture;
import net.kdt.pojavlaunch.R;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** The Android launcher owns the WebView. The game process never loads Chromium or llama.cpp. */
public final class ParkActivity extends Activity {
    private static final String ORIGIN = "https://appassets.androidplatform.net/park/";
    private static final String CSP = "default-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'; "
            + "script-src 'self'; style-src 'self'; font-src 'self'; img-src 'self'";
    private static final String GAME = "fxk.park.profile", HISTORY = "fxk.park.history";
    private static final String FROM_GAME = "fxk.park.inGame", PLAY = "fxk.park.play";
    private static final Gson JSON = new Gson();

    // The launcher process is explicitly closed when Minecraft starts. Hand a bounded transcript
    // to the host in its private Activity result, and carry it across that one process boundary.
    private static String lastGame, lastHistory;
    private static MobileModel model;

    public static Intent intent(Activity host, File game, boolean inGame) {
        Intent intent = new Intent(host, ParkActivity.class).putExtra(FROM_GAME, inGame);
        attachHistory(intent, game);
        return intent;
    }

    public static void attachHistory(Intent intent, File game) {
        String path = game.getAbsolutePath();
        intent.putExtra(GAME, path);
        if (path.equals(lastGame)) intent.putExtra(HISTORY, lastHistory);
    }

    public static boolean receive(Intent data) {
        if (data == null || !data.hasExtra(GAME)) return false;
        lastGame = data.getStringExtra(GAME);
        lastHistory = data.getStringExtra(HISTORY);
        return data.getBooleanExtra(PLAY, false);
    }

    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(16), task -> new Thread(task, "Park interface"));
    private WebView web;
    private MobilePark park;
    private boolean inGame, play;
    private volatile boolean closed;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        String path = getIntent().getStringExtra(GAME);
        if (path == null) { finish(); return; }
        inGame = getIntent().getBooleanExtra(FROM_GAME, false);
        if (model == null) {
            // Native bridges may translate JNI libraries on x86, but cannot run the ARM64 child process.
            File executable = Architecture.getDeviceArchitecture() == Architecture.ARCH_ARM64
                    ? new File(getApplicationInfo().nativeLibraryDir, "libfxk-completion.so") : null;
            ActivityManager am = (ActivityManager) getApplicationContext().getSystemService(ACTIVITY_SERVICE);
            model = new MobileModel(new File(getNoBackupFilesDir(), "park"), executable, Build.VERSION.SDK_INT, () -> {
                ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(memory);
                return !memory.lowMemory && memory.availMem > memory.threshold + 800L * 1024 * 1024;
            });
        }
        park = new MobilePark(new File(path), inGame, model, getIntent().getStringExtra(HISTORY));
        try {
            web = new WebView(this);
            web.setBackgroundColor(Color.rgb(16, 18, 30));
            WebSettings settings = web.getSettings();
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setBlockNetworkLoads(true);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            settings.setJavaScriptEnabled(true);
            settings.setTextZoom(100);
            web.setWebViewClient(new LocalContent());
            web.addJavascriptInterface(new Bridge(), "FXKAndroid");
            setContentView(web);
            web.loadUrl(ORIGIN + "index.html#park");
        } catch (RuntimeException ex) { webError(); }
    }

    private void webError() {
        Toast.makeText(this, R.string.fxk_park_web_error, Toast.LENGTH_LONG).show();
        finish();
    }

    private final class LocalContent extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) { return true; }
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return true; }

        @Override public void onPageFinished(WebView view, String url) {
            if (closed || web != view) return;
            // A WebView too old to parse the scripts would otherwise leave an empty, unusable page.
            view.evaluateJavascript("typeof window.parkBack === 'function'", ready -> {
                if (!closed && web == view && !"true".equals(ready)) webError();
            });
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String uri = request.getUrl().toString();
            if (uri.startsWith(ORIGIN) && "GET".equals(request.getMethod())) {
                String name = uri.substring(ORIGIN.length());
                int anchor = name.indexOf('#');
                if (anchor >= 0) name = name.substring(0, anchor);
                String mime;
                switch (name) {
                    case "index.html": mime = "text/html"; break;
                    case "assistant.js": case "art.js": case "mobile.js": case "ui.js": mime = "text/javascript"; break;
                    case "park.css": case "mobile.css": mime = "text/css"; break;
                    case "orbit.svg": mime = "image/svg+xml"; break;
                    case "inter_regular.ttf": case "inter_semibold.ttf": mime = "font/ttf"; break;
                    case "night.jpg": case "snow.jpg": case "autumn.jpg": case "sakura.jpg": mime = "image/jpeg"; break;
                    default: mime = null;
                }
                if (mime != null) try {
                    return new WebResourceResponse(mime, mime.startsWith("text/") ? "UTF-8" : null, 200, "OK",
                            Collections.singletonMap("Content-Security-Policy", CSP), getAssets().open("park/" + name));
                } catch (IOException ignored) { /* Unavailable resource: never fall through to a network request. */ }
            }
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
        }

        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            releaseView();
            webError();
            return true;
        }
    }

    @Keep
    public final class Bridge {
        @JavascriptInterface public void post(int id, String request) {
            if (closed || id < 1) return;
            try {
                worker.execute(() -> {
                    if (closed) return;
                    String result = park.request(request);
                    reply(id, result);
                });
            } catch (RejectedExecutionException ex) { reply(id, "{\"error\":\"Парк занят. Повтори запрос.\"}"); }
        }

        @JavascriptInterface public void leave(boolean start) {
            runOnUiThread(() -> {
                if (closed) return;
                play = start && !inGame;
                finish();
            });
        }

        private void reply(int id, String value) {
            // Quote JSON as a single string; message text never becomes JavaScript source.
            String call = "window.parkReply(" + id + "," + JSON.toJson(value) + ")";
            runOnUiThread(() -> { if (!closed && web != null) web.evaluateJavascript(call, null); });
        }
    }

    @Override public void onBackPressed() {
        if (web == null) { finish(); return; }
        web.evaluateJavascript("window.parkBack ? window.parkBack() : false", handled -> {
            if (!"true".equals(handled)) finish();
        });
    }

    @Override public void finish() {
        closed = true;
        if (park != null) {
            park.setVisible(false);
            setResult(RESULT_OK, new Intent().putExtra(GAME, getIntent().getStringExtra(GAME))
                    .putExtra(HISTORY, park.snapshot()).putExtra(PLAY, play));
        }
        super.finish();
    }

    @Override protected void onStart() {
        super.onStart();
        if (!closed && park != null) park.setVisible(true);
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override protected void onStop() {
        if (park != null) park.setVisible(false);
        super.onStop();
    }

    private void releaseView() {
        if (web == null) return;
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        web.removeJavascriptInterface("FXKAndroid");
        web.destroy();
        web = null;
    }

    @Override protected void onDestroy() {
        closed = true;
        worker.shutdownNow();
        releaseView();
        super.onDestroy();
    }
}
