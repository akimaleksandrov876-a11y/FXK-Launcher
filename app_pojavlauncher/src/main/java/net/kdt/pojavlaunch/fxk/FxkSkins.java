package net.kdt.pojavlaunch.fxk;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Log;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Skin installer for the FXK build: local PNG skins and ely.by skins are stored in
 * CustomSkinLoader/LocalSkin/skins/&lt;username&gt;.png. LocalSkin is moved to the top of the
 * CustomSkinLoader load list so the installed skin always wins over Ely.by/Mojang skins.
 */
public final class FxkSkins {
    private static final String TAG = "FxkSkins";
    private static final String USER_AGENT = "FXK-Launcher/1.0 (Android; skin installer)";
    private static final int MAX_SKIN_BYTES = 8 * 1024 * 1024;

    public interface Callback {
        void onFinished(String message, boolean success);
    }

    private FxkSkins() {
    }

    public static File getSkinsDir() {
        return new File(FxkContent.getGameDir(), "CustomSkinLoader/LocalSkin/skins");
    }

    public static File getCapesDir() {
        return new File(FxkContent.getGameDir(), "CustomSkinLoader/LocalSkin/capes");
    }

    public static String getCurrentUsername(Context context) {
        try {
            net.kdt.pojavlaunch.value.MinecraftAccount account =
                    net.kdt.pojavlaunch.PojavProfile.getCurrentProfileContent(context, null);
            if (account != null && Tools.isValidString(account.username)) return account.username;
        } catch (Throwable ignored) {
        }
        return FxkContent.getCurrentAccountName(context);
    }

    public static File getSkinFile(Context context) {
        return new File(getSkinsDir(), sanitizeName(getCurrentUsername(context)) + ".png");
    }

    public static boolean hasLocalSkin(Context context) {
        File file = getSkinFile(context);
        return file.isFile() && file.length() > 0;
    }

    public static boolean deleteLocalSkin(Context context) {
        File file = getSkinFile(context);
        return !file.exists() || file.delete();
    }

