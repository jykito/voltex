package com.jykito.industrialcore.api.solar;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Solar panels added by other mods or by pack scripts. Voltex turns every entry into a real panel block with its item
 * while the block registry fills: it generates power like Voltex's own panels, opens the panel window, shows in the
 * creative tab and works in the Panel Combiner.
 * <p>
 * Register before blocks are registered: from an add-on's constructor, or from a KubeJS startup script through
 * {@code ICStartupEvents.solarPanel}. Later entries are refused with an exception.
 * <p>
 * Looks: with KubeJS installed the block state, the models and the English name are generated from the definition. An
 * add-on without KubeJS ships its own {@code assets/<namespace>/blockstates/<path>.json} (variants {@code lit=false} and
 * {@code lit=true}) and models; {@code industrial_core:block/solar_panel_custom} is a parent model to build them on.
 */
public final class SolarPanelRegistry {

    private static final Map<ResourceLocation, SolarPanelDefinition> PANELS = new LinkedHashMap<>();
    private static boolean closed;

    private SolarPanelRegistry() {}

    /** Mods are built in parallel, so registering is synchronized. */
    public static synchronized void register(ResourceLocation id, SolarPanelDefinition def) {
        if ("minecraft".equals(id.getNamespace()) || "industrial_core".equals(id.getNamespace()))
            throw new IllegalArgumentException("Solar panel " + id + ": use your own namespace (kubejs: for pack scripts)");
        if (closed)
            throw new IllegalStateException("Solar panel " + id + " registered too late: the panel blocks are already made");
        if (PANELS.containsKey(id))
            throw new IllegalArgumentException("Solar panel already registered: " + id);
        PANELS.put(id, def);
    }

    @Nullable
    public static SolarPanelDefinition get(ResourceLocation id) {
        return PANELS.get(id);
    }

    public static Map<ResourceLocation, SolarPanelDefinition> getAll() {
        return Collections.unmodifiableMap(PANELS);
    }

    /** Called by Voltex once it has made the panel blocks; registering after this throws. */
    @ApiStatus.Internal
    public static synchronized void close() {
        closed = true;
    }

    /**
     * One panel.
     *
     * @param dayOutput   FE per tick by day
     * @param nightOutput FE per tick by night
     * @param bufferSize  energy buffer in FE
     * @param requiresSky whether it needs open sky above it to generate
     * @param name        English name, or null to leave the name to the pack's lang files
     * @param top         top texture, or null for the texture of Voltex's first panel
     * @param side        side texture, or null as above
     * @param bottom      bottom texture, or null as above
     * @param tint        RGB laid over the top face (an alpha byte is ignored), or -1 for none
     * @param window      which Voltex panel tier's window it opens, 1 to 10
     */
    public record SolarPanelDefinition(
            int dayOutput,
            int nightOutput,
            int bufferSize,
            boolean requiresSky,
            @Nullable String name,
            @Nullable ResourceLocation top,
            @Nullable ResourceLocation side,
            @Nullable ResourceLocation bottom,
            int tint,
            int window
    ) {
        public SolarPanelDefinition {
            dayOutput = Math.max(0, dayOutput);
            nightOutput = Math.max(0, nightOutput);
            bufferSize = Math.max(1, bufferSize);
            tint = tint == -1 ? -1 : tint & 0xFFFFFF;
            window = Math.max(1, Math.min(10, window));
        }

        /** Output only, with the default look: Voltex's first panel's textures, no tint, its window. */
        public SolarPanelDefinition(int dayOutput, int nightOutput, int bufferSize, boolean requiresSky) {
            this(dayOutput, nightOutput, bufferSize, requiresSky, null, null, null, null, -1, 1);
        }
    }
}
