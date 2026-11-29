package com.jykito.industrialcore.compat.kubejs;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.api.solar.SolarPanelRegistry;
import dev.latvian.mods.kubejs.client.LangEventJS;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import net.minecraft.resources.ResourceLocation;

/**
 * Client assets for the solar panels of {@link SolarPanelRegistry}, generated into KubeJS's virtual resource pack: a block
 * state (lit and unlit share one model), a block model on Voltex's panel template with the definition's textures, an item
 * model, and the English name. Only panels from scripts: an add-on registering through the API ships its own files. A
 * pack's own files under kubejs/assets take the place of the generated ones.
 */
final class SolarPanelAssets {

    private static final String TEMPLATE = IndustrialCore.MODID + ":block/solar_panel_custom";
    private static final String TEMPLATE_TINTED = IndustrialCore.MODID + ":block/solar_panel_custom_tinted";

    private SolarPanelAssets() {}

    static void generate(AssetJsonGenerator generator) {
        scriptPanels((panel, def) -> {
            String model = panel.getNamespace() + ":block/" + panel.getPath();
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

    static void lang(LangEventJS event) {
        if (!"en_us".equals(event.lang)) return;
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
        return given != null ? given.toString() : IndustrialCore.MODID + ":block/solar_panel_t1_" + face;
    }
}
