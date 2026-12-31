package com.fxk.park;

import com.google.gson.*;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Desktop;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.FutureTask;

/** Disk and native dialogs belong to the launcher. Browser input never supplies a path or process arguments. */
final class DesktopProfile {
    private final Path preferences;
    final Path pack;
    private volatile Path game;
    private Path program;
    private String confirmation;
    private JsonObject confirmedPlan;

    DesktopProfile(Path app, Path data, Path requestedGame, boolean fromGame) throws IOException {
        this(app, data, requestedGame, fromGame, System.getenv());
    }

    DesktopProfile(Path app, Path data, Path requestedGame, boolean fromGame, Map<String, String> env) throws IOException {
        Files.createDirectories(data);
        preferences = data.resolve("desktop.json");
        JsonObject saved = new JsonObject();
        try {
            if (Files.isRegularFile(preferences) && Files.size(preferences) <= 8192)
                saved = JsonParser.parseString(Files.readString(preferences)).getAsJsonObject();
        } catch (RuntimeException | IOException ignored) { }
        var base = Path.of(env.getOrDefault("APPDATA", System.getProperty("user.home")));
        var def = base.resolve(".minecraft");
        var fxk = base.resolve(".fxklauncher/instances/fabric-1.21.4");
        if (!Files.isDirectory(def.resolve("mods")) && Files.isDirectory(fxk.resolve("mods"))) def = fxk;
        game = requestedGame == null ? path(saved, "game", def) : requestedGame.toAbsolutePath().normalize();
        program = path(saved, "launcher", defaultLauncher(env, game.equals(fxk)));
        pack = fromGame && !Files.isDirectory(app.resolve("Park")) ? path(saved, "pack", game) : app;
        if (!fromGame && requestedGame == null) save();
    }

    private static Path path(JsonObject json, String key, Path fallback) {
        try {
            Path value = Path.of(json.get(key).getAsString());
            if (value.isAbsolute()) return value.normalize();
        } catch (RuntimeException ignored) { }
        return fallback;
    }

    private static Path defaultLauncher(Map<String, String> env, boolean fxk) {
        if (fxk) {
            var local = env.get("LOCALAPPDATA");
            if (local == null) return null;
            var exe = Path.of(local, "Programs/FXKLauncher/FXKlauncher.exe");
            return validProgram(exe) ? exe : null;
        }
        for (String base : List.of("ProgramFiles(x86)", "ProgramFiles")) {
            var dir = env.get(base);
            if (dir != null) {
                Path exe = Path.of(dir, "Minecraft Launcher", "MinecraftLauncher.exe");
                if (Files.isRegularFile(exe)) return exe;
            }
        }
        return null;
    }

    private void save() throws IOException {
        var json = new JsonObject();
        json.addProperty("game", game.toString()); json.addProperty("pack", pack.toString());
        if (program != null) json.addProperty("launcher", program.toString());
        var file = Files.createTempFile(preferences.getParent(), "prefs", ".tmp");
        try {
            Files.writeString(file, json.toString());
            Files.move(file, preferences, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(file); }
    }

    Path game() { return game; }

    synchronized JsonObject info() throws IOException {
        var json = new ModPack(pack, game).describe();
        json.addProperty("game", game.toString());
        json.addProperty("exists", Files.isDirectory(game));
        json.addProperty("launcher", program == null ? "" : program.toString());
        if (!json.equals(confirmedPlan)) {
            confirmation = UUID.randomUUID().toString(); confirmedPlan = json.deepCopy();
        }
        json.addProperty("confirmation", confirmation);
        return json;
    }

    synchronized JsonObject install(String confirmation) throws IOException {
        var plan = new ModPack(pack, game);
        if (confirmedPlan == null || !this.confirmation.equals(confirmation) || !Files.isDirectory(game)
                || !game.toString().equals(confirmedPlan.get("game").getAsString())
                || !plan.describe().get("plan").equals(confirmedPlan.get("plan")))
            return DesktopModel.error("Состав сборки изменился. Обновите список и проверьте файлы.");
        plan.install();
        return info();
    }

    synchronized JsonObject choose(boolean executable) throws Exception {
        var dialog = new FutureTask<Path>(() -> {
            var picker = new JFileChooser();
            picker.setDialogTitle(executable ? "Выберите установленный лаунчер Minecraft" : "Папка профиля Minecraft с папкой mods");
            picker.setFileSelectionMode(executable ? JFileChooser.FILES_ONLY : JFileChooser.DIRECTORIES_ONLY);
            if (executable) {
                picker.setFileFilter(new FileNameExtensionFilter("Приложение Windows (*.exe)", "exe"));
                picker.setAcceptAllFileFilterUsed(false);
            } else if (Files.isDirectory(game)) picker.setCurrentDirectory(game.toFile());
            var owner = new JFrame(); owner.setAlwaysOnTop(true); owner.setUndecorated(true); owner.setLocationRelativeTo(null);
            try {
                owner.setVisible(true);
                return picker.showDialog(owner, "Выбрать") == JFileChooser.APPROVE_OPTION
                        ? picker.getSelectedFile().toPath().toAbsolutePath().normalize() : null;
            } finally { owner.dispose(); }
        });
        SwingUtilities.invokeLater(dialog);
        Path choice = dialog.get();
        if (choice != null) {
            if (executable) {
                if (!validProgram(choice)) return DesktopModel.error("Выберите установленный лаунчер Minecraft в формате EXE.");
                program = choice;
            } else {
                if (!Files.isDirectory(choice) || choice.getParent() == null || choice.getFileName().toString().equalsIgnoreCase("mods"))
                    return DesktopModel.error("Выберите папку профиля на уровень выше mods.");
                game = choice;
            }
            save();
        }
        return info();
    }

    static boolean validProgram(Path path) {
        if (path == null || !path.isAbsolute() || !Files.isRegularFile(path)
                || !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".exe")) return false;
        // The original launcher and the Orbit app image both ship as FXKlauncher.exe.
        try {
            var exe = path.toRealPath();
            return !exe.getFileName().toString().equalsIgnoreCase("FXKlauncher.exe")
                    || !Files.isRegularFile(exe.resolveSibling("app/FXKlauncher.cfg"));
        } catch (IOException e) { return false; }
    }

    synchronized JsonObject open(boolean launch) throws IOException {
        if (launch) {
            if (!validProgram(program)) return DesktopModel.error("Укажите лаунчер Minecraft в настройках FXKlauncher.");
            new ProcessBuilder(program.toString()).directory(program.getParent().toFile()).start();
        } else {
            if (!Files.isDirectory(game)) return DesktopModel.error("Выберите папку профиля Minecraft.");
            Desktop.getDesktop().open(game.toFile());
        }
        return new JsonObject();
    }
}
