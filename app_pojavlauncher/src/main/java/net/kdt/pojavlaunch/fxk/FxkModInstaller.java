package net.kdt.pojavlaunch.fxk;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.DependentLibrary;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Installs lightweight optimization mods from Modrinth into <gameDir>/mods.
 * Fabric: Sodium, Lithium, FerriteCore, EntityCulling, ImmediatelyFast.
 * Forge/NeoForge: Embeddium, Radium (Lithium port), FerriteCore, EntityCulling, ImmediatelyFast.
 */
public final class FxkModInstaller {
    public interface Callback {
        void onFinished(String message, boolean success);
    }

    public static final class Target {
        public final String mcVersion;
        public final String loader;

        public Target(String mcVersion, String loader) {
            this.mcVersion = mcVersion;
            this.loader = loader;
        }

        public String displayName() {
            return loader + " " + mcVersion;
        }
    }

    private static final String USER_AGENT = "FXK-Launcher/1.0 (Android; Realme C35 Max FPS; Modrinth installer)";
    private static final String API_BASE = "https://api.modrinth.com/v2/project/";
    /** Tracks which jar belongs to which Modrinth slug so old versions can be replaced cleanly. */
    private static final String MANIFEST_FILE = ".fxk-mods.txt";
    private static final String[] FABRIC_MODS = {
            "sodium", "lithium", "ferrite-core", "entityculling", "immediatelyfast"
    };
    private static final String[] FORGE_MODS = {
            "embeddium", "radium", "ferrite-core", "entityculling", "immediatelyfast"
    };
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private static final Pattern FABRIC_PATTERN = Pattern.compile("fabric-loader-[^-]+-(.+)");
    private static final Pattern QUILT_PATTERN = Pattern.compile("quilt-loader-[^-]+-(.+)");
    private static final Pattern FORGE_SUFFIX_PATTERN = Pattern.compile("(.+)-forge-.+");
    private static final Pattern FORGE_PREFIX_PATTERN = Pattern.compile("forge-(\\d+\\.\\d+(?:\\.\\d+)?)-.+");
    private static final Pattern NEOFORGE_SUFFIX_PATTERN = Pattern.compile("(.+)-neoforge-.+");
    private static final Pattern NEOFORGE_PREFIX_PATTERN = Pattern.compile("neoforge-(\\d+)\\.(\\d+)(?:\\..*)?");

    private FxkModInstaller() {
    }

    /**
     * Maps a Pojav profile version id (Fabric/Quilt/Forge/NeoForge) to a Modrinth loader + MC version.
     * Returns null for vanilla profiles because they cannot load mods without a mod loader.
     */
    public static Target resolveTarget(String versionId) {
        if (!Tools.isValidString(versionId)) return null;
        String lower = versionId.toLowerCase(Locale.ROOT).trim();
        // Plain vanilla release / snapshot IDs cannot load mods; skip the metadata lookup
        if (lower.matches("\\d+\\.\\d+(?:\\.\\d+)?") || lower.matches("\\d{2}w\\d{2}[a-z]")) return null;
        Matcher matcher;

        if ((matcher = FABRIC_PATTERN.matcher(lower)).find()) {
            return new Target(matcher.group(1), "fabric");
        }
        if ((matcher = QUILT_PATTERN.matcher(lower)).find()) {
            return new Target(matcher.group(1), "fabric");
        }
        if ((matcher = FORGE_SUFFIX_PATTERN.matcher(lower)).find()) {
            return new Target(matcher.group(1), "forge");
        }
        if ((matcher = FORGE_PREFIX_PATTERN.matcher(lower)).find()) {
            return new Target(matcher.group(1), "forge");
        }
        if ((matcher = NEOFORGE_SUFFIX_PATTERN.matcher(lower)).find()) {
            return new Target(matcher.group(1), "neoforge");
        }
        if ((matcher = NEOFORGE_PREFIX_PATTERN.matcher(lower)).find()) {
            String mc = inferNeoForgeMinecraftVersion(matcher.group(1), matcher.group(2));
            if (mc != null) return new Target(mc, "neoforge");
        }

        // Fallback: inspect the local version JSON metadata for non-standard loader names
        try {
            JMinecraftVersionList.Version info = Tools.getVersionInfo(versionId, true);
            if (info != null) {
                StringBuilder meta = new StringBuilder(lower);
                if (info.id != null) meta.append(' ').append(info.id.toLowerCase(Locale.ROOT));
                if (info.inheritsFrom != null) meta.append(' ').append(info.inheritsFrom.toLowerCase(Locale.ROOT));
                if (info.libraries != null) {
                    for (DependentLibrary library : info.libraries) {
                        if (library != null && library.name != null) {
                            meta.append(' ').append(library.name.toLowerCase(Locale.ROOT));
                        }
                    }
                }
                String metadata = meta.toString();
                String mc = extractMinecraftVersion(info.inheritsFrom != null ? info.inheritsFrom : versionId);
                if (mc == null) mc = extractMinecraftVersion(metadata);
                if (mc != null) {
                    if (metadata.contains("fabric-loader") || metadata.contains("fabricmc")) {
                        return new Target(mc, "fabric");
                    }
                    if (metadata.contains("neoforge")) return new Target(mc, "neoforge");
                    if (metadata.contains("forge")) return new Target(mc, "forge");
                }
            }
        } catch (Throwable ignored) {
            // Vanilla or unreadable version metadata
        }
        return null;
    }

