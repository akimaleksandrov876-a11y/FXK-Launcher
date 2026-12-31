package com.fxk.park;

import com.google.gson.JsonObject;

import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Android 9+ ARM64. The executable and all CPU libraries are installed by the APK.
 * Only the optional GGUF and an incomplete transfer live in private, non-backed-up storage. */
public final class MobileModel {
    static final String NAME = "Qwen3 0.6B";
    static final String FILE = "Qwen3-0.6B-Q8_0.gguf";
    static final long BYTES = 639446688L;
    private static final int MIN_API = 28; // Minimum Android API of the packaged ARM64 llama.cpp executable.
    private static final String SHA = "9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031";
    private static final String SOURCE = "https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/resolve/"
            + "23749fefcc72300e3a2ad315e1317431b06b590a/" + FILE + "?download=true";

    public interface MemoryCheck { boolean available(); }
    private final File directory, program, weights, partial;
    private final MemoryCheck memory;
    private volatile Transfer transfer;
    private volatile Answer answer;
    private volatile long checked;

    public MobileModel(File directory, File program, int apiLevel, MemoryCheck memory) {
        this.directory = directory;
        this.program = apiLevel >= MIN_API ? program : null;
        this.memory = memory;
        weights = new File(directory, FILE);
        partial = new File(directory, FILE + ".part");
        // A process may have been reclaimed while a question was in flight.
        new File(directory, "prompt.txt").delete();
    }

    private boolean ready() { return weights.isFile() && weights.length() == BYTES; }
    private boolean supported() { return program != null && program.isFile() && program.canExecute(); }
    private boolean busy() { return answer != null && !answer.done; }
    private boolean downloading() { return transfer != null && !transfer.done; }

    static JsonObject error(String text) {
        JsonObject response = new JsonObject();
        response.addProperty("error", text);
        return response;
    }

    synchronized JsonObject status() {
        JsonObject info = new JsonObject();
        // Snapshot done before the file checks: publishing the renamed file happens before done.
        boolean active = downloading(), available = ready(), supported = supported();
        info.addProperty("supported", supported);
        info.addProperty("model", supported && available ? NAME : "");
        info.addProperty("total", BYTES);
        info.addProperty("downloaded", available ? BYTES : Math.min(BYTES, partial.length()));
        info.addProperty("downloading", active);
        info.addProperty("checking", active && transfer.checking);
        info.addProperty("pausing", active && transfer.cancel);
        if (transfer != null && !transfer.cancel && transfer.problem != null) info.addProperty("problem", transfer.problem);
        return info;
    }

    synchronized JsonObject download() {
        if (!supported()) return error("Для локального чата нужен Android 9 или новее и процессор ARM64.");
        if (ready() || downloading()) return status();
        if (!directory.isDirectory() && !directory.mkdirs()) return error("Не удалось подготовить папку модели.");
        if (partial.length() > BYTES && !partial.delete()) return error("Не удалось очистить незавершённую загрузку.");
        if (!spaceFor(BYTES - partial.length())) return error("Для загрузки освободи ещё немного места в памяти телефона.");
        transfer = new Transfer();
        new Thread(transfer, "Park download").start();
        return status();
    }

    private boolean spaceFor(long bytes) { return directory.getUsableSpace() >= bytes + 32 * 1024 * 1024; }

    synchronized JsonObject pause() {
        if (downloading()) transfer.cancel = true;
        return status();
    }

    synchronized JsonObject remove() {
        if (busy() || downloading()) return error("Сначала останови ответ или загрузку модели.");
        if ((weights.exists() && !weights.delete()) || (partial.exists() && !partial.delete()))
            return error("Не удалось удалить файл модели.");
        transfer = null;
        checked = 0;
        return status();
    }

    public synchronized void stop() {
        pause();
        if (busy()) answer.stop();
    }

