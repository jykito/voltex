package com.jykito.industrialcore;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.entity.BaseMachineBlockEntity;
import com.jykito.industrialcore.block.entity.ModBlockEntities;
import com.jykito.industrialcore.fluid.ModFluids;
import com.jykito.industrialcore.item.ModItems;
import com.jykito.industrialcore.menu.ModMenuTypes;
import com.jykito.industrialcore.networking.ModMessages;
import com.jykito.industrialcore.recipe.ModRecipes;
import com.jykito.industrialcore.worldgen.ModFeatures;
import com.mojang.logging.LogUtils;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

@Mod(IndustrialCore.MODID)
public class IndustrialCore {

    public static final String MODID = "industrial_core";
    private static final Logger LOGGER = LogUtils.getLogger();

    public IndustrialCore() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModFluids.register(modEventBus);
        com.jykito.industrialcore.sound.ModSounds.register(modEventBus);
        com.jykito.industrialcore.entity.ModEntities.register(modEventBus);
        com.jykito.industrialcore.particle.ModParticles.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModItems.register(modEventBus);
        ModFeatures.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModMenuTypes.register(modEventBus);
        // chemical multiblock ports: registered only when Mekanism is installed (Mekanism classes stay in compat/mekanism)
        com.jykito.industrialcore.compat.mekanism.ChemicalPorts.register(modEventBus);
        ModRecipes.register(modEventBus);
        ModCreativeTab.CREATIVE_MODE_TABS.register(modEventBus);
        com.jykito.industrialcore.module.DrillFilterModifier.register(modEventBus);
        // solar panels from add-ons and pack scripts: blocks and items made from the registry while the registries fill
        modEventBus.addListener(com.jykito.industrialcore.block.custom.CustomSolarPanels::onRegister);

        modEventBus.addListener(this::commonSetup);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new com.jykito.industrialcore.item.custom.NexiteArmorEventHandler());
        MinecraftForge.EVENT_BUS.register(new com.jykito.industrialcore.item.custom.PlasmaArmorEventHandler());
        MinecraftForge.EVENT_BUS.register(new com.jykito.industrialcore.item.custom.weapon.WeaponEventHandler());
        MinecraftForge.EVENT_BUS.register(new com.jykito.industrialcore.module.ArmorModuleEvents());
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModMessages::register);
        // our own advancement criterion "event" (data/industrial_core/advancements/voltex), before the world datapacks load
        event.enqueueWork(() -> net.minecraft.advancements.CriteriaTriggers.register(
                com.jykito.industrialcore.advancement.VoltexEventTrigger.INSTANCE));
    }

@SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {}

    @SubscribeEvent
    public void onTagsUpdated(TagsUpdatedEvent event) {
        com.jykito.industrialcore.item.custom.MinerLensItem.clearCache();
    }

    @SubscribeEvent
    public void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<Void>() {
            @Override
            protected Void prepare(@NotNull ResourceManager rm, @NotNull ProfilerFiller profiler) { return null; }
            @Override
            protected void apply(Void obj, @NotNull ResourceManager rm, @NotNull ProfilerFiller profiler) {
                BaseMachineBlockEntity.markAllRecipesDirty();
                com.jykito.industrialcore.recipe.CachedRecipe.markAllDirty();
            }
        });
    }
}
