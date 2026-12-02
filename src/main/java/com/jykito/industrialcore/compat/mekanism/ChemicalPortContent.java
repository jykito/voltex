package com.jykito.industrialcore.compat.mekanism;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import mekanism.api.chemical.gas.IGasHandler;
import mekanism.api.chemical.infuse.IInfusionHandler;
import mekanism.api.chemical.pigment.IPigmentHandler;
import mekanism.api.chemical.slurry.ISlurryHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Registry entries of the chemical ports: their own deferred registers, hooked to the mod bus only when Mekanism is
 * installed (through {@link ChemicalPorts}), so without Mekanism the blocks do not exist at all.
 * <p>
 * Look and recipes picked by the author (2026-11-28): the tube-cut sign on the regular ports' frame in Mekanism gas greens
 * (input: the middle channel lit, output: dark), their own window (textures/gui/chemical_*_port_gui.png), and shaped recipes
 * (data/industrial_core/recipes/chemical_input_port.json, chemical_output_port.json): a pressurized tube on the side the
 * chemical comes in, the port frame, a basic chemical tank.
 */
public final class ChemicalPortContent {

    private ChemicalPortContent() {}

    /*
     * Mekanism's chemical capabilities on Forge 1.20.1, one per kind of chemical. Forge hands out one capability per
     * interface, so these are the same objects as Mekanism's own (mekanism.common.capabilities.Capabilities); Voltex
     * compiles against the Mekanism API only.
     */
    public static final Capability<IGasHandler> GAS = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<IInfusionHandler> INFUSION = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<IPigmentHandler> PIGMENT = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<ISlurryHandler> SLURRY = CapabilityManager.get(new CapabilityToken<>() {});

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, IndustrialCore.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, IndustrialCore.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, IndustrialCore.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, IndustrialCore.MODID);

    public static final RegistryObject<Block> CHEMICAL_INPUT_PORT = BLOCKS.register("chemical_input_port",
            () -> new ChemicalPortBlock(MultiblockPortBlock.Kind.INPUT, portProperties()));
    public static final RegistryObject<Block> CHEMICAL_OUTPUT_PORT = BLOCKS.register("chemical_output_port",
            () -> new ChemicalPortBlock(MultiblockPortBlock.Kind.OUTPUT, portProperties()));

    public static final RegistryObject<Item> CHEMICAL_INPUT_PORT_ITEM = ITEMS.register("chemical_input_port",
            () -> new PortItem(CHEMICAL_INPUT_PORT.get()));
    public static final RegistryObject<Item> CHEMICAL_OUTPUT_PORT_ITEM = ITEMS.register("chemical_output_port",
            () -> new PortItem(CHEMICAL_OUTPUT_PORT.get()));

    /** One type for both chemical ports: the entity takes its direction from the block, like the regular ports. */
    public static final RegistryObject<BlockEntityType<ChemicalPortBlockEntity>> CHEMICAL_PORT_BE =
            BLOCK_ENTITIES.register("chemical_port_be", () ->
                    BlockEntityType.Builder.of(ChemicalPortBlockEntity::new,
                            CHEMICAL_INPUT_PORT.get(), CHEMICAL_OUTPUT_PORT.get()).build(null));

    public static final RegistryObject<MenuType<ChemicalPortMenu>> CHEMICAL_PORT_MENU =
            MENUS.register("chemical_port_menu", () -> IForgeMenuType.create(ChemicalPortMenu::new));

    /** The same block properties as the regular ports. */
    private static BlockBehaviour.Properties portProperties() {
        return BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).strength(2.0f);
    }

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
    }

    static void addToTab(CreativeModeTab.Output output) {
        output.accept(CHEMICAL_INPUT_PORT_ITEM.get());
        output.accept(CHEMICAL_OUTPUT_PORT_ITEM.get());
    }

    static List<RegistryObject<Block>> blocks() {
        return List.of(CHEMICAL_INPUT_PORT, CHEMICAL_OUTPUT_PORT);
    }

    /** Block item with a hint: Voltex's own machines do not take chemical ports. */
    private static final class PortItem extends BlockItem {
        PortItem(Block block) { super(block, new Item.Properties()); }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.industrial_core.chemical_port").withStyle(ChatFormatting.GRAY));
        }
    }
}