    // GET only. The server may ignore Range and provide a fresh full file. Never append it to a partial file.
    static long transferOffset(int status, long offset, String range) throws IOException {
        if (offset < 0 || offset >= BYTES) throw new IOException("Invalid local model size");
        if (status == 200) return 0;
        if (status == 206 && ("bytes " + offset + "-" + (BYTES - 1) + "/" + BYTES).equals(range)) return offset;
        throw new IOException("Unexpected model range");
    }

    private static HttpsURLConnection connect(long offset) throws IOException {
        URL url = new URL(SOURCE);
        for (int attempt = 0; attempt < 6; attempt++) {
            if (!"https".equals(url.getProtocol())) throw new IOException("HTTPS required");
            HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(16000);
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (offset > 0) connection.setRequestProperty("Range", "bytes=" + offset + "-");
            try {
                int code = connection.getResponseCode();
                if (code < 300 || code >= 400) return connection;
                String location = connection.getHeaderField("Location");
                if (location == null) throw new IOException("Missing redirect");
                url = new URL(url, location);
            } catch (IOException ex) { connection.disconnect(); throw ex; }
            connection.disconnect();
        }
        throw new IOException("Too many redirects");
    }

    private static class Task {
        volatile boolean done, cancel;
        volatile String problem;

        boolean valid(File file) throws IOException {
            if (file.length() != BYTES) return false;
            try (InputStream in = new FileInputStream(file)) {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] buffer = new byte[128 * 1024];
                int count;
                while (!cancel && (count = in.read(buffer)) >= 0) digest.update(buffer, 0, count);
                if (cancel) return false;
                StringBuilder text = new StringBuilder(64);
                for (byte b : digest.digest()) text.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
                return SHA.contentEquals(text);
            } catch (NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
        }
    }

    private final class Transfer extends Task implements Runnable {
        volatile boolean checking;

        @Override public void run() {
            try {
                long position = partial.length();
                if (position < BYTES && !cancel) fetch(position);
                if (cancel) return;
                checking = true;
                if (!valid(partial)) {
                    if (cancel) return;
                    partial.delete();
                    problem = "Контрольная сумма Qwen не совпала. Запусти загрузку заново.";
                    return;
                }
                if (cancel) return;
                if (!partial.renameTo(weights)) throw new IOException("Model rename failed");
                checked = weights.lastModified();
            } catch (IOException | RuntimeException ex) {
                problem = "Не удалось загрузить Qwen. Проверь связь с Hugging Face и свободное место. Загрузку можно продолжить.";
            } finally { done = true; }
        }

