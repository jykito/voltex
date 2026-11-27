package com.jykito.industrialcore.client;

import com.jykito.industrialcore.block.custom.ElectromagnetCoreBlock;
import com.jykito.industrialcore.block.entity.ElectromagnetCoreBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The electromagnet's renderer: the formed magnet as every machine drawn piece by piece ({@link LateFramedRenderer}: the
 * moving light, the hidden ports, the coil of the inserted tier turning between the holders while it works), and over
 * it the magnetic field the core always drew: two fans of arcs either side of the coil's axis, which brighten, breathe
 * faster and reach further out as instability grows. The field is drawn only with a coil in the core; its middle is
 * the coil's ({@link ElectromagnetCoreBlockEntity#FIELD_BACK}, {@link ElectromagnetCoreBlockEntity#FIELD_UP}). The field
 * is drawn after the particles ({@link #onRenderLevel}), not with the block entities.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = com.jykito.industrialcore.IndustrialCore.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class ElectromagnetCoreBER extends LateFramedRenderer<ElectromagnetCoreBlockEntity> {

    public ElectromagnetCoreBER(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(ElectromagnetCoreBlockEntity be, float partialTick, PoseStack ps,
                       MultiBufferSource buf, int light, int overlay) {
        super.render(be, partialTick, ps, buf, light, overlay);
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ElectromagnetCoreBlock) || !state.getValue(ElectromagnetCoreBlock.FORMED)) return;
        float yDeg = switch (state.getValue(ElectromagnetCoreBlock.FACING)) {
            case WEST  -> 90f;
            case SOUTH -> 180f;
            case EAST  -> 270f;
            default    -> 0f;
        };
        FIELDS.put(be, yDeg); // magnetic field: drawn later in the frame, after the particles (onRenderLevel)
    }

    // ── Magnetic field: two fans of arcs (blue/red) on the sides ────────────────────────────────
    // Canonical NORTH frame: coil axis = vertical x=0, z=CZ; centre (0,CY,CZ) from the middle of the core's block.
    // YP(yDeg) rotates by facing.
    private static final int ARC_SEGS = 24;
    private static final float CY = (float) ElectromagnetCoreBlockEntity.FIELD_UP, CZ = (float) ElectromagnetCoreBlockEntity.FIELD_BACK;
    // {half-height, outward reach}: nested arcs; reach < height -> gentle vertical bows, not loops. Sized for the old 7
    // wide cage (max reach 2.9 < its half-width 3.5) and kept as they were: at rest the outer one reaches 0.4 block past
    // the posts of the 5 wide cage.
    private static final float[][] ARCS = {
        {1.4f, 0.8f}, {1.9f, 1.3f}, {2.4f, 1.8f}, {2.9f, 2.3f}, {3.3f, 2.9f}
    };

    // Field scratch: there is one render thread -> buffers are reused, zero allocations in hot loops (output 1:1 the same).
    private static final Vector3f[] PTS = new Vector3f[ARC_SEGS + 1];
    static { for (int i = 0; i <= ARC_SEGS; i++) PTS[i] = new Vector3f(); }
    private static final Matrix4f SCR_INV = new Matrix4f();
    private static final Vector3f SCR_CAM = new Vector3f();
    private static final Vector3f SCR_TAN = new Vector3f(), SCR_TOCAM = new Vector3f(), SCR_SIDE = new Vector3f();
    private static final Vector3f SCR_A0 = new Vector3f(), SCR_B0 = new Vector3f(), SCR_A1 = new Vector3f(), SCR_B1 = new Vector3f();

    /** The cores whose field shows this frame (their renderer ran, so they are in view), with their turn by facing. */
    private static final java.util.Map<ElectromagnetCoreBlockEntity, Float> FIELDS = new java.util.IdentityHashMap<>();

    /**
     * The magnetic field of the cores in view, drawn after the translucent blocks and the particles. Drawn with the block
     * entities, its depth hid the water behind it, since water comes later in the frame. It still writes depth, so the
     * clouds drawn after it stay behind it; and a large translucent surface belongs after the particles under a shader
     * pack too (drawn with the block entities it can spoil the pack's lighting of everything behind it).
     */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || FIELDS.isEmpty()) return;
        net.minecraft.world.phys.Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource bs = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (java.util.Map.Entry<ElectromagnetCoreBlockEntity, Float> e : FIELDS.entrySet()) {
            ElectromagnetCoreBlockEntity be = e.getKey();
            if (be.isRemoved() || be.getLevel() == null) continue;
            net.minecraft.core.BlockPos p = be.getBlockPos();
            ps.pushPose();
            ps.translate(p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z);
            renderField(be, ps, bs, partialTick, e.getValue());
            ps.popPose();
        }
        FIELDS.clear();
        bs.endBatch(ModRenderTypes.magnetField());
    }

    /** Draws the magnetic field: blue fan on the left (−X), red on the right (+X). Arcs and brightness grow with instability. */
    private static void renderField(ElectromagnetCoreBlockEntity be, PoseStack ps, MultiBufferSource buf,
                             float partialTick, float yDeg) {
        if (be.getCoilTier() == 0) return;                              // the coil generates the field: no coil, no field
        float instab = be.getInstability();                             // 0..100 %
        float energy = Math.max(be.getSpinLevel(), instab / 100f);      // 0..1 total field "energy"
        float time = (float) (be.getLevel().getGameTime() % 100000L) + partialTick;
        float pulse = 0.55f + 0.45f * Mth.sin(time * (0.07f + 0.10f * energy)); // "breathing"
        float flowSpeed = 0.15f + 0.30f * energy;                              // speed of the running spark
        float baseAlpha = 0.12f + 0.16f * energy;                             // brighter under load/instability

        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(yDeg));
        Matrix4f mat = ps.last().pose();
        Vector3f cam = mat.invert(SCR_INV).transformPosition(SCR_CAM.set(0, 0, 0)); // camera in local space (scratch)

        VertexConsumer vc = buf.getBuffer(ModRenderTypes.magnetField());
        for (float[] a : ARCS) {                                        // base arcs
            drawArc(vc, mat, cam, -1f, a[0], a[1], time, flowSpeed, baseAlpha, pulse, 0.35f, 0.65f, 1.0f);
            drawArc(vc, mat, cam, +1f, a[0], a[1], time, flowSpeed, baseAlpha, pulse, 1.0f, 0.35f, 0.35f);
        }
        int extra = (int) (instab / 10f);                              // every 10% -> +1 arc outwards (+1 block)
        for (int k = 1; k <= extra; k++) {
            float h = 3.3f + k * 0.45f, b = 2.9f + k * 1.0f;
            drawArc(vc, mat, cam, -1f, h, b, time, flowSpeed, baseAlpha, pulse, 0.35f, 0.65f, 1.0f);
            drawArc(vc, mat, cam, +1f, h, b, time, flowSpeed, baseAlpha, pulse, 1.0f, 0.35f, 0.35f);
        }
        ps.popPose();
    }

    /** One arc = 2 ribbon layers: a wide dim halo + a thin bright core. Points are built in scratch PTS. */
    private static void drawArc(VertexConsumer vc, Matrix4f mat, Vector3f cam, float sign,
                                float h, float b, float time, float flowSpeed, float baseAlpha,
                                float pulse, float cr, float cg, float cb) {
        float bx = sign * b * 1.33f; // control point placed so that the middle of the arc reaches ±b
        for (int i = 0; i <= ARC_SEGS; i++) {
            float t = (float) i / ARC_SEGS;
            cubicInto(PTS[i], t, 0, CY + h, CZ, bx, CY + h * 0.45f, CZ, bx, CY - h * 0.45f, CZ, 0, CY - h, CZ);
        }
        ribbon(vc, mat, cam, 0.14f,  baseAlpha * 0.35f * pulse, time, flowSpeed, cr, cg, cb, false); // halo
        ribbon(vc, mat, cam, 0.045f, baseAlpha * pulse,         time, flowSpeed, cr, cg, cb, true);  // core
    }

    /** Billboard ribbon along scratch PTS: width is offset perpendicular to the view. Zero allocations (scratch). */
    private static void ribbon(VertexConsumer vc, Matrix4f mat, Vector3f cam,
                               float halfW, float alpha, float time, float flowSpeed,
                               float cr, float cg, float cb, boolean core) {
        int R = clampByte(cr * 255f), G = clampByte(cg * 255f), B = clampByte(cb * 255f);
        for (int i = 0; i < ARC_SEGS; i++) {
            Vector3f p0 = PTS[i], p1 = PTS[i + 1];
            SCR_TAN.set(p1).sub(p0);
            if (SCR_TAN.lengthSquared() < 1e-9f) continue;
            SCR_TAN.normalize();
            SCR_TOCAM.set(cam).sub(p0);
            SCR_TAN.cross(SCR_TOCAM, SCR_SIDE);                        // perpendicular to the tangent and the view
            if (SCR_SIDE.lengthSquared() < 1e-9f) continue;
            SCR_SIDE.normalize().mul(halfW);
            float t0 = (float) i / ARC_SEGS;
            float wave = core ? (0.45f + 0.55f * Mth.sin(t0 * 6.2831f - time * flowSpeed)) : 1f; // running spark
            int a = clampByte(alpha * wave * 255f);
            SCR_A0.set(p0).sub(SCR_SIDE); SCR_B0.set(p0).add(SCR_SIDE);
            SCR_A1.set(p1).sub(SCR_SIDE); SCR_B1.set(p1).add(SCR_SIDE);
            vc.addVertex(mat, SCR_A0.x, SCR_A0.y, SCR_A0.z).setColor(R, G, B, a);
            vc.addVertex(mat, SCR_B0.x, SCR_B0.y, SCR_B0.z).setColor(R, G, B, a);
            vc.addVertex(mat, SCR_B1.x, SCR_B1.y, SCR_B1.z).setColor(R, G, B, a);
            vc.addVertex(mat, SCR_A1.x, SCR_A1.y, SCR_A1.z).setColor(R, G, B, a);
        }
    }

    private static void cubicInto(Vector3f out, float t, float x0, float y0, float z0, float x1, float y1, float z1,
                                  float x2, float y2, float z2, float x3, float y3, float z3) {
        float u = 1 - t, w0 = u * u * u, w1 = 3 * u * u * t, w2 = 3 * u * t * t, w3 = t * t * t;
        out.set(w0 * x0 + w1 * x1 + w2 * x2 + w3 * x3,
                w0 * y0 + w1 * y1 + w2 * y2 + w3 * y3,
                w0 * z0 + w1 * z1 + w2 * z2 + w3 * z3);
    }

    private static int clampByte(float v) { return (int) Mth.clamp(v, 0f, 255f); }

    /** The machine and the field's reach at full instability (ten more arcs, out to 12.9 blocks), as the old box. */
    @Override
    public AABB getRenderBoundingBox(ElectromagnetCoreBlockEntity be) {
        if (!be.getBlockState().getValue(ElectromagnetCoreBlock.FORMED)) return super.getRenderBoundingBox(be);
        return new AABB(be.getBlockPos()).inflate(16);
    }
}
