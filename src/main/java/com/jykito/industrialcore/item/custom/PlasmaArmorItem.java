package com.jykito.industrialcore.item.custom;
import net.minecraft.world.item.Item;
import com.jykito.industrialcore.item.EnergyItem;
import com.jykito.industrialcore.item.ModDataComponents;
import com.jykito.industrialcore.capability.Caps;

import com.jykito.industrialcore.IndustrialCore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class PlasmaArmorItem extends ArmorItem implements EnergyItem, com.jykito.industrialcore.api.PowerSuitArmor {

    public static final int CAPACITY     = 1_000_000;
    public static final int MAX_TRANSFER = 1_000_000;
    public static final int FE_PER_DMG   = 400;   // FE per point of damage absorbed (was 100: a charged suit outlasted almost anything)
    public static final int BURST_MAX    = 500;

    public PlasmaArmorItem(net.minecraft.core.Holder<ArmorMaterial> material, Type type, Properties properties) {
        super(material, type, properties.durability(com.jykito.industrialcore.item.ModArmorMaterials.durability(material, type)));
    }

    /** Worn pieces only (1.21 has no armor tick: the inventory ticks every slot, armor included). */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide()) return;
        if (!(entity instanceof Player player) || player.getItemBySlot(getEquipmentSlot()) != stack) return;
        boolean full = hasFullPlasmaSet(player);
        if (full) {
            if (!player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
            }
        } else if (!player.isCreative() && !player.isSpectator()) {
            if (player.getAbilities().mayfly) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    private static boolean hasFullPlasmaSet(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!(player.getItemBySlot(slot).getItem() instanceof PlasmaArmorItem)) return false;
        }
        return true;
    }

    /** One texture for all parts of the power suit model (Plasma pattern, see PowerSuitModel). */
    @Override
    public net.minecraft.resources.ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean innerModel) {
        return net.minecraft.resources.ResourceLocation.parse(IndustrialCore.MODID + ":textures/models/armor/plasma_suit.png");
    }

    /** Shift+RMB with a piece that has modules opens its module panel (otherwise the piece is put on as usual). */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, net.minecraft.world.entity.player.Player player,
                                                                      net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && com.jykito.industrialcore.module.ModuleData.hasAny(stack)) {
            if (level.isClientSide()) com.jykito.industrialcore.client.ModuleClientHooks.openHandPanel(hand);   // client only
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        return super.use(level, player, hand);
    }

    @Override
    public boolean isDamageable(ItemStack stack) { return false; }

    /** 1.21 wears items by their components and no longer asks isDamageable: no wear at all, as in 1.20.1. */
    @Override
    public <T extends net.minecraft.world.entity.LivingEntity> int damageItem(ItemStack stack, int amount, @org.jetbrains.annotations.Nullable T entity,
                                                                              java.util.function.Consumer<net.minecraft.world.item.Item> onBroken) {
        return 0;
    }

    @Override
    public IEnergyStorage createEnergyStorage(ItemStack stack) {
        return new PlasmaEnergy(stack);
    }

    public static int getEnergy(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.ENERGY.get(), 0);
    }

    public static void setEnergy(ItemStack stack, int amount) {
        com.jykito.industrialcore.module.SuitEnergy.set(stack, amount);
    }

    public static int getBurstCharge(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.BURST_CHARGE.get(), 0);
    }

    public static void setBurstCharge(ItemStack stack, int amount) {
        stack.set(ModDataComponents.BURST_CHARGE.get(), Math.max(0, Math.min(amount, BURST_MAX)));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int energy = getEnergy(stack);
        int burst  = getBurstCharge(stack);
        lines.add(Component.literal(String.format("%,d / %,d FE", energy, com.jykito.industrialcore.module.SuitEnergy.capacity(stack)))
                .withStyle(com.jykito.industrialcore.ModStyle.ENERGY_STYLE));
        lines.add(Component.literal(String.format("⚡ %d / %d", burst, BURST_MAX))
                .withStyle(ChatFormatting.RED));
        com.jykito.industrialcore.module.ModuleTooltip.append(stack, lines);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) { return true; }

    @Override
    public int getBarWidth(ItemStack stack) {
        return com.jykito.industrialcore.ModStyle.energyBar(getEnergy(stack), com.jykito.industrialcore.module.SuitEnergy.capacity(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) { return com.jykito.industrialcore.ModStyle.ENERGY; }

    public static class PlasmaEnergy implements IEnergyStorage {
        private final ItemStack stack;

        public PlasmaEnergy(ItemStack stack) { this.stack = stack; }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            int stored   = getEnergyStored();
            int received = Math.min(MAX_TRANSFER, Math.min(maxReceive, Math.max(0, com.jykito.industrialcore.module.SuitEnergy.capacity(stack) - stored)));
            if (!simulate && received > 0) setEnergy(stack, stored + received);
            return received;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            int stored    = getEnergyStored();
            int extracted = Math.min(MAX_TRANSFER, Math.min(maxExtract, stored));
            if (!simulate && extracted > 0) setEnergy(stack, stored - extracted);
            return extracted;
        }

        @Override public int getEnergyStored()    { return PlasmaArmorItem.getEnergy(stack); }
        @Override public int getMaxEnergyStored()  { return com.jykito.industrialcore.module.SuitEnergy.capacity(stack); }
        @Override public boolean canExtract()      { return true; }
        @Override public boolean canReceive()      { return true; }
    }
}
