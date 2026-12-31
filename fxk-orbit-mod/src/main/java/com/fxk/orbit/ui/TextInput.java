package com.fxk.orbit.ui;

import com.fxk.orbit.gpu.Canvas;

import static org.lwjgl.glfw.GLFW.*;

/** Single-line text editing, shared by search and module strings. */
final class TextInput {
    private final int limit;
    private String value;
    private int caret;
    private boolean selected;

    TextInput(String initial, int limit) {
        this.limit = limit;
        set(initial);
    }

    String value() { return value; }
    void set(String text) { value = text; caret = text.length(); selected = false; }
    void select() { selected = true; }

    void type(String text) {
        if (selected) set("");
        int available = Math.max(0, limit - value.codePointCount(0,value.length()));
        StringBuilder filtered = new StringBuilder();
        text.codePoints().filter(c -> !Character.isISOControl(c)).limit(available).forEach(filtered::appendCodePoint);
        value = value.substring(0, caret) + filtered + value.substring(caret);
        caret += filtered.length();
    }

    void key(int key, int mods, Menu.Host host) {
        if ((mods & (GLFW_MOD_CONTROL | GLFW_MOD_SUPER)) != 0) {
            switch (key) {
                case GLFW_KEY_A -> select();
                case GLFW_KEY_V -> type(host.readClipboard());
                case GLFW_KEY_C -> host.writeClipboard(value);
                case GLFW_KEY_X -> { host.writeClipboard(value); set(""); }
            }
            return;
        }
        int prev = caret == 0 ? 0 : value.offsetByCodePoints(caret, -1);
        int next = caret == value.length() ? caret : value.offsetByCodePoints(caret, 1);
        switch (key) {
            case GLFW_KEY_BACKSPACE -> {
                if (selected) set("");
                else { value = value.substring(0,prev) + value.substring(caret); caret = prev; }
            }
            case GLFW_KEY_DELETE -> {
                if (selected) set("");
                else value = value.substring(0,caret) + value.substring(next);
            }
            case GLFW_KEY_LEFT -> caret = selected ? 0 : prev;
            case GLFW_KEY_RIGHT -> caret = selected ? value.length() : next;
            case GLFW_KEY_HOME -> caret = 0;
            case GLFW_KEY_END -> caret = value.length();
            default -> { return; }
        }
        selected = false;
    }

    void draw(Canvas c, float x, float y, float width, float size, float time, Style style) {
        float length = c.width(value, size, false);
        float prefix = c.width(value.substring(0,caret), size, false);
        float start = x + Math.min(0, width - prefix - 3);
        c.clip(x, y-size, width, size*2);
        if (selected) c.rect(start,y-size*0.7f,length,size*1.4f,2,Style.alpha(style.accent,0.34f));
        c.text(value,start,y,size,false,Style.WHITE);
        if (!selected && time%1 < 0.65f) c.rect(start+prefix,y-size*0.6f,1.5f,size*1.2f,1,style.accent);
        c.unclip();
    }
}
