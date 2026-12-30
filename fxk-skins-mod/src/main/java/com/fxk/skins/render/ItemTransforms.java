package com.fxk.skins.render;

import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.client.render.model.json.Transformation;
import org.joml.Vector3f;

/**
 * Vanilla-equivalent display transforms (degrees / 1/16 block units) for flat item skins.
 */
public final class ItemTransforms {
    private ItemTransforms() {
    }

    private static Transformation tr(float rx, float ry, float rz, float tx, float ty, float tz,
                                     float sx, float sy, float sz) {
        // Vanilla JSON display translations are in 1/16 block units; Transformation.apply uses blocks.
        // The vanilla deserializer multiplies them by 0.0625 (Transformation.Deserializer), so do the same.
        return new Transformation(new Vector3f(rx, ry, rz),
                new Vector3f(tx * 0.0625f, ty * 0.0625f, tz * 0.0625f),
                new Vector3f(sx, sy, sz));
    }

    private static ModelTransformation buildGenerated() {
        Transformation ground = tr(0, 0, 0, 0, 2, 0, .5f, .5f, .5f);
        Transformation head = tr(0, 180, 0, 0, 13, 7, 1, 1, 1);
        Transformation thirdRight = tr(0, 0, 0, 0, 3, 1, .55f, .55f, .55f);
        Transformation thirdLeft = thirdRight;
        Transformation firstRight = tr(0, -90, 25, 1.13f, 3.2f, 1.13f, .68f, .68f, .68f);
        Transformation firstLeft = firstRight;
        Transformation fixed = tr(0, 180, 0, 0, 0, 0, 1, 1, 1);
        return new ModelTransformation(thirdLeft, thirdRight, firstLeft, firstRight, head, Transformation.IDENTITY, ground, fixed);
    }

    private static ModelTransformation buildHandheld() {
        Transformation ground = tr(0, 0, 0, 0, 2, 0, .5f, .5f, .5f);
        Transformation head = tr(0, 180, 0, 0, 13, 7, 1, 1, 1);
        Transformation thirdRight = tr(0, -90, 55, 0, 4.0f, .5f, .85f, .85f, .85f);
        Transformation thirdLeft = tr(0, 90, -55, 0, 4.0f, .5f, .85f, .85f, .85f);
        Transformation firstRight = tr(0, -90, 25, 1.13f, 3.2f, 1.13f, .68f, .68f, .68f);
        Transformation firstLeft = tr(0, 90, -25, 1.13f, 3.2f, 1.13f, .68f, .68f, .68f);
        Transformation fixed = tr(0, 180, 0, 0, 0, 0, 1, 1, 1);
        return new ModelTransformation(thirdLeft, thirdRight, firstLeft, firstRight, head, Transformation.IDENTITY, ground, fixed);
    }

    private static ModelTransformation buildHandheldMace() {
        Transformation ground = tr(0, 0, 0, 0, 2, 0, .5f, .5f, .5f);
        Transformation head = tr(0, 180, 0, 0, 13, 7, 1, 1, 1);
        Transformation thirdRight = tr(0, -90, 55, 0, 4.0f, 1f, 1, 1, 1);
        Transformation thirdLeft = tr(0, 90, -55, 0, 4.0f, 1f, 1, 1, 1);
        Transformation firstRight = tr(0, -90, 25, 0, 3f, .8f, .9f, .9f, .9f);
        Transformation firstLeft = tr(0, 90, -25, 0, 3f, .8f, .9f, .9f, .9f);
        Transformation fixed = tr(0, 180, 0, 0, 0, 0, 1, 1, 1);
        return new ModelTransformation(thirdLeft, thirdRight, firstLeft, firstRight, head, Transformation.IDENTITY, ground, fixed);
    }

    public static final ModelTransformation GENERATED = buildGenerated();
    public static final ModelTransformation HANDHELD = buildHandheld();
    public static final ModelTransformation HANDHELD_MACE = buildHandheldMace();
}
