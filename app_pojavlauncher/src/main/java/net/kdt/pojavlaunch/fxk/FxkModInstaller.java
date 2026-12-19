package net.kdt.pojavlaunch.fxk;

import android.content.Context;
import android.util.Log;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.R;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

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
    private static final String API_V2 = "https://api.modrinth.com/v2/";
    /** Tracks which jar belongs to which Modrinth slug so old versions can be replaced cleanly. */
    private static final String MANIFEST_FILE = ".fxk-mods.txt";

    public interface SearchCallback {
        void onResult(List<ProjectInfo> results, String error);
    }

    public interface VersionsCallback {
        void onResult(List<VersionInfo> versions, String error);
    }

    /** Content types available in the Modrinth catalog of each launcher tab. */
    public enum ContentKind {
        MOD("mods", "mod", ".jar"),
        RESOURCEPACK("resourcepacks", "resourcepack", ".zip"),
        SHADER("shaderpacks", "shader", ".zip"),
        MODPACK("modpacks", "modpack", ".mrpack");

        public final String directory;
        public final String projectType;
        public final String extension;

        ContentKind(String directory, String projectType, String extension) {
            this.directory = directory;
            this.projectType = projectType;
            this.extension = extension;
        }
    }

    public static final class ProjectInfo {
        public String id;
        public String slug;
        public String title;
        public String description;
        public String author;
        public String iconUrl;
        public String projectType;
        public long downloads;
        public int followers;
    }

    public static final class VersionInfo {
        public String id;
        public String projectId;
        public String name;
        public String versionNumber;
        public String versionType;
        public String fileName;
        public String downloadUrl;
        public long size;
        public List<String> gameVersions = new ArrayList<>();
        public List<String> loaders = new ArrayList<>();
        public JSONArray dependencies;

        public String displayName() {
            String base = (versionNumber != null && !versionNumber.isEmpty()) ? versionNumber : (name != null ? name : "?");
            String type = versionType == null || versionType.isEmpty() ? "release" : versionType;
            return base + " · " + type;
        }
    }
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

    // =============================================================================================
    // Modrinth catalog (mods, resourcepacks, shaders, modpacks)
    // =============================================================================================

    public static void searchAsync(String query, ContentKind kind, String loader, String mcVersion,
                                   int limit, int offset, SearchCallback callback) {
        Thread thread = new Thread(() -> {
            List<ProjectInfo> results = null;
            String error = null;
            try {
                results = searchProjects(query, kind, loader, mcVersion, limit, offset);
            } catch (Throwable throwable) {
                error = String.valueOf(throwable.getMessage());
            }
            final List<ProjectInfo> finalResults = results;
            final String finalError = error;
            Tools.runOnUiThread(() -> {
                if (callback == null) return;
                try {
                    callback.onResult(finalResults, finalError);
                } catch (Throwable t) {
                    Log.w("FxkModInstaller", "Search callback failed", t);
                }
            });
        }, "FXK-ModrinthSearch");
        thread.start();
    }

    public static List<ProjectInfo> searchProjects(String query, ContentKind kind, String loader,
                                                   String mcVersion, int limit, int offset) throws Exception {
        JSONArray facets = new JSONArray();
        facets.put(new JSONArray().put("project_type:" + kind.projectType));
        if (kind == ContentKind.MOD) {
            if (mcVersion != null && !mcVersion.isEmpty()) {
                facets.put(new JSONArray().put("versions:" + mcVersion));
            }
            if (loader != null && !loader.isEmpty()) {
                facets.put(new JSONArray().put("categories:" + loader));
            }
        }
        String q = query == null ? "" : query.trim();
        String index = q.isEmpty() ? "downloads" : "relevance";
        String url = API_V2 + "search?limit=" + limit + "&offset=" + offset
                + "&index=" + index
                + "&query=" + encode(q)
                + "&facets=" + encode(facets.toString());
        String body = httpGet(url);
        JSONObject root = new JSONObject(body);
        JSONArray hits = root.optJSONArray("hits");
        List<ProjectInfo> results = new ArrayList<>();
        if (hits == null) return results;
        for (int i = 0; i < hits.length(); i++) {
            JSONObject hit = hits.optJSONObject(i);
            if (hit == null) continue;
            ProjectInfo info = new ProjectInfo();
            info.id = hit.optString("project_id", hit.optString("id", ""));
            if (info.id == null || info.id.isEmpty()) continue;
            info.slug = hit.optString("slug", "");
            info.title = hit.optString("title", info.slug);
            info.description = hit.optString("description", "");
            info.author = hit.optString("author", "");
            info.iconUrl = hit.optString("icon_url", "");
            info.projectType = hit.optString("project_type", kind.projectType);
            info.downloads = hit.optLong("downloads", 0);
            info.followers = hit.optInt("follows", 0);
            results.add(info);
        }
        return results;
    }

    public static void listVersionsAsync(String projectId, ContentKind kind, String loader,
                                         String mcVersion, VersionsCallback callback) {
        Thread thread = new Thread(() -> {
            List<VersionInfo> versions = null;
            String error = null;
            try {
                versions = listVersions(projectId, kind, loader, mcVersion);
            } catch (Throwable throwable) {
                error = String.valueOf(throwable.getMessage());
            }
            final List<VersionInfo> finalVersions = versions;
            final String finalError = error;
            Tools.runOnUiThread(() -> {
                if (callback == null) return;
                try {
                    callback.onResult(finalVersions, finalError);
                } catch (Throwable t) {
                    Log.w("FxkModInstaller", "Versions callback failed", t);
                }
            });
        }, "FXK-ModrinthVersions");
        thread.start();
    }

    public static List<VersionInfo> listVersions(String projectId, ContentKind kind, String loader,
                                                 String mcVersion) throws Exception {
        StringBuilder url = new StringBuilder(API_BASE).append(encode(projectId)).append("/version");
        if (kind == ContentKind.MOD) {
            List<String> params = new ArrayList<>();
            if (loader != null && !loader.isEmpty()) {
                params.add("loaders=" + encode("[\"" + loader + "\"]"));
            }
            if (mcVersion != null && !mcVersion.isEmpty()) {
                params.add("game_versions=" + encode("[\"" + mcVersion + "\"]"));
            }
            if (!params.isEmpty()) {
                url.append('?');
                for (int i = 0; i < params.size(); i++) {
                    if (i > 0) url.append('&');
                    url.append(params.get(i));
                }
            }
        }
        String body = httpGet(url.toString());
        JSONArray array = new JSONArray(body);
        List<VersionInfo> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) continue;
            VersionInfo version = parseVersion(object, kind);
            if (version != null) result.add(version);
        }
        final String targetMc = mcVersion;
        if (kind != ContentKind.MOD && targetMc != null && !targetMc.isEmpty()) {
            Collections.sort(result, new Comparator<VersionInfo>() {
                @Override
                public int compare(VersionInfo a, VersionInfo b) {
                    boolean ca = a.gameVersions.contains(targetMc);
                    boolean cb = b.gameVersions.contains(targetMc);
                    if (ca == cb) return 0;
                    return ca ? -1 : 1;
                }
            });
        }
        return result;
    }

    private static VersionInfo parseVersion(JSONObject object, ContentKind kind) throws JSONException {
        JSONObject file = pickPrimaryFileObj(object, kind);
        if (file == null) return null;
        VersionInfo version = new VersionInfo();
        version.id = object.optString("id", "");
        version.projectId = object.optString("project_id", "");
        version.name = object.optString("name", "");
        version.versionNumber = object.optString("version_number", "");
        version.versionType = object.optString("version_type", "release");
        version.fileName = sanitizeFileName(file.optString("filename", ""));
        version.downloadUrl = file.optString("url", "");
        version.size = file.optLong("size", 0);
        JSONArray loaders = object.optJSONArray("loaders");
        if (loaders != null) {
            for (int i = 0; i < loaders.length(); i++) version.loaders.add(loaders.optString(i));
        }
        JSONArray gameVersions = object.optJSONArray("game_versions");
        if (gameVersions != null) {
            for (int i = 0; i < gameVersions.length(); i++) version.gameVersions.add(gameVersions.optString(i));
        }
        version.dependencies = object.optJSONArray("dependencies");
        if (version.downloadUrl == null || version.downloadUrl.isEmpty() || version.fileName.isEmpty()) return null;
        return version;
    }

    private static JSONObject pickPrimaryFileObj(JSONObject version, ContentKind kind) {
        JSONArray files = version.optJSONArray("files");
        if (files == null || files.length() == 0) return null;
        JSONObject selected = null;
        for (int i = 0; i < files.length(); i++) {
            JSONObject candidate = files.optJSONObject(i);
            if (candidate == null) continue;
            String url = candidate.optString("url", "");
            String name = sanitizeFileName(candidate.optString("filename", ""));
            if (url.isEmpty() || name.isEmpty()) continue;
            if (!matchesKind(name, kind)) continue;
            selected = candidate;
            if (candidate.optBoolean("primary", false)) break;
        }
        if (selected == null) {
            // Some resourcepacks/shaders do not use the expected extension; fall back to first file.
            if (kind == ContentKind.MOD || kind == ContentKind.MODPACK) return null;
            for (int i = 0; i < files.length(); i++) {
                JSONObject candidate = files.optJSONObject(i);
                if (candidate == null) continue;
                if (candidate.optString("url", "").isEmpty() || candidate.optString("filename", "").isEmpty()) continue;
                selected = candidate;
                if (candidate.optBoolean("primary", false)) break;
            }
        }
        return selected;
    }

    private static boolean matchesKind(String fileName, ContentKind kind) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (kind == ContentKind.MOD) return lower.endsWith(".jar") && !lower.endsWith("-sources.jar");
        return lower.endsWith(kind.extension);
    }

    public static void installVersionAsync(Context context, VersionInfo version, ContentKind kind,
                                           String loader, String mcVersion, Callback callback) {
        final Context appContext = context.getApplicationContext();
        if (!RUNNING.compareAndSet(false, true)) {
            callback.onFinished(getString(appContext, R.string.fxk_install_busy), false);
            return;
        }
        Thread thread = new Thread(() -> {
            String message;
            boolean success = false;
            try {
                message = installVersion(appContext, FxkContent.getGameDir(), version, kind, loader, mcVersion);
                success = true;
            } catch (Throwable throwable) {
                message = appContext.getString(R.string.fxk_catalog_install_error,
                        String.valueOf(throwable.getMessage()));
            } finally {
                RUNNING.set(false);
            }
            final String finalMessage = message;
            final boolean finalSuccess = success;
            Tools.runOnUiThread(() -> {
                if (callback == null) return;
                try {
                    callback.onFinished(finalMessage, finalSuccess);
                } catch (Throwable t) {
                    Log.w("FxkModInstaller", "Install callback failed", t);
                }
            });
        }, "FXK-ModrinthInstall");
        thread.start();
    }

    private static String getString(Context context, int resId) {
        try {
            return context.getString(resId);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String installVersion(Context context, File gameDir, VersionInfo version,
                                         ContentKind kind, String loader, String mcVersion) throws Exception {
        if (version == null || version.downloadUrl == null || version.downloadUrl.isEmpty()) {
            throw new IOException("Нет файла для скачивания");
        }
        if (kind == ContentKind.MOD) {
            Set<String> visited = new HashSet<>();
            List<String> installed = new ArrayList<>();
            installModRecursive(context, gameDir, version, loader, mcVersion, visited, installed, 0);
            String names = join(installed);
            return context.getString(R.string.fxk_catalog_installed, names);
        }
        File destDir = new File(gameDir, kind.directory);
        if (!destDir.exists() && !destDir.mkdirs()) throw new IOException("Не удалось создать папку " + kind.directory);
        String fileName = sanitizeFileName(version.fileName);
        if (fileName.isEmpty()) fileName = sanitizeFileName(version.id) + kind.extension;
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(kind.extension)) fileName += kind.extension;
        if (FxkContent.FXKVISUAL_NAME.equals(fileName)) throw new IOException("Защищённый файл");
        File destination = new File(destDir, fileName);
        Map<String, String> manifest = loadManifest(destDir);
        String key = version.projectId != null && !version.projectId.isEmpty() ? version.projectId : version.id;
        String oldName = key == null ? null : manifest.get(key);
        if (oldName != null && !oldName.equals(fileName)) {
            File oldFile = new File(destDir, oldName);
            if (oldFile.isFile()) oldFile.delete();
        }
        if (!(destination.isFile() && destination.length() > 0 && (version.size <= 0 || destination.length() == version.size))) {
            downloadFile(version.downloadUrl, destination);
        }
        if (key != null && !key.isEmpty() && !fileName.equals(oldName)) {
            manifest.put(key, fileName);
            saveManifest(destDir, manifest);
        }
        if (kind == ContentKind.MODPACK) {
            int mods = installModpackMods(gameDir, destination);
            return context.getString(R.string.fxk_modpack_installed, version.name, fileName, mods);
        }
        return context.getString(R.string.fxk_catalog_installed, fileName);
    }

    private static void installModRecursive(Context context, File gameDir, VersionInfo version,
                                            String loader, String mcVersion, Set<String> visited,
                                            List<String> installed, int depth) throws Exception {
        if (version == null || version.id == null || version.id.isEmpty()) return;
        if (!visited.add(version.id)) return;
        File modsDir = new File(gameDir, "mods");
        if (!modsDir.exists() && !modsDir.mkdirs()) throw new IOException("Не удалось создать папку mods");
        String fileName = sanitizeFileName(version.fileName);
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            throw new IOException("Файл не является .jar: " + fileName);
        }
        if (FxkContent.FXKVISUAL_NAME.equals(fileName)) throw new IOException("Защищённый файл");
        File destination = new File(modsDir, fileName);
        // Replace a previously installed version of the same Modrinth project.
        Map<String, String> manifest = loadManifest(modsDir);
        String key = version.projectId != null && !version.projectId.isEmpty() ? version.projectId : version.id;
        String oldName = manifest.get(key);
        if (oldName != null && !oldName.equals(fileName)) {
            File oldFile = new File(modsDir, oldName);
            if (oldFile.isFile()) oldFile.delete();
        }
        if (!(destination.isFile() && destination.length() > 0)) {
            downloadFile(version.downloadUrl, destination);
        }
        if (!fileName.equals(oldName)) {
            manifest.put(key, fileName);
            saveManifest(modsDir, manifest);
        }
        String label = version.name != null && !version.name.isEmpty() ? version.name : fileName;
        installed.add(label);

        if (depth >= 4 || version.dependencies == null) return;
        for (int i = 0; i < version.dependencies.length(); i++) {
            JSONObject dep = version.dependencies.optJSONObject(i);
            if (dep == null) continue;
            if (!"required".equals(dep.optString("dependency_type", ""))) continue;
            try {
                String depVersionId = dep.optString("version_id", "");
                if (depVersionId != null && (depVersionId.isEmpty() || "null".equals(depVersionId))) depVersionId = null;
                if (depVersionId != null) {
                    VersionInfo depVersion = fetchVersionById(depVersionId, ContentKind.MOD);
                    if (depVersion != null) {
                        installModRecursive(context, gameDir, depVersion, loader, mcVersion, visited, installed, depth + 1);
                    }
                } else {
                    String depProject = dep.optString("project_id", "");
                    if (depProject == null || depProject.isEmpty() || "null".equals(depProject)) continue;
                    List<VersionInfo> versions = listVersions(depProject, ContentKind.MOD, loader, mcVersion);
                    VersionInfo pick = null;
                    for (VersionInfo candidate : versions) {
                        if ("release".equals(candidate.versionType)) {
                            pick = candidate;
                            break;
                        }
                    }
                    if (pick == null && !versions.isEmpty()) pick = versions.get(0);
                    if (pick != null) {
                        installModRecursive(context, gameDir, pick, loader, mcVersion, visited, installed, depth + 1);
                    }
                }
            } catch (Throwable ignored) {
                // A missing optional dependency must not fail the main mod download.
            }
        }
    }

    private static VersionInfo fetchVersionById(String versionId, ContentKind kind) throws Exception {
        String body = httpGet(API_V2 + "version/" + encode(versionId));
        JSONObject object = new JSONObject(body);
        return parseVersion(object, kind);
    }

    private static int installModpackMods(File gameDir, File archive) throws Exception {
        List<String> paths = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry entry = zip.getEntry("modrinth.index.json");
            if (entry == null) return 0;
            byte[] data;
            try (InputStream in = zip.getInputStream(entry)) {
                data = readAllBytes(in, 4 * 1024 * 1024);
            }
            JSONObject index = new JSONObject(new String(data, StandardCharsets.UTF_8));
            JSONArray files = index.optJSONArray("files");
            if (files == null) return 0;
            for (int i = 0; i < files.length(); i++) {
                JSONObject file = files.optJSONObject(i);
                if (file == null) continue;
                JSONObject env = file.optJSONObject("env");
                if (env != null && "unsupported".equals(env.optString("client", ""))) continue;
                String path = file.optString("path", "");
                if (!path.startsWith("mods/") || !path.toLowerCase(Locale.ROOT).endsWith(".jar")) continue;
                JSONArray downloads = file.optJSONArray("downloads");
                if (downloads == null || downloads.length() == 0) continue;
                String url = downloads.optString(0, "");
                if (url.isEmpty()) continue;
                String name = sanitizeFileName(path.substring(path.lastIndexOf('/') + 1));
                if (name.isEmpty() || FxkContent.FXKVISUAL_NAME.equals(name)) continue;
                paths.add(name);
                urls.add(url);
            }
        }
        File modsDir = new File(gameDir, "mods");
        if (!modsDir.exists() && !modsDir.mkdirs()) throw new IOException("Не удалось создать папку mods");
        int installed = 0;
        for (int i = 0; i < paths.size(); i++) {
            File destination = new File(modsDir, paths.get(i));
            if (destination.isFile() && destination.length() > 0) continue;
            try {
                downloadFile(urls.get(i), destination);
                installed++;
            } catch (Throwable ignored) {
                // Skip files that cannot be downloaded; the archive is still saved in modpacks/
            }
        }
        return installed;
    }

    private static byte[] readAllBytes(InputStream in, int maxBytes) throws IOException {
        try (InputStream input = in; java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (out.size() + read > maxBytes) throw new IOException("Response is too large");
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static String httpGet(String urlString) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(25000);
            connection.setInstanceFollowRedirects(true);
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("Modrinth HTTP " + code);
            }
            StringBuilder builder = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buffer = new char[4096];
                int read;
                while ((read = reader.read(buffer)) != -1) builder.append(buffer, 0, read);
            }
            return builder.toString();
        } finally {
            connection.disconnect();
        }
    }

    private static String encode(String value) throws IOException {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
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
            Tools.runOnUiThread(() -> {
                if (callback == null) return;
                try {
                    callback.onFinished(finalMessage, finalSuccess);
                } catch (Throwable t) {
                    Log.w("FxkModInstaller", "Install callback failed", t);
                }
            });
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