    private static String sanitizeName(String name) {
        if (name == null) return "player";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '_' || c == '-') builder.append(c);
        }
        return builder.length() == 0 ? "player" : builder.toString();
    }

    /** Validates PNG skins (64x64, 64x32 and HD multiples). */
    private static void validateSkin(byte[] data) throws IOException {
        if (data == null || data.length < 64) throw new IOException("Файл слишком маленький");
        if (!(data[0] == (byte) 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47
                && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A)) {
            throw new IOException("Файл не является PNG");
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, options);
        int width = options.outWidth;
        int height = options.outHeight;
        if (width < 64 || height < 32) throw new IOException("Неверный размер PNG: " + width + "×" + height);
        if (width > 4096 || height > 4096) throw new IOException("Слишком большое изображение");
        if (width % 64 != 0) throw new IOException("Ширина должна быть кратна 64 px");
        if (!(height == width || height * 2 == width)) {
            throw new IOException("Нужен формат 64×64 или 64×32 (получено " + width + "×" + height + ")");
        }
    }

    private static void writeAtomically(File dest, byte[] data) throws IOException {
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Не удалось создать папку " + parent.getAbsolutePath());
        }
        File temp = new File(parent, dest.getName() + ".part");
        try (OutputStream out = new FileOutputStream(temp)) {
            out.write(data);
        }
        if (dest.exists() && !dest.delete()) {
            // Try to overwrite directly below.
        }
        if (!temp.renameTo(dest)) {
            try (OutputStream out = new FileOutputStream(dest)) {
                out.write(data);
            }
            temp.delete();
        }
        if (!(dest.isFile() && dest.length() > 0)) throw new IOException("Не удалось сохранить скин");
    }

    public static void installFromPngAsync(Context context, Uri uri, Callback callback) {
        final Context appContext = context.getApplicationContext();
        Thread thread = new Thread(() -> {
            String message;
            boolean success = false;
            try {
                if (uri == null) throw new IOException("Файл не выбран");
                byte[] data;
                try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("Не удалось открыть файл");
                    data = readLimited(in);
                }
                validateSkin(data);
                File dest = getSkinFile(appContext);
                writeAtomically(dest, data);
                FxkSkins.ensureConfig(FxkContent.getGameDir());
                message = appContext.getString(R.string.fxk_skins_installed, dest.getName());
                success = true;
            } catch (Throwable throwable) {
                Log.w(TAG, "PNG skin install failed", throwable);
                message = appContext.getString(R.string.fxk_skins_error, String.valueOf(throwable.getMessage()));
            }
            final String finalMessage = message;
            final boolean finalSuccess = success;
            Tools.runOnUiThread(() -> {
                if (callback != null) {
                    try {
                        callback.onFinished(finalMessage, finalSuccess);
                    } catch (Throwable t) {
                        Log.w(TAG, "Skin callback failed", t);
                    }
                }
            });
        }, "FXK-SkinPng");
        thread.start();
    }

    public static void installFromElyByAsync(Context context, String nickname, Callback callback) {
        final Context appContext = context.getApplicationContext();
        final String nick = nickname == null ? "" : nickname.trim();
        Thread thread = new Thread(() -> {
            String message;
            boolean success = false;
            try {
                if (nick.isEmpty()) throw new IOException(appContext.getString(R.string.fxk_skins_elyby_empty));
                if (!nick.matches("[A-Za-z0-9_]{1,16}")) {
                    throw new IOException(appContext.getString(R.string.fxk_skins_invalid_nick));
                }
                String encoded = URLEncoder.encode(nick, StandardCharsets.UTF_8.name()).replace("+", "%20");
                byte[] data = downloadElyBySkin(appContext, encoded, nick);
                validateSkin(data);
                File dest = getSkinFile(appContext);
                writeAtomically(dest, data);
                FxkSkins.ensureConfig(FxkContent.getGameDir());
                message = appContext.getString(R.string.fxk_skins_installed, nick + " (Ely.by)");
                success = true;
            } catch (Throwable throwable) {
                Log.w(TAG, "Ely.by skin install failed", throwable);
                message = appContext.getString(R.string.fxk_skins_error, String.valueOf(throwable.getMessage()));
            }
            final String finalMessage = message;
            final boolean finalSuccess = success;
            Tools.runOnUiThread(() -> {
                if (callback != null) {
                    try {
                        callback.onFinished(finalMessage, finalSuccess);
                    } catch (Throwable t) {
                        Log.w(TAG, "Skin callback failed", t);
                    }
                }
            });
        }, "FXK-SkinElyBy");
        thread.start();
    }

    private static byte[] downloadElyBySkin(Context context, String encodedNick, String nick) throws IOException {
        String[] urls = new String[]{
                "https://skinsystem.ely.by/skins/" + encodedNick + ".png",
                "http://skinsystem.ely.by/skins/" + encodedNick + ".png"
        };
        IOException lastError = null;
        for (String url : urls) {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            try {
                connection.setRequestMethod("GET");
                connection.setRequestProperty("User-Agent", USER_AGENT);
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setInstanceFollowRedirects(true);
                int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    throw new java.io.FileNotFoundException(
                            context.getString(R.string.fxk_skins_not_found_elyby, nick));
                }
                if (code != HttpURLConnection.HTTP_OK) throw new IOException("Ely.by HTTP " + code);
                try (InputStream in = connection.getInputStream()) {
                    return readLimited(in);
                }
            } catch (java.io.FileNotFoundException e) {
                throw e;
            } catch (IOException e) {
                lastError = e;
            } finally {
                connection.disconnect();
            }
        }
        throw lastError != null ? lastError : new IOException("Ely.by download failed");
    }

    private static byte[] readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (out.size() + read > MAX_SKIN_BYTES) throw new IOException("Файл слишком большой");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    /** Moves LocalSkin to the top of the CustomSkinLoader load list. */
    public static void ensureConfig(File gameDir) {
        if (gameDir == null) return;
        try {
            File dir = new File(gameDir, "CustomSkinLoader");
            if (!dir.exists()) dir.mkdirs();
            File skinsDir = new File(dir, "LocalSkin/skins");
            if (!skinsDir.exists()) skinsDir.mkdirs();
            File capesDir = new File(dir, "LocalSkin/capes");
            if (!capesDir.exists()) capesDir.mkdirs();

            File config = new File(dir, "CustomSkinLoader.json");
            JSONObject root = null;
            if (config.isFile()) {
                try {
                    root = new JSONObject(readText(config));
                } catch (Throwable ignored) {
                    root = null;
                }
            }
            if (root == null) root = new JSONObject();

            JSONArray oldList = root.optJSONArray("loadlist");
            JSONObject local = null;
            JSONArray others = new JSONArray();
            if (oldList != null) {
                for (int i = 0; i < oldList.length(); i++) {
                    JSONObject item = oldList.optJSONObject(i);
                    if (item == null) continue;
                    if ("LocalSkin".equals(item.optString("name", "")) && local == null) {
                        local = item;
                    } else {
                        others.put(item);
                    }
                }
            }
            if (local == null) {
                local = new JSONObject();
                local.put("name", "LocalSkin");
                local.put("type", "Legacy");
            }
            local.put("checkPNG", false);
            local.put("skin", "LocalSkin/skins/{USERNAME}.png");
            local.put("model", "auto");
            local.put("cape", "LocalSkin/capes/{USERNAME}.png");
            local.put("elytra", "LocalSkin/elytras/{USERNAME}.png");

            JSONArray newList = new JSONArray();
            newList.put(local);
            for (int i = 0; i < others.length(); i++) newList.put(others.get(i));
            root.put("loadlist", newList);
            if (!root.has("version")) root.put("version", "14.28");
            if (!root.has("buildNumber")) root.put("buildNumber", 38);
            if (!root.has("enableDynamicSkull")) root.put("enableDynamicSkull", true);
            if (!root.has("enableTransparentSkin")) root.put("enableTransparentSkin", true);
            if (!root.has("forceLoadAllTextures")) root.put("forceLoadAllTextures", true);
            if (!root.has("enableCape")) root.put("enableCape", true);
            root.put("enableLocalProfileCache", false);
            writeText(config, root.toString(2));
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to patch CustomSkinLoader config", throwable);
        }
    }

    private static String readText(File file) throws IOException {
        try (InputStream in = new java.io.FileInputStream(file)) {
            return new String(readLimited(in), StandardCharsets.UTF_8);
        }
    }

    private static void writeText(File file, String text) throws IOException {
        writeAtomically(file, text.getBytes(StandardCharsets.UTF_8));
    }
}
