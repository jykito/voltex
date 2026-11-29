package com.jykito.industrialcore.compat.kubejs;

import com.jykito.industrialcore.api.solar.SolarPanelRegistry;
import dev.latvian.mods.kubejs.event.KubeStartupEvent;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Solar panels from a pack's startup script; each one becomes a real panel block with its item:
 * <pre>
 * ICStartupEvents.solarPanel(event => {
 *   event.register('kubejs:solar_panel_t11', {
 *     name: 'Hyperion Solar Panel',
 *     dayOutput: 100000000, nightOutput: 25000000, buffer: 2000000000,
 *     texture: 'kubejs:block/solar_panel_t11',   // uses solar_panel_t11_top, _side and _bottom
 *     window: 10
 *   })
 * })
 * </pre>
 * dayOutput, nightOutput: FE per tick by day and by night; buffer: FE (default 10,000); requiresSky: needs open sky above
 * (default true); name: English name (optional, else the pack's lang files); texture: a path whose _top, _side and _bottom
 * textures are used, or top, side, bottom one by one (default: the textures of Voltex's first panel); tint: RGB over the
 * top face (optional); window: the Voltex panel tier whose window it opens, 1 to 10 (default 1). An id without a
 * namespace goes under kubejs:. The block breaks by hand and drops itself; recipes are the pack's own. In the Panel
 * Combiner a panel generates under the combiner's own sky rule.
 */
public class SolarPanelEventJS implements KubeStartupEvent {

    /** Panels registered by scripts: only these get generated client assets (an add-on's own files stay in charge). */
    static final Set<ResourceLocation> FROM_SCRIPTS = ConcurrentHashMap.newKeySet();

    public void register(String id, Object params) {
        if (!(params instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException(
                    "SolarPanel.register: second argument must be an object, got " + params);
        }

        int dayOutput   = toInt(map, "dayOutput",   0);
        int nightOutput = toInt(map, "nightOutput",  0);
        int bufferSize  = toInt(map, "buffer",       10_000);
        boolean sky     = toBool(map, "requiresSky", true);
        String name     = toStr(map, "name");
        String texture  = toStr(map, "texture");
        ResourceLocation top    = texture(map, "top",    texture);
        ResourceLocation side   = texture(map, "side",   texture);
        ResourceLocation bottom = texture(map, "bottom", texture);
        int tint        = toTint(map);
        int window      = toInt(map, "window", 1);

        ResourceLocation panel = ResourceLocation.parse(id.indexOf(':') < 0 ? "kubejs:" + id : id);
        SolarPanelRegistry.register(
                panel,
                new SolarPanelRegistry.SolarPanelDefinition(dayOutput, nightOutput, bufferSize, sky,
                        name, top, side, bottom, tint, window)
        );
        FROM_SCRIPTS.add(panel);
    }

    /** The face's own key, else the shared texture path with the face as a suffix, else null (the default look). */
    private static ResourceLocation texture(Map<?, ?> map, String face, String shared) {
        String own = toStr(map, face);
        if (own != null) return ResourceLocation.parse(own);
        return shared != null ? ResourceLocation.parse(shared + "_" + face) : null;
    }

    private static int toInt(Map<?, ?> map, String key, int fallback) {
        Object v = map.get(key);
        if (v instanceof Number n) return n.intValue();
        if (v != null) throw new IllegalArgumentException("Expected number for '" + key + "', got " + v);
        return fallback;
    }

    /** RGB, also written as ARGB (0xFFrrggbb overflows an int in JS, so it is read as a long); absent means no tint. */
    private static int toTint(Map<?, ?> map) {
        Object v = map.get("tint");
        if (v == null) return -1;
        if (v instanceof Number n) return (int) (n.longValue() & 0xFFFFFF);
        throw new IllegalArgumentException("Expected number for 'tint', got " + v);
    }

    private static boolean toBool(Map<?, ?> map, String key, boolean fallback) {
        Object v = map.get(key);
        if (v instanceof Boolean b) return b;
        if (v != null) throw new IllegalArgumentException("Expected boolean for '" + key + "', got " + v);
        return fallback;
    }

    private static String toStr(Map<?, ?> map, String key) {
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof CharSequence s) return s.toString().isBlank() ? null : s.toString();   // blank = not given
        throw new IllegalArgumentException("Expected text for '" + key + "', got " + v);
    }
}
