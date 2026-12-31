package com.fxk.park;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.ZipFile;

/** A small installer for an existing Fabric instance. Only known FXK filenames are eligible for replacement. */
final class ModPack {
    private static final String VISUAL = "FXKVisual-1.1.3-Orbit.jar", ORBIT = "fxkorbit-1.0.0.jar",
            SKINS = "fxkskins-1.0.0.jar", API = "fabric-api-0.119.4+1.21.4.jar";
    private static final List<String> IDS = List.of("fxkvisual", "fxkorbit", "fxkskins", "fabric-api");
    private record Mod(Path path, String id, String version, boolean nested) {}
    private record Change(Path source, Path target, boolean replace) {}
    private final Path game, root, mods;
    private final Map<String, Mod> found = new HashMap<>();
    private final Set<String> disabled = new HashSet<>();
    private final List<Change> changes = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private int count;

    private static Mod inspect(Path file) {
        try (var zip = new ZipFile(file.toFile())) {
            var meta = zip.getEntry("fabric.mod.json");
            if (meta == null || meta.getSize() > 262144) return null;
            try (var in = zip.getInputStream(meta)) {
                var details = JsonParser.parseString(new String(in.readNBytes(262144), StandardCharsets.UTF_8)).getAsJsonObject();
                String id = details.get("id").getAsString();
                if (!IDS.contains(id)) return null;
                boolean nested = id.equals("fxkvisual") && zip.stream().anyMatch(e -> e.getName().startsWith("META-INF/jars/fxkorbit-"));
                return new Mod(file, id, details.get("version").getAsString(), nested);
            }
        } catch (IOException | RuntimeException e) { return null; }
    }

    private void scan(Path dir, boolean enabled) throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (var paths = Files.newDirectoryStream(dir, "*.jar")) {
            for (var path : paths) {
                if (enabled) count++;
                Mod mod = inspect(path);
                if (mod == null) continue;
                if (!enabled) {
                    disabled.add(mod.id);
                    if (mod.nested) disabled.add("fxkorbit");
                } else {
                    if (found.put(mod.id, mod) != null) notes.add("Два файла с идентификатором " + mod.id + ". Оставьте один.");
                    if (mod.nested && found.put("fxkorbit", mod) != null) notes.add("В FXKVisual уже есть Orbit. Уберите дубликат.");
                }
            }
        }
    }

    ModPack(Path root, Path game) throws IOException {
        this.game = game; this.root = root; mods = game.resolve("mods");
        scan(mods, true); scan(game.resolve("mods-disabled"), false);
        var visual = found.get("fxkvisual");
        if (visual != null && !"1.1.3".equals(visual.version)) notes.add("Требуется FXKVisual 1.1.3. В этом профиле: " + visual.version);
        if (!Files.isDirectory(root.resolve("mods"))) return;
        if (visual == null || visual.nested) {
            if (visual == null && found.containsKey("fxkorbit")) notes.add("Для отдельного Orbit добавьте исходный FXKVisual 1.1.3.");
            else if (disabled.contains("fxkorbit") && visual == null) notes.add("Orbit отключён в этом профиле.");
            else consider("fxkvisual", VISUAL);
        } else consider("fxkorbit", ORBIT);
        consider("fxkskins", SKINS);
        if (!found.containsKey("fabric-api")) consider("fabric-api", API);
    }

    private void consider(String id, String name) throws IOException {
        Path from = root.resolve(name.equals(ORBIT) ? "alternative" : "mods").resolve(name);
        Path to = mods.resolve(name);
        Mod current = found.get(id);
        if (current != null && !current.path.equals(to)) return;
        if (current == null && disabled.contains(id)) { notes.add("Мод отключён: " + id + ". Файл оставлен в mods-disabled."); return; }
        if (!Files.isRegularFile(from, LinkOption.NOFOLLOW_LINKS)) return;
        if (Files.exists(to, LinkOption.NOFOLLOW_LINKS)) {
            if (current == null || Files.isSymbolicLink(to)) { notes.add("Имя занято: " + name); return; }
            if (Files.mismatch(from, to) == -1) return;
        }
        if (Files.isSymbolicLink(mods)) { notes.add("Для установки выберите профиль с обычным каталогом mods."); return; }
        Mod source = inspect(from);
        if (source == null || !id.equals(source.id) || (id.equals("fxkvisual") && !source.nested)) {
            notes.add("Проверьте файл поставки: " + name); return;
        }
        changes.add(new Change(from, to, current != null));
    }

    JsonObject describe() {
        var json = new JsonObject(); var modules = new JsonObject(); var plan = new JsonArray();
        for (String id : IDS) {
            Mod mod = found.get(id);
            if (mod != null) modules.addProperty(id, mod.path.getFileName().toString());
        }
        for (var item : changes) plan.add((item.replace ? "Обновить: " : "Добавить: ") + item.target.getFileName());
        json.add("modules", modules); json.addProperty("modCount", count); json.add("plan", plan);
        json.addProperty("note", String.join(" ", notes));
        json.addProperty("canInstall", notes.isEmpty() && !changes.isEmpty());
        return json;
    }

    synchronized void install() throws IOException {
        if (!notes.isEmpty() || changes.isEmpty()) throw new IOException("No safe installation plan");
        Files.createDirectories(mods);
        Path stage = Files.createTempDirectory(mods, ".fxk-install-");
        Path backup = game.resolve("fxk-backups").resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")));
        var done = new ArrayList<Change>();
        try {
            for (var edit : changes) {
                Path tmp = stage.resolve(edit.target.getFileName());
                Files.copy(edit.source, tmp);
                if (Files.mismatch(edit.source, tmp) != -1) throw new IOException("Copy mismatch");
                if (edit.replace) {
                    Files.createDirectories(backup);
                    Files.copy(edit.target, backup.resolve(edit.target.getFileName()));
                }
            }
            for (var edit : changes) {
                Path tmp = stage.resolve(edit.target.getFileName());
                if (edit.replace) Files.move(tmp, edit.target, StandardCopyOption.REPLACE_EXISTING);
                else Files.move(tmp, edit.target);
                done.add(edit);
            }
        } catch (IOException failure) {
            for (var edit : done.reversed()) {
                try {
                    if (edit.replace) Files.copy(backup.resolve(edit.target.getFileName()), edit.target, StandardCopyOption.REPLACE_EXISTING);
                    else Files.deleteIfExists(edit.target);
                } catch (IOException rollback) { failure.addSuppressed(rollback); }
            }
            throw failure;
        } finally {
            for (var edit : changes) Files.deleteIfExists(stage.resolve(edit.target.getFileName()));
            Files.deleteIfExists(stage);
        }
    }
}
