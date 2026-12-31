package net.kdt.pojavlaunch.fxk;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.util.Log;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * FXK Visuals single-build bootstrap and bundled PC content installer.
 *
 * The launcher ships everything from the PC FXK Visuals instance (mods, configs, resourcepacks,
 * shaders, default options) in assets/fxk/content. On first start it creates the single
 * "1.21.4 Minecraft | FXK Visuals Fabric" profile, the default offline account and unpacks the
 * whole bundle into the game directory.
 */
public final class FxkContent {
    private static final String TAG = "FxkContent";

    public static final String PROFILE_KEY = "f1c4b2a0-2140-4fab-9a11-f00d00000001";
    public static final String PROFILE_NAME = "1.21.4 Minecraft | FXK Visuals Fabric";
    public static final String VERSION_ID = "fabric-loader-0.20.1-1.21.4";
    public static final String MINECRAFT_VERSION = "1.21.4";
    public static final int DEFAULT_RAM_MB = 6144;
    public static final int DEFAULT_RESOLUTION_PERCENT = 100;
    public static final String DEFAULT_ACCOUNT = "steve";
    public static final String LEGACY_DEFAULT_ACCOUNT = "dmead";
    public static final String FXKVISUAL_NAME = "FXKVisual-1.1.3.jar";
    public static final long FXKVISUAL_SIZE = 147281799L;
    public static final String FXKVISUAL_SHA256 = "bb2e9cdadea4c38ed5bffa62459d2fce6c86b23d33c78ee2a3b38b02a5ac8966";
    public static final String FXKVISUAL_URL =
            "https://github.com/akimaleksandrov876-a11y/FXK-Launcher/releases/download/fxk-latest/" + FXKVISUAL_NAME;
    public static final String FXKVISUAL_RELEASE_API =
            "https://api.github.com/repos/akimaleksandrov876-a11y/FXK-Launcher/releases/tags/fxk-latest";
    // Orbit and Skins keep their JAR names across the Park update, including in mods-disabled.
    public static final String BUNDLE_VERSION = "fxk-pc-bundle-2.1";
    private static final String USER_AGENT = "FXK-Launcher/1.0 (Android; FXKVisual downloader)";

    private static final String BUNDLE_MARKER = ".fxk-bundle.txt";
    private static final String LEGACY_MANIFEST = ".fxk-mods.txt";
    private static final String DISABLED_DIR = "mods-disabled";
    // Mods removed from the bundle (conflicts / unsuitable for Android). They are deleted from
    // existing installations on upgrade, including copies left in mods-disabled.
    private static final String[] REMOVED_MOD_PREFIXES = new String[]{
            "async-",
            "c2me-",
            "cwb-",
            "dynamic-fps-",
            "enhancedblockentities-",
            "iris-",
            "krypton-",
            "reeses-sodium-options-",
            "sodium-",
            "sodium_",
            "zakoopt-"
    };
    private static final String[] BUNDLED_OTHER_MODS = new String[]{
            "BadOptimizations-2.4.1-1.21.2-21.5.jar",
            "cloth-config-17.0.144-fabric.jar",
            "Clumps-fabric-1.21.4-22.0.0.1.jar",
            "CustomSkinLoader_Fabric-14.28.jar",
            "entityculling-fabric-1.11.3-mc1.21.4.jar",
            "fabric-api-0.119.4+1.21.4.jar",
            "fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar",
            "fastquit-3.0.0+1.21.4.jar",
            "ferritecore-7.1.3-fabric-1.21.4.jar",
            "fxkorbit-1.0.0.jar",
            "fxkskins-1.0.0.jar",
            "fxksync-1.0.0.jar",
            "fzzy_config-0.7.7+1.21.3.jar",
            "ImmediatelyFast-Fabric-1.8.7-1.21.4.jar",
            "language-reload-1.7.6+1.21.4.jar",
            "lithium-fabric-0.15.3-mc1.21.4.jar",
            "modernfix-fabric-5.20.3-mc1.21.4.jar",
            "modmenu-13.0.4.jar",
            "moreculling-fabric-1.21.4-1.2.10.jar",
            "noisium-fabric-2.5.0-mc1.21.4.jar",
            "particle_core-0.3.3+1.21.4.jar",
            "placeholder-api-2.5.2+1.21.3.jar",
            "resourcefulconfig-fabric-1.21.4-3.4.3.jar",
            "structure_layout_optimizer-fabric-1.1.4.jar",
            "ViaFabricPlus-4.0.5-BACKPORT.jar"
    };

    public interface Listener {
        void onContentState(boolean ready, String status, int installedMods, int totalMods);
    }

    public interface DownloadListener {
        void onDownloadProgress(int percent, long downloaded, long total);
        void onDownloadFinished(boolean success, String errorMessage);
    }

    public static final class ModEntry {
        public final String fileName;
        public final String displayName;
        public final boolean enabled;

        ModEntry(String fileName, String displayName, boolean enabled) {
            this.fileName = fileName;
            this.displayName = displayName;
            this.enabled = enabled;
        }
    }

