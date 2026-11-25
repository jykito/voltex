package com.jykito.industrialcore.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the core of a formed late machine drawn piece by piece draws itself, read from its {@code live/<machine>.json}
 * (written by tools/late_models/machines_ref/export_late.js from the same voxel model as the block pieces): the moving
 * light of the machine frame by frame, the bay cards (the kind's sign) and the three tier lamps under them by upgrade
 * block, the port faces by port block. Each file is loaded on first use and all are dropped on a resource reload.
 * <p>
 * A quad is four corners in the core's block coordinates for a machine facing south (top left, bottom left, bottom
 * right, top right as seen from outside), its face direction, the place of the cell it lies in, and its texel
 * rectangle inside the group's tile. A frame is the atlas position of its base tile (drawn in the world's light) and of
 * its glow tile (drawn at full light), -1 for a tile the frame does not have; the two have complementary alpha.
 */
public final class FramedLive {

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public record Quad(int cell, Direction dir, float[] p, float u0, float v0, float u1, float v1) {}

    /** {@code frames}: the working frames in order, then the stopped one; {@code kinds}: the same per block id path. */
    public record Group(int period, List<int[]> frames, Map<String, List<int[]>> kinds, List<Quad> quads) {}

    public record Data(ResourceLocation texture, float atlasW, float atlasH, Map<String, Group> groups) {}

    private static final Map<ResourceLocation, Data> DATA = new HashMap<>();
    private static final Set<ResourceLocation> FAILED = new HashSet<>();

    private FramedLive() {}

    /** The live data in {@code spec}, or null if it could not be read (logged once until the next reload). */
    public static Data get(ResourceLocation spec) {
        Data d = DATA.get(spec);
        if (d == null && !FAILED.contains(spec)) {
            d = load(spec);
            if (d == null) FAILED.add(spec);
            else DATA.put(spec, d);
        }
        return d;
    }

    public static void clear() {
        DATA.clear();
        FAILED.clear();
    }

    private static Data load(ResourceLocation spec) {
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(spec)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            JsonArray atlas = root.getAsJsonArray("atlas");
            Map<String, Group> groups = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("groups").entrySet()) {
                JsonObject g = e.getValue().getAsJsonObject();
                List<Quad> quads = new ArrayList<>();
                for (JsonElement qe : g.getAsJsonArray("quads")) {
                    JsonObject q = qe.getAsJsonObject();
                    JsonArray p = q.getAsJsonArray("p"), uv = q.getAsJsonArray("uv");
                    float[] pos = new float[12];
                    for (int i = 0; i < 12; i++) pos[i] = p.get(i).getAsFloat();
                    quads.add(new Quad(q.get("cell").getAsInt(), Direction.byName(q.get("dir").getAsString()), pos,
                            uv.get(0).getAsFloat(), uv.get(1).getAsFloat(), uv.get(2).getAsFloat(), uv.get(3).getAsFloat()));
                }
                Map<String, List<int[]>> kinds = new LinkedHashMap<>();
                if (g.has("kinds"))
                    for (Map.Entry<String, JsonElement> k : g.getAsJsonObject("kinds").entrySet()) kinds.put(k.getKey(), frames(k.getValue().getAsJsonArray()));
                groups.put(e.getKey(), new Group(g.get("period").getAsInt(), g.has("frames") ? frames(g.getAsJsonArray("frames")) : List.of(), kinds, quads));
            }
            return new Data(ResourceLocation.parse(root.get("texture").getAsString()), atlas.get(0).getAsFloat(), atlas.get(1).getAsFloat(), groups);
        } catch (Exception e) {
            LOGGER.error("Late machine live model {} not loaded", spec, e);
            return null;
        }
    }

    private static List<int[]> frames(JsonArray a) {
        List<int[]> out = new ArrayList<>();
        for (JsonElement f : a) {
            JsonArray v = f.getAsJsonArray();
            out.add(new int[]{v.get(0).getAsInt(), v.get(1).getAsInt(), v.get(2).getAsInt(), v.get(3).getAsInt()});
        }
        return out;
    }
}
