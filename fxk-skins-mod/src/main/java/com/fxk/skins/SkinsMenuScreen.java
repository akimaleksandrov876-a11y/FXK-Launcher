package com.fxk.skins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * Main FXK Skins menu, opened with the Right Shift key (configurable in controls).
 * Left: category tabs. Right: preset selector for the selected category.
 */
public class SkinsMenuScreen extends Screen {
    private final Screen parent;
    private String selectedCategory = "talismans";
    private int left;
    private int top;
    private int leftW;
    private int rightX;
    private int rightW;
    private int bottom;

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
        this.selectedCategory = id == null ? "talismans" : id;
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

    @Override
    protected void init() {
        SkinsConfig cfg = SkinsConfig.get();
        int margin = 8;
        top = 48;
        bottom = Math.max(top + 100, height - 28);
        left = margin;
        leftW = Math.min(156, Math.max(104, width / 3));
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
                        refresh();
                    }
                }));

        // ---- Category tabs (2 columns) ----
        List<SkinsRegistry.Category> cats = SkinsRegistry.CATEGORIES;
        int gap = 4;
        int tabW = (leftW - gap) / 2;
        int tabH = 20;
        for (int i = 0; i < cats.size(); i++) {
            SkinsRegistry.Category c = cats.get(i);
            int col = i % 2;
            int row = i / 2;
            int bx = left + gap + col * (tabW + gap);
            int by = top + row * (tabH + 2);
            String active = cfg.active(c.id);
            boolean on = active != null && !"none".equals(active);
            boolean sel = c.id.equals(selectedCategory);
            Text label = Text.literal(c.display + (on ? " *" : "")).formatted(sel ? Formatting.AQUA : Formatting.WHITE);
            addDrawableChild(ButtonWidget.builder(label, btn -> {
                selectedCategory = c.id;
                refresh();
            }).dimensions(bx, by, tabW, tabH).build());
        }

        // ---- Right panel ----
        SkinsRegistry.Category cat = SkinsRegistry.category(selectedCategory);
        if (cat == null) {
            cat = cats.get(0);
            selectedCategory = cat.id;
        }
        List<String> ids = new ArrayList<>();
        for (SkinsRegistry.Option o : cat.options) ids.add(o.id);
        for (String n : cfg.customNames) {
            if ((SkinTextures.existsOnDisk(n) || SkinTextures.hasCustom(n)) && !ids.contains("custom:" + n)) {
                ids.add("custom:" + n);
            }
        }
        String active = cfg.active(cat.id);
        if (active != null && active.startsWith("custom:") && !ids.contains(active)) {
            String n = active.substring(7);
            if (SkinTextures.hasCustom(n) || SkinTextures.existsOnDisk(n)) ids.add(active);
        }
        if (active == null || !ids.contains(active)) active = "none";
        final String catId = cat.id;
        int bx = rightX + 8;
        int bw = rightW - 16;
        int panelTop = top + 20;
        addDrawableChild(CyclingButtonWidget.builder((String id) -> Text.literal(optionLabel(catId, id)))
                .values(ids)
                .initially(active)
                .build(bx, panelTop, bw, 20, Text.literal("Пресет: "), (btn, value) -> {
                    cfg.setActive(catId, value);
                    SkinsConfig.save();
                    if ("optimizer".equals(catId)) {
                        SkinsRegistry.Option opt = SkinsRegistry.findOption("optimizer", value);
                        if (opt != null && opt.style != null) {
                            Optimizer.apply(opt.style);
                        }
                    }
                    refresh();
                }));

        // ---- Bottom buttons of the right panel ----
        int by2 = bottom - 24;
        addDrawableChild(ButtonWidget.builder(Text.literal("Студия скинов"), btn -> {
            if (client != null) client.setScreen(new SkinsStudioScreen(this, catId));
        }).dimensions(bx, by2 - 22, bw, 20).build());

        if ("optimizer".equals(catId)) {
            addDrawableChild(ButtonWidget.builder(Text.literal("Авто-применение: " + (cfg.optimizerAutoApply ? "ВКЛ" : "ВЫКЛ")), btn -> {
                cfg.optimizerAutoApply = !cfg.optimizerAutoApply;
                SkinsConfig.save();
                refresh();
            }).dimensions(bx, by2, bw, 20).build());
        } else {
            addDrawableChild(ButtonWidget.builder(Text.literal("Сбросить категорию"), btn -> {
                cfg.setActive(catId, "none");
                SkinsConfig.save();
                refresh();
            }).dimensions(bx, by2, bw, 20).build());
        }

        // ---- Done ----
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), btn -> close())
                .dimensions(width / 2 - 50, bottom, 100, 20).build());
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
                return "Скины талисманов по названию предмета: переименуй предмет, например «Талисман Крушитель». «Авто» подбирает рисунок по ключевому слову (RU/EN). Свой рисунок — в «Студии скинов».";
            case "armor":
                return "Перекрашивает броню (шлем, нагрудник, поножи, ботинки) из алмаза, незерита, железа, золота, кольчуги, кожи и черепашьего панциря.";
            case "swords":
                return "Все мечи (деревянный, каменный, железный, золотой, алмазный, незеритовый) получают выбранный клинок — в руке, в GUI и на земле.";
            case "weapons":
                return "Меняет вид булавы и трезубца: в руке, в GUI, на земле и в рамке.";
            case "items":
                return "Темы перекрашивают все предметы. Арт-пресеты заменяют текстуры еды и ягод либо обломков и ресурсов. Свой рисунок из студии заменит все предметы.";
            case "sky":
                return "Меняет цвет неба, облаков и тумана. Ночью цвета приглушаются, а под водой, в лаве и порошковом снегу туман остаётся ванильным.";
            case "grass":
                return "Подмешивает выбранный оттенок к цвету травы и листвы во всех биомах.";
            case "fire":
                return "Заменяет экранный оверлей огня, когда персонаж горит. Пламя анимировано и затемняет обзор лишь частично.";
            case "hud":
                return "Свой прицел, watermark, координаты и FPS. Прицел рисуется только от первого лица и заменяет ванильный.";
            case "optimizer":
                return "Меняет настройки графики: частицы, облака, тени сущностей, сглаживание биомов и дальность сущностей. Пресет применяется сразу при выборе.";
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
        context.drawCenteredTextWithShadow(textRenderer, "FXK Skins — скины и косметика", width / 2, 8, 0xFF7BFFEA);

        SkinsRegistry.Category cat = SkinsRegistry.category(selectedCategory);
        if (cat != null) {
            context.drawCenteredTextWithShadow(textRenderer, cat.display, rightX + rightW / 2, top + 2, 0xFFFFFFFF);
            int ty = top + 46;
            int maxW = Math.max(60, rightW - 20);
            for (OrderedText line : textRenderer.wrapLines(Text.literal(categoryHint(cat.id)), maxW)) {
                if (ty > bottom - 52) break;
                context.drawTextWithShadow(textRenderer, line, rightX + 10, ty, 0xFFC8CCE0);
                ty += 10;
            }
            String active = SkinsConfig.get().active(cat.id);
            if (active != null && active.startsWith("custom:")) {
                String name = active.substring(7);
                if (!SkinTextures.hasCustom(name)) {
                    context.drawTextWithShadow(textRenderer, "! Своя текстура не найдена", rightX + 10, bottom - 62, 0xFFFF6B6B);
                }
            }
            String footer = "ПКМ в студии — ластик · ЛКМ — кисть";
            context.drawTextWithShadow(textRenderer, footer, left + 4, top + 5 * 22 + 8, 0xFF8892B0);
        }
    }
}
