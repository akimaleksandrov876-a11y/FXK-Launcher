package com.fxk.orbit.gpu;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import static org.lwjgl.opengl.GL32C.*;

/** Materials for the colored and textured effect meshes. */
public final class EffectMaterial implements AutoCloseable {
    private final Program program;
    private final int view, projection, tint, sampler;

    public EffectMaterial(boolean textured) {
        program = textured ? new Program("effect", "#define TEXTURED", "Position", "UV", "Color")
                : new Program("effect", "", "Position", "Color");
        view = program.uniform("View");
        projection = program.uniform("Projection");
        tint = program.uniform("Tint");
        sampler = program.uniform("Image");
    }

    public void render(Matrix4f modelView, Matrix4f proj, float[] color, int texture, Runnable draw) {
        int previous = glGetInteger(GL_CURRENT_PROGRAM);
        int unit = 0, image = 0;
        if (sampler >= 0) {
            unit = glGetInteger(GL_ACTIVE_TEXTURE);
            glActiveTexture(GL_TEXTURE0);
            image = glGetInteger(GL_TEXTURE_BINDING_2D);
            glBindTexture(GL_TEXTURE_2D, texture);
        }
        try (var stack = MemoryStack.stackPush()) {
            program.bind();
            var matrix = stack.mallocFloat(16);
            glUniformMatrix4fv(view, false, modelView.get(matrix));
            glUniformMatrix4fv(projection, false, proj.get(matrix));
            glUniform4f(tint, color[0], color[1], color[2], color[3]);
            if (sampler >= 0) glUniform1i(sampler, 0);
            draw.run();
        } finally {
            glUseProgram(previous);
            if (sampler >= 0) {
                glBindTexture(GL_TEXTURE_2D, image);
                glActiveTexture(unit);
            }
        }
    }

    @Override public void close() { program.close(); }
}