    private static String extractMinecraftVersion(String text) {
        if (text == null) return null;
        int[] numbers = FxkOptimization.extractVersionNumbers(text);
        if (numbers == null) return null;
        return numbers[2] > 0 ? numbers[0] + "." + numbers[1] + "." + numbers[2]
                : numbers[0] + "." + numbers[1];
    }

    private static String inferNeoForgeMinecraftVersion(String majorText, String minorText) {
        try {
            int major = Integer.parseInt(majorText);
            int minor = Integer.parseInt(minorText);
            if (major == 21) return minor == 0 ? "1.21" : "1.21." + minor;
            if (major == 20) {
                if (minor == 2) return "1.20.2";
                if (minor == 4) return "1.20.4";
                if (minor == 6) return "1.20.6";
            }
        } catch (NumberFormatException ignored) {
            // Unknown version scheme
        }
        return null;
    }

    public static void installAsync(File gameDir, Target target, Callback callback) {
        if (!RUNNING.compareAndSet(false, true)) {
            callback.onFinished("Установка модов уже выполняется, подождите…", false);
            return;
        }
        Thread thread = new Thread(() -> {
            String message;
            boolean success = false;
            try {
                message = install(gameDir, target);
                success = true;
            } catch (Throwable throwable) {
                message = "Ошибка установки модов: " + String.valueOf(throwable.getMessage());
            } finally {
                RUNNING.set(false);
            }
            final String finalMessage = message;
            final boolean finalSuccess = success;
            Tools.runOnUiThread(() -> callback.onFinished(finalMessage, finalSuccess));
        }, "FXK-ModInstaller");
        thread.start();
    }

    private static String install(File gameDir, Target target) throws Exception {
        File modsDir = new File(gameDir, "mods");
        if (!modsDir.exists() && !modsDir.mkdirs()) {
            throw new IOException("Не удалось создать папку mods");
        }

        String[] mods = "fabric".equals(target.loader) ? FABRIC_MODS : FORGE_MODS;
        Map<String, String> manifest = loadManifest(modsDir);
        List<String> alreadyInstalled = new ArrayList<>();
        List<String> unavailable = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        int downloaded = 0;

        for (String slug : mods) {
            try {
                ModFile modFile = findLatestFile(slug, target);
                if (modFile == null) {
                    unavailable.add(slug);
                    continue;
                }
                File trackedFile = manifest.containsKey(slug)
                        ? new File(modsDir, manifest.get(slug)) : null;
                if (trackedFile != null && trackedFile.isFile() && trackedFile.length() > 0) {
                    alreadyInstalled.add(trackedFile.getName());
                    continue;
                }
                // The mod may already be present without a manifest entry (manual install or old build)
                File existing = findInstalledBySlug(modsDir, slug);
                if (existing != null) {
                    manifest.put(slug, existing.getName());
                    saveManifest(modsDir, manifest);
                    alreadyInstalled.add(existing.getName());
                    continue;
                }
                File destination = new File(modsDir, modFile.fileName);
                if (trackedFile != null && trackedFile.exists()) trackedFile.delete();
                downloadFile(modFile.downloadUrl, destination);
                manifest.put(slug, modFile.fileName);
                saveManifest(modsDir, manifest);
                downloaded++;
            } catch (Throwable throwable) {
                failed.add(slug + " (" + String.valueOf(throwable.getMessage()) + ")");
            }
        }

        StringBuilder result = new StringBuilder();
        result.append("Моды для ").append(target.displayName()).append(": загружено ")
                .append(downloaded).append(", уже были ").append(alreadyInstalled.size());
        if (!unavailable.isEmpty()) {
            result.append(". Нет для этой версии: ").append(join(unavailable));
        }
        if (!failed.isEmpty()) {
            result.append(". Ошибки: ").append(join(failed));
        }
        result.append(". Перезапустите игру.");
        return result.toString();
    }

    private static final class ModFile {
        final String fileName;
        final String downloadUrl;

        ModFile(String fileName, String downloadUrl) {
            this.fileName = fileName;
            this.downloadUrl = downloadUrl;
        }
    }

