package com.jykito.industrialcore.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jykito.industrialcore.IndustrialCore;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the formed Industrial Crusher's core draws itself, read from {@code live/macerator.json} (written by
 * tools/late_models/machines_ref/export_crusher.js from the same voxel model as the block pieces): the moving light of
 * the machine frame by frame, the bay cards (the kind's sign) and the three tier lamps under them by upgrade block, the
 * port faces by port block. Loaded on first use and dropped on a resource reload.
 * <p>
 * A quad is four corners in the core's block coordinates for a machine facing south (top left, bottom left, bottom
 * right, top right as seen from outside), its face direction, the place of the cell it lies in, and its texel
 * rectangle inside the group's tile. A frame is the atlas position of its base tile (drawn in the world's light) and of
 * its glow tile (drawn at full light), -1 for a tile the frame does not have; the two have complementary alpha.
 */
public final class MaceratorLive {

    private static final ResourceLocation SPEC = ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "live/macerator.json");
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public record Quad(int cell, Direction dir, float[] p, float u0, float v0, float u1, float v1) {}

    /** {@code frames}: the working frames in order, then the stopped one; {@code kinds}: the same per block id path. */
    public record Group(int period, List<int[]> frames, Map<String, List<int[]>> kinds, List<Quad> quads) {}

    public record Data(ResourceLocation texture, float atlasW, float atlasH, Map<String, Group> groups) {}

    private static Data data;
    private static boolean failed;

    private MaceratorLive() {}

    public static Data get() {
        if (data == null && !failed) {
            data = load();
            failed = data == null;
        }
        return data;
    }

    public static void clear() {
        data = null;
        failed = false;
    }

    private static Data load() {
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(SPEC)) {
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
            LOGGER.error("Industrial Crusher live model {} not loaded", SPEC, e);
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
