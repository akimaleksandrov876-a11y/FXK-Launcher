package com.fxk.park;

import java.io.*;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** The launcher and the client use the same bounded, local protocol. There is no HTTP listener in the game. */
public final class GameLink {
    public static final String FILE = "config/fxkpark.session";
    public static final int LIMIT = 16384;
    private GameLink() {}

    public static InetAddress local() throws IOException {
        return InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
    }

    public static String request(File profile, String json) throws IOException {
        File file = new File(profile, FILE);
        if (!file.isFile() || file.length() > 128 || json.length() > LIMIT) throw new IOException("No game session");
        String line;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.US_ASCII))) {
            line = in.readLine();
        }
        if (line == null || !line.matches("[0-9]{1,5}:[0-9a-f]{64}")) throw new IOException("Invalid session");
        int split = line.indexOf(':');
        int port = Integer.parseInt(line.substring(0, split));
        if (port < 1024 || port > 65535) throw new IOException("Bad port");
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(local(), port), 400);
            s.setSoTimeout(3500);
            DataOutputStream output = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            output.writeUTF(line.substring(split + 1));
            output.writeUTF(json);
            output.flush();
            return new DataInputStream(s.getInputStream()).readUTF();
        }
    }
}