    private static final List<Listener> sListeners = new ArrayList<>();
    private static final List<DownloadListener> sDownloadListeners = new ArrayList<>();
    private static volatile boolean sReady = false;
    private static volatile boolean sWorking = false;
    private static volatile boolean sDownloadingVisual = false;
    private static volatile String sStatus = "Preparing build…";
    private static volatile int sInstalledMods = 0;
    private static volatile boolean sBootstrapDone = false;
    private static volatile Context sAppContext = null;

    private FxkContent() {
    }

    public static Context getAppContext() {
        return sAppContext;
    }

    private static String tr(int resId, Object... args) {
        Context context = sAppContext;
        if (context == null) return "";
        try {
            return context.getString(resId, args);
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static int getTotalModsCount() {
        return BUNDLED_OTHER_MODS.length + 1;
    }

    public static List<String> getExpectedJarNames() {
        List<String> names = new ArrayList<>(Arrays.asList(BUNDLED_OTHER_MODS));
        names.add(FXKVISUAL_NAME);
        return names;
    }

    public static File getGameDir() {
        if (Tools.DIR_GAME_NEW != null) return new File(Tools.DIR_GAME_NEW);
        if (Tools.DIR_GAME_HOME != null) return new File(Tools.DIR_GAME_HOME, ".minecraft");
        if (Tools.DIR_DATA != null) return new File(Tools.DIR_DATA, ".minecraft");
        return new File(".minecraft");
    }

    public static String getCurrentAccountName(Context context) {
        try {
            String name = PojavProfile.getCurrentProfileName(context);
            if (Tools.isValidString(name)) return name;
        } catch (Throwable ignored) {
        }
        return DEFAULT_ACCOUNT;
    }

    // Android reports usable physical memory, which can be smaller than the marketed capacity.
    // Leave room for native graphics, WebView and the operating system on a new installation.
    public static int initialRamMb(int totalMb) {
        if (totalMb < 3200) return 1536;
        if (totalMb < 5000) return 2048;
        if (totalMb < 7000) return 3072;
        if (totalMb < 10000) return 4096;
        return DEFAULT_RAM_MB;
    }

    public static int initialResolution(int totalMb, int shortSide) {
        int target = totalMb < 5000 ? 720 : totalMb < 7000 ? 864 : 1080;
        if (shortSide <= target) return DEFAULT_RESOLUTION_PERCENT;
        return Math.max(50, Math.round(target * 20f / shortSide) * 5);
    }

    /** Single profile, default offline account and initial performance settings. */
    public static synchronized void bootstrap(Context context) {
        if (sBootstrapDone) return;
        Context appContext = context.getApplicationContext();
        if (appContext == null) appContext = context;
        sAppContext = appContext;
        try {
            if (Tools.DIR_GAME_NEW == null) Tools.initStorageConstants(appContext);
        } catch (Throwable throwable) {
            Log.e(TAG, "Storage init failed", throwable);
        }

        // Default offline account "steve": create it independently of the profile so a profile
        // problem can never leave the launcher without an account.
        File accountDir = null;
        try {
            if (Tools.DIR_ACCOUNT_NEW != null) {
                accountDir = new File(Tools.DIR_ACCOUNT_NEW);
                if (!accountDir.exists()) accountDir.mkdirs();
                File accountFile = new File(accountDir, DEFAULT_ACCOUNT + ".json");
                if (!accountFile.exists() || accountFile.length() == 0) {
                    MinecraftAccount account = new MinecraftAccount();
                    account.username = DEFAULT_ACCOUNT;
                    account.accessToken = "0";
                    account.clientToken = "0";
                    account.profileId = UUID.nameUUIDFromBytes(
                            ("OfflinePlayer:" + DEFAULT_ACCOUNT).getBytes(StandardCharsets.UTF_8)).toString();
                    account.selectedVersion = VERSION_ID;
                    account.isMicrosoft = false;
                    account.msaRefreshToken = "0";
                    account.expiresAt = 0;
                    account.save();
                }
            }
        } catch (Throwable throwable) {
            Log.e(TAG, "Account bootstrap failed", throwable);
        }

        try {
            // One build only: "1.21.4 Minecraft | FXK Visuals Fabric"
            File versionDir = new File(Tools.DIR_HOME_VERSION, VERSION_ID);
            if (!versionDir.exists()) versionDir.mkdirs();
            File versionJson = new File(versionDir, VERSION_ID + ".json");
            byte[] profileBytes = readAsset(appContext.getAssets(), "fxk/fabric-profile.json");
            writeBytes(versionJson, profileBytes);

            LauncherProfiles.mainProfileJson = null;
            LauncherProfiles.load();
            if (LauncherProfiles.mainProfileJson.profiles == null) {
                LauncherProfiles.mainProfileJson.profiles = new java.util.HashMap<>();
            }
            LauncherProfiles.mainProfileJson.profiles.clear();
            MinecraftProfile profile = new MinecraftProfile();
            profile.name = PROFILE_NAME;
            profile.type = "release";
            profile.lastVersionId = VERSION_ID;
            profile.created = "2026-12-18T00:00:00.000Z";
            profile.lastUsed = "2026-12-18T00:00:00.000Z";
            profile.icon = "Fabric";
            profile.gameDir = null;
            profile.javaArgs = null;
            profile.pojavRendererName = null;
            LauncherProfiles.mainProfileJson.profiles.put(PROFILE_KEY, profile);
            LauncherProfiles.write();
            if (LauncherPreferences.DEFAULT_PREF != null) {
                LauncherPreferences.DEFAULT_PREF.edit()
                        .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, PROFILE_KEY)
                        .apply();
            }
        } catch (Throwable throwable) {
            Log.e(TAG, "Profile bootstrap failed", throwable);
        }

        try {
            SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
            if (prefs != null) {
                boolean accountMigrated = prefs.getBoolean("fxk_account_steve_v2", false);
                String currentAccount = PojavProfile.getCurrentProfileName(appContext);
                if (!accountMigrated) {
                    // Older FXK builds used "dmead" as the default offline nick. Migrate it once,
                    // without touching custom accounts.
                    if (LEGACY_DEFAULT_ACCOUNT.equals(currentAccount)) {
                        PojavProfile.setCurrentProfile(appContext, DEFAULT_ACCOUNT);
                        currentAccount = DEFAULT_ACCOUNT;
                    }
                    prefs.edit().putBoolean("fxk_account_steve_v2", true).apply();
                }
                if (!Tools.isValidString(currentAccount)
                        || accountDir == null
                        || !new File(accountDir, currentAccount + ".json").isFile()) {
                    PojavProfile.setCurrentProfile(appContext, DEFAULT_ACCOUNT);
                }

                int total = Tools.getTotalDeviceMemory(appContext);
                android.util.DisplayMetrics screen = appContext.getResources().getDisplayMetrics();
                int ram = initialRamMb(total);
                int scale = initialResolution(total, Math.min(screen.widthPixels, screen.heightPixels));
                SharedPreferences.Editor editor = prefs.edit();
                boolean changed = false;
                if (!prefs.contains("allocation")) {
                    editor.putInt("allocation", ram);
                    changed = true;
                }
                if (!prefs.contains("resolutionRatio")) {
                    editor.putInt("resolutionRatio", scale);
                    changed = true;
                }
                if (!prefs.contains("autoRenderer")) {
                    editor.putBoolean("autoRenderer", true);
                    changed = true;
                }
                if (!prefs.contains("renderer")) {
                    editor.putString("renderer", "opengles2");
                    changed = true;
                }
                if (!prefs.contains("javaArgs")) {
                    editor.putString("javaArgs", FxkOptimization.DEFAULT_JVM_ARGS);
                    changed = true;
                }
                if (changed) editor.apply();
                LauncherPreferences.PREF_RAM_ALLOCATION = prefs.getInt("allocation", ram);
                LauncherPreferences.PREF_SCALE_FACTOR = prefs.getInt("resolutionRatio", scale) / 100f;
                LauncherPreferences.PREF_AUTO_RENDERER = prefs.getBoolean("autoRenderer", true);
                LauncherPreferences.PREF_RENDERER = prefs.getString("renderer", "opengles2");
                LauncherPreferences.PREF_CUSTOM_JAVA_ARGS = prefs.getString("javaArgs", FxkOptimization.DEFAULT_JVM_ARGS);
            }
        } catch (Throwable throwable) {
            Log.e(TAG, "Preferences bootstrap failed", throwable);
        }

        // ensureContentAsync patches LocalSkin after unpacking the default skin providers.
        // Creating a partial config here would hide the bundled Ely.by and Mojang entries.
        sBootstrapDone = true;
    }

    public static boolean isReady() {
        return sReady;
    }

    public static String getStatus() {
        return sStatus;
    }

    public static int getInstalledModsCount() {
        return countInstalledMods(getGameDir());
    }

    public static int countInstalledMods(File gameDir) {
        if (gameDir == null) return 0;
        int count = 0;
        File modsDir = new File(gameDir, "mods");
        File disabledDir = new File(gameDir, DISABLED_DIR);
        for (String name : getExpectedJarNames()) {
            if (new File(modsDir, name).isFile() || new File(disabledDir, name + ".disabled").isFile()) {
                count++;
            }
        }
        return count;
    }

    public static long getInstalledModsBytes() {
        File gameDir = getGameDir();
        File modsDir = new File(gameDir, "mods");
        File disabledDir = new File(gameDir, DISABLED_DIR);
        long total = 0;
        for (String name : getExpectedJarNames()) {
            File f = new File(modsDir, name);
            if (!f.isFile()) f = new File(disabledDir, name + ".disabled");
            if (f.isFile()) total += f.length();
        }
        return total;
    }

    public static String formatBundleSize() {
        return formatMegabytes(getInstalledModsBytes());
    }

    public static String formatMegabytes(long bytes) {
        if (bytes <= 0) return "0 MB";
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576f);
    }

