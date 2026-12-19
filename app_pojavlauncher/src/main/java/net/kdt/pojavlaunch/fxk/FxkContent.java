package net.kdt.pojavlaunch.fxk;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.util.Log;

import net.kdt.pojavlaunch.PojavProfile;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
    public static final String DEFAULT_ACCOUNT = "dmead";
    public static final String FXKVISUAL_NAME = "FXKVisual-1.1.3.jar";
    public static final long FXKVISUAL_SIZE = 147281799L;
    public static final String BUNDLE_VERSION = "fxk-pc-bundle-1.0";

    private static final String BUNDLE_MARKER = ".fxk-bundle.txt";
    private static final String LEGACY_MANIFEST = ".fxk-mods.txt";
    private static final String DISABLED_DIR = "mods-disabled";
    private static final String[] BUNDLED_OTHER_MODS = new String[]{
            "async-fabric-0.1.8alpha.1-1.21.4.jar",
            "BadOptimizations-2.4.1-1.21.2-21.5.jar",
            "c2me-fabric-mc1.21.4-0.3.2-alpha.0.45.jar",
            "cloth-config-17.0.144-fabric.jar",
            "Clumps-fabric-1.21.4-22.0.0.1.jar",
            "CustomSkinLoader_Fabric-14.28.jar",
            "cwb-5.0.0+1.21.2.fabric.jar",
            "dynamic-fps-3.11.8-minecraft-1.21.2-fabric.jar",
            "enhancedblockentities-0.11.3+1.21.4.jar",
            "entityculling-fabric-1.11.3-mc1.21.4.jar",
            "fabric-api-0.119.4+1.21.4.jar",
            "fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar",
            "fastquit-3.0.0+1.21.4.jar",
            "ferritecore-7.1.3-fabric-1.21.4.jar",
            "fzzy_config-0.7.7+1.21.3.jar",
            "ImmediatelyFast-Fabric-1.8.7-1.21.4.jar",
            "iris-fabric-1.8.8+mc1.21.4.jar",
            "krypton-0.2.8.jar",
            "language-reload-1.7.6+1.21.4.jar",
            "lithium-fabric-0.15.3-mc1.21.4.jar",
            "modernfix-fabric-5.20.3-mc1.21.4.jar",
            "modmenu-13.0.4.jar",
            "moreculling-fabric-1.21.4-1.2.10.jar",
            "noisium-fabric-2.5.0-mc1.21.4.jar",
            "particle_core-0.3.3+1.21.4.jar",
            "placeholder-api-2.5.2+1.21.3.jar",
            "reeses-sodium-options-fabric-1.8.3+mc1.21.4.jar",
            "resourcefulconfig-fabric-1.21.4-3.4.3.jar",
            "sodium-extra-fabric-0.6.1+mc1.21.4.jar",
            "sodium-fabric-0.6.13+mc1.21.4.jar",
            "structure_layout_optimizer-fabric-1.1.4.jar",
            "ViaFabricPlus-4.0.5-BACKPORT.jar",
            "zakoopt-2.0.4+1.21.4.jar"
    };

    public interface Listener {
        void onContentState(boolean ready, String status, int installedMods, int totalMods);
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
    private static volatile boolean sReady = false;
    private static volatile boolean sWorking = false;
    private static volatile String sStatus = "Подготовка сборки…";
    private static volatile int sInstalledMods = 0;
    private static volatile boolean sBootstrapDone = false;

    private FxkContent() {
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
        return new File(Tools.DIR_GAME_HOME, ".minecraft");
    }

    public static String getCurrentAccountName(Context context) {
        try {
            String name = PojavProfile.getCurrentProfileName(context);
            if (Tools.isValidString(name)) return name;
        } catch (Throwable ignored) {
        }
        return DEFAULT_ACCOUNT;
    }

    /**
     * Fast, synchronous setup: single profile, default offline account, bundled version JSON
     * and PC defaults (6 GB RAM, 100% resolution, automatic renderer).
     */
    public static synchronized void bootstrap(Context context) {
        if (sBootstrapDone) return;
        Context appContext = context.getApplicationContext();
        if (Tools.DIR_GAME_NEW == null) Tools.initStorageConstants(appContext);

        try {
            File gameDir = getGameDir();
            File versionDir = new File(Tools.DIR_HOME_VERSION, VERSION_ID);
            if (!versionDir.exists()) versionDir.mkdirs();
            File versionJson = new File(versionDir, VERSION_ID + ".json");
            byte[] profileBytes = readAsset(appContext.getAssets(), "fxk/fabric-profile.json");
            writeBytes(versionJson, profileBytes);

            // One build only: "1.21.4 Minecraft | FXK Visuals Fabric"
            LauncherProfiles.load();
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
            LauncherPreferences.DEFAULT_PREF.edit()
                    .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, PROFILE_KEY)
                    .apply();

            // Default offline account "dmead"
            File accountDir = new File(Tools.DIR_ACCOUNT_NEW);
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
            String currentAccount = PojavProfile.getCurrentProfileName(appContext);
            if (!Tools.isValidString(currentAccount)
                    || !new File(accountDir, currentAccount + ".json").isFile()) {
                PojavProfile.setCurrentProfile(appContext, DEFAULT_ACCOUNT);
            }

            // PC launcher defaults
            SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
            SharedPreferences.Editor editor = prefs.edit();
            boolean changed = false;
            if (!prefs.contains("allocation")) {
                editor.putInt("allocation", DEFAULT_RAM_MB);
                changed = true;
            }
            if (!prefs.contains("resolutionRatio")) {
                editor.putInt("resolutionRatio", DEFAULT_RESOLUTION_PERCENT);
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
            LauncherPreferences.PREF_RAM_ALLOCATION = prefs.getInt("allocation", DEFAULT_RAM_MB);
            LauncherPreferences.PREF_SCALE_FACTOR = prefs.getInt("resolutionRatio", DEFAULT_RESOLUTION_PERCENT) / 100f;
            LauncherPreferences.PREF_AUTO_RENDERER = prefs.getBoolean("autoRenderer", true);
            LauncherPreferences.PREF_RENDERER = prefs.getString("renderer", "opengles2");
            LauncherPreferences.PREF_CUSTOM_JAVA_ARGS = prefs.getString("javaArgs", FxkOptimization.DEFAULT_JVM_ARGS);

            sBootstrapDone = true;
        } catch (Throwable throwable) {
            Log.e(TAG, "Bootstrap failed", throwable);
        }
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
        long bytes = getInstalledModsBytes();
        if (bytes <= 0) return "182.2 МБ";
        return String.format(Locale.ROOT, "%.1f МБ", bytes / 1048576f);
    }

    public static String getFooterStats() {
        return String.format(Locale.ROOT, "%s · Модов: %d из %d · %s",
                MINECRAFT_VERSION, Math.min(countInstalledMods(getGameDir()), getTotalModsCount()),
                getTotalModsCount(), formatBundleSize());
    }

    /** Starts (or joins) the background extraction of the bundled PC instance. */
    public static void ensureContentAsync(Context context, Listener listener) {
        if (listener != null) {
            synchronized (sListeners) {
                sListeners.add(listener);
            }
        }
        if (sReady) {
            sInstalledMods = countInstalledMods(getGameDir());
            sStatus = "Готово к запуску";
            if (listener != null) {
                listener.onContentState(true, sStatus, sInstalledMods, getTotalModsCount());
            }
            return;
        }
        if (sWorking) {
            if (listener != null) {
                listener.onContentState(false, sStatus, sInstalledMods, getTotalModsCount());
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
                status = "Ошибка распаковки: " + String.valueOf(throwable.getMessage());
            }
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
                for (Listener l : copy) l.onContentState(finalReady, finalStatus, installed, total);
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

        if (isBundleCurrent(gameDir, modsDir, disabledDir, marker)) {
            publishProgress("Готово к запуску", 100);
            return "Готово к запуску";
        }

        sReady = false;
        publishProgress("Подготовка сборки… 0%", 0);

        // Remove old Realme C35 mods and any duplicates from previous installations.
        File legacyManifest = new File(modsDir, LEGACY_MANIFEST);
        if (legacyManifest.exists()) legacyManifest.delete();
        cleanOldJars(modsDir);
        cleanOldJars(disabledDir);

        AssetManager assets = context.getAssets();
        List<String> files = new ArrayList<>();
        collectAssetFiles(assets, "fxk/content", "", files);
        Collections.sort(files);
        final long totalBytes = FXKVISUAL_SIZE + 43737138L;
        long doneBytes = 0;
        int lastPercent = -1;
        final int updateEvery = 512 * 1024;
        int sinceUpdate = 0;

        for (String rel : files) {
            File dest = new File(gameDir, rel);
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
                    publishProgress("Распаковка сборки… " + percent + "%", percent);
                }
            }
        }

        // FXKVisual is the biggest file: copy it last so the progress bar reaches 100% smoothly.
        File fxkVisual = new File(modsDir, FXKVISUAL_NAME);
        if (!(fxkVisual.isFile() && fxkVisual.length() == FXKVISUAL_SIZE)) {
            copyAsset(assets, "fxk/content/mods/" + FXKVISUAL_NAME, fxkVisual);
        }

        // Android compatibility: CWB only changes desktop window borders through GLFW/JNA and is
        // useless on Android. Keep the jar installed in mods-disabled so the build stays complete
        // (34/34) while preventing GLFW window-hook crashes.
        applyCompatibilityPatches(modsDir, disabledDir);

        writeBytes(marker, (BUNDLE_VERSION + "\n").getBytes(StandardCharsets.UTF_8));
        publishProgress("Готово к запуску", 100);
        return "Готово к запуску";
    }

    private static boolean isBundleCurrent(File gameDir, File modsDir, File disabledDir, File marker) {
        if (!marker.isFile()) return false;
        try {
            String content = new String(readBytes(marker), StandardCharsets.UTF_8).trim();
            if (!BUNDLE_VERSION.equals(content)) return false;
        } catch (IOException e) {
            return false;
        }
        File fxkVisual = new File(modsDir, FXKVISUAL_NAME);
        if (!(fxkVisual.isFile() && fxkVisual.length() == FXKVISUAL_SIZE)) return false;
        for (String name : BUNDLED_OTHER_MODS) {
            boolean present = new File(modsDir, name).isFile()
                    || new File(disabledDir, name + ".disabled").isFile();
            if (!present) return false;
        }
        return true;
    }

    private static void cleanOldJars(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            String lower = file.getName().toLowerCase(Locale.ROOT);
            if (lower.endsWith(".jar") || lower.endsWith(".jar.disabled") || lower.endsWith(".part")) {
                // Keep a valid copy of FXKVisual to avoid re-copying 147 MB during migration.
                if (file.getName().equals(FXKVISUAL_NAME) && file.length() == FXKVISUAL_SIZE) continue;
                file.delete();
            }
        }
    }

    private static void applyCompatibilityPatches(File modsDir, File disabledDir) throws IOException {
        if (!disabledDir.exists() && !disabledDir.mkdirs()) {
            throw new IOException("Не удалось создать папку mods-disabled");
        }
        File[] files = modsDir.listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                if (name.startsWith("cwb-") && name.endsWith(".jar")) {
                    File dest = new File(disabledDir, name + ".disabled");
                    if (dest.exists()) dest.delete();
                    if (!file.renameTo(dest)) {
                        writeBytes(dest, readBytes(file));
                        file.delete();
                    }
                }
            }
        }
        // Keep a per-file explanation inside the disabled folder.
        String note = "cwb (Cubes Without Borders) отключён на Android: мод меняет оконные границы "
                + "рабочего стола через GLFW/JNA, которых нет в мобильной среде.\n"
                + "Остальные 33 мода и FXKVisual работают в mods/.\n";
        writeBytes(new File(disabledDir, "README.txt"), note.getBytes(StandardCharsets.UTF_8));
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
            for (Listener l : copy) l.onContentState(false, status, installed, total);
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

    public static List<ModEntry> getModEntries() {
        List<ModEntry> entries = new ArrayList<>();
        File gameDir = getGameDir();
        File modsDir = new File(gameDir, "mods");
        File disabledDir = new File(gameDir, DISABLED_DIR);
        for (String name : getExpectedJarNames()) {
            boolean enabled = new File(modsDir, name).isFile();
            boolean disabled = new File(disabledDir, name + ".disabled").isFile();
            if (!enabled && !disabled) continue;
            String display = name.endsWith(".jar") ? name.substring(0, name.length() - 4) : name;
            entries.add(new ModEntry(name, display, enabled));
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
