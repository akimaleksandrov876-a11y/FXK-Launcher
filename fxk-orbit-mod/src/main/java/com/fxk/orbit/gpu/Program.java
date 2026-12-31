package com.fxk.orbit.gpu;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL32C.*;

/** A GLSL 1.50 program. Attribute locations are fixed before linking for GL 3.2 and LTW. */
public final class Program implements AutoCloseable {
    private final int id;

    public Program(String name, String defines, String... attributes) {
        int vertex = 0, fragment = 0;
        id = glCreateProgram();
        try {
            vertex = compile(GL_VERTEX_SHADER, name + ".vert", defines);
            fragment = compile(GL_FRAGMENT_SHADER, name + ".frag", defines);
            glAttachShader(id, vertex);
            glAttachShader(id, fragment);
            for (int i = 0; i < attributes.length; i++) glBindAttribLocation(id, i, attributes[i]);
            glLinkProgram(id);
            if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalStateException(name + ": " + glGetProgramInfoLog(id));
            }
        } catch (RuntimeException | Error e) {
            close();
            throw e;
        } finally {
            if (vertex != 0) glDeleteShader(vertex);
            if (fragment != 0) glDeleteShader(fragment);
        }
    }

    private static int compile(int type, String file, String defines) {
        String source;
        try (var in = Program.class.getResourceAsStream("/assets/fxkorbit/glsl/" + file)) {
            if (in == null) throw new IOException("Missing shader " + file);
            source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        int shader = glCreateShader(type);
        glShaderSource(shader, "#version 150\n" + defines + "\n" + source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            String log = glGetShaderInfoLog(shader);
            glDeleteShader(shader);
            throw new IllegalStateException(file + ": " + log);
        }
        return shader;
    }

    public int uniform(String name) { return glGetUniformLocation(id, name); }
    public void bind() { glUseProgram(id); }
    @Override public void close() { glDeleteProgram(id); }
}
