package com.jykito.industrialcore.api;

import com.jykito.industrialcore.IndustrialCore;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinds of late multiblock upgrade blocks (API). Voltex has three built in ({@link #PARALLEL}, {@link #SPEED},
 * {@link #NO_PAUSE}); an add-on registers its own and makes upgrade blocks of them with
 * {@code new MechanismUpgradeBlock(props, kind, tier)}. Its own late machines take them in the bay slots their pattern
 * declares for them ({@code LateMultiblockPattern.bayKind} or {@code bayAny}); Voltex's own machines never take an
 * add-on kind. The core reads the levels with {@code LateMultiblockPattern.Result.level(kind)} and applies the effect
 * itself; Voltex applies only its built-in kinds.
 * <p>
 * Register a kind before the blocks of it are made: from a static field or the mod constructor, as
 * {@code public static final UpgradeKind EFFICIENCY = VoltexUpgradeKinds.register(...)}. Registering is thread safe.
 */
public final class VoltexUpgradeKinds {

    private static final Map<ResourceLocation, UpgradeKind> KINDS = new LinkedHashMap<>();

    /** Parallel, tiers I to III: more operations per batch. */
    public static final UpgradeKind PARALLEL = builtIn("parallel", 3, "mechanism_parallel_1");
    /** Speed, tiers I to III: a shorter batch for more energy. */
    public static final UpgradeKind SPEED = builtIn("speed", 3, "mechanism_speed_1");
    /** No pause, one block: the next batch starts right after a finished one. */
    public static final UpgradeKind NO_PAUSE = builtIn("no_pause", 1, "mechanism_no_pause");

    private VoltexUpgradeKinds() {}

    private static UpgradeKind builtIn(String name, int maxTier, String texture) {
        return register(ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, name), maxTier,
                ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "block/" + texture), null,
                "upgrade_kind." + IndustrialCore.MODID + "." + name);
    }

    /**
     * Registers a kind without a glow texture. See {@link #register(ResourceLocation, int, ResourceLocation, ResourceLocation, String)}.
     */
    public static UpgradeKind register(ResourceLocation id, int maxTier, ResourceLocation sign, String nameKey) {
        return register(id, maxTier, sign, null, nameKey);
    }

    /**
     * Registers a kind of upgrade block and returns it.
     *
     * @param id      unique id, in the add-on's namespace
     * @param maxTier the highest tier of its blocks, at least 1
     * @param sign    the card's sign on the block atlas (see {@link UpgradeKind#sign()})
     * @param glow    the lit part of the sign at full light, or null
     * @param nameKey translation key of the kind's name, in the add-on's lang files
     * @throws IllegalArgumentException for a taken id or a tier below 1
     */
    public static UpgradeKind register(ResourceLocation id, int maxTier, ResourceLocation sign, @Nullable ResourceLocation glow, String nameKey) {
        if (maxTier < 1) throw new IllegalArgumentException("upgrade kind " + id + ": max tier " + maxTier + " is below 1");
        synchronized (KINDS) {
            if (KINDS.containsKey(id)) throw new IllegalArgumentException("upgrade kind " + id + " is already registered");
            UpgradeKind kind = new UpgradeKind(id, maxTier, sign, glow, nameKey);
            KINDS.put(id, kind);
            return kind;
        }
    }

    /** The kind with this id, or null. */
    public static @Nullable UpgradeKind get(ResourceLocation id) {
        synchronized (KINDS) {
            return KINDS.get(id);
        }
    }

    /** Every registered kind, the built-in ones first, then in the order they were registered. */
    public static List<UpgradeKind> all() {
        synchronized (KINDS) {
            return List.copyOf(new ArrayList<>(KINDS.values()));
        }
    }

    /** Whether this is one of the three kinds of Voltex, whose effects Voltex's core applies itself. */
    public static boolean isBuiltIn(UpgradeKind kind) {
        return kind == PARALLEL || kind == SPEED || kind == NO_PAUSE;
    }
}
