package net.kdt.pojavlaunch.tasks;


import static net.kdt.pojavlaunch.Architecture.archAsString;
import static net.kdt.pojavlaunch.PojavApplication.sExecutorService;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.multirt.MultiRTUtils;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

public class AsyncAssetManager {

    /** SHA-256 of the old v1 default.json that shipped in previous builds. */
    private static final String OLD_DEFAULT_CTRL_SHA256 =
            "256a3dc3af4da55f76ca27d15668180df0ebe63e3348a952373cb2d800d284a8";
    /** SHA-256 of the 1.9 layout before the collapsible Skin Deep controls. */
    private static final String V2_DEFAULT_CTRL_SHA256 =
            "dd36817111353934707935003e7e84f246106d125905fed4ed56fd01a82795e3";

    private AsyncAssetManager(){}

    /**
     * Copies the built-in default control layout if missing and upgrades an unmodified copy
     * of the old built-in layout to the new default without touching customized layouts.
     */
    private static void unpackDefaultControlLayout(Context ctx) throws IOException {
        Tools.copyAssetFile(ctx, "default.json", Tools.CTRLMAP_PATH, false);
        File destination = new File(Tools.CTRLMAP_PATH, "default.json");
        if (!destination.isFile()) return;
        String currentHash = sha256Hex(destination);
        if (OLD_DEFAULT_CTRL_SHA256.equalsIgnoreCase(currentHash) || V2_DEFAULT_CTRL_SHA256.equalsIgnoreCase(currentHash)) {
            Tools.copyAssetFile(ctx, "default.json", Tools.CTRLMAP_PATH, true);
        }
    }

    private static String sha256Hex(File file) {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            byte[] hash = digest.digest();
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            Log.w("AsyncAssetManager", "Failed to hash " + file.getName(), e);
            return null;
        }
    }

    /**
     * Attempt to install the java 8 runtime, if necessary
     * @param am App context
     */
    public static void unpackRuntime(AssetManager am) {
        try {
            /* Check if JRE is included */
            String rt_version = null;
            String current_rt_version = MultiRTUtils.readInternalRuntimeVersion("Internal");
            try {
                rt_version = Tools.read(am.open("components/jre/version"));
            } catch (IOException e) {
                Log.e("JREAuto", "JRE was not included on this APK.", e);
            }
            String exactJREName = MultiRTUtils.getExactJreName(8);
            if(current_rt_version == null && exactJREName != null && !exactJREName.equals("Internal")/*this clause is for when the internal runtime is goofed*/) return;
            if(rt_version == null) return;
            if(rt_version.equals(current_rt_version)) return;

            // Install the runtime in an async manner, hope for the best
            String finalRt_version = rt_version;
            sExecutorService.execute(() -> {
                try {
                    MultiRTUtils.installRuntimeNamedBinpack(
                            am.open("components/jre/universal.tar.xz"),
                            am.open("components/jre/bin-" + archAsString(Tools.DEVICE_ARCHITECTURE) + ".tar.xz"),
                            "Internal", finalRt_version);
                    MultiRTUtils.postPrepare("Internal");
                } catch (Throwable e) {
                    Log.e("JREAuto", "Internal JRE unpack failed", e);
                }
            });
        } catch (Throwable e) {
            Log.e("JREAuto", "Internal JRE unpack setup failed", e);
        }
    }

    /** Unpack single files, with no regard to version tracking */
    public static void unpackSingleFiles(Context ctx){
        try {
            ProgressLayout.setProgress(ProgressLayout.EXTRACT_SINGLE_FILES, 0);
            sExecutorService.execute(() -> {
                try {
                    if (Tools.DIR_GAME_NEW != null) {
                        // Seed the same 1.21.4 options as FxkContent, whichever extraction runs first.
                        Tools.copyAssetFile(ctx, "fxk/content/options.txt", Tools.DIR_GAME_NEW, false);
                        Tools.copyAssetFile(ctx, "launcher_profiles.json", Tools.DIR_GAME_NEW, false);
                    }
                    if (Tools.CTRLMAP_PATH != null) {
                        unpackDefaultControlLayout(ctx);
                    }
                    if (Tools.DIR_DATA != null) {
                        Tools.copyAssetFile(ctx, "resolv.conf", Tools.DIR_DATA, false);
                    }
                } catch (Throwable e) {
                    Log.e("AsyncAssetManager", "Failed to unpack critical components !", e);
                } finally {
                    try {
                        ProgressLayout.clearProgress(ProgressLayout.EXTRACT_SINGLE_FILES);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable e) {
            Log.e("AsyncAssetManager", "Failed to schedule single file unpack", e);
        }
    }

    public static void unpackComponents(Context ctx){
        try {
            ProgressLayout.setProgress(ProgressLayout.EXTRACT_COMPONENTS, 0);
            sExecutorService.execute(() -> {
                try {
                    unpackComponent(ctx, "caciocavallo", false);
                    unpackComponent(ctx, "caciocavallo17", false);
                    // Since the Java module system doesn't allow multiple JARs to declare the same module,
                    // we repack them to a single file here
                    unpackComponent(ctx, "lwjgl3", false);
                    unpackComponent(ctx, "security", true);
                    unpackComponent(ctx, "arc_dns_injector", true);
                    unpackComponent(ctx, "forge_installer", true);
                } catch (Throwable e) {
                    Log.e("AsyncAssetManager", "Failed o unpack components !", e);
                } finally {
                    try {
                        ProgressLayout.clearProgress(ProgressLayout.EXTRACT_COMPONENTS);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable e) {
            Log.e("AsyncAssetManager", "Failed to schedule component unpack", e);
        }
    }

    private static void unpackComponent(Context ctx, String component, boolean privateDirectory) throws IOException {
        AssetManager am = ctx.getAssets();
        String rootDir = privateDirectory ? Tools.DIR_DATA : Tools.DIR_GAME_HOME;
        if (rootDir == null) return;

        File versionFile = new File(rootDir + "/" + component + "/version");
        InputStream is = am.open("components/" + component + "/version");
        try {
            if(!versionFile.exists()) {
                if (versionFile.getParentFile().exists() && versionFile.getParentFile().isDirectory()) {
                    FileUtils.deleteDirectory(versionFile.getParentFile());
                }
                versionFile.getParentFile().mkdirs();

                Log.i("UnpackPrep", component + ": Pack was installed manually, or does not exist, unpacking new...");
                extractComponent(ctx, am, component, rootDir);
            } else {
                FileInputStream fis = new FileInputStream(versionFile);
                try {
                    String release1 = Tools.read(is);
                    String release2 = Tools.read(fis);
                    if (!release1.equals(release2)) {
                        is.close();
                        if (versionFile.getParentFile().exists() && versionFile.getParentFile().isDirectory()) {
                            FileUtils.deleteDirectory(versionFile.getParentFile());
                        }
                        versionFile.getParentFile().mkdirs();

                        extractComponent(ctx, am, component, rootDir);
                    } else {
                        Log.i("UnpackPrep", component + ": Pack is up-to-date with the launcher, continuing...");
                    }
                } finally {
                    try {
                        fis.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } finally {
            try {
                is.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void extractComponent(Context ctx, AssetManager am, String component, String rootDir) throws IOException {
        String[] fileList = am.list("components/" + component);
        if (fileList == null) return;
        for (String fileName : fileList) {
            if (fileName == null || fileName.isEmpty()) continue;
            Tools.copyAssetFile(ctx, "components/" + component + "/" + fileName, rootDir + "/" + component, true);
        }
    }
}
