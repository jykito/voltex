package com.jykito.industrialcore.block.custom;

import com.jykito.industrialcore.api.solar.SolarPanelRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Makes the panels of {@link SolarPanelRegistry} while the registries fill (mod bus {@link RegisterEvent}): a
 * {@link CustomSolarPanelBlock} under the entry's id, then its item. KubeJS startup scripts and add-on constructors have
 * run by then; the registry is closed afterwards. The shared block entity type takes these blocks
 * ({@code ModBlockEntities.CUSTOM_SOLAR_PANEL_BE}, registered after blocks).
 */
public final class CustomSolarPanels {

    private static final Map<ResourceLocation, CustomSolarPanelBlock> BLOCKS = new LinkedHashMap<>();

    private CustomSolarPanels() {}

    /** The panel blocks made from the registry, in registration order (empty before blocks are registered). */
    public static List<CustomSolarPanelBlock> blocks() {
        return Collections.unmodifiableList(new ArrayList<>(BLOCKS.values()));
    }

    public static void onRegister(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> {
            SolarPanelRegistry.close();
            SolarPanelRegistry.getAll().forEach((id, def) -> {
                // vanilla and Voltex blocks are in by now: a clash would crash (NeoForge) or silently replace the block (Forge)
                if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id))
                    throw new IllegalStateException("Solar panel id " + id + " is already taken by another block");
                CustomSolarPanelBlock block = new CustomSolarPanelBlock(def);
                helper.register(id, block);
                BLOCKS.put(id, block);
            });
        });
        event.register(Registries.ITEM, helper ->
                BLOCKS.forEach((id, block) -> helper.register(id, new BlockItem(block, new Item.Properties()))));
    }
}
