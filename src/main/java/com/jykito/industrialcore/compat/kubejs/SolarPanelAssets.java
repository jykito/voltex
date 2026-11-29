package com.jykito.industrialcore.compat.kubejs;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.api.solar.SolarPanelRegistry;
import dev.latvian.mods.kubejs.client.LangKubeEvent;
import dev.latvian.mods.kubejs.generator.KubeAssetGenerator;
import net.minecraft.resources.ResourceLocation;

/**
 * Client assets for the solar panels of {@link SolarPanelRegistry}, generated into KubeJS's virtual resource pack: a block
 * state (lit and unlit share one model), a block model on Voltex's panel template with the definition's textures, an item
 * model, and the English name. Only panels from scripts: an add-on registering through the API ships its own files. A
 * pack's own files under kubejs/assets take the place of the generated ones.
 */
final class SolarPanelAssets {

    private static final ResourceLocation TEMPLATE = id("block/solar_panel_custom");
    private static final ResourceLocation TEMPLATE_TINTED = id("block/solar_panel_custom_tinted");

    private SolarPanelAssets() {}

    static void generate(KubeAssetGenerator generator) {
        scriptPanels((panel, def) -> {
            ResourceLocation model = panel.withPrefix("block/");
            generator.blockModel(panel, m -> {
                m.parent(def.tint() >= 0 ? TEMPLATE_TINTED : TEMPLATE);
                m.texture("top", texture(def.top(), "top"));
                m.texture("side", texture(def.side(), "side"));
                m.texture("bottom", texture(def.bottom(), "bottom"));
            });
            generator.blockState(panel, s -> {
                s.simpleVariant("lit=false", model);
                s.simpleVariant("lit=true", model);
            });
            generator.itemModel(panel, m -> m.parent(model));
        });
    }

    static void lang(LangKubeEvent event) {
        if (!"en_us".equals(event.lang())) return;
        scriptPanels((panel, def) -> {
            if (def.name() != null)
                event.add(panel.getNamespace(), net.minecraft.Util.makeDescriptionId("block", panel), def.name());
        });
    }

    private static void scriptPanels(java.util.function.BiConsumer<ResourceLocation, SolarPanelRegistry.SolarPanelDefinition> action) {
        SolarPanelRegistry.getAll().forEach((panel, def) -> {
            if (SolarPanelEventJS.FROM_SCRIPTS.contains(panel)) action.accept(panel, def);
        });
    }

    /** The definition's texture, else the matching face of Voltex's first panel. */
    private static String texture(ResourceLocation given, String face) {
        return given != null ? given.toString() : id("block/solar_panel_t1_" + face).toString();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, path);
    }
}
