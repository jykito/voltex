package com.jykito.industrialcore.client;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.custom.LateFrameBlock;
import com.jykito.industrialcore.block.custom.LateMachineCoreBlock;
import com.jykito.industrialcore.block.custom.MechanismUpgradeBlock;
import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import com.jykito.industrialcore.block.entity.LateMachineCoreBlockEntity;
import com.jykito.industrialcore.multiblock.BlastFurnacePieces;
import com.jykito.industrialcore.multiblock.CompressorPieces;
import com.jykito.industrialcore.multiblock.CrafterPieces;
import com.jykito.industrialcore.multiblock.FluidEnricherPieces;
import com.jykito.industrialcore.multiblock.FurnacePieces;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.LiquefierPieces;
import com.jykito.industrialcore.multiblock.MaceratorPieces;
import com.jykito.industrialcore.multiblock.MagnetPieces;
import com.jykito.industrialcore.multiblock.RollingMillPieces;
import com.jykito.industrialcore.multiblock.WasherPieces;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;
import java.util.Map;

/**
 * What changes on a formed late machine drawn piece by piece ({@link LateMultiblockPattern#framed}), drawn by its core;
 * everything that stands still is in the frame blocks' pieces, baked into the chunk. Only for the cores listed in
 * {@link #machineOf} (every late core of Voltex) with FORMED; a core of this type not listed there is skipped.
 * <ul>
 *   <li>The moving light (grille glow, light strips, lamps, the washer's perforated drum, the assembler's glazing,
 *   the enricher's level windows, the rolling mill's hot grilles, the liquefier's heater slits and level window, the
 *   blast furnace's round lamps chasing round its collar, the late magnet's plasma band running round its head),
 *   frame by frame at the mock-up's light tick of 8 a second while the core is LIT, the stopped frame otherwise. The
 *   screen and the status lamps are an animated texture on the core's own piece instead.</li>
 *   <li>The moving parts (the compressor's ram), on the same clock: the quads of the part where it stands in that frame,
 *   at rest while the core is not LIT.</li>
 *   <li>Where a hidden port stands in a plinth cell: the socket piece of that cell and the port's face on its outer
 *   sides. Where a hidden upgrade stands in a bay cell: the bay piece without its floor and tier lamps, the upgrade's
 *   card (its kind's sign) and, under a parallel or speed card, the three lamps lit by its tier (I the middle one, II the
 *   outer two, III all three); every group with kinds is drawn this way, by the block in the quad's cell.</li>
 * </ul>
 * The pieces go through their baked quads and the faces through their own quads, both in block render types on the
 * block atlas with the face shading the chunk gives, so they match the pieces next to them; glowing texels at full
 * light. The light of a cell is the brightest of the six around it (a hidden port or upgrade is dark inside).
 * Everything comes from block states and the game time: the server sends nothing per frame.
 */
public class LateFramedRenderer implements BlockEntityRenderer<LateMachineCoreBlockEntity> {

    private static final Direction[] SIDES = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    /**
     * A machine this renderer draws: its schema, the extra pieces of its frame block by place (from its generated
     * {@code *Pieces} class), its live data, and how far it reaches from the core sideways and up or down (in blocks,
     * the same for every facing).
     */
    public record Machine(LateMultiblockPattern pattern, int[] socketPart, int[] cardPart, ResourceLocation live, int reachH, int reachV) {}

    private static Map<Block, Machine> machines;