    private static Map<String, String> loadManifest(File modsDir) {
        Map<String, String> manifest = new LinkedHashMap<>();
        File manifestFile = new File(modsDir, MANIFEST_FILE);
        if (!manifestFile.isFile()) return manifest;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(manifestFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int separator = line.indexOf('=');
                if (separator <= 0) continue;
                String slug = line.substring(0, separator).trim().toLowerCase(Locale.ROOT);
                String fileName = sanitizeFileName(line.substring(separator + 1).trim());
                if (!slug.isEmpty() && !fileName.isEmpty()) manifest.put(slug, fileName);
            }
        } catch (IOException ignored) {
            // Broken manifest: fall back to scanning the mods folder
        }
        return manifest;
    }

    private static void saveManifest(File modsDir, Map<String, String> manifest) {
        File manifestFile = new File(modsDir, MANIFEST_FILE);
        File tempFile = new File(modsDir, MANIFEST_FILE + ".tmp");
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : manifest.entrySet()) {
            builder.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        try (OutputStream output = new FileOutputStream(tempFile)) {
            output.write(builder.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            return;
        }
        if (manifestFile.exists()) manifestFile.delete();
        if (!tempFile.renameTo(manifestFile)) tempFile.delete();
    }

    /** Finds an already present jar for a Modrinth slug, e.g. sodium-fabric-0.5.8.jar or ferritecore-6.0.1.jar. */
    private static File findInstalledBySlug(File modsDir, String slug) {
        File[] files = modsDir.listFiles((dir, name) -> {
            String lower = name.toLowerCase(Locale.ROOT);
            return lower.endsWith(".jar") && !lower.endsWith("-sources.jar");
        });
        if (files == null) return null;
        String compactSlug = slug.replace("-", "").toLowerCase(Locale.ROOT);
        for (File file : files) {
            String name = file.getName();
            String base = name.substring(0, name.length() - 4).toLowerCase(Locale.ROOT);
            String[] tokens = base.split("[^a-z0-9]+");
            if (tokens.length > 0 && (tokens[0].equals(slug) || tokens[0].equals(compactSlug))) {
                return file;
            }
            String compactBase = base.replaceAll("[^a-z0-9]", "");
            if (compactBase.startsWith(compactSlug) && compactBase.length() > compactSlug.length()
                    && Character.isDigit(compactBase.charAt(compactSlug.length()))) {
                return file;
            }
        }
        return null;
    }

    /** Queries Modrinth and returns the newest compatible file, or null when no version exists. */
    private static ModFile findLatestFile(String slug, Target target) throws Exception {
        String loaders = URLEncoder.encode("[\"" + target.loader + "\"]", StandardCharsets.UTF_8.name());
        String gameVersions = URLEncoder.encode("[\"" + target.mcVersion + "\"]", StandardCharsets.UTF_8.name());
        URL url = new URL(API_BASE + slug + "/version?loaders=" + loaders + "&game_versions=" + gameVersions);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/json");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setInstanceFollowRedirects(true);
            int responseCode = connection.getResponseCode();
            if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null;
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("Modrinth HTTP " + responseCode + " для " + slug);
            }
            String body = readFully(connection.getInputStream());
            JSONArray versions = new JSONArray(body);
            ModFile stable = null;
            ModFile fallback = null;
            for (int i = 0; i < versions.length(); i++) {
                JSONObject version = versions.getJSONObject(i);
                ModFile file = pickPrimaryFile(version);
                if (file == null) continue;
                // Modrinth returns newest first: remember the newest beta/alpha as a fallback
                if (fallback == null) fallback = file;
                if ("release".equals(version.optString("version_type", "release"))) {
                    stable = file;
                    break;
                }
            }
            return stable != null ? stable : fallback;
        } finally {
            connection.disconnect();
        }
    }

    private static ModFile pickPrimaryFile(JSONObject version) throws JSONException {
        JSONArray files = version.optJSONArray("files");
        if (files == null || files.length() == 0) return null;
        JSONObject selected = files.getJSONObject(0);
        for (int j = 0; j < files.length(); j++) {
            JSONObject candidate = files.getJSONObject(j);
            if (candidate.optBoolean("primary", false)) {
                selected = candidate;
                break;
            }
        }
        String fileName = sanitizeFileName(selected.optString("filename", ""));
        String fileUrl = selected.optString("url", "");
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".jar") || fileUrl.isEmpty()) return null;
        return new ModFile(fileName, fileUrl);
    }

    private static String sanitizeFileName(String name) {
        if (name == null) return "";
        name = name.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        return name.replace("..", "").trim();
    }

    private static void downloadFile(String urlString, File destination) throws IOException {
        File tempFile = new File(destination.getParentFile(), destination.getName() + ".part");
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        try {
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(true);
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code);
            }
            try (InputStream input = connection.getInputStream();
                 OutputStream output = new FileOutputStream(tempFile)) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
            }
            if (tempFile.length() <= 0) throw new IOException("Пустой файл");
            if (destination.exists()) destination.delete();
            if (!tempFile.renameTo(destination)) {
                try (InputStream input = new java.io.FileInputStream(tempFile);
                     OutputStream output = new FileOutputStream(destination)) {
                    byte[] buffer = new byte[16384];
                    int read;
                    while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                }
                tempFile.delete();
            }
        } finally {
            connection.disconnect();
            if (tempFile.exists()) tempFile.delete();
        }
    }

    private static String readFully(InputStream inputStream) throws IOException {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, read);
            }
        }
        return builder.toString();
    }

    private static String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) builder.append(", ");
            builder.append(value);
        }
        return builder.toString();
    }
}
