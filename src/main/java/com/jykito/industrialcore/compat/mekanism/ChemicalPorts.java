package com.jykito.industrialcore.compat.mekanism;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * Switch for the chemical multiblock ports without Mekanism references, like {@code compat.ae2.MePorts}: this class always
 * loads, the classes with the Mekanism API ({@link ChemicalPortContent} and the rest of this package) only when Mekanism is
 * installed. Without Mekanism the chemical ports are not registered at all.
 * <p>
 * Voltex's own machines do not take these ports (see {@code LateMultiblockPattern.acceptsChemicalPorts()}); they are for
 * add-on machines on Mekanism's chemicals.
 */
public final class ChemicalPorts {

    private ChemicalPorts() {}

    public static final boolean MEKANISM = ModList.get().isLoaded("mekanism");

    /** Blocks, items, block entity and window of the chemical ports; a no-op without Mekanism. Called from the mod constructor. */
    public static void register(IEventBus modBus) {
        if (MEKANISM) ChemicalPortContent.register(modBus);
    }

    /** The chemical ports in the creative tab, only with Mekanism. */
    public static void addToTab(CreativeModeTab.Output output) {
        if (MEKANISM) ChemicalPortContent.addToTab(output);
    }

    /** The chemical port blocks (for the port upgrade tooltip); empty without Mekanism. */
    public static List<RegistryObject<Block>> blocks() {
        return MEKANISM ? ChemicalPortContent.blocks() : List.of();
    }
}
