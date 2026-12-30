package com.fxk.skins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.Arrays;
import java.util.List;

/**
 * Built-in 16x16 pixel studio: draw a skin, name it, pick a target category and save it as PNG.
 */
public class SkinsStudioScreen extends Screen {
    private static final int[] PALETTE = {
            0xFFFFFFFF, 0xFF101018, 0xFFFF3B3B, 0xFFFF8A3D,
            0xFFFFE14D, 0xFF5CFF7A, 0xFF35F0FF, 0xFF3D7BFF,
            0xFF9B5CFF, 0xFFFF3DF2, 0xFF8B5A2B, 0xFFC9A27E,
            0xFF7A7A7A, 0xFFB0B0B0, 0xFF1E8E4E, 0xFFFFC0CB
    };
    private static final List<String> TARGETS = List.of("talismans", "swords", "weapons", "items");

    private final Screen parent;
    private String target;
    private final int[] pixels = new int[256];
    private int currentColor = 0xFFFF3B3B;
    private boolean initialLoaded;
    private String nameToShow = "my_skin";
    private boolean dragging;
    private boolean eraseDrag;
    private int lastPx = -1;
    private int lastPy = -1;
    private TextFieldWidget nameField;
    private String status = "ЛКМ — рисовать, ПКМ — стирать";
    private int statusColor = 0xFF8892B0;

    private int top;
    private int bottom;
    private int canvasX;
    private int canvasY;
    private int cell;
    private int canvasSize;
    private int rightX;
    private int rightW;
    private int paletteX;
    private int paletteY;
    private int swatchSize;
    private int paletteCols;
    private int nameLabelY;
    private int paletteLabelY;

    public SkinsStudioScreen(Screen parent, String category) {
        super(Text.literal("FXK Студия скинов"));
        this.parent = parent;
        this.target = TARGETS.contains(category) ? category : "items";
    }

    private static String targetLabel(String id) {
        switch (id) {
            case "talismans": return "Талисманы";
            case "swords": return "Мечи";
            case "weapons": return "Оружие";
            case "items": return "Предметы";
            default: return id;
        }
    }

    private static String defaultName(String target) {
        switch (target) {
            case "talismans": return "tal_is";
            case "swords": return "my_sword";
            case "weapons": return "my_weapon";
            default: return "my_item";
        }
    }

    private void loadActiveForTarget() {
        Arrays.fill(pixels, 0);
        nameToShow = defaultName(target);
        String active = SkinsConfig.get().active(target);
        if (active != null && active.startsWith("custom:")) {
            String n = active.substring(7);
            int[] loaded = SkinTextures.loadPixels(n);
            if (loaded != null) {
                System.arraycopy(loaded, 0, pixels, 0, 256);
                nameToShow = n;
            }
        }
    }

    private void refresh() {
        if (client != null) {
            init(client, width, height);
        } else {
            clearAndInit();
        }
    }