    public static String getFooterStats() {
        String text = String.format(Locale.ROOT, "%s · %d/%d · %s",
                MINECRAFT_VERSION, Math.min(countInstalledMods(getGameDir()), getTotalModsCount()),
                getTotalModsCount(), formatBundleSize());
        Context ctx = sAppContext;
        if (ctx != null) {
            try {
                return ctx.getString(R.string.fxk_footer_stats_format, MINECRAFT_VERSION,
                        Math.min(countInstalledMods(getGameDir()), getTotalModsCount()),
                        getTotalModsCount(), formatBundleSize());
            } catch (Throwable ignored) {
            }
        }
        return text;
    }

    public static File getFxkVisualFile() {
        return new File(getGameDir(), "mods/" + FXKVISUAL_NAME);
    }

    public static boolean isFxkVisualInstalled() {
        File file = getFxkVisualFile();
        return file.isFile() && file.length() == FXKVISUAL_SIZE;
    }

    public static boolean isDownloadingFxkVisual() {
        return sDownloadingVisual;
    }

    private static String getReadyStatus() {
        return isFxkVisualInstalled() ? tr(R.string.fxk_status_ready) : tr(R.string.fxk_status_ready_download);
    }

    /**
     * Downloads FXKVisual-1.1.3.jar from the GitHub release when it is not present in mods/.
     * Single-flight: concurrent callers are queued on the same download.
     */
    public static void downloadFxkVisualAsync(Context context, DownloadListener listener) {
        final Context appContext = context.getApplicationContext();
        sAppContext = appContext;
        if (isFxkVisualInstalled()) {
            if (listener != null) {
                Tools.runOnUiThread(() -> {
                    try {
                        listener.onDownloadProgress(100, FXKVISUAL_SIZE, FXKVISUAL_SIZE);
                        listener.onDownloadFinished(true, null);
                    } catch (Throwable t) {
                        Log.e(TAG, "Download listener failed", t);
                    }
                });
            }
            return;
        }
        synchronized (sDownloadListeners) {
            if (listener != null) sDownloadListeners.add(listener);
            if (sDownloadingVisual) return;
            sDownloadingVisual = true;
        }
        Thread thread = new Thread(() -> {
            boolean success = false;
            String error = null;
            try {
                downloadFxkVisual(appContext);
                success = true;
            } catch (Throwable throwable) {
                Log.e(TAG, "FXKVisual download failed", throwable);
                error = String.valueOf(throwable.getMessage());
            }
            final boolean finalSuccess = success;
            final String finalError = error;
            List<DownloadListener> copy;
            synchronized (sDownloadListeners) {
                sDownloadingVisual = false;
                copy = new ArrayList<>(sDownloadListeners);
                sDownloadListeners.clear();
            }
            Tools.runOnUiThread(() -> {
                for (DownloadListener l : copy) {
                    try {
                        l.onDownloadFinished(finalSuccess, finalError);
                    } catch (Throwable t) {
                        Log.e(TAG, "Download listener failed", t);
                    }
                }
            });
        }, "FXKVisual-Download");
        thread.start();
    }

