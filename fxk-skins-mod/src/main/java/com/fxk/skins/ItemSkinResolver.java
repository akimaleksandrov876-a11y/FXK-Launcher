package com.fxk.skins;

import com.fxk.skins.mixin.ItemRenderStateAccessor;
import com.fxk.skins.mixin.LayerRenderStateAccessor;
import com.fxk.skins.render.ItemTransforms;
import com.fxk.skins.render.SpriteBakedModel;
import com.fxk.skins.render.TintedBakedModel;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ModelTransformationMode;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.util.Locale;
import java.util.Set;

/**
 * Resolves which FXK skin applies to an item stack and rewrites the resolved ItemRenderState layers.
 * Called from ItemModelManagerMixin after vanilla resolves the item model.
 */
public final class ItemSkinResolver {
    private static final Set<String> ART_FOOD = Set.of(
            "apple", "golden_apple", "enchanted_golden_apple", "carrot", "golden_carrot", "chorus_fruit", "glow_berries");
    private static final Set<String> ART_DEBRIS = Set.of(
            "ancient_debris", "netherite_scrap", "netherite_ingot", "nether_star");
    private static final Set<String> ARMOR_BASES = Set.of(
            "diamond", "netherite", "iron", "gold", "chainmail", "leather", "turtle_scute");

    private ItemSkinResolver() {
    }

