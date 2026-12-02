package com.jykito.industrialcore.client.miner;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.block.custom.DrillBeaconBlock;
import com.jykito.industrialcore.block.entity.DrillBeaconBlockEntity;
import com.jykito.industrialcore.client.FramedLive;
import com.jykito.industrialcore.item.custom.MinerLensItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Drill beacon: what changes on it, over its block model (tools/late_models/machines_ref/export_beacon.js), from
 * {@code live/drill_beacon.json}:
 * <ul>
 *   <li>The answer lamps: the ladder of three rungs up each side of the mast, the lamp in the lantern and the slot lamps on
 *   the box. While the beacon is linked to nothing or its miner does not ask it, they stand at their stopped frame: the
 *   lantern steady, the ladder and the slots dim. While the industrial miner asks it as its site k (the miner works and
 *   site k takes part, {@link DrillBeaconBlockEntity#getAnsweringSite}), they show frame (tick - 4k) mod 16 of the
 *   mock-up's cycle for site 0: the slots wake up, and in ticks 4k..4k+3 the rungs light one after another bottom to top
 *   and the lantern flashes. The tick is the light clock of client.LateFramedRenderer (8 a second, from the game time),
 *   on which the miner's mast lamp k (group {@code siteK}) is hot in exactly those ticks.</li>
 *   <li>The lens in the slot, in the round socket on the box's front, by its kind (an empty socket is black); its glass
 *   keeps a little light in the dark.</li>
 *   <li>While scanning, three square waves spread from the beacon over the ground, as before.</li>
 * </ul>
 * The faces drawn here are left out of the block model, so the renderer reaches as far as the block is seen.
 */
public class DrillBeaconBER implements BlockEntityRenderer<DrillBeaconBlockEntity> {

    private static final ResourceLocation LIVE = new ResourceLocation(IndustrialCore.MODID, "live/drill_beacon.json");
    /** The waves' colour: the old beacon crystal's green, a sprite of its own on the block atlas. */
    private static final ResourceLocation WAVE = new ResourceLocation(IndustrialCore.MODID, "block/drill_beacon/wave");
    /** The miner's cycle in light ticks: four sites, four ticks each. Also the index of the stopped frame. */
    static final int STOPPED = 16;
    /** The block light the lens glass keeps in the dark: the mock-up paints it at 0.35 emission (export_beacon.js checks it). */
    private static final int LENS_LIGHT = 5;

    /** The face shade a face in a direction gets. */
    interface Shade { float of(Direction face); }

    public DrillBeaconBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(DrillBeaconBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) return;
        int site = be.getAnsweringSite();
        // the light clock exactly as LateFramedRenderer works it out for the miner's mast lamps
        int tick = Mth.floor((level.getGameTime() + pt) / 2.5);
        int frame = site < 0 ? STOPPED : Math.floorMod(tick - 4 * site, STOPPED);
        drawLive(ps, buf, facingOf(be.getBlockState()), frame, be.getClientLens(), light, face -> level.getShade(face, true));
        if (be.getState() == DrillBeaconBlockEntity.State.SCANNING) {
            ps.pushPose();
            ps.translate(0.5, 0, 0.5);
            waves(ps, buf, level.getGameTime() + pt);
            ps.popPose();
        }
    }

    private static Direction facingOf(BlockState state) {
        return state.hasProperty(DrillBeaconBlock.FACING) ? state.getValue(DrillBeaconBlock.FACING) : Direction.NORTH;
    }

    /** The lens kind in the live data for the lens in the slot. */
    private static String lensKind(@Nullable MinerLensItem.LensType lens) {
        if (lens == null) return "none";
        return switch (lens) {
            case OVERWORLD -> "over";
            case NETHER -> "nether";
            case END -> "end";
            case ALL -> "any";
        };
    }

    /**
     * The live faces of a beacon facing {@code facing}, with the pose at its block: the answer lamps at {@code frame}
     * ({@link #STOPPED} for the stopped look) and the lens, in the block render types on the block atlas, base texels in
     * {@code light} shaded by {@code shade}, glowing texels at full light. The world and the item share it.
     */
    static void drawLive(PoseStack ps, MultiBufferSource buf, Direction facing, int frame, @Nullable MinerLensItem.LensType lens,
                         int light, Shade shade) {
        FramedLive.Data live = FramedLive.get(LIVE);
        if (live == null) return;
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(live.texture());
        VertexConsumer vc = buf.getBuffer(RenderType.cutout());
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(turn(facing)));
        ps.translate(-0.5, 0, -0.5);
        PoseStack.Pose pose = ps.last();
        FramedLive.Group answer = live.groups().get("answer");
        if (answer != null && !answer.frames().isEmpty()) {
            int[] fr = answer.frames().get(Math.min(frame, answer.frames().size() - 1));
            for (FramedLive.Quad q : answer.quads()) draw(vc, pose, sprite, live, q, fr, shade.of(turned(q.dir(), facing)), light);
        }
        FramedLive.Group lenses = live.groups().get("lens");
        List<int[]> kind = lenses == null ? null : lenses.kinds().get(lensKind(lens));
        if (kind != null && !kind.isEmpty()) {
            int glass = LightTexture.pack(Math.max(LightTexture.block(light), LENS_LIGHT), LightTexture.sky(light));
            for (FramedLive.Quad q : lenses.quads()) draw(vc, pose, sprite, live, q, kind.get(0), shade.of(turned(q.dir(), facing)), glass);
        }
        ps.popPose();
    }

    /** A live quad: its base tile in {@code light} and shaded, its glow tile at full light, whichever the frame has. */
    private static void draw(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, FramedLive.Data live,
                             FramedLive.Quad q, int[] frame, float shade, int light) {
        if (frame[0] >= 0) quad(vc, pose, sprite, live, q, frame[0], frame[1], shade, light);
        if (frame[2] >= 0) quad(vc, pose, sprite, live, q, frame[2], frame[3], 1f, LightTexture.FULL_BRIGHT);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, FramedLive.Data live,
                             FramedLive.Quad q, int ox, int oy, float shade, int light) {
        // TextureAtlasSprite.getU/getV take sixteenths on 1.20.1 (fractions on 1.21.1)
        float u0 = sprite.getU(16.0 * (ox + q.u0()) / live.atlasW()), u1 = sprite.getU(16.0 * (ox + q.u1()) / live.atlasW());
        float v0 = sprite.getV(16.0 * (oy + q.v0()) / live.atlasH()), v1 = sprite.getV(16.0 * (oy + q.v1()) / live.atlasH());
        float[] p = q.p();
        Direction n = q.dir();
        vertex(vc, pose, p, 0, u0, v0, shade, light, n);
        vertex(vc, pose, p, 1, u0, v1, shade, light, n);
        vertex(vc, pose, p, 2, u1, v1, shade, light, n);
        vertex(vc, pose, p, 3, u1, v0, shade, light, n);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float[] p, int i, float u, float v, float shade, int light, Direction n) {
        vc.vertex(pose.pose(), p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).color(shade, shade, shade, 1f).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), n.getStepX(), n.getStepY(), n.getStepZ()).endVertex();
    }

    /** A direction of the model (made facing south) in a beacon facing {@code facing}. */
    private static Direction turned(Direction d, Direction facing) {
        return d.getAxis() == Direction.Axis.Y ? d : Direction.from2DDataValue(d.get2DDataValue() + facing.get2DDataValue());
    }

    /** The turn from south to a facing about the vertical axis, as the blockstate turns the model. */
    private static float turn(Direction d) {
        return switch (d) {
            case EAST -> 90f;
            case NORTH -> 180f;
            case WEST -> 270f;
            default -> 0f;
        };
    }

    private static void waves(PoseStack ps, MultiBufferSource buf, float time) {
        TextureAtlasSprite wave = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WAVE);
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
        float[] uv = {wave.getU(8.0), wave.getV(8.0)};   // sixteenths on 1.20.1
        Matrix4f pose = ps.last().pose();
        Matrix3f normal = ps.last().normal();
        for (int k = 0; k < 3; k++) {
            float f = (time * 0.0225f + k / 3f) % 1f, r = 0.6f + 5.4f * f, a = 0.85f * (1 - f), w = 0.06f, y = 0.02f;
            strip(vc, pose, normal, -r - w, -r - w, r + w, -r + w, y, a, uv);
            strip(vc, pose, normal, -r - w, r - w, r + w, r + w, y, a, uv);
            strip(vc, pose, normal, -r - w, -r + w, -r + w, r - w, y, a, uv);
            strip(vc, pose, normal, r - w, -r + w, r + w, r - w, y, a, uv);
        }
    }

    private static void strip(VertexConsumer vc, Matrix4f pose, Matrix3f normal, float x1, float z1, float x2, float z2, float y, float a, float[] uv) {
        float[][] p = {{x1, z1}, {x1, z2}, {x2, z2}, {x2, z1}};
        for (float[] c : p)
            vc.vertex(pose, c[0], y, c[1]).color(1f, 1f, 1f, a).uv(uv[0], uv[1]).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LightTexture.FULL_BRIGHT).normal(normal, 0, 1, 0).endVertex();
    }

    /** The beacon reaches into the block over it, and its waves far round it while scanning. */
    @Override
    public boolean shouldRenderOffScreen(DrillBeaconBlockEntity be) { return true; }

    /** The answer lamps and the lens exist only here (the block model leaves their faces out). */
    @Override
    public int getViewDistance() { return 256; }
}
