package com.jykito.industrialcore.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * A kind of late multiblock upgrade block (parallel, speed, no pause, or an add-on's own). Made and registered only
 * through {@link VoltexUpgradeKinds#register}, so every kind is a registered one; kinds compare by identity.
 * <ul>
 *   <li>{@link #id()}: the kind's id, unique among all kinds.</li>
 *   <li>{@link #maxTier()}: its upgrade blocks have tiers 1 to this (1 for a kind without tiers, like no pause).</li>
 *   <li>{@link #sign()}: a texture on the block atlas (a path under {@code textures/block/}, without the folder and
 *   extension: {@code mymod:block/upgrade_sign_efficiency}). A formed machine drawn piece by piece shows it on the card
 *   in the bay when its live data has no frames of its own for the block, in the light of the cell, over the slot's
 *   recess, so it should be opaque.</li>
 *   <li>{@link #glow()}: an optional texture of the same size drawn over the sign at full light (the lit symbol), or
 *   null.</li>
 *   <li>{@link #nameKey()}: the translation key of the kind's name, as the core window lists it.</li>
 * </ul>
 */
public final class UpgradeKind {

    private final ResourceLocation id;
    private final int maxTier;
    private final ResourceLocation sign;
    private final @Nullable ResourceLocation glow;
    private final String nameKey;

    UpgradeKind(ResourceLocation id, int maxTier, ResourceLocation sign, @Nullable ResourceLocation glow, String nameKey) {
        this.id = id;
        this.maxTier = maxTier;
        this.sign = sign;
        this.glow = glow;
        this.nameKey = nameKey;
    }

    public ResourceLocation id() { return id; }
    public int maxTier() { return maxTier; }
    public ResourceLocation sign() { return sign; }
    public @Nullable ResourceLocation glow() { return glow; }
    public String nameKey() { return nameKey; }

    /** The kind's name. */
    public Component name() { return Component.translatable(nameKey); }

    /** The kind's name with the tier as a Roman numeral ("Efficiency II"); the bare name for a kind without tiers. */
    public Component name(int tier) {
        return maxTier > 1 ? Component.translatable("upgrade_kind.industrial_core.with_tier", name(), roman(tier)) : name();
    }

    /** A tier as a Roman numeral, 1 to 3999; anything else as the plain number. */
    public static String roman(int n) {
        if (n <= 0 || n >= 4000) return Integer.toString(n);
        int[] v = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] s = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < v.length; i++) while (n >= v[i]) { out.append(s[i]); n -= v[i]; }
        return out.toString();
    }

    @Override
    public String toString() { return id.toString(); }
}