    @Override
    protected void init() {
        if (!initialLoaded) {
            initialLoaded = true;
            loadActiveForTarget();
        }
        top = 46;
        bottom = height - 10;
        int availH = bottom - top - 78;
        cell = Math.max(5, Math.min(12, Math.max(0, availH) / 16));
        canvasSize = cell * 16;
        canvasX = 18;
        canvasY = top + 2;
        if (canvasSize > Math.max(64, height - 120)) {
            cell = 8;
            canvasSize = cell * 16;
        }
        rightX = canvasX + canvasSize + 18;
        rightW = Math.max(110, width - rightX - 10);

        // Target selector
        addDrawableChild(CyclingButtonWidget.builder((String id) -> Text.literal(targetLabel(id)))
                .values(TARGETS)
                .initially(target)
                .build(rightX, top + 16, rightW, 20, Text.literal("Куда: "), (btn, value) -> {
                    target = value;
                    loadActiveForTarget();
                    status = "ЛКМ — рисовать, ПКМ — стирать";
                    statusColor = 0xFF8892B0;
                    refresh();
                }));

        nameLabelY = top + 44;
        nameField = new TextFieldWidget(textRenderer, rightX, nameLabelY + 10, rightW, 18, Text.literal("Имя скина"));
        nameField.setMaxLength(24);
        nameField.setText(nameToShow);
        addDrawableChild(nameField);

        paletteLabelY = nameLabelY + 34;
        int cols = Math.min(8, Math.max(4, (rightW + 3) / 19));
        paletteCols = cols;
        swatchSize = Math.min(18, (rightW - (cols - 1) * 3) / cols);
        if (swatchSize < 8) swatchSize = 8;
        paletteX = rightX;
        paletteY = paletteLabelY + 12;
        int palRows = (PALETTE.length + cols - 1) / cols;
        int maxPaletteH = Math.max(16, bottom - 88 - paletteY - (palRows - 1) * 3);
        swatchSize = Math.min(swatchSize, Math.max(6, maxPaletteH / palRows));
        nameField.setChangedListener(s -> nameToShow = s);

        int saveY = bottom - 70;
        addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить и применить"), btn -> save())
                .dimensions(rightX, saveY, rightW, 20).build());
        int half = (rightW - 4) / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Очистить"), btn -> {
            Arrays.fill(pixels, 0);
        }).dimensions(rightX, saveY + 24, half, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Залить цветом"), btn -> {
            Arrays.fill(pixels, 0xFF000000 | currentColor);
        }).dimensions(rightX + half + 4, saveY + 24, half, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), btn -> back())
                .dimensions(rightX, saveY + 48, rightW, 20).build());
    }

    private void save() {
        boolean hasPixels = false;
        for (int p : pixels) {
            if ((p >>> 24) != 0) {
                hasPixels = true;
                break;
            }
        }
        if (!hasPixels) {
            status = "Пусто: сначала нарисуй скин (ЛКМ)";
            statusColor = 0xFFFF6B6B;
            return;
        }
        String raw = nameField != null ? nameField.getText() : nameToShow;
        String name = SkinTextures.sanitizeName(raw);
        if (name.isEmpty()) name = "my_skin";
        String saved = SkinTextures.saveCustom(name, pixels);
        if (saved != null) {
            SkinsConfig cfg = SkinsConfig.get();
            cfg.rememberCustom(saved);
            cfg.setActive(target, "custom:" + saved);
            SkinsConfig.save();
            nameToShow = saved;
            if (nameField != null && !saved.equals(nameField.getText())) {
                nameField.setText(saved);
            }
            status = "Сохранено: " + saved + " → " + targetLabel(target);
            statusColor = 0xFF7BFFEA;
        } else {
            status = "Ошибка: не удалось сохранить PNG";
            statusColor = 0xFFFF6B6B;
        }
    }

    private void back() {
        if (client != null) {
            SkinsMenuScreen menu = parent instanceof SkinsMenuScreen m ? m : new SkinsMenuScreen();
            menu.setSelectedCategory(target);
            client.setScreen(menu);
        }
    }

    @Override
    public void close() {
        back();
    }

    private boolean insideCanvas(double mx, double my) {
        return mx >= canvasX && mx < canvasX + canvasSize && my >= canvasY && my < canvasY + canvasSize;
    }

    private int swatchAt(double mx, double my) {
        for (int i = 0; i < PALETTE.length; i++) {
            int col = i % paletteCols;
            int row = i / paletteCols;
            int x = paletteX + col * (swatchSize + 3);
            int y = paletteY + row * (swatchSize + 3);
            if (mx >= x && mx < x + swatchSize && my >= y && my < y + swatchSize) return i;
        }
        return -1;
    }

    private void paint(double mx, double my, int color) {
        int px = (int) Math.floor((mx - canvasX) / cell);
        int py = (int) Math.floor((my - canvasY) / cell);
        if (px < 0 || px > 15 || py < 0 || py > 15) {
            lastPx = -1;
            lastPy = -1;
            return;
        }
        if (lastPx >= 0 && lastPy >= 0 && (lastPx != px || lastPy != py)) {
            // Bresenham line between last and current pixel for smooth strokes.
            int x0 = lastPx;
            int y0 = lastPy;
            int dx = Math.abs(px - x0);
            int dy = Math.abs(py - y0);
            int sx = x0 < px ? 1 : -1;
            int sy = y0 < py ? 1 : -1;
            int err = dx - dy;
            int guard = 0;
            while (guard++ < 64) {
                if (x0 >= 0 && x0 < 16 && y0 >= 0 && y0 < 16) pixels[y0 * 16 + x0] = color;
                if (x0 == px && y0 == py) break;
                int e2 = 2 * err;
                if (e2 > -dy) {
                    err -= dy;
                    x0 += sx;
                }
                if (e2 < dx) {
                    err += dx;
                    y0 += sy;
                }
            }
        } else {
            pixels[py * 16 + px] = color;
        }
        lastPx = px;
        lastPy = py;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int sw = swatchAt(mouseX, mouseY);
            if (sw >= 0) {
                currentColor = PALETTE[sw];
                return true;
            }
        }
        if (insideCanvas(mouseX, mouseY) && (button == 0 || button == 1)) {
            eraseDrag = button == 1;
            dragging = true;
            lastPx = -1;
            lastPy = -1;
            paint(mouseX, mouseY, eraseDrag ? 0 : currentColor);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging) {
            paint(mouseX, mouseY, eraseDrag ? 0 : currentColor);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        lastPx = -1;
        lastPy = -1;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xD00A0F22);
        context.fill(canvasX - 3, canvasY - 3, canvasX + canvasSize + 3, canvasY + canvasSize + 3, 0xFF1B2440);
        context.fill(canvasX, canvasY, canvasX + canvasSize, canvasY + canvasSize, 0xFF0B1020);
        context.fill(rightX - 6, top - 4, rightX + rightW + 6, bottom - 2, 0x80141C36);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        // Canvas pixels
        for (int py = 0; py < 16; py++) {
            for (int px = 0; px < 16; px++) {
                int color = pixels[py * 16 + px];
                if ((color >>> 24) == 0) continue;
                int x0 = canvasX + px * cell;
                int y0 = canvasY + py * cell;
                context.fill(x0, y0, x0 + cell, y0 + cell, color);
            }
        }
        // Grid lines
        for (int i = 0; i <= 16; i++) {
            int gx = canvasX + i * cell;
            int gy = canvasY + i * cell;
            context.fill(gx, canvasY, gx + 1, canvasY + canvasSize, 0x22FFFFFF);
            context.fill(canvasX, gy, canvasX + canvasSize, gy + 1, 0x22FFFFFF);
        }
        if (insideCanvas(mouseX, mouseY)) {
            int hx = canvasX + (int) ((mouseX - canvasX) / cell) * cell;
            int hy = canvasY + (int) ((mouseY - canvasY) / cell) * cell;
            context.fill(hx, hy, hx + cell, hy + 1, 0xFFFFFFFF);
            context.fill(hx, hy + cell - 1, hx + cell, hy + cell, 0xFFFFFFFF);
            context.fill(hx, hy, hx + 1, hy + cell, 0xFFFFFFFF);
            context.fill(hx + cell - 1, hy, hx + cell, hy + cell, 0xFFFFFFFF);
        }

        // Palette
        for (int i = 0; i < PALETTE.length; i++) {
            int col = i % paletteCols;
            int row = i / paletteCols;
            int x = paletteX + col * (swatchSize + 3);
            int y = paletteY + row * (swatchSize + 3);
            if (PALETTE[i] == currentColor) {
                context.fill(x - 2, y - 2, x + swatchSize + 2, y + swatchSize + 2, 0xFFFFFFFF);
            }
            context.fill(x, y, x + swatchSize, y + swatchSize, PALETTE[i]);
        }

        // Text
        context.drawCenteredTextWithShadow(textRenderer, "FXK Студия скинов — 16×16", width / 2, 8, 0xFF7BFFEA);
        context.drawTextWithShadow(textRenderer, "Имя скина:", rightX, nameLabelY, 0xFFC8CCE0);
        context.drawTextWithShadow(textRenderer, "Палитра:", rightX, paletteLabelY, 0xFFC8CCE0);
        context.drawTextWithShadow(textRenderer, status, rightX + 2, bottom - 82, statusColor);
    }
}