    private static void dispatchDownloadProgress(int percent, long downloaded, long total) {
        List<DownloadListener> copy;
        synchronized (sDownloadListeners) {
            if (sDownloadListeners.isEmpty()) return;
            copy = new ArrayList<>(sDownloadListeners);
        }
        Tools.runOnUiThread(() -> {
            for (DownloadListener l : copy) {
                try {
                    l.onDownloadProgress(percent, downloaded, total);
                } catch (Throwable t) {
                    Log.e(TAG, "Download listener failed", t);
                }
            }
        });
    }

    private static void downloadFxkVisual(Context context) throws Exception {
        File modsDir = new File(getGameDir(), "mods");
        if (!modsDir.exists() && !modsDir.mkdirs()) throw new IOException("Cannot create mods folder");
        File target = new File(modsDir, FXKVISUAL_NAME);
        String url = FXKVISUAL_URL;
        Exception firstError;
        try {
            downloadVisualFrom(url, target, context);
            return;
        } catch (Exception e) {
            firstError = e;
            Log.w(TAG, "Direct FXKVisual download failed, trying GitHub API", e);
        }
        try {
            String resolved = resolveFxkViusalAssetUrl();
            downloadVisualFrom(resolved, target, context);
        } catch (Exception second) {
            throw firstError != null ? firstError : second;
        }
    }

