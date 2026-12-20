package net.kdt.pojavlaunch.fxk;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the public {@code fxk-latest} GitHub release for a newer launcher build.
 * The CI workflow puts "Build: N" into the release body and the APK into the release assets.
 */
public final class FxkUpdateChecker {
    public static final String RELEASE_API =
            "https://api.github.com/repos/akimaleksandrov876-a11y/FXK-Launcher/releases/tags/fxk-latest";
    public static final String RELEASE_PAGE =
            "https://github.com/akimaleksandrov876-a11y/FXK-Launcher/releases/tag/fxk-latest";
    public static final String APK_NAME = "FXK-Launcher-release.apk";
    private static final String USER_AGENT = "FXK-Launcher/1.0 (Android; update checker)";
    private static final Pattern BUILD_PATTERN = Pattern.compile("Build:\\s*`?(\\d+)");
    private static final Pattern VERSION_BUILD_PATTERN = Pattern.compile("-build(\\d+)$");

    public static final class Result {
        public final int currentBuild;
        public final int latestBuild;
        public final String downloadUrl;
        public final String releasePage;
        public final String versionName;

        Result(int currentBuild, int latestBuild, String downloadUrl, String releasePage, String versionName) {
            this.currentBuild = currentBuild;
            this.latestBuild = latestBuild;
            this.downloadUrl = downloadUrl;
            this.releasePage = releasePage;
            this.versionName = versionName;
        }

        public boolean hasUpdate() {
            return latestBuild > 0 && currentBuild > 0 && latestBuild > currentBuild;
        }
    }

    public interface Listener {
        void onResult(Result result, String error);
    }

    private FxkUpdateChecker() {
    }

    public static int getCurrentBuild() {
        try {
            String versionName = BuildConfig.VERSION_NAME;
            if (versionName == null) return -1;
            Matcher matcher = VERSION_BUILD_PATTERN.matcher(versionName);
            if (matcher.find()) return Integer.parseInt(matcher.group(1));
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public static String getCurrentVersionName() {
        try {
            return BuildConfig.VERSION_NAME == null ? "" : BuildConfig.VERSION_NAME;
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static void checkAsync(Listener listener) {
        new Thread(() -> {
            Result result = null;
            String error = null;
            try {
                result = fetchLatest();
            } catch (Throwable throwable) {
                error = String.valueOf(throwable.getMessage());
            }
            final Result finalResult = result;
            final String finalError = error;
            Tools.runOnUiThread(() -> {
                if (listener == null) return;
                try {
                    listener.onResult(finalResult, finalError);
                } catch (Throwable ignored) {
                }
            });
        }, "FXK-UpdateCheck").start();
    }

    private static Result fetchLatest() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(RELEASE_API).openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new java.io.IOException("GitHub API HTTP " + code);
            String body;
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (out.size() + read > 2 * 1024 * 1024) throw new java.io.IOException("Response is too large");
                    out.write(buffer, 0, read);
                }
                body = new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
            JSONObject release = new JSONObject(body);
            String releaseBody = release.optString("body", "");
            int latestBuild = -1;
            Matcher matcher = BUILD_PATTERN.matcher(releaseBody);
            if (matcher.find()) {
                try {
                    latestBuild = Integer.parseInt(matcher.group(1));
                } catch (NumberFormatException ignored) {
                }
            }
            String downloadUrl = "";
            String releasePage = release.optString("html_url", RELEASE_PAGE);
            JSONArray assets = release.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) continue;
                    if (APK_NAME.equals(asset.optString("name", ""))) {
                        String url = asset.optString("browser_download_url", "");
                        if (Tools.isValidString(url)) downloadUrl = url;
                    }
                }
            }
            if (!Tools.isValidString(downloadUrl)) downloadUrl = releasePage;
            return new Result(getCurrentBuild(), latestBuild, downloadUrl, releasePage,
                    getCurrentVersionName());
        } finally {
            connection.disconnect();
        }
    }
}
