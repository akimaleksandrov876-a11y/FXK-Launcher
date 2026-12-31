package com.fxk.park;

import com.google.gson.JsonObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipFile;

/** Run one short, offline completion at a time. No model server stays resident while playing. */
final class DesktopModel implements AutoCloseable {
    private static final String BIN_HASH = "afcdf0b07663df5b8486758143a9304939f077851f4de97d06a8588f3ea35742";
    private record Weights(String label, String file, long bytes, String hash) {}
    private static final List<Weights> SUPPORTED = List.of(
            new Weights("Qwen3 1.7B", "Qwen3-1.7B-Q4_K_M.gguf", 1107409472L,
                    "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897"),
            new Weights("Qwen3 0.6B", "Qwen3-0.6B-Q8_0.gguf", 639446688L,
                    "9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031"));
    private final Path directory;
    private final Weights weights;
    private volatile Job job;
    private Path runtime;
    private long verifiedTime;

    DesktopModel(Path directory) {
        this.directory = directory;
        weights = detect();
    }

    private Weights detect() {
        if (!System.getProperty("os.name", "").startsWith("Windows") || !System.getProperty("os.arch", "").equals("amd64")
                || !Files.isRegularFile(directory.resolve("llama-cpu.zip"))) return null;
        for (Weights option : SUPPORTED) {
            try { if (Files.size(directory.resolve(option.file)) == option.bytes) return option; }
            catch (IOException ignored) { }
        }
        return null;
    }

    String name() { return weights == null ? "" : weights.label; }

    static String sha256(Path path) throws IOException {
        try (var in = new DigestInputStream(Files.newInputStream(path), MessageDigest.getInstance("SHA-256"))) {
            in.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(in.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private void prepare() throws IOException {
        Path model = directory.resolve(weights.file);
        long time = Files.getLastModifiedTime(model).toMillis();
        if (time != verifiedTime || verifiedTime == 0) {
            if (!weights.hash.equals(sha256(model))) throw new IOException("Не совпала контрольная сумма Qwen.");
            verifiedTime = time;
        }
        if (runtime != null) return;
        Path archive = directory.resolve("llama-cpu.zip");
        if (!BIN_HASH.equals(sha256(archive))) throw new IOException("Проверьте архив llama-cpu.zip.");
        // A unique, private working directory keeps other programs' plugins and DLLs out of the search path.
        Path work = Files.createTempDirectory(directory, ".cpu-");
        try (var zip = new ZipFile(archive.toFile())) {
            for (var entry : Collections.list(zip.entries())) {
                String name = entry.getName();
                if (!name.matches("[a-zA-Z0-9-]+\\.dll|llama-completion\\.exe") || name.equals("ggml-rpc.dll")) continue;
                try (var in = zip.getInputStream(entry)) { Files.copy(in, work.resolve(name)); }
            }
            runtime = work;
        } finally { if (runtime == null) removeRuntime(work); }
    }

    private static void removeRuntime(Path path) {
        if (path == null) return;
        try (var entries = Files.newDirectoryStream(path)) {
            for (var file : entries) Files.deleteIfExists(file);
        } catch (IOException ignored) { }
        try { Files.deleteIfExists(path); } catch (IOException ignored) { }
    }

    static JsonObject error(String message) {
        var result = new JsonObject(); result.addProperty("error", message); return result;
    }

    synchronized JsonObject start(String input, List<ModelPrompt.Pair> memory) {
        if (weights == null) return error("Для свободного диалога нужна папка Park с моделью. Справка и команды работают без неё.");
        if (input.isBlank() || input.length() > ModelPrompt.INPUT_LIMIT) return error("Введите сообщение до 640 символов.");
        if (job != null && !job.done) return error("Дождитесь предыдущего ответа или остановите его.");
        Job next = new Job(); job = next;
        next.worker = Thread.ofPlatform().daemon().name("Park chat").start(() -> next.generate(ModelPrompt.compose(input, memory)));
        return next.status();
    }

    JsonObject progress(String id, boolean cancel) {
        var current = job;
        if (current == null || !current.id.equals(id)) return error("Диалог уже завершён.");
        if (cancel) current.stop();
        return current.status();
    }

    private final class Job {
        final String id = UUID.randomUUID().toString();
        volatile boolean done, cancelled;
        volatile String text = "", problem;
        volatile Process process;
        Thread worker;

        void generate(String prompt) {
            Path file = null;
            try {
                prepare();
                if (cancelled) return;
                // Only a relative filename crosses the native argument boundary, including on Cyrillic profiles.
                file = Files.createTempFile(runtime, "message-", ".txt");
                Files.writeString(file, prompt, StandardCharsets.UTF_8);
                String threads = String.valueOf(Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 4));
                var cmd = new ProcessBuilder(runtime.resolve("llama-completion.exe").toString(),
                        "-m", "../" + weights.file, "-f", file.getFileName().toString(), "--offline", "--no-conversation",
                        "--no-display-prompt", "--no-escape", "--no-warmup", "--simple-io", "--color", "off",
                        "-c", "2048", "-n", "224", "-t", threads, "-tb", threads, "--temp", "0.60", "--top-k", "20",
                        "--top-p", "0.83", "--repeat-penalty", "1.09");
                cmd.environment().keySet().removeIf(k -> k.startsWith("LLAMA_ARG_") || k.startsWith("GGML_"));
                process = cmd.directory(runtime.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
                process.getOutputStream().close();
                if (cancelled) return;
                var reader = Thread.ofVirtual().start(this::read);
                if (!process.waitFor(150, TimeUnit.SECONDS)) {
                    problem = text.isBlank() ? "Модель не успела ответить. Попробуйте более короткий вопрос."
                            : text + "\n\nДостигнут лимит времени. Можно задать уточняющий вопрос.";
                    return;
                }
                reader.join(1500);
                if (process.exitValue() != 0 || text.isBlank()) problem = "Модель не вернула ответ. Проверьте файлы Park и свободную память.";
            } catch (IOException e) {
                problem = "Не удалось запустить локальную модель. Проверьте файлы и доступ на запись в Park.";
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally {
                if (process != null && process.isAlive()) {
                    process.destroyForcibly();
                    try { process.waitFor(1200,TimeUnit.MILLISECONDS); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                if (file != null) try { Files.deleteIfExists(file); } catch (IOException ignored) { }
                done = true;
            }
        }

        private void read() {
            try (var stream = process.inputReader(StandardCharsets.UTF_8)) {
                char[] buffer = new char[256]; StringBuilder answer = new StringBuilder();
                int n;
                while ((n = stream.read(buffer)) >= 0 && answer.length() < 8192 && !cancelled) {
                    answer.append(buffer, 0, n); text = ModelPrompt.answer(answer.toString());
                }
            } catch (IOException ignored) { }
        }

        void stop() {
            cancelled = true;
            if (process != null) process.destroyForcibly();
        }

        JsonObject status() {
            var result = new JsonObject();
            result.addProperty("id", id); result.addProperty("done", done || cancelled);
            result.addProperty("text", text); result.addProperty("cancelled", cancelled);
            if (!cancelled && problem != null) result.addProperty("error", problem);
            return result;
        }
    }

    @Override public void close() {
        if (job != null) {
            job.stop();
            try { job.worker.join(2500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        removeRuntime(runtime);
    }
}
