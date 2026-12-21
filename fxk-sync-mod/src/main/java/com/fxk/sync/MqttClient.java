package com.fxk.sync;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Minimal MQTT 3.1.1 client over WebSocket (QoS 0, clean session). Uses only java.net.http, so it
 * works on any Java 21 runtime without extra dependencies.
 */
final class MqttClient {
    interface MessageListener {
        void onMessage(String topic, byte[] payload, boolean retained);
    }

    private final WebSocket webSocket;
    private final Object sendLock = new Object();
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicBoolean closedNotified = new AtomicBoolean(false);

    private MqttClient(WebSocket webSocket) {
        this.webSocket = webSocket;
    }

    static MqttClient connect(URI uri, String clientId, MessageListener listener, long timeoutMs) throws Exception {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMs))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        CountDownLatch connack = new CountDownLatch(1);
        AtomicInteger returnCode = new AtomicInteger(-1);
        MqttClient[] holder = new MqttClient[1];
        ByteArrayOutputStream rx = new ByteArrayOutputStream();
        Object rxLock = new Object();

        WebSocket.Listener wsListener = new WebSocket.Listener() {
            @Override
            public void onOpen(WebSocket webSocket) {
                webSocket.request(1);
            }

            @Override
            public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
                byte[] chunk = new byte[data.remaining()];
                data.get(chunk);
                synchronized (rxLock) {
                    rx.write(chunk, 0, chunk.length);
                    byte[] all = rx.toByteArray();
                    int consumed = parsePackets(all, holder[0], listener, connack, returnCode);
                    rx.reset();
                    if (consumed < all.length) {
                        rx.write(all, consumed, all.length - consumed);
                    }
                }
                webSocket.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
                MqttClient client = holder[0];
                if (client != null) client.notifyClosed();
                return null;
            }

            @Override
            public void onError(WebSocket webSocket, Throwable error) {
                MqttClient client = holder[0];
                if (client != null) client.notifyClosed();
                connack.countDown();
            }
        };

        WebSocket ws = http.newWebSocketBuilder()
                .subprotocols("mqtt")
                .connectTimeout(Duration.ofMillis(timeoutMs))
                .buildAsync(uri, wsListener)
                .get(timeoutMs + 2000L, TimeUnit.MILLISECONDS);

        MqttClient client = new MqttClient(ws);
        holder[0] = client;
        client.sendRaw(encodeConnect(clientId, 60));
        if (!connack.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            client.abort();
            throw new IOException("MQTT CONNACK timeout");
        }
        if (returnCode.get() != 0) {
            client.abort();
            throw new IOException("MQTT connection refused, code=" + returnCode.get());
        }
        return client;
    }

    boolean isOpen() {
        return !closed.get() && !closedNotified.get()
                && !webSocket.isInputClosed() && !webSocket.isOutputClosed();
    }

    void subscribe(String topicFilter) throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(0x00);
        body.write(0x01); // packet identifier
        body.writeBytes(utf(topicFilter));
        body.write(0x00); // requested QoS 0
        byte[] b = body.toByteArray();
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        packet.write(0x82);
        packet.writeBytes(encodeLength(b.length));
        packet.writeBytes(b);
        sendRaw(packet.toByteArray());
    }

    void publish(String topic, byte[] payload, boolean retained) throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(utf(topic));
        if (payload != null && payload.length > 0) {
            body.writeBytes(payload);
        }
        byte[] b = body.toByteArray();
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        packet.write(retained ? 0x31 : 0x30);
        packet.writeBytes(encodeLength(b.length));
        packet.writeBytes(b);
        sendRaw(packet.toByteArray());
    }

    void disconnect() {
        closed.set(true);
        try {
            webSocket.sendBinary(ByteBuffer.wrap(new byte[]{(byte) 0xE0, 0x00}), true)
                    .get(2L, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
        }
        try {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "").get(2L, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
        }
    }

    void abort() {
        closed.set(true);
        try {
            webSocket.abort();
        } catch (Throwable ignored) {
        }
    }

    private void notifyClosed() {
        if (closedNotified.compareAndSet(false, true)) {
            closed.set(true);
        }
    }

    private void sendRaw(byte[] data) throws Exception {
        synchronized (sendLock) {
            if (closed.get() || closedNotified.get()) {
                throw new IOException("MQTT connection closed");
            }
            webSocket.sendBinary(ByteBuffer.wrap(data), true).get(5L, TimeUnit.SECONDS);
        }
    }

    private static int parsePackets(byte[] all, MqttClient client, MessageListener listener,
                                    CountDownLatch connack, AtomicInteger returnCode) {
        int pos = 0;
        while (pos < all.length) {
            int header = all[pos] & 0xFF;
            int packetType = header & 0xF0;
            int mult = 1;
            int len = 0;
            int p = pos + 1;
            boolean complete = false;
            while (p < all.length) {
                int b = all[p++] & 0xFF;
                len += (b & 0x7F) * mult;
                if ((b & 0x80) == 0) {
                    complete = true;
                    break;
                }
                mult *= 128;
                if (mult > 128 * 128 * 128) {
                    return all.length;
                }
            }
            if (!complete || p + len > all.length) break;
            int body = p;
            int end = p + len;
            if (packetType == 0x20) {
                if (end - body >= 2) returnCode.set(all[body + 1] & 0xFF);
                connack.countDown();
            } else if (packetType == 0x30 && client != null && end - body >= 2) {
                int topicLen = ((all[body] & 0xFF) << 8) | (all[body + 1] & 0xFF);
                int qos = (header >> 1) & 0x03;
                int off = body + 2;
                if (off + topicLen <= end) {
                    String topic = new String(all, off, topicLen, StandardCharsets.UTF_8);
                    off += topicLen;
                    if (qos > 0) off += 2;
                    boolean retained = (header & 0x01) != 0;
                    if (off <= end) {
                        byte[] payload = new byte[end - off];
                        System.arraycopy(all, off, payload, 0, payload.length);
                        try {
                            listener.onMessage(topic, payload, retained);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            pos = end;
        }
        return pos;
    }

    private static byte[] utf(String value) {
        byte[] b = value.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[2 + b.length];
        out[0] = (byte) (b.length >> 8);
        out[1] = (byte) b.length;
        System.arraycopy(b, 0, out, 2, b.length);
        return out;
    }

    private static byte[] encodeLength(int length) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(4);
        int x = length;
        do {
            int b = x % 128;
            x /= 128;
            if (x > 0) b |= 0x80;
            out.write(b);
        } while (x > 0);
        return out.toByteArray();
    }

    private static byte[] encodeConnect(String clientId, int keepAliveSeconds) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(utf("MQTT"));
        body.write(4); // protocol level 3.1.1
        body.write(0x02); // clean session
        body.write((keepAliveSeconds >> 8) & 0xFF);
        body.write(keepAliveSeconds & 0xFF);
        body.writeBytes(utf(clientId));
        byte[] b = body.toByteArray();
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        packet.write(0x10);
        packet.writeBytes(encodeLength(b.length));
        packet.writeBytes(b);
        return packet.toByteArray();
    }
}
