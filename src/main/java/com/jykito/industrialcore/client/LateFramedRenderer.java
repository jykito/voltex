package com.jykito.industrialcore.client;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.api.client.PortFaces;
import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.custom.LateFrameBlock;
import com.jykito.industrialcore.block.custom.LateMachineCoreBlock;
import com.jykito.industrialcore.block.custom.MechanismUpgradeBlock;
import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import com.jykito.industrialcore.block.entity.CryoCoreBlockEntity;
import com.jykito.industrialcore.block.entity.ElectromagnetCoreBlockEntity;
import com.jykito.industrialcore.block.entity.IndustrialMinerCoreBlockEntity;
import com.jykito.industrialcore.block.entity.LateMachineCoreBlockEntity;
import com.jykito.industrialcore.multiblock.BlastFurnacePieces;
import com.jykito.industrialcore.multiblock.CompressorPieces;
import com.jykito.industrialcore.multiblock.CrafterPieces;
import com.jykito.industrialcore.multiblock.CryoPieces;
import com.jykito.industrialcore.multiblock.ElectromagnetPieces;
import com.jykito.industrialcore.multiblock.FluidEnricherPieces;
import com.jykito.industrialcore.multiblock.FurnacePieces;
import com.jykito.industrialcore.multiblock.IndustrialMinerPieces;
import com.jykito.industrialcore.multiblock.LateMachines;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import com.jykito.industrialcore.multiblock.LiquefierPieces;
import com.jykito.industrialcore.multiblock.MaceratorPieces;
import com.jykito.industrialcore.multiblock.MagnetPieces;
import com.jykito.industrialcore.multiblock.MinerPieces;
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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * What changes on a formed late machine drawn piece by piece ({@link LateMultiblockPattern#framed}), drawn by its core;
 * everything that stands still is in the frame blocks' pieces, baked into the chunk. Only for the cores listed in
 * {@link #machines} (every late core of Voltex, and the cores of the cryo chamber, the miner, the industrial miner and
 * the electromagnet, which have block entity types of their own: the renderer is registered for all five, the
 * electromagnet's through {@link ElectromagnetCoreBER}, which adds its field) with FORMED; a core of these types not
 * listed there is skipped.
 * <ul>
 *   <li>The moving light (grille glow, light strips, lamps, the washer's perforated drum, the assembler's glazing,
 *   the enricher's level windows, the rolling mill's hot grilles, the liquefier's heater slits and level window, the
 *   blast furnace's round lamps chasing round its collar, the late magnet's plasma band running round its head),
 *   frame by frame at the mock-up's light tick of 8 a second while the core is LIT, the stopped frame otherwise. The
 *   screen and the status lamps are an animated texture on the core's own piece instead. A group named
 *   {@code stageK} (the cryo chamber's refrigerator towers, one each) runs only while the core is LIT and its stage is
 *   K or deeper ({@link CryoCoreBlockEntity#getStage}, the client's copy), else it shows its stopped frame. A group named
 *   {@code siteK} (the industrial miner's mast lamps, one each) runs only while the core is LIT and its K-th drill site
 *   takes part in mining ({@link IndustrialMinerCoreBlockEntity#activeSites}, the client's copy), else it shows its
 *   stopped frame.</li>
 *   <li>The moving parts (the compressor's ram, the miner's and the industrial miner's augers turning as they step down
 *   into their wells), on the same clock: the quads of the part where it stands in that frame, at rest while the core is
 *   not LIT. A moving part named {@code coilK} (the electromagnet's coils, one per tier) is drawn only while the coil of
 *   tier K is in the core ({@link ElectromagnetCoreBlockEntity#getCoilTier}), on the core's own coil clock
 *   ({@link ElectromagnetCoreBlockEntity#coilTick}): it turns slowly with the coil in and no recipe, at full speed while
 *   LIT, and holds the frame it stopped on.</li>
 *   <li>Where a hidden port stands in a plinth cell: the socket piece of that cell and the port's face on its outer
 *   sides: the face an add-on registered for its block (API, {@link PortFaces}, {@link #portFace}), else the one the
 *   export wrote for its block, else the one of its role ({@link #portOf}); in an add-on's own machine (its live
 *   texture in the port block's namespace) the face its export wrote for the block comes before a registered one. Where a hidden upgrade stands in a bay
 *   cell: the bay piece without its floor and tier lamps, the upgrade's card (its kind's sign) and, under a parallel or
 *   speed card, the three lamps lit by its tier (I the middle one, II the outer two, III all three); every group with
 *   kinds is drawn this way, by the block in the quad's cell. An upgrade of
 *   an add-on's kind (API, {@link com.jykito.industrialcore.api.VoltexUpgradeKinds}) takes the frames the export wrote
 *   for its block; without them its card (a quad of a group named {@code card*}) shows the kind's sign texture and its
 *   lamps (a group named {@code lamp*}) the parallel lamps of its tier ({@link #addonFrames}, {@link #sign}).</li>
 * </ul>
 * Add-on machines plug in through {@link com.jykito.industrialcore.api.client.FramedMachines} ({@link #registerAddon}).
 * The pieces go through their baked quads and the faces through their own quads, both in block render types on the
 * block atlas with the face shading the chunk gives, so they match the pieces next to them; glowing texels at full
 * light. The light of a cell is the brightest of the six around it (a hidden port or upgrade is dark inside).
 * Everything comes from block states and the game time: the server sends nothing per frame.
 * <p>
 * The render box is the block entity's own on Forge 1.20.1 ({@link LateMachineCoreBlockEntity#getRenderBoundingBox()},
 * {@link CryoCoreBlockEntity#getRenderBoundingBox()}, and the same method of the miner's, the industrial miner's and the
 * electromagnet's core), which holds how far each machine reaches from its core.
 * <p>
 * The guide's model view draws the same formed machine from its schema ({@link #renderGuide}): the pieces the chunk holds
 * in the world, then this renderer's own drawing ({@link #drawMoving}) over them, as a working machine at full light.
 */
public class LateFramedRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    private static final Direction[] SIDES = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    /**
     * A machine this renderer draws: its schema, the extra pieces of its frame block by place (from its generated
     * {@code *Pieces} class) and its live data. How far it reaches from the core is in the block entity's render box on
     * Forge 1.20.1.
     */
    public record Machine(LateMultiblockPattern pattern, int[] socketPart, int[] cardPart, ResourceLocation live) {}

    private static Map<Block, Machine> machines;

    /**
     * The machines drawn piece by piece, by core block. A new machine plugs in here with its export: its line in this map,
     * its reach in its core block entity's {@code getRenderBoundingBox()} ({@link LateMachineCoreBlockEntity}, or the
     * machine's own core type), and for the guide's model view only the
     * {@code "model"} field of its schema in the guide generator, naming this core block (screen.GuideStructureModels).
     */
    private static Map<Block, Machine> machines() {
        if (machines == null)
            machines = Map.ofEntries(
                    Map.entry(ModBlocks.MULTIBLOCK_MACERATOR.get(), new Machine(LateMachines.MACERATOR,
                            MaceratorPieces.SOCKET_PART, MaceratorPieces.CARD_PART, live("macerator"))),
                    Map.entry(ModBlocks.MULTIBLOCK_FURNACE.get(), new Machine(LateMachines.FURNACE,
                            FurnacePieces.SOCKET_PART, FurnacePieces.CARD_PART, live("furnace"))),
                    Map.entry(ModBlocks.MULTIBLOCK_COMPRESSOR.get(), new Machine(LateMachines.COMPRESSOR,
                            CompressorPieces.SOCKET_PART, CompressorPieces.CARD_PART, live("compressor"))),
                    Map.entry(ModBlocks.MULTIBLOCK_WASHER.get(), new Machine(LateMachines.WASHER,
                            WasherPieces.SOCKET_PART, WasherPieces.CARD_PART, live("washer"))),
                    Map.entry(ModBlocks.MULTIBLOCK_CRAFTER.get(), new Machine(LateMachines.CRAFTER,
                            CrafterPieces.SOCKET_PART, CrafterPieces.CARD_PART, live("crafter"))),
                    Map.entry(ModBlocks.MULTIBLOCK_FLUID_ENRICHER.get(), new Machine(LateMachines.FLUID_ENRICHER,
                            FluidEnricherPieces.SOCKET_PART, FluidEnricherPieces.CARD_PART, live("fluid_enricher"))),
                    Map.entry(ModBlocks.MULTIBLOCK_ROLLING_MILL.get(), new Machine(LateMachines.ROLLING_MILL,
                            RollingMillPieces.SOCKET_PART, RollingMillPieces.CARD_PART, live("rolling_mill"))),
                    Map.entry(ModBlocks.MULTIBLOCK_LIQUEFIER.get(), new Machine(LateMachines.LIQUEFIER,
                            LiquefierPieces.SOCKET_PART, LiquefierPieces.CARD_PART, live("liquefier"))),
                    Map.entry(ModBlocks.MULTIBLOCK_BLAST_FURNACE.get(), new Machine(LateMachines.BLAST_FURNACE,
                            BlastFurnacePieces.SOCKET_PART, BlastFurnacePieces.CARD_PART, live("blast_furnace"))),
                    Map.entry(ModBlocks.MULTIBLOCK_MAGNET.get(), new Machine(LateMachines.MAGNET,
                            MagnetPieces.SOCKET_PART, MagnetPieces.CARD_PART, live("magnet"))),
                    // the cryo chamber: its own core and block entity type, on the same pipeline; the core in the middle
                    // of the vessel's front, the back row 4 blocks behind, the sides 3 either way, the plinth 1 below,
                    // the towers' caps 3 layers above (its reach in CryoCoreBlockEntity.getRenderBoundingBox)
                    Map.entry(ModBlocks.CRYO_CORE.get(), new Machine(LateMachines.CRYO_CHAMBER,
                            CryoPieces.SOCKET_PART, CryoPieces.CARD_PART, live("cryo"))),
                    // the miner: its own core and block entity type too; the core in the middle of the drill house's front,
                    // the back row 2 blocks behind, the sides 1 either way, the plinth 2 below, the roof's beacons 2 layers and
                    // 3 px above (its reach in MinerCoreBlockEntity.getRenderBoundingBox)
                    Map.entry(ModBlocks.MINER_CORE.get(), new Machine(LateMachines.MINER,
                            MinerPieces.SOCKET_PART, MinerPieces.CARD_PART, live("miner"))),
                    // the industrial miner: its own core and block entity type too; the core at the foot of the front leg,
                    // the back row 4 blocks behind, the sides 2 either way, the plinth 1 below, the mast's beacon 6 layers
                    // and 3 px above (its reach in IndustrialMinerCoreBlockEntity.getRenderBoundingBox)
                    Map.entry(ModBlocks.INDUSTRIAL_MINER_CORE.get(), new Machine(LateMachines.INDUSTRIAL_MINER,
                            IndustrialMinerPieces.SOCKET_PART, IndustrialMinerPieces.CARD_PART, live("industrial_miner"))),
                    // the electromagnet: its own core and block entity type too; the core on the walkway in front of the
                    // podium, the back row 4 blocks behind, the sides 2 either way, the plinth 1 below, the lid 5 layers
                    // above (its field reaches further: ElectromagnetCoreBlockEntity.getRenderBoundingBox covers both)
                    Map.entry(ModBlocks.ELECTROMAGNET_CORE.get(), new Machine(LateMachines.ELECTROMAGNET,
                            ElectromagnetPieces.SOCKET_PART, ElectromagnetPieces.CARD_PART, live("electromagnet"))));
        return machines;
    }

    /** Add-on machines drawn here (API, {@link com.jykito.industrialcore.api.client.FramedMachines}), by core block. */
    private static final Map<Block, Machine> ADDON_MACHINES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Draws an add-on's machine here (API): its core block, a {@link LateMachineCoreBlock} with FACING, FORMED and LIT, its
     * framed pattern, its pieces and its live data. Voltex's own machines cannot be replaced.
     *
     * @throws IllegalArgumentException for a core of Voltex's own machines
     */
    public static void registerAddon(Block core, Machine machine) {
        if (machines().containsKey(core)) throw new IllegalArgumentException("a Voltex machine's core: " + core);
        ADDON_MACHINES.put(core, machine);
    }

    private static Machine machineOf(BlockState state) {
        return machineOf(state.getBlock());
    }

    private static Machine machineOf(Block core) {
        Machine m = machines().get(core);
        return m != null ? m : ADDON_MACHINES.get(core);
    }

    /** Whether {@code core} is the core of a machine drawn piece by piece here (the guide asks this of a schema's model). */
    public static boolean draws(Block core) {
        return machineOf(core) != null;
    }

    private static ResourceLocation live(String machine) {
        return new ResourceLocation(IndustrialCore.MODID, "live/" + machine + ".json");
    }

    /**
     * What the drawing reads about the cells of the machine around its core: the block in a place (as numbered by
     * {@link LateMultiblockPattern#place}), the light there and the shade of a face in that direction.
     */
    private interface Cells {
        BlockState at(int place);
        int light(int place);
        float shade(Direction face);
    }

    /** The cells of a machine in the world: their blocks read once a frame, each light worked out when first needed. */
    private static final class WorldCells implements Cells {
        private final Level level;
        private final BlockPos[] pos;
        private final BlockState[] at;
        private final int[] lights;

        WorldCells(Level level, BlockPos core, Direction facing, LateMultiblockPattern pattern) {
            this.level = level;
            int places = pattern.places();
            pos = new BlockPos[places];
            at = new BlockState[places];
            lights = new int[places];
            for (int p = 0; p < places; p++) {
                pos[p] = pattern.toWorld(core, facing, p);
                at[p] = level.getBlockState(pos[p]);
                lights[p] = -1;
            }
        }

        @Override public BlockState at(int place) { return at[place]; }

        @Override public int light(int place) {
            if (lights[place] < 0) lights[place] = lightAround(level, pos[place]);
            return lights[place];
        }

        @Override public float shade(Direction face) { return level.getShade(face, true); }
    }

    /**
     * The cells of a machine in the guide: the blocks the world would hold once it formed, everything at full light, the
     * faces shaded as the overworld shades a chunk (no level is needed).
     */
    private record GuideCells(BlockState[] at) implements Cells {
        @Override public BlockState at(int place) { return at[place]; }
        @Override public int light(int place) { return LightTexture.FULL_BRIGHT; }
        @Override public float shade(Direction face) {
            return switch (face) {
                case DOWN -> 0.5f;
                case UP -> 1f;
                case NORTH, SOUTH -> 0.8f;
                case WEST, EAST -> 0.6f;
            };
        }
    }

    public LateFramedRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(T be, float partialTick, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        Level level = be.getLevel();
        Machine machine = machineOf(state);
        if (level == null || machine == null || !state.getValue(LateMachineCoreBlock.FORMED)) return;
        FramedLive.Data live = FramedLive.get(machine.live());
        if (live == null) return;
        Direction facing = state.getValue(LateMachineCoreBlock.FACING);
        int tick = Mth.floor((level.getGameTime() + partialTick) / 2.5);
        boolean lit = state.getValue(LateMachineCoreBlock.LIT);
        int coilTick = be instanceof ElectromagnetCoreBlockEntity mag ? mag.coilTick(tick) : tick;
        drawMoving(machine, live, facing, lit, stageOf(be), sitesOf(be), coilOf(be), coilTick, tick, ps, buffers,
                new WorldCells(level, be.getBlockPos(), facing, machine.pattern()));
    }

    /** The coil in the machine, for its coilK groups: the electromagnet's coil tier (0 without one), 0 for any other. */
    private static int coilOf(BlockEntity be) {
        return be instanceof ElectromagnetCoreBlockEntity mag ? mag.getCoilTier() : 0;
    }

    /** The coil tier a group draws: K of a group named {@code coilK}, -1 for any other group (drawn always). */
    private static int coilGate(String group) {
        if (!group.startsWith("coil")) return -1;
        try { return Integer.parseInt(group.substring(4)); } catch (NumberFormatException e) { return -1; }
    }

    /** The coil the guide's model view shows in the electromagnet: copper, as it always did. */
    private static final int GUIDE_COIL = 1;

    /** How deep the machine works, for its stageK groups: the cryo chamber's stage, any other machine all of them. */
    private static int stageOf(BlockEntity be) {
        return be instanceof CryoCoreBlockEntity cryo ? cryo.getStage() : Integer.MAX_VALUE;
    }

    /** The stage a group's light waits for: K of a group named {@code stageK}, 0 for any other group. */
    private static int stageGate(String group) {
        if (!group.startsWith("stage")) return 0;
        try { return Integer.parseInt(group.substring(5)); } catch (NumberFormatException e) { return 0; }
    }

    /** Every drill site at once: what the siteK groups of a machine without sites, and of the guide's view, run with. */
    private static final int ALL_SITES = ~0;

    /**
     * The drill sites that take part in mining, for the siteK groups: the industrial miner's (bit K for its K-th site),
     * any other machine all of them.
     */
    private static int sitesOf(BlockEntity be) {
        return be instanceof IndustrialMinerCoreBlockEntity miner ? miner.activeSites() : ALL_SITES;
    }

    /** Whether a group's light runs with these sites: a group named {@code siteK} only with site K, any other group always. */
    private static boolean siteOpen(String group, int sites) {
        if (!group.startsWith("site")) return true;
        try {
            int k = Integer.parseInt(group.substring(4));
            return k >= 0 && k < 32 && (sites & (1 << k)) != 0;
        } catch (NumberFormatException e) { return true; }
    }

    /**
     * The formed machine of {@code core} for the guide's model view, with the pose at the core block of the guide's schema:
     * as the world shows it once formed and working, facing north like the schema's rows (the face first), at full light.
     * <ul>
     *   <li>Every structure cell's piece of the frame block and the core's own piece with its working face, which the
     *   chunk holds in the world; a port in the schema shows as the blank casing piece of its cell (the guide shows no
     *   ports on the model).</li>
     *   <li>An upgrade block the schema puts into a bay slot stands hidden as in the world, so its card and tier lamps show
     *   ({@link #drawMoving}); a slot the schema leaves as casing shows the empty slot of its piece.</li>
     *   <li>The moving light and the moving parts of a working machine, on {@code tick}: the light clock, 8 a second;
     *   the cryo chamber's towers all lit, as at its deepest stage, the industrial miner's mast lamps all answering,
     *   as with four sites, and the copper coil turning in the electromagnet.</li>
     * </ul>
     * The pieces go in the block render types with the chunk's face shading baked in, as in the world, so the guide's
     * item lighting (Lighting.setupFor3DItems or setupForFlatItems) does not touch them; glowing texels are at full light.
     *
     * @param schema the block the guide's schema puts at a position relative to the core
     * @return false if {@code core} is not a machine drawn here
     */
    public static boolean renderGuide(Block core, Function<BlockPos, BlockState> schema, int tick, PoseStack ps, MultiBufferSource buffers) {
        Machine machine = machineOf(core);
        if (machine == null) return false;
        LateMultiblockPattern pattern = machine.pattern();
        LateFrameBlock frame = (LateFrameBlock) pattern.frame();
        Direction facing = Direction.NORTH;
        BlockState[] at = new BlockState[pattern.places()];
        for (int p = 0; p < at.length; p++) {
            BlockState s = schema.apply(pattern.toWorld(BlockPos.ZERO, facing, p));
            boolean upgrade = s.getBlock() instanceof MechanismUpgradeBlock;
            at[p] = switch (pattern.cellAt(p)) {
                case ANY -> Blocks.AIR.defaultBlockState();
                case CORE -> core.defaultBlockState().setValue(LateMachineCoreBlock.FACING, facing)
                        .setValue(LateMachineCoreBlock.FORMED, true).setValue(LateMachineCoreBlock.LIT, true);
                // the cells whose casing (or fixed block) turns into the frame
                case CASING, SOCKET, BAY, BAY_PARALLEL, BAY_SPEED, BAY_NO_PAUSE, BAY_KIND, BAY_ANY, FIXED ->
                        upgrade ? s.setValue(MechanismUpgradeBlock.HIDDEN, true) : frame.placed(p, facing);
                // glass and mechanism cells keep their blocks in the world; no framed machine has them, so the guide
                // leaves them out
                default -> upgrade ? s.setValue(MechanismUpgradeBlock.HIDDEN, true) : s;
            };
        }
        Cells cells = new GuideCells(at);
        // what the chunk holds in the world: the frame pieces and the core's piece (the hidden upgrades draw nothing there)
        VertexConsumer solid = buffers.getBuffer(RenderType.solid());
        for (int p = 0; p < at.length; p++) {
            if (!at[p].is(frame) && !at[p].is(core)) continue;
            BlockPos rel = pattern.toWorld(BlockPos.ZERO, facing, p);
            ps.pushPose();
            ps.translate(rel.getX(), rel.getY(), rel.getZ());
            piece(ps, solid, cells, at[p], cells.light(p));
            ps.popPose();
        }
        FramedLive.Data live = FramedLive.get(machine.live());
        if (live != null) drawMoving(machine, live, facing, true, Integer.MAX_VALUE, ALL_SITES, GUIDE_COIL, tick, tick, ps, buffers, cells);
        return true;
    }

    /**
     * What the core draws itself (see the class doc), with the pose at the core block: the pieces under hidden ports and
     * upgrades, then the moving light and parts, working if {@code lit}, on {@code tick}, the light clock of 8 a second;
     * a {@code stageK} group only if {@code stage} is K or more, a {@code siteK} group only if bit K of {@code sites} is
     * set, a {@code coilK} group only if {@code coil} is K, on {@code coilTick}, whether lit or not. The world and the
     * guide share it.
     */
    private static void drawMoving(Machine machine, FramedLive.Data live, Direction facing, boolean lit, int stage, int sites,
                                   int coil, int coilTick, int tick, PoseStack ps, MultiBufferSource buffers, Cells cells) {
        LateMultiblockPattern pattern = machine.pattern();
        int places = pattern.places();

        // the pieces under hidden ports and upgrades first: their buffer is closed when the next one is taken
        LateFrameBlock frame = (LateFrameBlock) pattern.frame();
        VertexConsumer solid = null;
        for (int p = 0; p < places; p++) {
            BlockState s = cells.at(p);
            int part = -1;
            if (machine.socketPart()[p] >= 0 && hiddenPort(s)) part = machine.socketPart()[p];
            else if (machine.cardPart()[p] >= 0 && hiddenUpgrade(s)) part = machine.cardPart()[p];
            if (part < 0) continue;
            if (solid == null) solid = buffers.getBuffer(RenderType.solid());
            BlockPos rel = pattern.toWorld(BlockPos.ZERO, facing, p);
            ps.pushPose();
            ps.translate(rel.getX(), rel.getY(), rel.getZ());
            piece(ps, solid, cells, frame.placed(part, facing), cells.light(p));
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
                // an electromagnet coil is drawn only while its tier is in the core, on the core's coil clock (it holds
                // where it stopped, so it never shows the stopped frame)
                int coilTier = coilGate(e.getKey());
                if (coilTier >= 0 && coilTier != coil) continue;
                // a stage-gated group (the cryo chamber's towers) runs from its stage on, a site-gated one (the industrial
                // miner's mast lamps) while its site takes part, else either stands at its stopped frame
                boolean run = lit && stage >= stageGate(e.getKey()) && siteOpen(e.getKey(), sites);
                int f = coilTier >= 0 ? Math.floorMod(coilTick, g.period()) : run ? Math.floorMod(tick, g.period()) : g.period();
                int[] fr = g.frames().get(Math.min(f, g.frames().size() - 1));
                if (g.steps().length > 0) {
                    // a moving part: only the quads of where it stands in this frame
                    for (int i : g.sets().get(g.steps()[Math.min(f, g.steps().length - 1)])) {
                        FramedLive.Quad q = g.quads().get(i);
                        draw(vc, pose, sprite, live, q, fr, cells, facing, cells.light(q.cell()));
                    }
                    continue;
                }
                for (FramedLive.Quad q : g.quads()) draw(vc, pose, sprite, live, q, fr, cells, facing, cells.light(q.cell()));
                continue;
            }
            for (FramedLive.Quad q : g.quads()) {
                BlockState s = cells.at(q.cell());
                List<int[]> kf = null;
                if (s.getBlock() instanceof MechanismUpgradeBlock up && hiddenUpgrade(s)) {
                    if (up.kind() != null) kf = g.kinds().getOrDefault(idOf(s), g.kinds().get(cardOf(up)));
                    else {
                        // an add-on's kind: the frames of its own block if the export has them; else a card shows the
                        // kind's sign, the tier lamps light by its tier
                        kf = addonFrames(e.getKey(), g, s, up);
                        if (kf == null && e.getKey().startsWith("card")) {
                            sign(vc, pose, q, up.upgradeKind(), cells, facing);
                            continue;
                        }
                    }
                }
                else if (s.getBlock() instanceof MultiblockPortBlock port && hiddenPort(s)) {
                    ResourceLocation id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
                    List<int[]> own = g.kinds().get(id.getPath());
                    kf = own != null ? own : g.kinds().get(portOf(port));
                    // a face an add-on registered for its port block (API) goes in place of that one, on the same quads;
                    // the add-on's own machines keep the face their export drew for that port (same namespace as the
                    // live texture), so registering for Voltex's machines does not change how they look
                    boolean exported = own != null && id.getNamespace().equals(live.texture().getNamespace());
                    PortFaces.Face face = kf == null || kf.isEmpty() || exported ? null : PortFaces.get(id);
                    if (face != null) {
                        portFace(vc, pose, q, face, cells, facing);
                        continue;
                    }
                }
                if (kf == null || kf.isEmpty()) continue;
                // a kind keeps its own cycle: its working frames, then the stopped one; a single frame stands still
                int per = kf.size() - 1, k = per == 0 ? 0 : lit ? Math.floorMod(tick, per) : per;
                draw(vc, pose, sprite, live, q, kf.get(k), cells, facing, cells.light(q.cell()));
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

    /**
     * The frames of an upgrade of an add-on's kind in a group: those the export wrote for its block (by full id, then by
     * path, as Voltex's own blocks are named); else, in a group named {@code lamp*}, the parallel lamps of its tier (I to
     * III, a higher tier as III). Null if there are none: a {@code card*} group then shows the kind's sign.
     */
    private static List<int[]> addonFrames(String group, FramedLive.Group g, BlockState s, MechanismUpgradeBlock up) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        List<int[]> kf = g.kinds().get(id.toString());
        if (kf == null) kf = g.kinds().get(id.getPath());
        if (kf == null && group.startsWith("lamp")) kf = g.kinds().get("mechanism_parallel_" + Math.max(1, Math.min(3, up.tier())));
        return kf;
    }

    /**
     * The sign of an add-on's kind on a card quad: its sign texture stretched over the quad in the cell's light, the glow
     * texture over it at full light if the kind has one. Both are on the block atlas, drawn into the cutout buffer of the
     * live quads.
     */
    private static void sign(VertexConsumer vc, PoseStack.Pose pose, FramedLive.Quad q, com.jykito.industrialcore.api.UpgradeKind kind,
                             Cells cells, Direction facing) {
        Function<ResourceLocation, TextureAtlasSprite> atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        signQuad(vc, pose, atlas.apply(kind.sign()), q, cells.shade(turned(q.dir(), facing)), cells.light(q.cell()));
        if (kind.glow() != null) signQuad(vc, pose, atlas.apply(kind.glow()), q, 1f, LightTexture.FULL_BRIGHT);
    }

    private static void signQuad(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, FramedLive.Quad q, float shade, int light) {
        float[] p = q.p();
        Direction n = q.dir();
        vertex(vc, pose, p, 0, sprite.getU0(), sprite.getV0(), shade, light, n);
        vertex(vc, pose, p, 1, sprite.getU0(), sprite.getV1(), shade, light, n);
        vertex(vc, pose, p, 2, sprite.getU1(), sprite.getV1(), shade, light, n);
        vertex(vc, pose, p, 3, sprite.getU1(), sprite.getV0(), shade, light, n);
    }

    /** The texels of a port's 16 x 16 texture left out round a 14 x 14 socket face (the socket's frame stands there). */
    private static final float PORT_INSET = 1f;

    /**
     * The face an add-on registered for its port block ({@link PortFaces}) on a socket quad, where the export's face would
     * be: the texture's inner 14 x 14 texels on the quad's texels of the 14 x 14 tile, in the cell's light with the face
     * shade; the glow texture over it at full light if there is one. One look, as the built-in port faces have: it stands
     * still whether the machine works or not. Both are on the block atlas, drawn into the cutout buffer of the live quads.
     */
    private static void portFace(VertexConsumer vc, PoseStack.Pose pose, FramedLive.Quad q, PortFaces.Face face, Cells cells,
                                 Direction facing) {
        Function<ResourceLocation, TextureAtlasSprite> atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        portFaceQuad(vc, pose, atlas.apply(face.texture()), q, cells.shade(turned(q.dir(), facing)), cells.light(q.cell()));
        if (face.glow() != null) portFaceQuad(vc, pose, atlas.apply(face.glow()), q, 1f, LightTexture.FULL_BRIGHT);
    }

    private static void portFaceQuad(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, FramedLive.Quad q,
                                     float shade, int light) {
        // TextureAtlasSprite.getU/getV take sixteenths on 1.20.1 (fractions on 1.21.1)
        float u0 = sprite.getU(PORT_INSET + q.u0()), u1 = sprite.getU(PORT_INSET + q.u1());
        float v0 = sprite.getV(PORT_INSET + q.v0()), v1 = sprite.getV(PORT_INSET + q.v1());
        float[] p = q.p();
        Direction n = q.dir();
        vertex(vc, pose, p, 0, u0, v0, shade, light, n);
        vertex(vc, pose, p, 1, u0, v1, shade, light, n);
        vertex(vc, pose, p, 2, u1, v1, shade, light, n);
        vertex(vc, pose, p, 3, u1, v0, shade, light, n);
    }

    /** The card of an upgrade block of a built-in kind the export has no card for (an add-on's): the card of its kind. */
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
    private static void piece(PoseStack ps, VertexConsumer vc, Cells cells, BlockState s, int light) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
        RandomSource rand = RandomSource.create();
        for (Direction side : SIDES) {
            rand.setSeed(42L);
            for (BakedQuad q : model.getQuads(s, side, rand, ModelData.EMPTY, null)) {
                float shade = q.isShade() ? cells.shade(q.getDirection()) : 1f;
                // Forge's putBulkData keeps the light baked into a quad (forge_data) where it is brighter
                vc.putBulkData(ps.last(), q, shade, shade, shade, light, OverlayTexture.NO_OVERLAY);
            }
        }
    }

    /** A live quad: its base tile in the cell's light and its glow tile at full light, whichever the frame has. */
    private static void draw(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sprite, FramedLive.Data live,
                             FramedLive.Quad q, int[] frame, Cells cells, Direction facing, int light) {
        if (frame[0] >= 0) quad(vc, pose, sprite, live, q, frame[0], frame[1], cells.shade(turned(q.dir(), facing)), light);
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
    public boolean shouldRenderOffScreen(T be) {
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
}
