package com.fxk.park;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.ServerSocket;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class MobileParkTest {
    @TempDir Path dir;

    private MobilePark park(boolean inGame, String history) {
        return new MobilePark(dir.toFile(), inGame, new MobileModel(dir.toFile(), null, 30, () -> false), history);
    }

    private static JsonObject call(MobilePark park, String json) {
        return JsonParser.parseString(park.request(json)).getAsJsonObject();
    }

    @Test void readsOnlyInstalledModsAndDoesNotNeedAChatModel() throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        for (String name : List.of("FXKVisual-1.1.3.jar", "fxkorbit-1.0.0.jar", "other.jar", "fxkskins-1.0.jar.disabled", "fabric-api-1.jar.part"))
            Files.writeString(mods.resolve(name), "test");
        var p = park(false, null);
        var init = call(p, "{\"op\":\"init\"}");
        assertEquals("android", init.get("platform").getAsString());
        assertFalse(init.get("inGame").getAsBoolean());
        assertFalse(init.getAsJsonObject("modelInfo").get("supported").getAsBoolean());
        assertEquals("", init.get("model").getAsString());
        assertEquals(3, init.get("modCount").getAsInt());
        var files = init.getAsJsonObject("modules");
        assertEquals(2, files.size());
        assertEquals("FXKVisual-1.1.3.jar", files.get("fxkvisual").getAsString());
        assertTrue(files.has("fxkorbit"));
        assertFalse(init.toString().contains(dir.toString()));
        assertFalse(call(p, "{\"op\":\"state\"}").get("connected").getAsBoolean());
        for (String op : List.of("download", "install", "folder", "chooseGame", "play", "quit", "apply", "undo"))
            assertTrue(call(p, "{\"op\":\"" + op + "\"}").has("error"), op);
        assertTrue(call(p, "{\"op\":\"ask\",\"input\":\"Привет\"}").has("error"));
    }

    @Test void handoffKeepsOnlyRecentMessagesAndPlainText() {
        var p = park(false, "[");
        assertEquals("[]", p.snapshot());
        var req = new JsonObject();
        req.addProperty("op", "remember");
        var messages = new JsonArray();
        req.add("messages", messages);
        for (int i = 0; i < 30; i++) {
            var item = new JsonObject();
            item.addProperty("role", i % 2 == 0 ? "user" : "park");
            item.addProperty("text", "Реплика " + i + "\n<текст>\"🌙");
            item.addProperty("generated", true);
            item.addProperty("action", "apply");
            messages.add(item);
        }
        assertFalse(call(p, req.toString()).has("error"));
        var game = call(park(true, p.snapshot()), "{\"op\":\"init\"}");
        assertTrue(game.get("inGame").getAsBoolean());
        var log = game.getAsJsonArray("history");
        assertEquals(24, log.size());
        assertFalse(log.get(0).getAsJsonObject().get("generated").getAsBoolean());
        assertTrue(log.get(23).getAsJsonObject().get("generated").getAsBoolean());
        assertEquals("Реплика 29\n<текст>\"🌙", log.get(23).getAsJsonObject().get("text").getAsString());
        assertFalse(log.toString().contains("action"));
        for (var item : messages) item.getAsJsonObject().addProperty("text", "ж".repeat(2047) + "🌙");
        assertFalse(call(p, req.toString()).has("error"));
        assertTrue(p.snapshot().length() <= 24576);
        var reduced = JsonParser.parseString(p.snapshot()).getAsJsonArray();
        assertEquals(2047, reduced.get(0).getAsJsonObject().get("text").getAsString().length());
        assertEquals(p.snapshot(), park(true, p.snapshot()).snapshot());
        assertEquals("[]", park(true, "[null,{},42,{\"role\":\"system\",\"text\":\"x\"}]").snapshot());
        assertFalse(call(p, "{\"op\":\"remember\",\"messages\":[]}").has("error"));
        assertEquals("[]", p.snapshot());
    }

    @Test void invalidRequestsAreRecoverable() {
        var p = park(false, null);
        for (String raw : new String[]{null, "", "[", "null", "[]", "{}", "{\"op\":\"progress\"}", "x".repeat(MobilePark.MAX_REQUEST + 1)})
            assertTrue(call(p, raw).has("error"));
        assertFalse(call(p, "{\"op\":\"library\"}").has("error"));
    }

    @Test void backgroundingBlocksQueuedModelWorkButKeepsHistory() {
        var p = park(true, "[{\"role\":\"user\",\"text\":\"Мой мир\"}]");
        String snapshot = p.snapshot();
        p.setVisible(false);
        for (String op : List.of("ask", "download")) {
            var reply = call(p, "{\"op\":\"" + op + "\",\"input\":\"Идея\"}");
            assertTrue(reply.get("error").getAsString().contains("Открой Парк"));
        }
        p.setVisible(true);
        assertTrue(call(p, "{\"op\":\"download\"}").get("error").getAsString().contains("Android 9"));
        assertEquals(snapshot, p.snapshot());
    }

    @Test void readsTheGameReplyForTheActivityProfile() throws Exception {
        var p = park(true, null);
        try (var server = new ServerSocket(0, 1, GameLink.local())) {
            server.setSoTimeout(3000);
            Path link = dir.resolve(GameLink.FILE);
            Files.createDirectories(link.getParent());
            Files.writeString(link, server.getLocalPort() + ":" + "ab".repeat(32));
            var reply = CompletableFuture.supplyAsync(() -> call(p, "{\"op\":\"state\"}"));
            try (var peer = server.accept()) {
                peer.setSoTimeout(2000);
                var in = new DataInputStream(peer.getInputStream());
                assertEquals("ab".repeat(32), in.readUTF());
                assertEquals("{\"op\":\"state\"}", in.readUTF());
                new DataOutputStream(peer.getOutputStream()).writeUTF("{\"connected\":true,\"values\":{\"weather.mode\":\"Метель\"}}");
            }
            assertEquals("Метель", reply.get(3, TimeUnit.SECONDS).getAsJsonObject("values").get("weather.mode").getAsString());
        }
    }

    @Test void resumeRequiresTheExactByteRangeOrAFreshFullResponse() throws IOException {
        long total = MobileModel.BYTES;
        String suffix = "-" + (total - 1) + "/" + total;
        assertEquals(0, MobileModel.transferOffset(200, 80, null));
        assertEquals(80, MobileModel.transferOffset(206, 80, "bytes 80" + suffix));
        for (String range : new String[]{null, "bytes 0" + suffix, "bytes 80-100/101", "bytes 80-100/" + total})
            assertThrows(IOException.class, () -> MobileModel.transferOffset(206, 80, range));
        assertThrows(IOException.class, () -> MobileModel.transferOffset(416, 80, null));
        assertThrows(IOException.class, () -> MobileModel.transferOffset(206, -1, "bytes -1" + suffix));
        assertThrows(IOException.class, () -> MobileModel.transferOffset(200, total, null));
    }

    private static File executable() {
        return new File(System.getProperty("java.home"), File.separatorChar == '/' ? "bin/java" : "bin/java.exe");
    }

    @Test void oldAndroidKeepsCommandsAndHistoryEvenWithAnExecutableAndWeights() throws IOException {
        try (var file = new RandomAccessFile(dir.resolve(MobileModel.FILE).toFile(), "rw")) { file.setLength(MobileModel.BYTES); }
        for (int api : new int[]{21, 25, 26, 27}) {
            var model = new MobileModel(dir.toFile(), executable(), api, () -> fail("Inference attempted on API " + api));
            var park = new MobilePark(dir.toFile(), false, model, "[{\"role\":\"user\",\"text\":\"Привет\"}]");
            var init = call(park, "{\"op\":\"init\"}");
            assertFalse(init.getAsJsonObject("modelInfo").get("supported").getAsBoolean());
            assertEquals("", init.get("model").getAsString());
            assertEquals(1, init.getAsJsonArray("history").size());
            assertTrue(call(park, "{\"op\":\"download\"}").has("error"));
            assertTrue(call(park, "{\"op\":\"ask\",\"input\":\"Привет\"}").has("error"));
            assertFalse(call(park, "{\"op\":\"state\"}").get("connected").getAsBoolean());
        }
    }

    @Test void modelStatusSurvivesAPauseAndRemovalDoesNotTouchOtherFiles() throws IOException {
        // No download or executable invocation: the memory check always declines inference.
        Files.writeString(dir.resolve("prompt.txt"), "unfinished");
        Files.writeString(dir.resolve("keep"), "other file");
        var part = Files.write(dir.resolve(MobileModel.FILE + ".part"), new byte[128]);
        var model = new MobileModel(dir.toFile(), executable(), 28, () -> false);
        assertFalse(Files.exists(dir.resolve("prompt.txt")));
        assertTrue(model.status().get("supported").getAsBoolean());
        assertEquals(MobileModel.BYTES, model.status().get("total").getAsLong());
        assertEquals(128, model.pause().get("downloaded").getAsLong());
        assertFalse(model.status().get("downloading").getAsBoolean());
        assertEquals("", model.status().get("model").getAsString());
        assertEquals(0, model.remove().get("downloaded").getAsLong());
        assertFalse(Files.exists(part));
        try (var file = new RandomAccessFile(dir.resolve(MobileModel.FILE).toFile(), "rw")) { file.setLength(MobileModel.BYTES); }
        assertEquals(MobileModel.NAME, model.status().get("model").getAsString());
        assertTrue(model.ask("Идея для дома", List.of()).get("error").getAsString().contains("ОЗУ"));
        assertTrue(model.ask("x".repeat(641), List.of()).has("error"));
        assertTrue(model.progress("absent", true).has("error"));
        assertEquals("", model.remove().get("model").getAsString());
        assertEquals("other file", Files.readString(dir.resolve("keep")));
    }
}
