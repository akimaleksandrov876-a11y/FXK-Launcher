package com.fxk.skins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Main FXK Skins menu, opened with the Right Shift key (configurable in controls) or from the
 * "FXK Skins" module in FXKVisual's ClickGUI.
 * Left: category list + studio/reset buttons. Right: scrollable gallery of skin cards with
 * live previews; a click on a card applies that skin immediately.
 */
public class SkinsMenuScreen extends Screen {
    private static java.util.function.Function<Screen, SkinsMenuScreen> factory = SkinsMenuScreen::new;

    /** Registered by Orbit when both mods are installed. Skins still works on its own. */
    public static void install(java.util.function.Function<Screen, SkinsMenuScreen> view) {
        factory = view;
    }

    public static SkinsMenuScreen create(Screen parent) {
        return factory.apply(parent);
    }

    private static final Function<Identifier, RenderLayer> GUI_TEXTURE = RenderLayer::getGuiTextured;
    private static final Identifier VANILLA_APPLE = Identifier.of("minecraft", "textures/item/apple.png");

    private static final int CARD_H = 58;
    private static final int CARD_GAP = 6;
    private static final int ICON = 32;
    private static final int LABEL_Y = 37;

    private static final class Card {
        final String categoryId;
        final String optionId;
        final String display;
        final SkinsRegistry.Option option;

        Card(String categoryId, String optionId, String display, SkinsRegistry.Option option) {
            this.categoryId = categoryId;
            this.optionId = optionId;
            this.display = display;
            this.option = option;
        }
    }

    private final Screen parent;
    private String selectedCategory = "talismans";
    private int left;
    private int top;
    private int leftW;
    private int rightX;
    private int rightW;
    private int bottom;

    private int gridX;
    private int gridTop;
    private int gridBottom;
    private int gridW;
    private int cardW;
    private int cols = 1;
    private double scroll;
    private double maxScroll;
    private final List<Card> cards = new ArrayList<>();

    public SkinsMenuScreen(Screen parent) {
        super(Text.literal("FXK Skins"));
        this.parent = parent;
    }

    public SkinsMenuScreen() {
        this(null);
    }

    public Screen getParentScreen() {
        return parent;
    }

