package net.kdt.pojavlaunch.fxk;

import android.content.Context;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.MCOptionUtils;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Central place for FXK Launcher defaults, the single 1.21.4 Fabric build and renderer choice.
 * Kept in a separate package so upstream PojavLauncher code stays easy to update.
 */
public final class FxkOptimization {
    public static final int PC_RAM_MB = FxkContent.DEFAULT_RAM_MB;
    public static final int PC_RESOLUTION_PERCENT = FxkContent.DEFAULT_RESOLUTION_PERCENT;

    /**
     * Safe G1GC tuning for Java 8/17/21 on ARM64 mobile CPUs.
     * The flags avoid experimental options so the same profile works with every bundled runtime.
     */
    public static final String[] DEFAULT_JVM_FLAGS = new String[]{
            "-XX:+UseG1GC",
            "-XX:MaxGCPauseMillis=40",
            "-XX:G1HeapRegionSize=8M",
            "-XX:G1ReservePercent=20",
            "-XX:ParallelGCThreads=4",
            "-XX:ConcGCThreads=2",
            "-XX:+UseStringDeduplication",
            "-XX:+DisableExplicitGC",
            "-Dfml.ignoreInvalidMinecraftCertificates=true"
    };

    public static final String DEFAULT_JVM_ARGS = joinFlags(DEFAULT_JVM_FLAGS);

    private static final Pattern MC_VERSION_PATTERN = Pattern.compile("(\\d+\\.\\d+(?:\\.\\d+)?)");
    private static final Pattern LOADER_PREFIX_PATTERN =
            Pattern.compile("(?:fabric|quilt)-loader-[^-]+-", Pattern.CASE_INSENSITIVE);
    private static final Pattern SNAPSHOT_PATTERN =
            Pattern.compile("(?<![a-z0-9])(\\d{2})w(\\d{2})[a-z](?![a-z0-9])");

    private FxkOptimization() {
    }

    private static String joinFlags(String[] flags) {
        StringBuilder builder = new StringBuilder();
        for (String flag : flags) {
            if (builder.length() > 0) builder.append(' ');
            builder.append(flag);
        }
        return builder.toString();
    }

    public static List<String> getDefaultJvmFlags() {
        return new ArrayList<>(Arrays.asList(DEFAULT_JVM_FLAGS));
    }

    /** Applies the PC FXK Visuals preset: 6 GB RAM, 100% resolution, auto renderer, G1GC. */
    public static void applyPcPreset(Context context) {
        LauncherPreferences.DEFAULT_PREF.edit()
                .putString("renderer", "opengles2")
                .putBoolean("autoRenderer", true)
                .putInt("allocation", PC_RAM_MB)
                .putInt("resolutionRatio", PC_RESOLUTION_PERCENT)
                .putString("javaArgs", DEFAULT_JVM_ARGS)
                .apply();
        LauncherPreferences.loadPreferences(context);
        // Do not overwrite the bundled PC options.txt when it already exists.
        applyDefaultGraphicsIfNeeded(getCurrentGameDir());
    }

    /**
     * Applies the lightweight FXK graphics defaults only when the profile has no options.txt yet
     * (brand-new game directory). Existing player settings are never overwritten on launch.
     */
    public static void applyDefaultGraphicsIfNeeded(File gameDir) {
        if (gameDir == null) return;
        File optionsFile = new File(gameDir, "options.txt");
        if (optionsFile.exists() && optionsFile.length() > 0) return;
        applyGraphicsOptions(gameDir);
    }

    /** Writes lightweight graphics options into the selected profile's options.txt. */
    public static void applyGraphicsOptions(File gameDir) {
        if (gameDir == null) return;
        if (!gameDir.exists()) gameDir.mkdirs();
        MCOptionUtils.load(gameDir.getAbsolutePath());
        MCOptionUtils.set("graphicsMode", "0");            // 1.19+: Fast
        MCOptionUtils.set("fancyGraphics", "false");       // 1.18 and older: Fast
        MCOptionUtils.set("renderDistance", "6");
        MCOptionUtils.set("simulationDistance", "5");      // 1.18+
        MCOptionUtils.set("entityDistanceScaling", "0.5"); // 1.16+
        MCOptionUtils.set("particles", "2");               // Minimal
        MCOptionUtils.set("renderClouds", "false");        // 1.13+
        MCOptionUtils.set("clouds", "false");              // 1.12 and older
        MCOptionUtils.set("entityShadows", "false");
        MCOptionUtils.set("ao", "false");                  // Smooth lighting off
        MCOptionUtils.set("biomeBlendRadius", "0");
        MCOptionUtils.set("mipmapLevels", "0");
        MCOptionUtils.set("maxFps", "60");
        MCOptionUtils.set("enableVsync", "false");
        MCOptionUtils.set("pauseOnLostFocus", "false");
        MCOptionUtils.save();
    }

