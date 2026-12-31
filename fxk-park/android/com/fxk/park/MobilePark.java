package com.fxk.park;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Small Android API. Paths come from the host activity, never from the WebView. */
public final class MobilePark {
    public static final int MAX_REQUEST = 65536;
    private static final int MAX_HISTORY = 24576;
    private final File game;
    private final boolean inGame;
    private final MobileModel model;
    private volatile JsonArray history = new JsonArray();
    private boolean visible = true;

    public MobilePark(File game, boolean inGame, MobileModel model, String snapshot) {
        this.game = game;
        this.inGame = inGame;
        this.model = model;
        if (snapshot != null && snapshot.length() <= MAX_HISTORY) {
            try { remember(JsonParser.parseString(snapshot).getAsJsonArray()); }
            catch (RuntimeException ignored) { /* Ignore an incomplete Activity hand-off. */ }
        }
    }

    public String snapshot() { return history.toString(); }

    // A slow game request may have left an ask/download queued behind it when the Activity stopped.
    // Serialize just the start and stop operations. The UI thread never waits on the game socket.
    public synchronized void setVisible(boolean value) {
        if (visible && !value) model.stop();
        visible = value;
    }

    private synchronized JsonObject startModelTask(String op, JsonObject request) {
        if (!visible) return MobileModel.error("Открой Парк и повтори запрос.");
        if (op.equals("download")) return model.download();
        return model.ask(request.get("input").getAsString(), pairs(request));
    }

    private void remember(JsonArray messages) {
        JsonArray filtered = new JsonArray();
        for (int i = Math.max(0, messages.size() - 24); i < messages.size(); i++) {
            if (!messages.get(i).isJsonObject()) continue;
            JsonObject message = messages.get(i).getAsJsonObject();
            if (!message.has("role") || !message.get("role").isJsonPrimitive()
                    || !message.has("text") || !message.get("text").isJsonPrimitive()
                    || !message.getAsJsonPrimitive("text").isString()) continue;
            String role = message.get("role").getAsString();
            if (!role.equals("user") && !role.equals("park")) continue;
            String text = message.get("text").getAsString();
            JsonObject item = new JsonObject();
            item.addProperty("role", role);
            int end = Math.min(text.length(), 2048);
            if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
            item.addProperty("text", text.substring(0, end));
            item.addProperty("generated", role.equals("park") && message.has("generated")
                    && message.get("generated").isJsonPrimitive() && message.get("generated").getAsBoolean());
            filtered.add(item);
        }
        while (filtered.toString().length() > MAX_HISTORY) filtered.remove(0);
        history = filtered;
    }

    private JsonObject library() {
        File mods = new File(game, "mods");
        File[] jars = mods.listFiles(f -> f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".jar"));
        JsonObject modules = new JsonObject();
        if (jars != null) for (File file : jars) {
            String name = file.getName().toLowerCase(Locale.ROOT);
            for (String id : new String[]{"fxkvisual", "fxkorbit", "fxkskins", "fabric-api"}) {
                if (name.startsWith(id + "-") && file.length() > 0) modules.addProperty(id, file.getName());
            }
        }
        JsonObject info = new JsonObject();
        info.addProperty("platform", "android");
        info.addProperty("game", "Fabric 1.21.4");
        info.addProperty("inGame", inGame);
        info.addProperty("modCount", jars == null ? 0 : jars.length);
        info.add("modules", modules);
        return info;
    }

    private JsonObject game(JsonObject request) {
        try {
            String reply = GameLink.request(game, request.toString());
            return JsonParser.parseString(reply).getAsJsonObject();
        } catch (IOException | RuntimeException ex) {
            JsonObject result = new JsonObject();
            result.addProperty("connected", false);
            if (!request.get("op").getAsString().equals("state")) result.addProperty("error", "Связь с игрой потеряна. Открой Парк в игре ещё раз.");
            return result;
        }
    }

    private List<ModelPrompt.Pair> pairs(JsonObject request) {
        List<ModelPrompt.Pair> pairs = new ArrayList<>();
        if (!request.has("memory")) return pairs;
        JsonArray memory = request.getAsJsonArray("memory");
        for (int i = Math.max(0, memory.size() - 2); i < memory.size(); i++) {
            JsonObject p = memory.get(i).getAsJsonObject();
            pairs.add(new ModelPrompt.Pair(p.get("question").getAsString(), p.get("answer").getAsString()));
        }
        return pairs;
    }

    public String request(String raw) {
        if (raw == null || raw.length() > MAX_REQUEST) return MobileModel.error("Слишком большой запрос.").toString();
        try { return call(JsonParser.parseString(raw).getAsJsonObject()).toString(); }
        catch (RuntimeException e) { return MobileModel.error("Проверь запрос и попробуй ещё раз.").toString(); }
    }

    private JsonObject call(JsonObject req) {
        String op = req.get("op").getAsString();
        switch (op) {
            case "init":
                JsonObject info = library();
                JsonObject status = model.status();
                info.add("modelInfo", status);
                info.add("model", status.get("model"));
                info.add("history", history);
                return info;
            case "library": return library();
            case "state": case "apply": case "undo": return game(req);
            case "remember":
                remember(req.getAsJsonArray("messages"));
                return new JsonObject();
            case "ask": case "download": return startModelTask(op, req);
            case "progress": case "stop": return model.progress(req.get("id").getAsString(), op.equals("stop"));
            case "model": return model.status();
            case "pause": return model.pause();
            case "remove": return model.remove();
            default: return MobileModel.error("Это действие недоступно на телефоне.");
        }
    }
}