    public void setSelectedCategory(String id) {
        String next = id == null ? "talismans" : id;
        if (!next.equals(this.selectedCategory)) {
            this.selectedCategory = next;
            this.scroll = 0.0;
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (FxkSkinsClient.isMenuKey(keyCode, scanCode)) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        if (client == null) return;
        try {
            client.setScreen(parent);
        } catch (Throwable t) {
            client.setScreen(null);
        }
    }

    private void refresh() {
        if (client != null) {
            init(client, width, height);
        } else {
            clearAndInit();
        }
    }

    private void applyOption(String catId, String optionId) {
        SkinsConfig cfg = SkinsConfig.get();
        cfg.setActive(catId, optionId);
        SkinsConfig.save();
        if ("optimizer".equals(catId)) {
            SkinsRegistry.Option opt = SkinsRegistry.findOption(catId, optionId);
            if (opt != null && opt.style != null) {
                Optimizer.apply(opt.style);
            }
        }
        refresh();
    }

    private static boolean supportsCustom(String catId) {
        return "talismans".equals(catId) || "swords".equals(catId)
                || "weapons".equals(catId) || "items".equals(catId);
    }

    @Override
    protected void init() {
        SkinsConfig cfg = SkinsConfig.get();
        try {
            SkinTextures.ensureRegistered();
        } catch (Throwable ignored) {
        }
        cards.clear();

        int margin = 8;
        top = 48;
        bottom = Math.max(top + 96, height - 28);
        left = margin;
        leftW = Math.min(156, Math.max(112, width / 3));
        rightX = left + leftW + 8;
        rightW = Math.max(120, width - rightX - margin);

        // ---- Theme selector ----
        List<String> themeIds = new ArrayList<>();
        for (SkinsRegistry.Theme t : SkinsRegistry.THEMES) themeIds.add(t.id);
        String curTheme = SkinsRegistry.themeById(cfg.theme) != null ? cfg.theme : "theme_fxk";
        int tw = Math.min(300, width - 2 * margin);
        addDrawableChild(CyclingButtonWidget.builder((String id) -> {
            SkinsRegistry.Theme t = SkinsRegistry.themeById(id);
            return Text.literal(t == null ? id : t.display);
        }).values(themeIds).initially(curTheme).build((width - tw) / 2, 24, tw, 20, Text.literal("Тема: "),
                (btn, value) -> {
                    SkinsRegistry.Theme t = SkinsRegistry.themeById(value);
                    if (t != null) {
                        t.apply(cfg);
                        SkinsConfig.save();
                        String optActive = cfg.active("optimizer");
                        SkinsRegistry.Option opt = SkinsRegistry.findOption("optimizer", optActive);
                        if (opt != null && opt.style != null) {
                            Optimizer.apply(opt.style);
                        }
                        scroll = 0.0;
                        refresh();
                    }
                }));

        // ---- Category list (one column when there is room, two columns on small screens) ----
        List<SkinsRegistry.Category> cats = SkinsRegistry.CATEGORIES;
        int buttonsTop = bottom - 48;
        int availH = buttonsTop - top - 4;
        boolean singleCol = cats.size() * 19 <= availH;
        int tabH = 18;
        int tabStep = singleCol ? 19 : 20;
        for (int i = 0; i < cats.size(); i++) {
            SkinsRegistry.Category c = cats.get(i);
            int bx;
            int by;
            int bw;
            if (singleCol) {
                bx = left + 4;
                by = top + i * tabStep;
                bw = leftW - 8;
            } else {
                int gap = 4;
                bw = (leftW - 8 - gap) / 2;
                int col = i % 2;
                int row = i / 2;
                bx = left + 4 + col * (bw + gap);
                by = top + row * tabStep;
            }
            String active = cfg.active(c.id);
            boolean on = active != null && !"none".equals(active);
            boolean sel = c.id.equals(selectedCategory);
            Formatting color = sel ? Formatting.AQUA : (on ? Formatting.GREEN : Formatting.WHITE);
            Text label = Text.literal(tabLabel(c)).formatted(color);
            addDrawableChild(ButtonWidget.builder(label, btn -> {
                if (!c.id.equals(selectedCategory)) {
                    scroll = 0.0;
                }
                selectedCategory = c.id;
                refresh();
            }).dimensions(bx, by, bw, tabH).build());
        }

        // ---- Bottom buttons of the left panel ----
        SkinsRegistry.Category cat = SkinsRegistry.category(selectedCategory);
        if (cat == null) {
            cat = cats.get(0);
            selectedCategory = cat.id;
        }
        final String catId = cat.id;
        int yReset = bottom - 22;
        int yStudio = yReset - 24;
        addDrawableChild(ButtonWidget.builder(Text.literal("Студия скинов"), btn -> {
            if (client != null) client.setScreen(new SkinsStudioScreen(this, catId));
        }).dimensions(left + 4, yStudio, leftW - 8, 20).build());

        if ("optimizer".equals(catId)) {
            addDrawableChild(ButtonWidget.builder(Text.literal("Авто-применение: " + (cfg.optimizerAutoApply ? "ВКЛ" : "ВЫКЛ")), btn -> {
                cfg.optimizerAutoApply = !cfg.optimizerAutoApply;
                SkinsConfig.save();
                refresh();
            }).dimensions(left + 4, yReset, leftW - 8, 20).build());
        } else {
            addDrawableChild(ButtonWidget.builder(Text.literal("Сбросить категорию"), btn -> {
                applyOption(catId, "none");
            }).dimensions(left + 4, yReset, leftW - 8, 20).build());
        }

        // ---- Done ----
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), btn -> close())
                .dimensions(width / 2 - 50, bottom, 100, 20).build());

        // ---- Build the card list for the selected category ----
        String active = cfg.active(cat.id);
        Set<String> seen = new LinkedHashSet<>();
        for (SkinsRegistry.Option o : cat.options) {
            cards.add(new Card(cat.id, o.id, o.display, o));
        }
        if (supportsCustom(cat.id)) {
            for (String n : cfg.customNames) {
                if (n == null || n.isEmpty()) continue;
                if (SkinTextures.existsOnDisk(n) || SkinTextures.hasCustom(n)) {
                    if (seen.add(n)) {
                        cards.add(new Card(cat.id, "custom:" + n, "Свой: " + n, null));
                    }
                }
            }
            if (active != null && active.startsWith("custom:")) {
                String n = active.substring(7);
                if (!n.isEmpty() && seen.add(n)) {
                    cards.add(new Card(cat.id, active, "Свой: " + n, null));
                }
            }
        }

        // ---- Gallery geometry ----
        gridX = rightX + 2;
        gridW = Math.max(40, rightW - 8);
        gridTop = top + 26;
        gridBottom = bottom - 2;
        if (gridBottom - gridTop < 40) gridBottom = gridTop + 40;
        cols = MathHelper.clamp((gridW + CARD_GAP) / 102, 2, 8);
        cardW = Math.max(40, (gridW - (cols - 1) * CARD_GAP) / cols);

        int rows = (cards.size() + cols - 1) / cols;
        double contentH = rows <= 0 ? 0 : rows * CARD_H + (rows - 1) * CARD_GAP;
        maxScroll = Math.max(0.0, contentH - (gridBottom - gridTop));
        scroll = MathHelper.clamp(scroll, 0.0, maxScroll);
    }

    private static String tabLabel(SkinsRegistry.Category c) {
        switch (c.id) {
            case "talismans":
                return "Талисманы";
            case "optimizer":
                return "Оптим.";
            default:
                return c.display;
        }
    }

    private int cardX(int index) {
        return gridX + (index % cols) * (cardW + CARD_GAP);
    }

    private int cardY(int index) {
        return gridTop + (index / cols) * (CARD_H + CARD_GAP) - (int) Math.round(scroll);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= gridX && mouseX < gridX + gridW
                && mouseY >= gridTop && mouseY < gridBottom) {
            int scrollY = (int) Math.round(scroll);
            for (int i = 0; i < cards.size(); i++) {
                int x = gridX + (i % cols) * (cardW + CARD_GAP);
                int y = gridTop + (i / cols) * (CARD_H + CARD_GAP) - scrollY;
                if (mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + CARD_H) {
                    Card c = cards.get(i);
                    applyOption(c.categoryId, c.optionId);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (maxScroll > 0.0 && mouseX >= rightX - 4 && mouseX <= rightX + rightW + 4
                && mouseY >= gridTop && mouseY <= gridBottom) {
            scroll = MathHelper.clamp(scroll - verticalAmount * 24.0, 0.0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private static String optionLabel(String catId, String id) {
        if (id == null || "none".equals(id)) return "Выкл";
        if (id.startsWith("custom:")) return "Свой: " + id.substring(7);
        SkinsRegistry.Option o = SkinsRegistry.findOption(catId, id);
        return o == null ? id : o.display;
    }

    private static String categoryHint(String id) {
        switch (id) {
            case "talismans":
                return "Талисманы по названию предмета: Крушитель, Каратель, Демон…";
            case "armor":
                return "Перекрашивает броню: алмаз, незерит, железо, золото, кожу";
            case "swords":
                return "Меняет клинок всех мечей — в руке, в GUI и на земле";
            case "weapons":
                return "Меняет вид булавы и трезубца";
            case "items":
                return "Арт-пресеты и цветовые темы для всех предметов";
            case "sky":
                return "Цвет неба, облаков и тумана";
            case "grass":
                return "Оттенок травы и листвы во всех биомах";
            case "fire":
                return "Экранный оверлей огня, когда персонаж горит";
            case "hud":
                return "Свой прицел, watermark, координаты и FPS";
            case "optimizer":
                return "Настройки графики: частицы, облака, тени, FPS";
            default:
                return "";
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xC00A0F22);
        context.fill(left, top - 4, left + leftW, bottom - 2, 0x80141C36);
        context.fill(rightX - 4, top - 4, rightX + rightW + 4, bottom - 2, 0x80141C36);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "FXK Skins — каталог скинов", width / 2, 8, 0xFF7BFFEA);

        SkinsRegistry.Category cat = SkinsRegistry.category(selectedCategory);
        if (cat == null) return;
        context.drawCenteredTextWithShadow(textRenderer, cat.display, rightX + rightW / 2, top + 2, 0xFFFFFFFF);
        String hint = textRenderer.trimToWidth(categoryHint(cat.id), Math.max(40, rightW - 10));
        context.drawCenteredTextWithShadow(textRenderer, hint, rightX + rightW / 2, top + 14, 0xFFAAB3D0);

        // ---- Card grid (clipped to the panel) ----
        int scissorLeft = Math.max(0, rightX - 4);
        int scissorTop = Math.max(0, gridTop - 1);
        int scissorRight = Math.min(width, rightX + rightW + 4);
        int scissorBottom = Math.min(height, gridBottom + 1);
        if (scissorRight > scissorLeft && scissorBottom > scissorTop) {
            context.enableScissor(scissorLeft, scissorTop, scissorRight, scissorBottom);
            String active = SkinsConfig.get().active(selectedCategory);
            int scrollY = (int) Math.round(scroll);
            for (int i = 0; i < cards.size(); i++) {
                int x = gridX + (i % cols) * (cardW + CARD_GAP);
                int y = gridTop + (i / cols) * (CARD_H + CARD_GAP) - scrollY;
                if (y + CARD_H <= scissorTop || y >= scissorBottom) continue;
                boolean hovered = mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + CARD_H
                        && mouseX >= scissorLeft && mouseX < scissorRight
                        && mouseY >= gridTop && mouseY < gridBottom;
                drawCard(context, cards.get(i), x, y, hovered, cards.get(i).optionId.equals(active));
            }
            context.disableScissor();
        }

        // ---- Scrollbar ----
        if (maxScroll > 0.5) {
            int trackX = gridX + gridW + 2;
            int trackY = gridTop;
            int trackH = gridBottom - gridTop;
            context.fill(trackX, trackY, trackX + 4, trackY + trackH, 0x60101630);
            int thumbH = Math.max(16, (int) (trackH * (trackH / (trackH + maxScroll))));
            int thumbY = trackY + (int) ((trackH - thumbH) * (scroll / maxScroll));
            context.fill(trackX, thumbY, trackX + 4, thumbY + thumbH, 0xFF35F0FF);
        }
    }

    private void drawCard(DrawContext context, Card card, int x, int y, boolean hovered, boolean active) {
        int bg = active ? 0xE6223F55 : (hovered ? 0xE02A3358 : 0xC81A2142);
        int border = active ? 0xFF35F0FF : (hovered ? 0xFF7BFFEA : 0xFF2E3A66);
        context.fill(x, y, x + cardW, y + CARD_H, bg);
        context.fill(x, y, x + cardW, y + 1, border);
        context.fill(x, y + CARD_H - 1, x + cardW, y + CARD_H, border);
        context.fill(x, y, x + 1, y + CARD_H, border);
        context.fill(x + cardW - 1, y, x + cardW, y + CARD_H, border);
        if (active) {
            context.fill(x + cardW - 7, y + 4, x + cardW - 3, y + 8, 0xFF35F0FF);
        }

        int px = x + (cardW - ICON) / 2;
        int py = y + 3;
        drawPreview(context, card, px, py);

        List<OrderedText> lines = textRenderer.wrapLines(Text.literal(card.display), Math.max(20, cardW - 8));
        int color = active ? 0xFF9FFFF2 : 0xFFE8ECFF;
        int labelY = y + LABEL_Y;
        for (int i = 0; i < lines.size() && i < 2; i++) {
            context.drawCenteredTextWithShadow(textRenderer, lines.get(i), x + cardW / 2, labelY + i * 9, color);
        }
    }

    private void drawPreview(DrawContext context, Card card, int px, int py) {
        SkinsRegistry.Category cat = SkinsRegistry.category(card.categoryId);
        SkinsRegistry.Option opt = card.option;

        if ("none".equals(card.optionId)) {
            context.fill(px, py, px + ICON, py + ICON, 0xFF10152A);
            for (int i = 6; i < ICON - 6; i += 2) {
                context.fill(px + i, py + i, px + i + 2, py + i + 2, 0xFFFF5C7A);
            }
            outline(context, px, py, 0xFF39456B);
            return;
        }
        if (card.optionId.startsWith("custom:")) {
            String name = card.optionId.substring(7);
            if (SkinTextures.hasCustom(name)) {
                Identifier id = SkinTextures.customId(name);
                context.drawTexture(GUI_TEXTURE, id, px, py, 0f, 0f, ICON, ICON, 16, 16, 16, 16);
            } else {
                drawMissing(context, px, py);
            }
            return;
        }
        if (cat == null || opt == null) {
            drawMissing(context, px, py);
            return;
        }

        switch (cat.type) {
            case TALISMAN:
                drawItemTex(context, opt.tex != null ? opt.tex : "talisman_krushitel", px, py);
                break;
            case SWORD:
                drawItemTex(context, opt.tex, px, py);
                break;
            case ARMOR:
                context.drawTexture(GUI_TEXTURE,
                        SkinTextures.id("textures/entity/equipment/humanoid/" + opt.tex + ".png"),
                        px + 8, py + 4, 20f, 20f, 16, 24, 8, 12, 64, 32);
                break;
            case WEAPON:
                drawItemTex(context, "weapon_" + opt.style + "_mace", px, py);
                break;
            case ITEMS:
                drawItemsPreview(context, opt, px, py);
                break;
            case SKY:
                context.fill(px, py, px + ICON, py + ICON, opt.color);
                context.fillGradient(px, py, px + ICON, py + 22, opt.color, opt.color2);
                context.fill(px, py + 25, px + ICON, py + 30, opt.color3);
                outline(context, px, py, 0x55FFFFFF);
                break;
            case GRASS:
                context.fill(px, py, px + ICON, py + ICON, 0xFF101828);
                context.fillGradient(px, py + 5, px + ICON, py + ICON - 3, opt.color, darken(opt.color, 0.45f));
                outline(context, px, py, 0xFF2E3A66);
                break;
            case FIRE:
                context.drawTexture(GUI_TEXTURE,
                        SkinTextures.id("textures/fire/fire_" + opt.style + ".png"),
                        px, py, 0f, 0f, ICON, ICON, 32, 32, 32, 32);
                break;
            case HUD:
                drawHudPreview(context, opt.style, opt.color, px, py);
                break;
            case OPTIMIZER:
                drawOptimizerPreview(context, px, py);
                break;
            default:
                drawMissing(context, px, py);
                break;
        }
    }

    private void drawItemTex(DrawContext context, String name, int px, int py) {
        context.drawTexture(GUI_TEXTURE, SkinTextures.tex("item/" + name),
                px, py, 0f, 0f, ICON, ICON, 16, 16, 16, 16);
    }

    private void drawItemsPreview(DrawContext context, SkinsRegistry.Option opt, int px, int py) {
        if ("art_food".equals(opt.style)) {
            drawItemTex(context, "art_food_golden_apple", px, py);
        } else if ("art_debris".equals(opt.style)) {
            drawItemTex(context, "art_debris_netherite_ingot", px, py);
        } else if (opt.color != 0) {
            int c = opt.color;
            context.fill(px, py, px + ICON, py + ICON, 0xFF101828);
            context.fillGradient(px + 2, py + 2, px + ICON - 2, py + ICON - 2, withAlpha(c, 0x33), withAlpha(c, 0xCC));
            context.drawTexture(GUI_TEXTURE, VANILLA_APPLE, px + 4, py + 4, 0f, 0f, 24, 24, 16, 16, 16, 16, c);
            outline(context, px, py, 0xFF2E3A66);
        } else {
            int[] rb = {0xFFFF3B3B, 0xFFFF8A3D, 0xFFFFE14D, 0xFF5CFF7A, 0xFF35F0FF, 0xFF3D7BFF, 0xFF9B5CFF};
            for (int i = 0; i < rb.length; i++) {
                int y0 = py + i * ICON / rb.length;
                int y1 = py + (i + 1) * ICON / rb.length;
                context.fillGradient(px, y0, px + ICON, y1, rb[i], rb[(i + 1) % rb.length]);
            }
            context.drawTexture(GUI_TEXTURE, VANILLA_APPLE, px + 4, py + 4, 0f, 0f, 24, 24, 16, 16, 16, 16, 0xFFFFFFFF);
            outline(context, px, py, 0xFFFFFFFF);
        }
    }

    private void drawHudPreview(DrawContext context, String style, int c, int px, int py) {
        context.fill(px, py, px + ICON, py + ICON, 0xFF0C1226);
        String st = style == null ? "cross" : style;
        switch (st) {
            case "dot":
                context.fill(px + 14, py + 14, px + 18, py + 18, c);
                break;
            case "circle": {
                for (int dy = -8; dy <= 8; dy++) {
                    for (int dx = -8; dx <= 8; dx++) {
                        double d = Math.sqrt(dx * dx + dy * dy);
                        if (d <= 8.5 && d >= 6.2) {
                            context.fill(px + 15 + dx, py + 15 + dy, px + 16 + dx, py + 16 + dy, c);
                        }
                    }
                }
                context.fill(px + 15, py + 15, px + 17, py + 17, c);
                break;
            }
            case "x":
                for (int i = 0; i < 11; i++) {
                    context.fill(px + 10 + i, py + 10 + i, px + 12 + i, py + 12 + i, c);
                    context.fill(px + 20 - i, py + 10 + i, px + 22 - i, py + 12 + i, c);
                }
                break;
            case "corners":
                context.fill(px + 7, py + 8, px + 14, py + 10, c);
                context.fill(px + 7, py + 8, px + 9, py + 15, c);
                context.fill(px + 18, py + 8, px + 25, py + 10, c);
                context.fill(px + 23, py + 8, px + 25, py + 15, c);
                context.fill(px + 7, py + 22, px + 14, py + 24, c);
                context.fill(px + 7, py + 17, px + 9, py + 24, c);
                context.fill(px + 18, py + 22, px + 25, py + 24, c);
                context.fill(px + 23, py + 17, px + 25, py + 24, c);
                break;
            default: // cross
                context.fill(px + 8, py + 15, px + 24, py + 17, c);
                context.fill(px + 15, py + 8, px + 17, py + 24, c);
                break;
        }
        outline(context, px, py, 0xFF2E3A66);
    }

    private void drawOptimizerPreview(DrawContext context, int px, int py) {
        context.fill(px, py, px + ICON, py + ICON, 0xFF0C1226);
        context.fill(px + 6, py + 20, px + 11, py + 28, 0xFF35F0FF);
        context.fill(px + 14, py + 14, px + 19, py + 28, 0xFF5CFF7A);
        context.fill(px + 22, py + 8, px + 27, py + 28, 0xFFFFE14D);
        outline(context, px, py, 0xFF2E3A66);
    }

    private void drawMissing(DrawContext context, int px, int py) {
        context.fill(px, py, px + ICON, py + ICON, 0xFF10152A);
        context.drawCenteredTextWithShadow(textRenderer, "?", px + ICON / 2, py + 12, 0xFFFF6B6B);
        outline(context, px, py, 0xFF39456B);
    }

    private static void outline(DrawContext context, int px, int py, int color) {
        context.fill(px, py, px + ICON, py + 1, color);
        context.fill(px, py + ICON - 1, px + ICON, py + ICON, color);
        context.fill(px, py, px + 1, py + ICON, color);
        context.fill(px + ICON - 1, py, px + ICON, py + ICON, color);
    }

    private static int withAlpha(int rgbColor, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgbColor & 0xFFFFFF);
    }

    private static int darken(int color, float factor) {
        int r = (int) (((color >> 16) & 0xFF) * factor);
        int g = (int) (((color >> 8) & 0xFF) * factor);
        int b = (int) ((color & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