    private static String resolveFxkViusalAssetUrl() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(FXKVISUAL_RELEASE_API).openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("GitHub API HTTP " + code);
            String body;
            try (InputStream in = connection.getInputStream()) {
                body = new String(readAllBytes(in, 4 * 1024 * 1024), StandardCharsets.UTF_8);
            }
            org.json.JSONObject release = new org.json.JSONObject(body);
            org.json.JSONArray assets = release.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    org.json.JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) continue;
                    if (FXKVISUAL_NAME.equals(asset.optString("name", ""))) {
                        String url = asset.optString("browser_download_url", "");
                        if (Tools.isValidString(url)) return url;
                    }
                }
            }
            throw new IOException("FXKVisual asset not found in release fxk-latest");
        } finally {
            connection.disconnect();
        }
    }

    private static void downloadVisualFrom(String urlString, File target, Context context) throws Exception {
        File temp = new File(target.getParentFile(), target.getName() + ".part");
        long existing = temp.isFile() ? temp.length() : 0;
        if (existing > FXKVISUAL_SIZE) {
            temp.delete();
            existing = 0;
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "*/*");
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(true);
            if (existing > 0) {
                connection.setRequestProperty("Range", "bytes=" + existing + "-");
            }
            int code = connection.getResponseCode();
            boolean append;
            long baseOffset;
            if (code == HttpURLConnection.HTTP_PARTIAL && existing > 0) {
                // Server supports resume: append the remaining bytes to the existing .part file.
                append = true;
                baseOffset = existing;
            } else if (code == HttpURLConnection.HTTP_OK) {
                // Server ignored Range (or this is a fresh download): start from zero.
                append = false;
                baseOffset = 0;
            } else if (code == 416 && existing > 0) {
                // Range not satisfiable: the .part file is already full (or stale). Verify it.
                verifyAndCommitFxkViusal(temp, target, existing);
                return;
            } else {
                throw new IOException("HTTP " + code);
            }
            long contentLength = connection.getContentLength();
            long total = contentLength > 0 ? baseOffset + contentLength : FXKVISUAL_SIZE;
            if (total <= 0) total = FXKVISUAL_SIZE;
            long downloaded = baseOffset;
            int lastPercent = -1;
            if (baseOffset > 0) {
                lastPercent = (int) Math.min(99, (baseOffset * 100L) / total);
                dispatchDownloadProgress(lastPercent, baseOffset, total);
            }
            try (InputStream input = connection.getInputStream();
                 OutputStream output = new FileOutputStream(temp, append)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    downloaded += read;
                    if (downloaded > FXKVISUAL_SIZE) {
                        throw new IOException("FXKVisual is larger than expected");
                    }
                    int percent = (int) Math.min(100, (downloaded * 100L) / total);
                    if (percent != lastPercent) {
                        lastPercent = percent;
                        dispatchDownloadProgress(percent, downloaded, total);
                    }
                }
                output.flush();
            }
            if (downloaded < FXKVISUAL_SIZE) {
                // Keep the .part file so the next attempt resumes instead of starting over.
                throw new IOException("Загрузка прервана на " + downloaded + " из " + FXKVISUAL_SIZE
                        + " байт — при следующей попытке докачается с этого места");
            }
            verifyAndCommitFxkViusal(temp, target, downloaded);
        } finally {
            connection.disconnect();
        }
    }

    private static void verifyAndCommitFxkViusal(File temp, File target, long size) throws Exception {
        if (size != FXKVISUAL_SIZE) {
            if (size > FXKVISUAL_SIZE) temp.delete();
            throw new IOException("Unexpected FXKVisual size: " + size + " (expected " + FXKVISUAL_SIZE + ")");
        }
        String actualHash = sha256OfFile(temp);
        if (Tools.isValidString(FXKVISUAL_SHA256) && !FXKVISUAL_SHA256.equalsIgnoreCase(actualHash)) {
            temp.delete();
            throw new IOException("FXKVisual checksum mismatch");
        }
        if (target.exists()) target.delete();
        if (!temp.renameTo(target)) {
            try (InputStream in = new FileInputStream(temp);
                 OutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
            temp.delete();
        }
        if (!(target.isFile() && target.length() == FXKVISUAL_SIZE)) {
            throw new IOException("FXKVisual was not saved correctly");
        }
        dispatchDownloadProgress(100, FXKVISUAL_SIZE, FXKVISUAL_SIZE);
    }

    private static String sha256OfFile(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        byte[] hash = digest.digest();
        StringBuilder hex = new StringBuilder();
        for (byte b : hash) hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return hex.toString();
    }

    public static void removeListener(Listener listener) {
        if (listener == null) return;
        synchronized (sListeners) {
            sListeners.remove(listener);
        }
    }

    /** Starts (or joins) the background extraction of the bundled PC instance. */
    public static void ensureContentAsync(Context context, Listener listener) {
        sAppContext = context.getApplicationContext();
        if (sReady) {
            sInstalledMods = countInstalledMods(getGameDir());
            sStatus = getReadyStatus();
            if (listener != null) {
                try {
                    listener.onContentState(true, sStatus, sInstalledMods, getTotalModsCount());
                } catch (Throwable t) {
                    Log.e(TAG, "Content listener failed", t);
                }
            }
            return;
        }
        if (listener != null) {
            synchronized (sListeners) {
                sListeners.add(listener);
            }
        }
        if (sWorking) {
            if (listener != null) {
                try {
                    listener.onContentState(false, sStatus, sInstalledMods, getTotalModsCount());
                } catch (Throwable t) {
                    Log.e(TAG, "Content listener failed", t);
                }
            }
            return;
        }
        sWorking = true;
        final Context appContext = context.getApplicationContext();
        Thread thread = new Thread(() -> {
            boolean ready = false;
            String status;
            try {
                status = unpackBundle(appContext);
                ready = true;
            } catch (Throwable throwable) {
                Log.e(TAG, "Bundle extraction failed", throwable);
                status = tr(R.string.fxk_status_error, String.valueOf(throwable.getMessage()));
            }
            FxkSkins.ensureConfig(getGameDir());
            sWorking = false;
            sReady = ready;
            sStatus = status;
            sInstalledMods = countInstalledMods(getGameDir());
            final boolean finalReady = ready;
            final String finalStatus = status;
            final int installed = sInstalledMods;
            final int total = getTotalModsCount();
            Tools.runOnUiThread(() -> {
                List<Listener> copy;
                synchronized (sListeners) {
                    copy = new ArrayList<>(sListeners);
                    sListeners.clear();
                }
                for (Listener l : copy) {
                    try {
                        l.onContentState(finalReady, finalStatus, installed, total);
                    } catch (Throwable t) {
                        Log.e(TAG, "Content listener failed", t);
                    }
                }
            });
        }, "FXK-Bundle");
        thread.start();
    }

    private static String unpackBundle(Context context) throws IOException {
        File gameDir = getGameDir();
        File modsDir = new File(gameDir, "mods");
        File disabledDir = new File(gameDir, DISABLED_DIR);
        File marker = new File(gameDir, BUNDLE_MARKER);
        if (!modsDir.exists() && !modsDir.mkdirs()) throw new IOException("Не удалось создать папку mods");

        if (isBundleCurrent(modsDir, disabledDir, marker)) {
            String ready = getReadyStatus();
            publishProgress(ready, 100);
            return ready;
        }

        sReady = false;
        publishProgress(tr(R.string.fxk_status_preparing), 0);

        // Remove old mods that are not part of the bundle and any duplicates from previous installations.
        File legacyManifest = new File(modsDir, LEGACY_MANIFEST);
        if (legacyManifest.exists()) legacyManifest.delete();
        cleanOldJars(modsDir);
        cleanOldJars(disabledDir);

        AssetManager assets = context.getAssets();
        List<String> files = new ArrayList<>();
        collectAssetFiles(assets, "fxk/content", "", files);
        Collections.sort(files);
        final long totalBytes = BuildConfig.FXK_CONTENT_BYTES;
        long doneBytes = 0;
        int lastPercent = -1;
        final int updateEvery = 512 * 1024;
        int sinceUpdate = 0;

        for (String rel : files) {
            if (rel.startsWith("mods/" + FXKVISUAL_NAME)) continue;
            File dest = new File(gameDir, rel);
            // Updating the renderer must preserve the player's themes, bindings, module
            // values and game options. Seed a default only if that file is missing.
            if (dest.isFile() && (rel.startsWith("config/") || rel.startsWith("fxkvisual/files/")
                    || rel.startsWith("CustomSkinLoader/") || rel.equals("options.txt") || rel.equals("servers.dat"))) continue;
            if (rel.startsWith("mods/")) {
                File disabled = new File(disabledDir, dest.getName() + ".disabled");
                if (disabled.isFile() && !dest.exists()) dest = disabled;
            }
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            long copied = copyAsset(assets, "fxk/content/" + rel, dest);
            doneBytes += copied;
            sinceUpdate += (int) copied;
            if (sinceUpdate >= updateEvery) {
                sinceUpdate = 0;
                int percent = (int) Math.min(99, (doneBytes * 100L) / totalBytes);
                if (percent != lastPercent) {
                    lastPercent = percent;
                    publishProgress(tr(R.string.fxk_status_unpacking, percent), percent);
                }
            }
        }

        // Remove mods that were dropped from the bundle (conflicts / Android incompatibility).
        removeUnsupportedMods(modsDir, disabledDir);

        writeBytes(marker, (BUNDLE_VERSION + "\n").getBytes(StandardCharsets.UTF_8));
        String ready = getReadyStatus();
        publishProgress(ready, 100);
        return ready;
    }

    private static boolean isBundleCurrent(File modsDir, File disabledDir, File marker) {
        if (!marker.isFile()) return false;
        try {
            String content = new String(readBytes(marker), StandardCharsets.UTF_8).trim();
            if (!BUNDLE_VERSION.equals(content)) return false;
        } catch (IOException e) {
            return false;
        }
        for (String name : BUNDLED_OTHER_MODS) {
            boolean present = new File(modsDir, name).isFile()
                    || new File(disabledDir, name + ".disabled").isFile();
            if (!present) return false;
        }
        return true;
    }

    // A name such as fabric-api-0.119.4.jar must not match a user's fabric-seasons-2.4.jar.
    private static String modNameBeforeVersion(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (int i = 1; i + 1 < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c == '-' || c == '_') && Character.isDigit(lower.charAt(i + 1))) return lower.substring(0, i);
        }
        return lower;
    }

    private static void cleanOldJars(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        Set<String> expected = new HashSet<>(Arrays.asList(BUNDLED_OTHER_MODS));
        expected.add(FXKVISUAL_NAME);
        // Only remove old duplicates of bundled mods and temp files. Mods downloaded by the
        // user from Modrinth (or copied manually) must survive a bundle re-unpack.
        Set<String> managed = new HashSet<>();
        for (String name : BUNDLED_OTHER_MODS) managed.add(modNameBeforeVersion(name));
        for (File file : files) {
            String name = file.getName();
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".part")) {
                // Keep an in-progress FXKVisual download so it can resume after an update.
                if (!lower.equals((FXKVISUAL_NAME + ".part").toLowerCase(Locale.ROOT))) {
                    file.delete();
                }
                continue;
            }
            String jarName = name.endsWith(".disabled")
                    ? name.substring(0, name.length() - ".disabled".length()) : name;
            if (expected.contains(jarName)) {
                // Keep bundled mods (and a valid copy of FXKVisual to avoid re-downloading 147 MB).
                continue;
            }
            if (jarName.toLowerCase(Locale.ROOT).endsWith(".jar") && managed.contains(modNameBeforeVersion(jarName))) file.delete();
        }
    }

    private static void removeUnsupportedMods(File modsDir, File disabledDir) {
        removeUnsupportedModsIn(modsDir);
        removeUnsupportedModsIn(disabledDir);
        // Keep a per-file explanation inside the disabled folder.
        try {
            if (!disabledDir.exists()) disabledDir.mkdirs();
            String note = "Моды, несовместимые с Android или конфликтующие между собой, удалены из сборки: "
                    + "async, c2me, cwb, dynamic-fps, enhancedblockentities, iris, krypton, "
                    + "reeses-sodium-options, sodium, sodium-extra, zakoopt.\n"
                    + "Остальные " + BUNDLED_OTHER_MODS.length + " модов и FXKVisual работают в mods/.\n";
            writeBytes(new File(disabledDir, "README.txt"), note.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
        }
    }

    private static void removeUnsupportedModsIn(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            String name = file.getName();
            String jarName = name.endsWith(".disabled")
                    ? name.substring(0, name.length() - ".disabled".length()) : name;
            String lower = jarName.toLowerCase(Locale.ROOT);
            for (String prefix : REMOVED_MOD_PREFIXES) {
                if (lower.startsWith(prefix)) {
                    file.delete();
                    break;
                }
            }
        }
    }

    private static void publishProgress(String status, int percent) {
        if (status.equals(sStatus) && percent < 100) return;
        sStatus = status;
        List<Listener> copy;
        synchronized (sListeners) {
            if (sListeners.isEmpty()) return;
            copy = new ArrayList<>(sListeners);
        }
        int installed = sInstalledMods;
        int total = getTotalModsCount();
        Tools.runOnUiThread(() -> {
            for (Listener l : copy) {
                try {
                    l.onContentState(false, status, installed, total);
                } catch (Throwable t) {
                    Log.e(TAG, "Content listener failed", t);
                }
            }
        });
    }

    private static void collectAssetFiles(AssetManager assets, String assetPath, String relPrefix,
                                          List<String> out) throws IOException {
        String[] children = assets.list(assetPath);
        if (children == null || children.length == 0) {
            out.add(relPrefix);
            return;
        }
        for (String child : children) {
            String childAsset = assetPath + "/" + child;
            String childRel = relPrefix.isEmpty() ? child : relPrefix + "/" + child;
            String[] sub = assets.list(childAsset);
            if (sub == null || sub.length == 0) {
                out.add(childRel);
            } else {
                collectAssetFiles(assets, childAsset, childRel, out);
            }
        }
    }

    private static long copyAsset(AssetManager assets, String assetPath, File dest) throws IOException {
        File temp = new File(dest.getParentFile(), dest.getName() + ".part");
        long total = 0;
        try (InputStream input = assets.open(assetPath);
             OutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[128 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
                total += read;
            }
        } catch (IOException e) {
            temp.delete();
            throw e;
        }
        if (dest.exists()) dest.delete();
        if (!temp.renameTo(dest)) {
            try (InputStream in = new FileInputStream(temp); OutputStream out = new FileOutputStream(dest)) {
                byte[] buffer = new byte[128 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
            temp.delete();
        }
        return total;
    }

    private static byte[] readAsset(AssetManager assets, String path) throws IOException {
        try (InputStream in = assets.open(path); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private static byte[] readBytes(File file) throws IOException {
        try (InputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private static byte[] readAllBytes(InputStream in, int maxBytes) throws IOException {
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (out.size() + read > maxBytes) throw new IOException("Response is too large");
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    /** Opens an external link safely from any context. */
    public static void openUrl(Context context, String url) {
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(url));
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable throwable) {
            try {
                android.widget.Toast.makeText(context, R.string.fxk_tg_error, android.widget.Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void writeBytes(File file, byte[] data) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // UI helpers
    // ---------------------------------------------------------------------------------------------

    // ---------------------------------------------------------------------------------------------
    // Mod & content management
    // ---------------------------------------------------------------------------------------------

    public static boolean isBundledMod(String jarName) {
        if (jarName == null) return false;
        for (String name : BUNDLED_OTHER_MODS) {
            if (name.equals(jarName)) return true;
        }
        return false;
    }

    public static boolean isFxkVisualMod(String jarName) {
        return FXKVISUAL_NAME.equals(jarName);
    }

    /** Moves a mod between mods/ and mods-disabled/ (enable or disable). */
    public static boolean setModEnabled(String jarName, boolean enabled) {
        if (!Tools.isValidString(jarName) || jarName.contains("/") || jarName.contains("\\")) return false;
        File gameDir = getGameDir();
        File modsDir = new File(gameDir, "mods");
        File disabledDir = new File(gameDir, DISABLED_DIR);
        File enabledFile = new File(modsDir, jarName);
        File disabledFile = new File(disabledDir, jarName + ".disabled");
        try {
            if (enabled) {
                if (enabledFile.isFile()) return true;
                if (!disabledFile.isFile()) return false;
                if (!modsDir.exists() && !modsDir.mkdirs()) return false;
                if (disabledFile.renameTo(enabledFile)) return true;
                copyFile(disabledFile, enabledFile);
                disabledFile.delete();
                return enabledFile.isFile();
            } else {
                if (disabledFile.isFile()) return true;
                if (!enabledFile.isFile()) return false;
                if (!disabledDir.exists() && !disabledDir.mkdirs()) return false;
                if (enabledFile.renameTo(disabledFile)) return true;
                copyFile(enabledFile, disabledFile);
                enabledFile.delete();
                return disabledFile.isFile();
            }
        } catch (Throwable throwable) {
            Log.e(TAG, "Failed to change mod state: " + jarName, throwable);
            return false;
        }
    }

    /** Deletes a mod jar from both mods/ and mods-disabled/. */
    public static boolean deleteMod(String jarName) {
        if (!Tools.isValidString(jarName) || jarName.contains("/") || jarName.contains("\\")) return false;
        File gameDir = getGameDir();
        File enabledFile = new File(new File(gameDir, "mods"), jarName);
        File disabledFile = new File(new File(gameDir, DISABLED_DIR), jarName + ".disabled");
        boolean ok = true;
        try {
            if (enabledFile.isFile() && !enabledFile.delete()) ok = false;
            if (disabledFile.isFile() && !disabledFile.delete()) ok = false;
        } catch (Throwable throwable) {
            Log.e(TAG, "Failed to delete mod: " + jarName, throwable);
            return false;
        }
        return ok && !enabledFile.exists() && !disabledFile.exists();
    }

    /** Deletes a resource pack, shader pack or modpack entry by name (direct child only). */
    public static boolean deleteContentEntry(String folder, String name) {
        if (!"resourcepacks".equals(folder) && !"shaderpacks".equals(folder) && !"modpacks".equals(folder)) {
            return false;
        }
        if (!Tools.isValidString(name) || name.contains("/") || name.contains("\\")
                || name.startsWith(".") || name.contains("..")) {
            return false;
        }
        try {
            File parent = new File(getGameDir(), folder);
            File target = new File(parent, name);
            String parentPath = parent.getCanonicalPath();
            String targetPath = target.getCanonicalPath();
            if (!targetPath.startsWith(parentPath + File.separator)) return false;
            return deleteRecursively(target);
        } catch (Throwable throwable) {
            Log.e(TAG, "Failed to delete " + folder + "/" + name, throwable);
            return false;
        }
    }

    private static boolean deleteRecursively(File file) {
        if (file == null || !file.exists()) return true;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        return file.delete();
    }

    private static void copyFile(File source, File dest) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
    }

    public static List<ModEntry> getModEntries() {
        List<ModEntry> entries = new ArrayList<>();
        File gameDir = getGameDir();
        File modsDir = new File(gameDir, "mods");
        File disabledDir = new File(gameDir, DISABLED_DIR);
        Set<String> known = new HashSet<>();
        for (String name : getExpectedJarNames()) {
            known.add(name);
            boolean enabled = new File(modsDir, name).isFile();
            boolean disabled = new File(disabledDir, name + ".disabled").isFile();
            if (!enabled && !disabled) continue;
            String display = name.endsWith(".jar") ? name.substring(0, name.length() - 4) : name;
            entries.add(new ModEntry(name, display, enabled));
        }
        // Mods installed from Modrinth or copied manually by the user.
        File[] modFiles = modsDir.listFiles();
        if (modFiles != null) {
            for (File file : modFiles) {
                String name = file.getName();
                if (!file.isFile() || !name.toLowerCase(Locale.ROOT).endsWith(".jar")) continue;
                if (known.contains(name)) continue;
                known.add(name);
                entries.add(new ModEntry(name, name.substring(0, name.length() - 4), true));
            }
        }
        File[] disabledFiles = disabledDir.listFiles();
        if (disabledFiles != null) {
            for (File file : disabledFiles) {
                String name = file.getName();
                if (!file.isFile() || !name.endsWith(".disabled")) continue;
                String jarName = name.substring(0, name.length() - ".disabled".length());
                if (!jarName.toLowerCase(Locale.ROOT).endsWith(".jar") || known.contains(jarName)) continue;
                known.add(jarName);
                entries.add(new ModEntry(jarName, jarName.substring(0, jarName.length() - 4), false));
            }
        }
        Collections.sort(entries, new Comparator<ModEntry>() {
            @Override
            public int compare(ModEntry a, ModEntry b) {
                return a.displayName.compareToIgnoreCase(b.displayName);
            }
        });
        return entries;
    }

    public static List<String> listResourcePacks() {
        return listFolderContent(new File(getGameDir(), "resourcepacks"), false);
    }

    public static List<String> listShaderPacks() {
        return listFolderContent(new File(getGameDir(), "shaderpacks"), true);
    }

    public static List<String> listModpacks() {
        List<String> names = new ArrayList<>();
        File[] files = new File(getGameDir(), "modpacks").listFiles();
        if (files == null) return names;
        for (File file : files) {
            String name = file.getName();
            if (file.isFile() && !name.startsWith(".") && !name.endsWith(".part")) names.add(name);
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private static List<String> listFolderContent(File dir, boolean zipOnly) {
        List<String> names = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files == null) return names;
        for (File file : files) {
            String name = file.getName();
            if (name.startsWith(".")) continue;
            String lower = name.toLowerCase(Locale.ROOT);
            if (file.isDirectory()) {
                if (!zipOnly) names.add(name);
            } else if (lower.endsWith(".zip") || (!zipOnly && (lower.endsWith(".mcpack") || lower.endsWith(".mcaddon")))) {
                names.add(name);
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }
}