    /** The machines drawn piece by piece, by core block; a new one is added here with its export. */
    private static Machine machineOf(BlockState state) {
        if (machines == null)
            machines = Map.of(
                    ModBlocks.MULTIBLOCK_MACERATOR.get(), new Machine(LateMachines.MACERATOR,
                            MaceratorPieces.SOCKET_PART, MaceratorPieces.CARD_PART, live("macerator"), 3, 4),
                    ModBlocks.MULTIBLOCK_FURNACE.get(), new Machine(LateMachines.FURNACE,
                            FurnacePieces.SOCKET_PART, FurnacePieces.CARD_PART, live("furnace"), 3, 5),
                    ModBlocks.MULTIBLOCK_COMPRESSOR.get(), new Machine(LateMachines.COMPRESSOR,
                            CompressorPieces.SOCKET_PART, CompressorPieces.CARD_PART, live("compressor"), 5, 5),
                    ModBlocks.MULTIBLOCK_WASHER.get(), new Machine(LateMachines.WASHER,
                            WasherPieces.SOCKET_PART, WasherPieces.CARD_PART, live("washer"), 5, 3),
                    ModBlocks.MULTIBLOCK_CRAFTER.get(), new Machine(LateMachines.CRAFTER,
                            CrafterPieces.SOCKET_PART, CrafterPieces.CARD_PART, live("crafter"), 4, 3),
                    ModBlocks.MULTIBLOCK_FLUID_ENRICHER.get(), new Machine(LateMachines.FLUID_ENRICHER,
                            FluidEnricherPieces.SOCKET_PART, FluidEnricherPieces.CARD_PART, live("fluid_enricher"), 5, 4),
                    ModBlocks.MULTIBLOCK_ROLLING_MILL.get(), new Machine(LateMachines.ROLLING_MILL,
                            RollingMillPieces.SOCKET_PART, RollingMillPieces.CARD_PART, live("rolling_mill"), 4, 4),
                    ModBlocks.MULTIBLOCK_LIQUEFIER.get(), new Machine(LateMachines.LIQUEFIER,
                            LiquefierPieces.SOCKET_PART, LiquefierPieces.CARD_PART, live("liquefier"), 5, 4),
                    ModBlocks.MULTIBLOCK_BLAST_FURNACE.get(), new Machine(LateMachines.BLAST_FURNACE,
                            BlastFurnacePieces.SOCKET_PART, BlastFurnacePieces.CARD_PART, live("blast_furnace"), 4, 5),
                    ModBlocks.MULTIBLOCK_MAGNET.get(), new Machine(LateMachines.MAGNET,
                            MagnetPieces.SOCKET_PART, MagnetPieces.CARD_PART, live("magnet"), 5, 8));
        return machines.get(state.getBlock());
    }

