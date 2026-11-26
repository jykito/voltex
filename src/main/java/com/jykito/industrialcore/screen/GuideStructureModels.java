package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.client.ElectromagnetCoreBER;
import com.jykito.industrialcore.client.LateFramedRenderer;
import com.jykito.industrialcore.client.miner.IndustrialMinerModel;
import com.jykito.industrialcore.miner.IndustrialMinerStructure;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Formed view of structures with their own model, for the guide preview: in the world their blocks hide when formed and the
 * core BER draws instead of them. Here the same model is drawn from the schema's core block (front to the north, like the schema rows), without
 * a block entity; motion comes from the clock, not the world.
 * <p>
 * The late machines drawn piece by piece (client.LateFramedRenderer) need no code here: a schema whose {@code "model"} is
 * the id of such a machine's core block ({@code "multiblock_macerator"}, Voltex's namespace if none is given) shows the
 * formed machine, working, through {@link LateFramedRenderer#renderGuide}. A new framed machine plugs in with its line in
 * that renderer's {@code machines()} and the {@code "model"} field of its schema in tools/guide-review/build_guide.js.
 */
final class GuideStructureModels {

    private GuideStructureModels() {}

    /** The core block the model is drawn from; null means the model is unknown. */
    static @Nullable String coreOf(String model) {
        return switch (model) {
            case "industrial_miner" -> "industrial_core:industrial_miner_core";
            case "miner" -> "industrial_core:miner_core";
            case "magnet" -> "industrial_core:electromagnet_core";
            case "wind_turbine" -> "industrial_core:wind_turbine_nacelle";
            default -> {
                Block framed = framedCore(model);
                yield framed != null ? String.valueOf(BuiltInRegistries.BLOCK.getKey(framed))
                        : com.jykito.industrialcore.api.client.GuideModels.coreOf(model);   // models of other mods
            }
        };
    }

    /** Models drawn over the schema's blocks instead of replacing them: the wind turbine mast stays ordinary blocks. */
    static boolean overBlocks(String model) {
        return "wind_turbine".equals(model);
    }

    /**
     * The pose is already set in the core block.
     *
     * @param schema the block the schema puts at a position relative to the core block
     */
    static void render(String model, PoseStack ps, MultiBufferSource buf, Function<BlockPos, BlockState> schema) {
        float t = (System.currentTimeMillis() % 3_600_000L) / 50f;   // in ticks
        int light = LightTexture.FULL_BRIGHT, ov = OverlayTexture.NO_OVERLAY;
        switch (model) {
            case "industrial_miner" -> industrialMiner(ps, buf, t, light, ov);
            // the miner is drawn piece by piece like the late machines; the guide names its model "miner"
            case "miner" -> LateFramedRenderer.renderGuide(com.jykito.industrialcore.block.ModBlocks.MINER_CORE.get(), schema,
                    (int) ((System.currentTimeMillis() / 125L) & 0x3FFFFFFF), ps, buf);
            case "magnet" -> ElectromagnetCoreBER.renderModels(ps, buf, 0f, (t * 2f) % 360f, 1, ov);   // with a copper coil
            // rotor to the north like the schema front, the nacelle swaying a little as if after the wind
            case "wind_turbine" -> com.jykito.industrialcore.client.wind.WindTurbineBER.renderParts(ps, buf,
                    Mth.PI + Mth.sin(t * 0.01f) * 0.4f, t * 0.15f, t * 0.25f,
                    com.jykito.industrialcore.block.custom.wind.WindRotors.BASIC, light, ov, 0.8f);
            default -> {
                Block framed = framedCore(model);
                // the light clock of the world's renderer, 8 a second (125 ms), kept well inside an int
                if (framed != null) LateFramedRenderer.renderGuide(framed, schema, (int) ((System.currentTimeMillis() / 125L) & 0x3FFFFFFF), ps, buf);
                else com.jykito.industrialcore.api.client.GuideModels.render(model, ps, buf, t);
            }
        }
    }

    /** The core of a late machine drawn piece by piece that the model names by its block id, or null if it names none. */
    private static @Nullable Block framedCore(String model) {
        ResourceLocation id = ResourceLocation.tryParse(model.indexOf(':') < 0 ? IndustrialCore.MODID + ":" + model : model);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return null;
        Block core = BuiltInRegistries.BLOCK.get(id);
        return core != null && LateFramedRenderer.draws(core) ? core : null;
    }

    /** Like IndustrialMinerBER with the front facing north. */
    private static void industrialMiner(PoseStack ps, MultiBufferSource buf, float t, int light, int ov) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(IndustrialMinerModel.TEX));
        ps.pushPose();
        ps.translate(0.5, -IndustrialMinerStructure.CORE_LAYER, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(180f));
        ps.translate(0, 0, -2);
        IndustrialMinerModel.render("static", ps, vc, light, ov, true);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotation(t * 0.12f));
        IndustrialMinerModel.render("drill", ps, vc, light, ov, true);
        ps.popPose();
        IndustrialMinerModel.render("ring", ps, vc, light, ov, true);
        ps.pushPose();
        ps.translate(0, 5.2, 0);
        ps.mulPose(Axis.YP.rotation(Mth.sin(t * 0.0175f) * 1.4f));
        IndustrialMinerModel.render("head", ps, vc, light, ov, true);
        ps.translate(0, 0.35, 0.15);
        ps.mulPose(Axis.XP.rotationDegrees(-32));
        IndustrialMinerModel.render("dish", ps, vc, light, ov, true);
        ps.popPose();
        ps.popPose();
    }
}