        private void fetch(long position) throws IOException {
            HttpsURLConnection c = connect(position);
            try {
                position = transferOffset(c.getResponseCode(), position, c.getHeaderField("Content-Range"));
                int length = c.getContentLength();
                if (length >= 0 && length != BYTES - position) throw new IOException("Wrong size");
                if (cancel) return;
                try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(partial, position != 0)) {
                    byte[] block = new byte[64 * 1024];
                    int count;
                    while (!cancel && (count = in.read(block)) != -1) {
                        if (position + count > BYTES) throw new IOException("Too much data");
                        out.write(block, 0, count);
                        position += count;
                    }
                    if (!cancel && position != BYTES) throw new EOFException();
                    out.getFD().sync();
                }
            } finally { c.disconnect(); }
        }
    }

    synchronized JsonObject ask(String input, List<ModelPrompt.Pair> previous) {
        if (!supported() || !ready()) return error("Скачай модель в настройках Парка для свободного диалога.");
        if (busy()) return error("Дождись предыдущего ответа или останови его.");
        if (input.trim().isEmpty() || input.length() > ModelPrompt.INPUT_LIMIT) return error("Введи сообщение до 640 символов.");
        if (!memory.available()) return error("Для ответа мало свободной ОЗУ. Закрой другие приложения. Справка и команды доступны.");
        Answer task = new Answer();
        answer = task;
        new Thread(() -> task.run(ModelPrompt.compose(input, previous)), "Park answer").start();
        return task.progress();
    }

    synchronized JsonObject progress(String id, boolean cancel) {
        if (answer == null || !id.equals(answer.id)) return error("Диалог уже завершён.");
        if (cancel && !answer.done) answer.stop();
        return answer.progress();
    }

    // Only ask() constructs an Answer, after supported() has checked the API-gated executable.
    // Keep the API 26 Process methods here so help and commands remain usable from API 21.
    @SuppressWarnings("NewApi")
    private final class Answer extends Task {
        final String id = UUID.randomUUID().toString();
        volatile Process process;
        volatile String text = "";

        void run(String prompt) {
            File file = new File(directory, "prompt.txt");
            try {
                if (checked == 0 || checked != weights.lastModified()) {
                    if (!valid(weights)) {
                        if (cancel) return;
                        weights.delete();
                        problem = "Файл модели повреждён. Скачай Qwen ещё раз в настройках.";
                        return;
                    }
                    checked = weights.lastModified();
                }
                if (cancel) return;
                try (OutputStream out = new FileOutputStream(file)) { out.write(prompt.getBytes(StandardCharsets.UTF_8)); }
                String threads = String.valueOf(Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 2)));
                File lib = program.getParentFile();
                ProcessBuilder cmd = new ProcessBuilder(program.getAbsolutePath(), "-m", weights.getAbsolutePath(),
                        "-f", file.getAbsolutePath(), "--offline", "--no-conversation", "--no-display-prompt", "--no-escape",
                        "--no-warmup", "--simple-io", "--color", "off", "-ngl", "0", "-c", "2048", "-n", "160", "-b", "128",
                        "-ub", "64", "-t", threads, "-tb", threads, "--temp", "0.6", "--top-k", "20", "--top-p", "0.83", "--repeat-penalty", "1.09");
                // Only the APK's native library directory participates in ggml CPU backend discovery.
                cmd.environment().put("LD_LIBRARY_PATH", lib.getAbsolutePath());
                cmd.environment().put("HOME", directory.getAbsolutePath());
                cmd.environment().put("TMPDIR", directory.getAbsolutePath());
                process = cmd.directory(lib).redirectError(ProcessBuilder.Redirect.to(new File(File.separatorChar == '/' ? "/dev/null" : "NUL"))).start();
                process.getOutputStream().close();
                if (cancel) return;
                Thread read = new Thread(this::read, "Park tokens");
                read.start();
                if (!process.waitFor(180, TimeUnit.SECONDS)) {
                    problem = text.isEmpty() ? "Ответ занял слишком много времени. Попробуй короткий вопрос."
                            : text + "\n\nВремя ответа истекло.";
                    return;
                }
                read.join(1500);
                if (process.exitValue() != 0 || text.isEmpty()) problem = "Модель не вернула ответ. Проверь свободную память телефона.";
            } catch (IOException | RuntimeException ex) {
                problem = "Не удалось запустить Qwen на устройстве. Справка и команды доступны.";
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                cancel = true;
            } finally {
                if (process != null && process.isAlive()) process.destroyForcibly();
                file.delete();
                done = true;
            }
        }

        private void read() {
            try (Reader in = new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)) {
                StringBuilder output = new StringBuilder();
                char[] chars = new char[256];
                int n;
                while (!cancel && output.length() < 8192 && (n = in.read(chars)) >= 0) {
                    output.append(chars, 0, n);
                    text = ModelPrompt.answer(output.toString());
                }
            } catch (IOException ignored) { /* interrupted generation */ }
        }

        void stop() {
            cancel = true;
            Process p = process;
            if (p != null) p.destroyForcibly();
        }

        JsonObject progress() {
            JsonObject result = new JsonObject();
            result.addProperty("id", id);
            result.addProperty("done", done || cancel);
            result.addProperty("cancelled", cancel);
            result.addProperty("text", text);
            if (problem != null && !cancel) result.addProperty("error", problem);
            return result;
        }
    }
}
