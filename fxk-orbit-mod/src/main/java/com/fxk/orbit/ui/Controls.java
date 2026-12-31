package com.fxk.orbit.ui;

import com.fxk.orbit.gpu.Canvas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** The same clipped rectangles drive pointer input, touch scrolling and rendering. */
final class Controls {
    @FunctionalInterface interface Drag { void move(float x, float y); }

    private record Hit(float x, float y, float w, float h, IntConsumer action, Drag drag) {
        boolean contains(float mx, float my) { return mx >= x && my >= y && mx < x+w && my < y+h; }
    }

    static final class Scroll {
        private float x, y, width, height, max, target, offset;
        void set(float value) { offset = target = Math.clamp(value, 0, max); }
        void reset() { set(0); }
        void reveal(float y, float content, float viewport) {
            max = Math.max(0, content-viewport);
            if (y < offset || y+50 > offset+viewport) set(y-viewport/2+25);
        }
        void scroll(float amount) { target = Math.clamp(target + amount, 0, max); }
        boolean contains(float mx, float my) { return mx >= x && my >= y && mx < x+width && my < y+height; }
        float offset() { return offset; }
    }

    private final List<Hit> hits = new ArrayList<>();
    private final List<Scroll> panes = new ArrayList<>();
    private Scroll clip, dragging;
    private Hit pressed;
    private float mx, my, originX, originY, startOffset;
    private boolean moved;
    private int button;

    void begin(float mouseX, float mouseY) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        panes.clear();
        clip = null;
    }

    void pane(Canvas c, Scroll scroll, float x, float y, float w, float h, float content, float delta) {
        panes.add(scroll);
        clip = scroll;
        scroll.x = x;
        scroll.y = y;
        scroll.width = w;
        scroll.height = h;
        scroll.max = Math.max(0, content - h);
        scroll.target = Math.min(scroll.max, scroll.target);
        scroll.offset += (scroll.target - scroll.offset) * (1f - (float)Math.exp(-20*delta));
        scroll.offset = Math.min(scroll.max, scroll.offset);
        c.clip(x, y, w, h);
    }

    void endPane(Canvas c, int color) {
        c.unclip();
        Scroll pane = clip;
        clip = null;
        if (pane.max <= 0) return;
        float h = Math.max(32, pane.height * pane.height / (pane.height + pane.max));
        float y = pane.y + (pane.height - h) * pane.offset / pane.max;
        float x = pane.x + pane.width - 3;
        boolean hover = over(x-6, pane.y, 16, pane.height);
        c.rect(x, pane.y, 3, pane.height, 2, 0x0bffffff);
        c.rect(x, y, 3, h, 2, Style.alpha(color, hover ? 0.85f : 0.46f));
        slider(x-6, pane.y, 16, pane.height, (a, b) -> pane.set((b-pane.y-h/2) * pane.max / (pane.height-h)));
    }

    boolean over(float x, float y, float w, float h) {
        return mx >= x && my >= y && mx < x+w && my < y+h && (clip == null || clip.contains(mx,my));
    }

    void button(float x, float y, float w, float h, Runnable action) {
        click(x, y, w, h, b -> { if (b == 0) action.run(); });
    }

    void click(float x, float y, float w, float h, IntConsumer action) { hit(x,y,w,h,action,null); }
    void slider(float x, float y, float w, float h, Drag drag) { hit(x,y,w,h,null,drag); }

    private void hit(float x, float y, float w, float h, IntConsumer action, Drag drag) {
        if (clip != null) {
            float x2 = Math.min(clip.x+clip.width,x+w), y2 = Math.min(clip.y+clip.height,y+h);
            x = Math.max(clip.x,x);
            y = Math.max(clip.y,y);
            w = x2-x;
            h = y2-y;
        }
        if (w > 0 && h > 0) hits.add(new Hit(x,y,w,h,action,drag));
    }

    void press(float x, float y, int btn) {
        originX = x;
        originY = y;
        button = btn;
        moved = false;
        pressed = null;
        dragging = null;
        for (var pane : panes) if (pane.contains(x, y)) {
            dragging = pane;
            startOffset = pane.offset;
            pane.set(pane.offset);
        }
        for (var hit : hits.reversed()) if (hit.contains(x,y)) {
            pressed = hit;
            if (hit.drag != null && btn == 0) hit.drag.move(x,y);
            break;
        }
    }

    void drag(float x, float y) {
        if (button != 0) return;
        if (pressed != null && pressed.drag != null) {
            pressed.drag.move(x,y);
            return;
        }
        if (Math.abs(x-originX) + Math.abs(y-originY) > 5) moved = true;
        if (dragging != null && moved) dragging.set(startOffset + originY-y);
    }

    void release(float x, float y, int btn) {
        Hit hit = pressed;
        boolean click = hit != null && hit.action != null && !moved && btn == button && hit.contains(x,y);
        cancel();
        if (click) hit.action.accept(btn);
    }

    void cancel() { dragging = null; pressed = null; }
    boolean busy() { return pressed != null || dragging != null; }

    void wheel(float x, float y, float amount) {
        for (var pane : panes) if (pane.contains(x,y)) pane.scroll(-amount * 44);
    }
}