    private static ResourceLocation live(String machine) {
        return ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "live/" + machine + ".json");
    }

    public LateFramedRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(LateMachineCoreBlockEntity be, float partialTick, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        Level level = be.getLevel();
        Machine machine = machineOf(state);
        if (level == null || machine == null || !state.getValue(LateMachineCoreBlock.FORMED)) return;
        FramedLive.Data live = FramedLive.get(machine.live());
        if (live == null) return;
        LateMultiblockPattern pattern = machine.pattern();
        Direction facing = state.getValue(LateMachineCoreBlock.FACING);
        boolean lit = state.getValue(LateMachineCoreBlock.LIT);
        BlockPos core = be.getBlockPos();
        int tick = Mth.floor((level.getGameTime() + partialTick) / 2.5);

        int places = pattern.places();
        BlockPos[] pos = new BlockPos[places];
        BlockState[] at = new BlockState[places];
        int[] lights = new int[places];
        for (int p = 0; p < places; p++) {
            pos[p] = pattern.toWorld(core, facing, p);
            at[p] = level.getBlockState(pos[p]);
            lights[p] = -1;
        }

        // the pieces under hidden ports and upgrades first: their buffer is closed when the next one is taken
        LateFrameBlock frame = (LateFrameBlock) pattern.frame();
        VertexConsumer solid = null;
        for (int p = 0; p < places; p++) {
            int part = -1;
            if (machine.socketPart()[p] >= 0 && hiddenPort(at[p])) part = machine.socketPart()[p];
            else if (machine.cardPart()[p] >= 0 && hiddenUpgrade(at[p])) part = machine.cardPart()[p];
            if (part < 0) continue;
            if (solid == null) solid = buffers.getBuffer(RenderType.solid());
            BlockPos rel = pos[p].subtract(core);
            ps.pushPose();
            ps.translate(rel.getX(), rel.getY(), rel.getZ());
            piece(ps, solid, level, frame.placed(part, facing), light(level, pos, lights, p));
            ps.popPose();
        }

        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(live.texture());
        VertexConsumer vc = buffers.getBuffer(RenderType.cutout());
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(turn(facing)));
        ps.translate(-0.5, 0, -0.5);
        PoseStack.Pose pose = ps.last();
        for (Map.Entry<String, FramedLive.Group> e : live.groups().entrySet()) {
            FramedLive.Group g = e.getValue();
            if (!g.frames().isEmpty()) {
                int f = lit ? Math.floorMod(tick, g.period()) : g.period();
                int[] fr = g.frames().get(Math.min(f, g.frames().size() - 1));
                if (g.steps().length > 0) {
                    // a moving part: only the quads of where it stands in this frame
                    for (int i : g.sets().get(g.steps()[Math.min(f, g.steps().length - 1)])) {
                        FramedLive.Quad q = g.quads().get(i);
                        draw(vc, pose, sprite, live, q, fr, level, facing, light(level, pos, lights, q.cell()));
                    }
                    continue;
                }
                for (FramedLive.Quad q : g.quads()) draw(vc, pose, sprite, live, q, fr, level, facing, light(level, pos, lights, q.cell()));
                continue;
            }
            for (FramedLive.Quad q : g.quads()) {
                BlockState s = at[q.cell()];
                List<int[]> kf = null;
                if (s.getBlock() instanceof MechanismUpgradeBlock up && hiddenUpgrade(s)) kf = g.kinds().getOrDefault(idOf(s), g.kinds().get(cardOf(up)));
                else if (s.getBlock() instanceof MultiblockPortBlock port && hiddenPort(s)) kf = g.kinds().getOrDefault(idOf(s), g.kinds().get(portOf(port)));
                if (kf == null || kf.isEmpty()) continue;
                // a kind keeps its own cycle: its working frames, then the stopped one; a single frame stands still
                int per = kf.size() - 1, k = per == 0 ? 0 : lit ? Math.floorMod(tick, per) : per;
                draw(vc, pose, sprite, live, q, kf.get(k), level, facing, light(level, pos, lights, q.cell()));
            }
        }
        ps.popPose();
    }

    private static boolean hiddenPort(BlockState s) {
        return s.getBlock() instanceof MultiblockPortBlock && s.getValue(MultiblockPortBlock.CONCEALED);
    }

    private static boolean hiddenUpgrade(BlockState s) {
        return s.getBlock() instanceof MechanismUpgradeBlock && s.getValue(MechanismUpgradeBlock.HIDDEN);
    }

    private static String idOf(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    /** The card of an upgrade block the export has no card for (an add-on's): the card of its kind. */
    private static String cardOf(MechanismUpgradeBlock up) {
        return switch (up.kind()) {
            case PARALLEL -> "mechanism_parallel_" + Math.max(1, Math.min(3, up.tier()));
            case SPEED -> "mechanism_speed_" + Math.max(1, Math.min(3, up.tier()));
            case NO_PAUSE -> "mechanism_no_pause";
        };
    }

    /** The face of a port block the export has no face for (an add-on's): the face of its kind. */
    private static String portOf(MultiblockPortBlock port) {
        return switch (port.kind()) {
            case INPUT -> "multiblock_input_port";
            case OUTPUT -> "multiblock_output_port";
            case ENERGY -> "multiblock_energy_port";
            case HEAT -> "multiblock_heat_port";
        };
    }

    private static int light(Level level, BlockPos[] pos, int[] lights, int p) {
        if (lights[p] < 0) lights[p] = lightAround(level, pos[p]);
        return lights[p];
    }

    /** The brightest of the six cells around, sky and block light apart: a block may stand against any side. */
    static int lightAround(BlockAndTintGetter level, BlockPos at) {
        int sky = 0, block = 0;
        for (Direction d : Direction.values()) {
            int l = LevelRenderer.getLightColor(level, at.relative(d));
            sky = Math.max(sky, LightTexture.sky(l));
            block = Math.max(block, LightTexture.block(l));
        }
        return LightTexture.pack(block, sky);
    }

    /** A frame piece through its baked quads, shaded by face as the chunk shades it (glowing quads keep their light). */
    private static void piece(PoseStack ps, VertexConsumer vc, Level level, BlockState s, int light) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
        RandomSource rand = RandomSource.create();
        for (Direction side : SIDES) {
            rand.setSeed(42L);
            for (BakedQuad q : model.getQuads(s, side, rand, ModelData.EMPTY, null)) {
                float shade = q.isShade() ? level.getShade(q.getDirection(), true) : 1f;
                vc.putBulkData(ps.last(), q, shade, shade, shade, 1f, light, OverlayTexture.NO_OVERLAY);
            }
        }
    }

    /** A live quad: its base tile in the cell's light and its glow tile at full light, whichever the frame has. */
    private static void draw(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, FramedLive.Data live,
                             FramedLive.Quad q, int[] frame, Level level, Direction facing, int light) {
        if (frame[0] >= 0) quad(vc, pose, sprite, live, q, frame[0], frame[1], level.getShade(turned(q.dir(), facing), true), light);
        if (frame[2] >= 0) quad(vc, pose, sprite, live, q, frame[2], frame[3], 1f, LightTexture.FULL_BRIGHT);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, FramedLive.Data live,
                             FramedLive.Quad q, int ox, int oy, float shade, int light) {
        float u0 = sprite.getU((ox + q.u0()) / live.atlasW()), u1 = sprite.getU((ox + q.u1()) / live.atlasW());
        float v0 = sprite.getV((oy + q.v0()) / live.atlasH()), v1 = sprite.getV((oy + q.v1()) / live.atlasH());
        float[] p = q.p();
        Direction n = q.dir();
        vertex(vc, pose, p, 0, u0, v0, shade, light, n);
        vertex(vc, pose, p, 1, u0, v1, shade, light, n);
        vertex(vc, pose, p, 2, u1, v1, shade, light, n);
        vertex(vc, pose, p, 3, u1, v0, shade, light, n);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float[] p, int i, float u, float v, float shade, int light, Direction n) {
        vc.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(shade, shade, shade, 1f).setUv(u, v).setLight(light)
                .setNormal(pose, n.getStepX(), n.getStepY(), n.getStepZ());
    }

    /** A direction of the model (made facing south) in a machine facing {@code facing}. */
    private static Direction turned(Direction d, Direction facing) {
        return d.getAxis() == Direction.Axis.Y ? d : Direction.from2DDataValue(d.get2DDataValue() + facing.get2DDataValue());
    }

    /** The turn from south to a facing about the vertical axis, as the blockstates turn the pieces. */
    private static float turn(Direction d) {
        return switch (d) {
            case EAST -> 90f;
            case NORTH -> 180f;
            case WEST -> 270f;
            default -> 0f;
        };
    }

    /** The whole machine may be on screen while the core's own section is not. */
    @Override
    public boolean shouldRenderOffScreen(LateMachineCoreBlockEntity be) {
        return machineOf(be.getBlockState()) != null;
    }

    /**
     * The moving light and the hidden ports and upgrades exist only here (the pieces leave their faces out), so the
     * renderer reaches as far as the machine is seen.
     */
    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public AABB getRenderBoundingBox(LateMachineCoreBlockEntity be) {
        BlockPos p = be.getBlockPos();
        Machine machine = machineOf(be.getBlockState());
        return machine != null ? new AABB(p).inflate(machine.reachH(), machine.reachV(), machine.reachH()) : new AABB(p);
    }
}
