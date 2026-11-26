package com.jykito.industrialcore.compat.jade;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.block.entity.CreativeBarrelBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import snownee.jade.api.Accessor;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.view.ClientViewGroup;
import snownee.jade.api.view.FluidView;
import snownee.jade.api.view.IClientExtensionProvider;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ViewGroup;

import java.util.List;

/**
 * Jade's fluid bar for the creative barrel: a full bar that reads "infinite" instead of the tank's
 * Integer.MAX_VALUE. It is asked before Jade's own fluid storage provider (lower priority number wins);
 * an empty barrel returns no groups, so no bar at all.
 * <p>
 * ⚠️ Loaded by Jade only, through {@link VoltexJadePlugin}; regular mod code must not reference it.
 */
public enum CreativeBarrelJadeProvider
        implements IServerExtensionProvider<CompoundTag>, IClientExtensionProvider<CompoundTag, FluidView> {
    INSTANCE;

    public static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "creative_barrel");

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public List<ViewGroup<CompoundTag>> getGroups(Accessor<?> accessor) {
        if (!(accessor.getTarget() instanceof CreativeBarrelBlockEntity barrel)) return null;
        FluidStack fluid = barrel.getFluid();
        if (fluid.isEmpty()) return List.of();
        long bucket = FluidType.BUCKET_VOLUME;
        CompoundTag view = FluidView.writeDefault(JadeFluidObject.of(fluid.getFluid(), bucket, fluid.getComponentsPatch()), bucket, accessor.nbtOps());
        return List.of(new ViewGroup<>(List.of(view)));
    }

    @Override
    public List<ClientViewGroup<FluidView>> getClientGroups(Accessor<?> accessor, List<ViewGroup<CompoundTag>> groups) {
        return ClientViewGroup.map(groups, tag -> {
            FluidView view = FluidView.readDefault(tag, accessor.nbtOps());
            if (view != null)
                view.overrideText = Component.translatable("tooltip.industrial_core.creative_barrel_fluid", view.fluidName);
            return view;
        }, null);
    }
}
