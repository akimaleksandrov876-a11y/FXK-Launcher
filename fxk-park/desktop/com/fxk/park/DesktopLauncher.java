package com.fxk.park;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.awt.Desktop;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shared launcher and ClickGUI companion. The browser has no filesystem access or general-purpose RPC. */
public final class DesktopLauncher implements AutoCloseable {
    private static final Set<String> ASSETS = Set.of("index.html", "park.css", "mobile.css", "ui.js", "assistant.js", "art.js", "mobile.js",
            "orbit.svg", "inter_regular.ttf", "inter_semibold.ttf", "night.jpg", "snow.jpg", "autumn.jpg", "sakura.jpg");
    private final HttpServer server;
    private final ExecutorService workers = Executors.newFixedThreadPool(5, Thread.ofPlatform().daemon().name("Park UI ", 0).factory());
    private final String key = random(), wake = random();
    private final DesktopProfile profile;
    private final DesktopModel model;
    private final String host, origin;
    private final Path marker;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final CountDownLatch exit = new CountDownLatch(1);
    private volatile long last = System.nanoTime();
    private volatile JsonArray history = new JsonArray();
    private String registration;

    private static String random() {
        byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    public static void main(String[] args) throws Exception {
        boolean agent = false; Path game = null;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--agent")) agent = true;
            else if (args[i].equals("--game") && i + 1 < args.length) game = Path.of(args[++i]);
            else throw new IllegalArgumentException("Usage: FXKlauncher [--agent] [--game directory]");
        }
        Path app = Path.of(DesktopLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
        String packaged = System.getProperty("jpackage.app-path");
        if (packaged != null) app = Path.of(packaged).getParent();
        var data = Path.of(System.getProperty("user.home"), ".fxk", "orbit");
        var profile = new DesktopProfile(app, data, game, agent);
        var file = data.resolve("window");
        if (reuse(file, agent, profile.game())) return;
        try (var window = new DesktopLauncher(profile, file)) {
            Runtime.getRuntime().addShutdownHook(new Thread(window::close, "Park shutdown"));
            window.start();
            window.show(agent);
            window.awaitClose();
        }
    }

    DesktopLauncher(DesktopProfile profile, Path marker) throws IOException {
        this.profile = profile; this.marker = marker;
        var dir = profile.pack.resolve("Park");
        if (!Files.isDirectory(dir)) dir = profile.game().resolve("Park");
        model = new DesktopModel(dir);
        server = HttpServer.create(new InetSocketAddress(GameLink.local(), 0), 8);
        host = "127.0.0.1:" + server.getAddress().getPort(); origin = "http://" + host;
        server.createContext("/", this::handle); server.setExecutor(workers);
    }

    void start() throws IOException {
        server.start();
        registration = server.getAddress().getPort() + ":" + wake;
        var tmp = Files.createTempFile(marker.getParent(), "window-", ".tmp");
        try {
            Files.writeString(tmp, registration);
            Files.move(tmp, marker, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }

    private static boolean reuse(Path file, boolean agent, Path game) {
        HttpURLConnection connection = null;
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > 128) return false;
            String data = Files.readString(file);
            if (!data.matches("[0-9]{4,5}:[0-9a-f]{64}")) return false;
            int index = data.indexOf(':');
            var uri = URI.create("http://127.0.0.1:" + data.substring(0, index) + "/bring");
            connection = (HttpURLConnection)uri.toURL().openConnection(Proxy.NO_PROXY);
            connection.setInstanceFollowRedirects(false); connection.setConnectTimeout(350); connection.setReadTimeout(1800);
            connection.setRequestMethod("POST"); connection.setDoOutput(true);
            connection.setRequestProperty("X-FXK-Window", data.substring(index + 1));
            var request = new JsonObject(); request.addProperty("agent", agent); request.addProperty("game", game.toString());
            try (var out = connection.getOutputStream()) { out.write(request.toString().getBytes(StandardCharsets.UTF_8)); }
            return connection.getResponseCode() == 204;
        } catch (IOException | RuntimeException ex) { return false; }
        finally { if (connection != null) connection.disconnect(); }
    }

    URI address(boolean agent) { return URI.create(origin + "/#" + (agent ? "park" : "home") + ":" + key); }

    private void show(boolean agent) throws IOException {
        URI uri = address(agent);
        for (String base : List.of("ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA")) {
            String dir = System.getenv(base);
            if (dir == null) continue;
            for (String app : List.of("Google/Chrome/Application/chrome.exe", "Microsoft/Edge/Application/msedge.exe")) {
                Path browser = Path.of(dir, app);
                if (Files.isRegularFile(browser)) {
                    // Keep loopback sessions and app preferences separate from the player's browsing profile.
                    new ProcessBuilder(browser.toString(), "--user-data-dir=" + marker.getParent().resolve("browser"),
                            "--no-first-run", "--no-default-browser-check", "--disable-background-mode", "--app=" + uri,
                            "--window-size=" + (agent ? "1050,750" : "1230,815")).start();
                    return;
                }
            }
        }
        Desktop.getDesktop().browse(uri);
    }

    private static void send(HttpExchange exchange, int code, String type, byte[] response) throws IOException {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", type); headers.set("Cache-Control", "no-store");
        headers.set("X-Content-Type-Options", "nosniff"); headers.set("Referrer-Policy", "no-referrer");
        headers.set("Content-Security-Policy", "default-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'; "
                + "script-src 'self'; style-src 'self'; img-src 'self'; font-src 'self'; connect-src 'self'");
        exchange.sendResponseHeaders(code, response == null ? -1 : response.length);
        if (response != null) exchange.getResponseBody().write(response);
    }

    private static void sendCode(HttpExchange exchange, int code) throws IOException { send(exchange, code, "text/plain", null); }

    private static void serve(HttpExchange exchange, String name) throws IOException {
        if (!ASSETS.contains(name)) { sendCode(exchange, 404); return; }
        String type = switch (name.substring(name.lastIndexOf('.') + 1)) {
            case "js" -> "text/javascript; charset=utf-8";
            case "css" -> "text/css; charset=utf-8";
            case "ttf" -> "font/ttf";
            case "svg" -> "image/svg+xml";
            case "jpg" -> "image/jpeg";
            default -> "text/html; charset=utf-8";
        };
        try (InputStream in = DesktopLauncher.class.getResourceAsStream("/web/" + name)) {
            if (in == null) { sendCode(exchange, 404); return; }
            send(exchange, 200, type, in.readAllBytes());
        }
    }

    private void handle(HttpExchange e) throws IOException {
        try (e) {
            var h = e.getRequestHeaders(); String path = e.getRequestURI().getRawPath();
            if (!host.equals(h.getFirst("Host")) || !e.getRemoteAddress().getAddress().isLoopbackAddress()) { sendCode(e, 403); return; }
            if (e.getRequestMethod().equals("GET")) { serve(e, path.equals("/") ? "index.html" : path.substring(1)); return; }
            boolean bring = path.equals("/bring") && wake.equals(h.getFirst("X-FXK-Window")) && h.getFirst("Origin") == null;
            boolean api = path.equals("/api") && key.equals(h.getFirst("X-FXK-Park")) && origin.equals(h.getFirst("Origin"))
                    && "application/json".equals(h.getFirst("Content-Type"));
            if (!e.getRequestMethod().equals("POST") || (!bring && !api)) { sendCode(e, 403); return; }
            byte[] body = e.getRequestBody().readNBytes(65537);
            if (body.length > 65536) { sendCode(e, 413); return; }
            JsonObject result;
            try {
                JsonObject data = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
                last = System.nanoTime();
                if (bring) {
                    Path pathIn = Path.of(data.get("game").getAsString());
                    if (!pathIn.equals(profile.game()) && !Files.isSameFile(pathIn, profile.game())) { sendCode(e, 409); return; }
                    show(data.get("agent").getAsBoolean()); sendCode(e, 204); return;
                }
                result = call(data);
            } catch (Exception ex) {
                result = DesktopModel.error("Не удалось выполнить действие. Проверьте выбранный профиль и доступ к файлам.");
            }
            send(e, 200, "application/json; charset=utf-8", result.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private JsonObject game(JsonObject request) {
        try {
            return JsonParser.parseString(GameLink.request(profile.game().toFile(), request.toString())).getAsJsonObject();
        } catch (IOException | RuntimeException ex) {
            var r = new JsonObject(); r.addProperty("connected", false);
            if (!request.get("op").getAsString().equals("state")) r.addProperty("error", "Нет связи с игрой. Откройте выбранный профиль с Orbit.");
            return r;
        }
    }

    private static List<ModelPrompt.Pair> memory(JsonObject req) {
        var pairs = new ArrayList<ModelPrompt.Pair>();
        if (req.has("memory")) for (var element : req.getAsJsonArray("memory")) {
            var pair = element.getAsJsonObject();
            pairs.add(new ModelPrompt.Pair(pair.get("question").getAsString(), pair.get("answer").getAsString()));
        }
        return pairs;
    }

    JsonObject call(JsonObject req) throws Exception {
        String op = req.get("op").getAsString();
        return switch (op) {
            case "init" -> {
                var r = profile.info(); r.addProperty("model", model.name()); r.addProperty("platform", "desktop");
                r.add("history", history); yield r;
            }
            case "library" -> profile.info();
            case "chooseGame", "chooseLauncher" -> {
                var previous=profile.game();
                var info=profile.choose(op.equals("chooseLauncher"));
                if (!profile.game().equals(previous)) history=new JsonArray();
                yield info;
            }
            case "folder", "play" -> profile.open(op.equals("play"));
            case "install" -> {
                var state = new JsonObject(); state.addProperty("op", "state");
                if (game(state).has("revision")) yield DesktopModel.error("Сначала закройте игру в этом профиле.");
                yield profile.install(req.get("confirmation").getAsString());
            }
            case "state", "apply", "undo" -> game(req);
            case "ask" -> model.start(req.get("input").getAsString(), memory(req));
            case "progress", "stop" -> model.progress(req.get("id").getAsString(), op.equals("stop"));
            case "remember" -> {
                synchronized (profile) {
                    if (req.has("game") && !profile.game().toString().equals(req.get("game").getAsString()))
                        yield DesktopModel.error("Профиль уже изменён.");
                    var messages = req.getAsJsonArray("messages");
                    if (messages.size() > 24) yield DesktopModel.error("Слишком длинная история.");
                    history = messages.deepCopy(); yield new JsonObject();
                }
            }
            case "ping" -> new JsonObject();
            case "quit" -> { exit.countDown(); yield new JsonObject(); }
            default -> DesktopModel.error("Действие недоступно.");
        };
    }

    private void awaitClose() throws InterruptedException {
        while (!exit.await(15, TimeUnit.SECONDS)) {
            if (System.nanoTime() - last > TimeUnit.SECONDS.toNanos(150)) return;
        }
    }

    @Override public void close() {
        if (!closed.compareAndSet(false, true)) return;
        server.stop(1); workers.shutdownNow(); model.close();
        try {
            if (Files.isRegularFile(marker) && registration != null && registration.equals(Files.readString(marker))) Files.deleteIfExists(marker);
        } catch (IOException ignored) { }
    }
}
