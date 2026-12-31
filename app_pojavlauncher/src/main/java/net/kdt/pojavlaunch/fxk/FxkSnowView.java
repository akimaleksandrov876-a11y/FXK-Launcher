package net.kdt.pojavlaunch.fxk;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/** Decorative layer between the home artwork and its controls. */
public final class FxkSnowView extends View {
    private static final int FRAME_MS = 33;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path crystal = new Path();
    private final float density = getResources().getDisplayMetrics().density;
    private final Random random = new Random();
    private Flake[] flakes = new Flake[0];
    private long lastFrame;

    private static final class Flake {
        float x, y, speed, phase, radius;
        int opacity;
        boolean crystal;
    }

    public FxkSnowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(0xFFF2FCFF);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(0.17f);
        // Unit snowflake. Build the six branches once; only the canvas moves during a frame.
        for (int i = 0; i < 6; i++) {
            float x = (float) Math.cos(i * Math.PI / 3);
            float y = (float) Math.sin(i * Math.PI / 3);
            crystal.moveTo(0, 0);
            crystal.lineTo(x, y);
            crystal.moveTo(.78f * x - .24f * y, .78f * y + .24f * x);
            crystal.lineTo(.53f * x, .53f * y);
            crystal.lineTo(.78f * x + .24f * y, .78f * y - .24f * x);
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        int count = Math.min(96, Math.round((w / density) * (h / density) / 1650));
        flakes = new Flake[count];
        for (int i = 0; i < count; i++) {
            Flake flake = flakes[i] = new Flake();
            flake.x = random.nextFloat() * w;
            flake.y = random.nextFloat() * h;
            flake.phase = random.nextFloat() * 6.28f;
            flake.crystal = i % 6 == 0;
            float depth = random.nextFloat();
            flake.radius = density * (flake.crystal ? 4f + 2f * depth : .6f + depth);
            flake.speed = density * (14 + 23 * depth);
            flake.opacity = 110 + random.nextInt(134);
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        lastFrame = 0;
        if (focused) invalidate();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        lastFrame = 0;
        if (visibility == VISIBLE) invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        boolean moving = hasWindowFocus() && isShown() && getWindowVisibility() == VISIBLE
                && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
        long now = getDrawingTime();
        float seconds = moving && lastFrame != 0 ? Math.min(80, now - lastFrame) / 1000f : 0;
        lastFrame = moving ? now : 0;
        for (Flake f : flakes) {
            f.y += f.speed * seconds;
            f.phase += seconds * .85f;
            if (f.y - f.radius > getHeight()) {
                f.y = -f.radius;
                f.x = random.nextFloat() * getWidth();
            }
            float x = f.x + density * 9 * (float) Math.sin(f.phase);
            paint.setAlpha(x < getWidth() * .4f ? f.opacity / 3 : f.opacity);
            if (f.crystal) {
                paint.setStyle(Paint.Style.STROKE);
                canvas.save();
                canvas.translate(x, f.y);
                canvas.rotate(f.phase * 19);
                canvas.scale(f.radius, f.radius);
                canvas.drawPath(crystal, paint);
                canvas.restore();
            } else {
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(x, f.y, f.radius, paint);
            }
        }
        // No animator or worker survives hiding the menu, opening Park or launching the game.
        if (moving) postInvalidateDelayed(FRAME_MS);
    }
}
