package com.jykito.industrialcore.compat.mekanism;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Registry entries of the chemical ports: their own deferred registers, hooked to the mod bus only when Mekanism is
 * installed (through {@link ChemicalPorts}), so without Mekanism the blocks do not exist at all.
 * <p>
 * Look and recipes picked by the author (2026-11-28): the tube-cut sign on the regular ports' frame in Mekanism gas greens
 * (input: the middle channel lit, output: dark), their own window (textures/gui/chemical_*_port_gui.png), and shaped recipes
 * (data/industrial_core/recipe/chemical_input_port.json, chemical_output_port.json): a pressurized tube on the side the chemical
 * comes in, the port frame, a basic chemical tank.
 */
public final class ChemicalPortContent {

    private ChemicalPortContent() {}

    /**
     * Mekanism's sided chemical block capability. NeoForge hands out one capability per name and type, so this is the same
     * object as Mekanism's own {@code Capabilities.CHEMICAL.block()}; Voltex compiles against the Mekanism API only.
     */
    public static final BlockCapability<IChemicalHandler, @Nullable Direction> CHEMICAL =
            BlockCapability.createSided(ResourceLocation.fromNamespaceAndPath("mekanism", "chemical_handler"), IChemicalHandler.class);

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, IndustrialCore.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, IndustrialCore.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, IndustrialCore.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, IndustrialCore.MODID);

    public static final DeferredHolder<Block, Block> CHEMICAL_INPUT_PORT = BLOCKS.register("chemical_input_port",
            () -> new ChemicalPortBlock(MultiblockPortBlock.Kind.INPUT, portProperties()));
    public static final DeferredHolder<Block, Block> CHEMICAL_OUTPUT_PORT = BLOCKS.register("chemical_output_port",
            () -> new ChemicalPortBlock(MultiblockPortBlock.Kind.OUTPUT, portProperties()));

    public static final DeferredHolder<Item, Item> CHEMICAL_INPUT_PORT_ITEM = ITEMS.register("chemical_input_port",
            () -> new PortItem(CHEMICAL_INPUT_PORT.get()));
    public static final DeferredHolder<Item, Item> CHEMICAL_OUTPUT_PORT_ITEM = ITEMS.register("chemical_output_port",
            () -> new PortItem(CHEMICAL_OUTPUT_PORT.get()));

    /** One type for both chemical ports: the entity takes its direction from the block, like the regular ports. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ChemicalPortBlockEntity>> CHEMICAL_PORT_BE =
            BLOCK_ENTITIES.register("chemical_port_be", () ->
                    BlockEntityType.Builder.of(ChemicalPortBlockEntity::new,
                            CHEMICAL_INPUT_PORT.get(), CHEMICAL_OUTPUT_PORT.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<ChemicalPortMenu>> CHEMICAL_PORT_MENU =
            MENUS.register("chemical_port_menu", () -> IMenuTypeExtension.create(ChemicalPortMenu::new));

    /** The same block properties as the regular ports. */
    private static BlockBehaviour.Properties portProperties() {
        return BlockBehaviour.Properties.ofLegacyCopy(Blocks.IRON_BLOCK).strength(2.0f);
    }

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
    }

    /** Pipes see only the port's direction: the input takes chemicals in, the output gives them out. */
    static void registerCaps(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(CHEMICAL, CHEMICAL_PORT_BE.get(), (be, side) -> be.getChemicalAccess());
    }

    static void addToTab(CreativeModeTab.Output output) {
        output.accept(CHEMICAL_INPUT_PORT_ITEM.get());
        output.accept(CHEMICAL_OUTPUT_PORT_ITEM.get());
    }

    static List<DeferredHolder<Block, Block>> blocks() {
        return List.of(CHEMICAL_INPUT_PORT, CHEMICAL_OUTPUT_PORT);
    }

    /** Block item with a hint: Voltex's own machines do not take chemical ports. */
    private static final class PortItem extends BlockItem {
        PortItem(Block block) { super(block, new Item.Properties()); }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.industrial_core.chemical_port").withStyle(ChatFormatting.GRAY));
        }
    }
}
