package net.kdt.pojavlaunch.fxk;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import net.kdt.pojavlaunch.Tools;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Crash report discovery and sharing helpers for the FXK launcher.
 * The crash handler in {@code PojavApplication} writes {@code latestcrash.txt} to the app data
 * directory and, when storage is available, to the game home directory.
 */
public final class FxkDiagnostics {
    public static final String CRASH_FILE_NAME = "latestcrash.txt";
    private static final int MAX_LOG_CHARS = 200 * 1024;

    private FxkDiagnostics() {
    }

    /** Returns the newest non-empty latestcrash.txt from all known locations, or null. */
    public static File getLatestCrashFile(Context context) {
        List<File> candidates = new ArrayList<>();
        try {
            if (Tools.DIR_GAME_HOME != null) {
                candidates.add(new File(Tools.DIR_GAME_HOME, CRASH_FILE_NAME));
                candidates.add(new File(Tools.DIR_GAME_HOME, ".minecraft/" + CRASH_FILE_NAME));
            }
            if (Tools.DIR_DATA != null) {
                candidates.add(new File(Tools.DIR_DATA, CRASH_FILE_NAME));
                candidates.add(new File(Tools.DIR_DATA, "files/" + CRASH_FILE_NAME));
            }
            if (context != null) {
                try {
                    candidates.add(new File(context.getFilesDir(), CRASH_FILE_NAME));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        File best = null;
        for (File file : candidates) {
            try {
                if (file.isFile() && file.length() > 0) {
                    if (best == null || file.lastModified() > best.lastModified()) best = file;
                }
            } catch (Throwable ignored) {
            }
        }
        return best;
    }

    /** Reads a crash report, truncated to a safe size for dialogs and sharing. */
    public static String readCrashLog(File file, int maxChars) {
        if (file == null || !file.isFile()) return "";
        int limit = maxChars > 0 ? Math.min(maxChars, MAX_LOG_CHARS) : MAX_LOG_CHARS;
        try (InputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() >= limit) break;
            }
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
            if (text.length() > limit) text = text.substring(0, limit) + "\n…";
            return text;
        } catch (Throwable throwable) {
            return "Не удалось прочитать crash-лог: " + throwable.getMessage();
        }
    }

    /** Opens the Android share sheet with the crash report text. */
    public static boolean shareText(Context context, String title, String text) {
        if (context == null) return false;
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_SUBJECT, title);
            intent.putExtra(Intent.EXTRA_TEXT, text == null ? "" : text);
            Intent chooser = Intent.createChooser(intent, title);
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Opens the folder that holds the crash report (or the game directory as a fallback). */
    public static void openCrashFolder(Context context, File crashFile) {
        if (context == null) return;
        try {
            File target = crashFile != null ? crashFile.getParentFile() : null;
            if (target == null && Tools.DIR_GAME_HOME != null) target = new File(Tools.DIR_GAME_HOME);
            if (target == null) return;
            if (!target.exists()) target.mkdirs();
            Tools.openPath(context, target, false);
        } catch (Throwable ignored) {
        }
    }

    /** Opens a URL in the browser. */
    public static void openUrl(Context context, String url) {
        if (context == null || url == null || url.trim().isEmpty()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }
}