    private static String customNameLower(ItemStack stack) {
        try {
            Text name = stack.getCustomName();
            if (name == null) return null;
            return name.getString().toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void apply(ItemRenderState state, ItemStack stack, ModelTransformationMode mode, World world, LivingEntity entity) {
        if (state == null || stack == null || stack.isEmpty() || state.isEmpty()) return;
        if (!SkinsConfig.isLoaded()) return;
        SkinsConfig cfg = SkinsConfig.get();
        Identifier itemId = Registries.ITEM.getId(stack.getItem());
        if (itemId == null) return;
        String ns = itemId.getNamespace();
        String path = itemId.getPath();

        // 1. Talismans: matched by custom item name (RU / EN keywords), any base item.
        String tal = cfg.active("talismans");
        if (tal != null && !"none".equals(tal)) {
            String lower = customNameLower(stack);
            if (lower != null && SkinsRegistry.looksLikeTalisman(lower)) {
                Identifier texId = null;
                if (tal.startsWith("custom:")) {
                    String cname = tal.substring(7);
                    if (SkinTextures.hasCustom(cname)) texId = SkinTextures.customId(cname);
                } else if ("auto".equals(tal)) {
                    String key = SkinsRegistry.talismanKey(lower);
                    if (key != null) texId = SkinTextures.tex("item/talisman_" + key);
                } else {
                    SkinsRegistry.Option opt = SkinsRegistry.findOption("talismans", tal);
                    if (opt != null && opt.tex != null) texId = SkinTextures.tex("item/" + opt.tex);
                }
                if (texId != null) {
                    replaceWithSprite(state, texId, ItemTransforms.GENERATED);
                    return;
                }
            }
        }

        if (!"minecraft".equals(ns)) return;

        // 2. Swords: all vanilla *_sword items.
        if (path.endsWith("_sword")) {
            Identifier texId = null;
            String sw = cfg.resolve("swords", path);
            if (sw != null) {
                if (sw.startsWith("custom:")) {
                    String cname = sw.substring(7);
                    if (SkinTextures.hasCustom(cname)) texId = SkinTextures.customId(cname);
                } else {
                    SkinsRegistry.Option opt = SkinsRegistry.findOption("swords", sw);
                    if (opt != null && opt.tex != null) texId = SkinTextures.tex("item/" + opt.tex);
                }
            }
            if (texId != null) {
                replaceWithSprite(state, texId, ItemTransforms.HANDHELD);
                return;
            }
        }

        // 3. Weapons: mace + trident.
        if ("mace".equals(path) || "trident".equals(path)) {
            boolean isMace = "mace".equals(path);
            Identifier texId = null;
            String wp = cfg.resolve("weapons", path);
            if (wp != null) {
                if (wp.startsWith("custom:")) {
                    String cname = wp.substring(7);
                    if (SkinTextures.hasCustom(cname)) texId = SkinTextures.customId(cname);
                } else {
                    SkinsRegistry.Option opt = SkinsRegistry.findOption("weapons", wp);
                    if (opt != null && opt.style != null) {
                        texId = SkinTextures.tex("item/weapon_" + opt.style + (isMace ? "_mace" : "_trident"));
                    }
                }
            }
            if (texId != null) {
                replaceWithSprite(state, texId, isMace ? ItemTransforms.HANDHELD_MACE : ItemTransforms.HANDHELD);
                return;
            }
        }

        // 4. Items: art presets or recolour themes.
        String it = cfg.resolve("items", path);
        if (it == null || "none".equals(it)) return;
        if (it.startsWith("custom:")) {
            String cname = it.substring(7);
            if (SkinTextures.hasCustom(cname)) {
                replaceWithSprite(state, SkinTextures.customId(cname), ItemTransforms.GENERATED);
            }
            return;
        }
        SkinsRegistry.Option opt = SkinsRegistry.findOption("items", it);
        if (opt == null) return;
        if ("art_food".equals(opt.style)) {
            if (ART_FOOD.contains(path)) {
                replaceWithSprite(state, SkinTextures.tex("item/art_food_" + path), ItemTransforms.GENERATED);
            }
            return;
        }
        if ("art_debris".equals(opt.style)) {
            if (ART_DEBRIS.contains(path)) {
                replaceWithSprite(state, SkinTextures.tex("item/art_debris_" + path), ItemTransforms.GENERATED);
            }
            return;
        }
        if ("items_rainbow".equals(opt.id)) {
            tintAllLayers(state, rainbowColor());
            return;
        }
        if (opt.color != 0) {
            tintAllLayers(state, opt.color);
        }
    }

    /** Replaces every render layer of the state with a single flat sprite model using a standalone texture. */
    private static void replaceWithSprite(ItemRenderState state, Identifier texId, ModelTransformation transform) {
        try {
            ItemRenderStateAccessor acc = (ItemRenderStateAccessor) state;
            int n = acc.fxkskins$getLayerCount();
            ItemRenderState.LayerRenderState[] layers = acc.fxkskins$getLayers();
            if (n <= 0 || layers == null || layers[0] == null) return;
            SpriteBakedModel model = new SpriteBakedModel(texId, transform);
            RenderLayer layer = RenderLayer.getEntityCutoutNoCull(texId);
            ItemRenderState.LayerRenderState first = layers[0];
            first.clear();
            first.setModel(model, layer);
            ((LayerRenderStateAccessor) first).fxkskins$setSpecialModelType(null);
            for (int i = 1; i < n && i < layers.length; i++) {
                if (layers[i] != null) {
                    layers[i].clear();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tintAllLayers(ItemRenderState state, int color) {
        try {
            ItemRenderStateAccessor acc = (ItemRenderStateAccessor) state;
            int n = acc.fxkskins$getLayerCount();
            ItemRenderState.LayerRenderState[] layers = acc.fxkskins$getLayers();
            if (layers == null) return;
            for (int i = 0; i < n && i < layers.length; i++) {
                ItemRenderState.LayerRenderState l = layers[i];
                if (l == null) continue;
                LayerRenderStateAccessor la = (LayerRenderStateAccessor) l;
                if (la.fxkskins$getSpecialModelType() != null) continue;
                BakedModel model = la.fxkskins$getModel();
                if (model == null) continue;
                if (!(model instanceof TintedBakedModel && ((TintedBakedModel) model).getColor() == color)) {
                    l.setModel(new TintedBakedModel(model, color), la.fxkskins$getRenderLayer());
                }
                int[] tints = l.initTints(1);
                if (tints != null && tints.length > 0) tints[0] = color;
            }
        } catch (Throwable ignored) {
        }
    }

    private static int rainbowColor() {
        float hue = (System.currentTimeMillis() % 4000L) / 4000.0f;
        return 0xFF000000 | hsvToRgb(hue, 0.72f, 1.0f);
    }

    private static int hsvToRgb(float h, float s, float v) {
        float hh = (h - (float) Math.floor(h)) * 6.0f;
        int sector = (int) Math.floor(hh);
        float f = hh - sector;
        float p = v * (1.0f - s);
        float q = v * (1.0f - s * f);
        float t = v * (1.0f - s * (1.0f - f));
        float r;
        float g;
        float b;
        switch (sector % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        int ri = (int) (r * 255.0f + 0.5f);
        int gi = (int) (g * 255.0f + 0.5f);
        int bi = (int) (b * 255.0f + 0.5f);
        return ((ri & 0xFF) << 16) | ((gi & 0xFF) << 8) | (bi & 0xFF);
    }

    /**
     * Armor skin override, invoked from EquipmentModelLayerMixin.
     * Returns the replacement texture identifier or null to keep vanilla.
     */
    public static Identifier armorOverride(Identifier textureId, EquipmentModel.LayerType layerType) {
        if (textureId == null || layerType == null) return null;
        if (!"minecraft".equals(textureId.getNamespace())) return null;
        if (!ARMOR_BASES.contains(textureId.getPath())) return null;
        if (layerType != EquipmentModel.LayerType.HUMANOID && layerType != EquipmentModel.LayerType.HUMANOID_LEGGINGS) return null;
        if (!SkinsConfig.isLoaded()) return null;
        String active = SkinsConfig.get().active("armor");
        if (active == null || "none".equals(active)) return null;
        if (active.startsWith("custom:")) {
            String cname = active.substring(7);
            if (SkinTextures.hasCustom(cname)) return SkinTextures.customId(cname);
            return null;
        }
        SkinsRegistry.Option opt = SkinsRegistry.findOption("armor", active);
        if (opt == null || opt.tex == null) return null;
        return SkinTextures.tex("entity/equipment/" + layerType.asString() + "/" + opt.tex);
    }
}
