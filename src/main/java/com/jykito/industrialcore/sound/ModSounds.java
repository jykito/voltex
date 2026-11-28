package com.jykito.industrialcore.sound;

import com.jykito.industrialcore.IndustrialCore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, IndustrialCore.MODID);

    public static final RegistryObject<SoundEvent> PLASMA_BURST = SOUNDS.register("plasma_burst",
            () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(IndustrialCore.MODID, "plasma_burst")));

    // Drill: a loop while the player digs with a drill (DrillSound; the sound comes from tools/sounds/drill_sound.js)
    public static final RegistryObject<SoundEvent> DRILL_RUN = SOUNDS.register("drill_run",
            () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(IndustrialCore.MODID, "drill_run")));

    public static void register(IEventBus eventBus) {
        SOUNDS.register(eventBus);
    }
}