    /** Returns the game directory of the currently selected launcher profile. */
    public static File getCurrentGameDir() {
        try {
            LauncherProfiles.load();
            String currentProfile = LauncherPreferences.DEFAULT_PREF.getString(
                    LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
            if (LauncherProfiles.mainProfileJson != null
                    && LauncherProfiles.mainProfileJson.profiles != null
                    && Tools.isValidString(currentProfile)) {
                MinecraftProfile profile = LauncherProfiles.mainProfileJson.profiles.get(currentProfile);
                if (profile != null) return Tools.getGameDirPath(profile);
            }
        } catch (Throwable ignored) {
            // Fall back to the default game directory below
        }
        return new File(Tools.DIR_GAME_NEW);
    }

    public static String getSelectedVersionId() {
        try {
            LauncherProfiles.load();
            MinecraftProfile profile = LauncherProfiles.getCurrentProfile();
            if (profile != null && Tools.isValidString(profile.lastVersionId)) return profile.lastVersionId;
        } catch (Throwable ignored) {
            // No profiles yet
        }
        return "";
    }

    /**
     * Chooses the renderer for a launch.
     * Priority: explicit profile override -> manual preference (if auto is off) -> automatic
     * version-aware choice. Zink is never selected automatically because it is unstable on Mali-G57.
     */
    public static String resolveRenderer(Context context, String versionId, MinecraftProfile profile) {
        try {
            if (profile != null && Tools.isValidString(profile.pojavRendererName)
                    && Tools.checkRendererCompatible(context, profile.pojavRendererName)) {
                return profile.pojavRendererName;
            }
            if (!LauncherPreferences.PREF_AUTO_RENDERER
                    && Tools.checkRendererCompatible(context, LauncherPreferences.PREF_RENDERER)) {
                return LauncherPreferences.PREF_RENDERER;
            }
        } catch (Throwable ignored) {
            // Fall through to the automatic choice below
        }
        return chooseAutomaticRenderer(context, versionId);
    }

    public static String chooseAutomaticRenderer(Context context, String versionId) {
        try {
            Tools.RenderersList renderers = Tools.getCompatibleRenderers(context);
            if (renderers != null && renderers.rendererIds != null) {
                if (isModernVersion(versionId) && renderers.rendererIds.contains("opengles3_ltw")) {
                    return "opengles3_ltw";
                }
                if (renderers.rendererIds.contains("opengles2")) return "opengles2";
                for (String id : renderers.rendererIds) {
                    if (id != null && !id.contains("zink")) return id;
                }
                if (!renderers.rendererIds.isEmpty() && renderers.rendererIds.get(0) != null) {
                    return renderers.rendererIds.get(0);
                }
            }
        } catch (Throwable ignored) {
            // Fall back to the safe default renderer
        }
        return "opengles2";
    }

    /** Minecraft 1.17+ (and modern snapshots) can use LTW/ANGLE; older versions use GL4ES. */
    public static boolean isModernVersion(String versionId) {
        if (versionId == null) return false;
        String lower = versionId.toLowerCase(Locale.ROOT);
        // Fabric/Quilt snapshots look like fabric-loader-0.16.10-24w14a
        Matcher snapshot = SNAPSHOT_PATTERN.matcher(lower);
        if (snapshot.find()) {
            try {
                int year = Integer.parseInt(snapshot.group(1));
                int week = Integer.parseInt(snapshot.group(2));
                if (year >= 22) return true;
                if (year == 21) return true;
                // 1.17 snapshots started at 20w45a
                return year == 20 && week >= 45;
            } catch (NumberFormatException ignored) {
                return true;
            }
        }
        int[] version = extractVersionNumbers(versionId);
        if (version == null) return false;
        if (version[0] != 1) return version[0] > 1;
        return version[1] >= 17;
    }

    /**
     * Extracts major/minor/patch from strings like 1.20.1-forge-47.2.0 or
     * fabric-loader-0.16.10-1.21.1. A real Minecraft version (1.x) is preferred over
     * loader/build numbers, so the Fabric loader version never hides the game version.
     */
    public static int[] extractVersionNumbers(String text) {
        if (text == null) return null;
        String searchText = LOADER_PREFIX_PATTERN.matcher(text).replaceFirst("");
        Matcher matcher = MC_VERSION_PATTERN.matcher(searchText);
        int[] first = null;
        while (matcher.find()) {
            String[] parts = matcher.group(1).split("\\.");
            int[] candidate = new int[]{0, 0, 0};
            boolean parsed = true;
            for (int i = 0; i < parts.length && i < 3; i++) {
                try {
                    candidate[i] = Integer.parseInt(parts[i]);
                } catch (NumberFormatException ignored) {
                    parsed = false;
                    break;
                }
            }
            if (!parsed) continue;
            // Minecraft-style versions (1.7 .. 1.99) win over loader/build numbers
            if (candidate[0] == 1 && candidate[1] >= 7 && candidate[1] < 100) return candidate;
            if (first == null) first = candidate;
        }
        return first;
    }

    public static String getRendererDisplayName(String rendererId) {
        if ("opengles3_ltw".equals(rendererId)) return "LTW / ANGLE (GLES 3)";
        if ("opengles2".equals(rendererId)) return "GL4ES 1.1.4";
        if ("opengles2_5".equals(rendererId)) return "GL4ES 1.1.4 (GLES 2.5)";
        if ("opengles3".equals(rendererId)) return "GL4ES 1.1.4 (GLES 3)";
        if ("vulkan_zink".equals(rendererId)) return "Zink (Vulkan)";
        return rendererId == null ? "GL4ES 1.1.4" : rendererId;
    }
}
