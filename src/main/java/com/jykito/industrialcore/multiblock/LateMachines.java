package com.jykito.industrialcore.multiblock;

/**
 * Late multiblock shapes. The source is the author's builds, captured with the structure wand.
 * Layers bottom to top, rows from the face inwards, symbols left to right (see {@link LateMultiblockPattern}).
 */
public final class LateMachines {

    private LateMachines() {}

    /**
     * Industrial macerator "Tower 4" 3x3x5: all 45 cells solid. Ports go into the eight outer plinth
     * cells (P) on any side, the buried centre of the plinth is casing; a column of three bay slots on the left side
     * (seen from the front), fixed by kind: parallel on top (p), speed in the middle (s), no pause at the bottom (n).
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_crusher.js): the casing turns into {@code multiblock_macerator_frame}.
     */
    public static final LateMultiblockPattern MACERATOR = new LateMultiblockPattern(1,
            new String[]{"PPP", "PCP", "PPP"},
            new String[]{"CKC", "CCn", "CCC"},
            new String[]{"CCC", "CCs", "CCC"},
            new String[]{"CCC", "CCp", "CCC"},
            new String[]{"CCC", "CCC", "CCC"})
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_MACERATOR_FRAME.get());

    /**
     * Industrial furnace «Two chambers» 7x3x6: two round chambers either side of a narrow middle block with the core at
     * its foot. Ports go into the sixteen outer plinth cells (P) on any side, the buried middle row of the plinth is
     * casing; a column of three bay slots on the flat left side of the left chamber (seen from the front), fixed by
     * kind: parallel on top (p), speed in the middle (s), no pause at the bottom (n). The top layer is the middle block's
     * crown alone; the cells above the chambers are not part of the structure.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js furnace): the casing turns into {@code multiblock_furnace_frame}.
     */
    public static final LateMultiblockPattern FURNACE = new LateMultiblockPattern(1,
            new String[]{"PPPPPPP", "PCCCCCP", "PPPPPPP"},
            new String[]{"CCCKCCC", "CCCCCCn", "CCCCCCC"},
            new String[]{"CCCCCCC", "CCCCCCs", "CCCCCCC"},
            new String[]{"CCCCCCC", "CCCCCCp", "CCCCCCC"},
            new String[]{"CCCCCCC", "CCCCCCC", "CCCCCCC"},
            new String[]{"...C...", "...C...", "...C..."})
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_FURNACE_FRAME.get());

    /**
     * Industrial compressor «C-frame» 3x5x6: a tall column at the back, an upper jaw reaching three blocks forward over
     * an open throat, a lower jaw with the core on its front. Ports go into the twelve outer plinth cells (P) on any
     * side, the buried middle of the plinth is casing; a column of three bay slots on the left side of the column at its
     * back edge (seen from the front), fixed by kind: parallel on top (p), speed in the middle (s), no pause at the
     * bottom (n). The throat is not part of the structure but for the two steel guides at its back corners.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js compressor): the casing turns into
     * {@code multiblock_compressor_frame}.
     */
    public static final LateMultiblockPattern COMPRESSOR = new LateMultiblockPattern(1,
            new String[]{"PPP", "PCP", "PCP", "PCP", "PPP"},
            new String[]{"CKC", "CCC", "CCC", "CCC", "CCn"},
            new String[]{"CCC", "CCC", "C.C", "CCC", "CCs"},
            new String[]{"...", "...", "C.C", "CCC", "CCp"},
            new String[]{"CCC", "CCC", "CCC", "CCC", "CCC"},
            new String[]{"CCC", "CCC", "CCC", "CCC", "CCC"})
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_COMPRESSOR_FRAME.get());

    /**
     * Industrial rolling mill «Big stand» 7x3x5: one big roll stand in the middle under a heavy dark beam with two
     * screw-down cylinders, a closed run-in and run-out table one layer high on either side, the core at the foot of the
     * stand's front. Ports go into the sixteen outer plinth cells (P) on any side, the buried middle row of the plinth is
     * casing; a column of three bay slots on the front of the stand's left column (seen from the front), fixed by kind:
     * parallel on top (p), speed in the middle (s), no pause at the bottom (n). Over the tables the three upper layers
     * are not part of the structure. Modes: rolling, drawing, industrial rolling.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js rolling_mill): the casing turns into
     * {@code multiblock_rolling_mill_frame}.
     */
    public static final LateMultiblockPattern ROLLING_MILL = new LateMultiblockPattern(1,
            new String[]{"PPPPPPP", "PCCCCCP", "PPPPPPP"},
            new String[]{"CCCKnCC", "CCCCCCC", "CCCCCCC"},
            new String[]{"..CCs..", "..CCC..", "..CCC.."},
            new String[]{"..CCp..", "..CCC..", "..CCC.."},
            new String[]{"..CCC..", "..CCC..", "..CCC.."})
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_ROLLING_MILL_FRAME.get());

    /**
     * Industrial ore washer «Drum» 5x3x4: a long perforated drum lying between two crowned houses of the same height,
     * the core on the front of the left house (seen from the front) at its foot. Ports go into the nine outer plinth
     * cells (P) on the sides and the back; the front of the plinth under the drum carries a light line and stays casing,
     * as does the buried middle row. A column of three bay slots on the left end of the left house, fixed by kind:
     * parallel on top (p), speed in the middle (s), no pause at the bottom (n). The top layer is the two crowns alone;
     * the nine cells over the drum are not part of the structure.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js washer): the casing turns into {@code multiblock_washer_frame}.
     */
    public static final LateMultiblockPattern WASHER = new LateMultiblockPattern(1,
            new String[]{"PCCCP", "PCCCP", "PPPPP"},
            new String[]{"CCCCK", "CCCCn", "CCCCC"},
            new String[]{"CCCCC", "CCCCs", "CCCCC"},
            new String[]{"C...C", "C...p", "C...C"})
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_WASHER_FRAME.get());

    /**
     * Industrial assembler «Sawtooth hall» 7x4x4: a long assembly hall under a sawtooth roof of three teeth, a crowned
     * end house on its left (seen from the front), the core on the hall's front between the two shutters. Ports go into
     * the eighteen outer plinth cells (P) on any side, the buried middle of the plinth is casing; a column of three bay
     * slots on the left end wall of the end house, fixed by kind: parallel on top (p), speed in the middle (s), no pause
     * at the bottom (n). Every cell of the grid is part of the structure.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js crafter): the casing turns into {@code multiblock_crafter_frame}.
     */
    public static final LateMultiblockPattern CRAFTER = new LateMultiblockPattern(1,
            new String[]{"PPPPPPP", "PCCCCCP", "PCCCCCP", "PPPPPPP"},
            new String[]{"CCCKCCC", "CCCCCCC", "CCCCCCn", "CCCCCCC"},
            new String[]{"CCCCCCC", "CCCCCCC", "CCCCCCs", "CCCCCCC"},
            new String[]{"CCCCCCC", "CCCCCCC", "CCCCCCp", "CCCCCCC"})
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_CRAFTER_FRAME.get());

    /**
     * Industrial liquefier «Crucible» 6x5x5, tier two: advanced casing, needs a heat port. A wide round crucible of three
     * layers on a 5x5 plinth, a dark heater collar round its middle, a low domed lid on top with a grilled feed chute,
     * the core on its front under a narrow grille; a heater column with a crown in the two back cells of the right column
     * (seen from the front), copper pipes from it into the crucible. Ports go into the seventeen outer plinth cells (P) on
     * any side (a heat port among them), the buried middle of the plinth is casing; a column of three bay slots on the
     * right side of the heater column, fixed by kind: parallel on top (p), speed in the middle (s), no pause at the
     * bottom (n). The four corner cells of the round crucible, the right column in front of the heater column and the top
     * layer but for the lid and the column's crown are not part of the structure.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js liquefier): the casing turns into {@code multiblock_liquefier_frame}.
     */
    public static final LateMultiblockPattern LIQUEFIER = new LateMultiblockPattern(1,
            new String[]{".PPPPP", ".PCCCP", ".PCCCP", "PCCCCP", "PPPPPP"},
            new String[]{"..CKC.", ".CCCCC", ".CCCCC", "nCCCCC", "C.CCC."},
            new String[]{"..CCC.", ".CCCCC", ".CCCCC", "sCCCCC", "C.CCC."},
            new String[]{"..CCC.", ".CCCCC", ".CCCCC", "pCCCCC", "C.CCC."},
            new String[]{"......", "..CCC.", "..CCC.", "C.CCC.", "C....."})
            .advancedTier().requiresHeat()
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_LIQUEFIER_FRAME.get());

    /**
     * Industrial blast furnace «Shaft» 5x5x6, tier two: advanced casing, needs a heat port. A tall round shaft of five
     * layers in the middle of a 5x5 plinth, four down pipes at its corners and a dark ring round its second layer, a
     * wide round collar with a ring of round lamps round its fifth layer, a grilled cap with the glow of the charge on
     * top; the core at the foot of the shaft's front, a covered taphole on the plinth in front of it, so the plinth's
     * front row stands one block before the core. Ports go into the sixteen outer plinth cells (P) on any side (a heat
     * port among them), the buried middle of the plinth is casing; a column of three bay slots on the flat left side of
     * the shaft (seen from the front), fixed by kind: parallel on top (p), speed in the middle (s), no pause at the
     * bottom (n). Round the shaft the ring of cells over the plinth is not part of the structure, but in the collar's
     * layer, where only the four corners of the round collar are left out.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js blast_furnace): the casing turns into
     * {@code multiblock_blast_furnace_frame}.
     */
    public static final LateMultiblockPattern BLAST_FURNACE = new LateMultiblockPattern(1,
            new String[]{"PPPPP", "PCCCP", "PCCCP", "PCCCP", "PPPPP"},
            new String[]{".....", ".CKC.", ".CCn.", ".CCC.", "....."},
            new String[]{".....", ".CCC.", ".CCs.", ".CCC.", "....."},
            new String[]{".....", ".CCC.", ".CCp.", ".CCC.", "....."},
            new String[]{".CCC.", "CCCCC", "CCCCC", "CCCCC", ".CCC."},
            new String[]{".....", ".CCC.", ".CCC.", ".CCC.", "....."})
            .advancedTier().requiresHeat()
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_BLAST_FURNACE_FRAME.get());

    /**
     * Industrial fluid enricher «Two tanks and a mixer» 9x3x5: two round tanks at the ends, four blocks high, a low
     * mixer house of two layers between them with the core on its front, under the grille, and a hub on its roof that
     * copper pipes from both tanks run into. Ports go into the twenty outer plinth cells (P) on any side, the buried
     * middle row of the plinth is casing; a column of three bay slots on the left side of the left tank (seen from the
     * front), fixed by kind: parallel on top (p), speed in the middle (s), no pause at the bottom (n). Over the mixer
     * house only the middle row of the third layer (the hub and the pipes) is part of the structure.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js fluid_enricher): the casing turns into
     * {@code multiblock_fluid_enricher_frame}.
     */
    public static final LateMultiblockPattern FLUID_ENRICHER = new LateMultiblockPattern(1,
            new String[]{"PPPPPPPPP", "PCCCCCCCP", "PPPPPPPPP"},
            new String[]{"CCCCKCCCC", "CCCCCCCCn", "CCCCCCCCC"},
            new String[]{"CCCCCCCCC", "CCCCCCCCs", "CCCCCCCCC"},
            new String[]{"CCC...CCC", "CCCCCCCCp", "CCC...CCC"},
            new String[]{"CCC...CCC", "CCC...CCC", "CCC...CCC"})
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_FLUID_ENRICHER_FRAME.get());

    /**
     * Late magnet «Coil» 7x7x9, tier two: advanced casing. A 7x7 slab with its four corners cut; on it a 3x3 base of three
     * layers with the core at the foot of its front, so the slab stands two blocks before the core, and field grilles on
     * its front and right side; a copper coil post two layers high with a beacon on each corner of the ring round the
     * base; a cross trunk two layers high with slot lamps up its arms; a wide round head of two layers with a plasma band
     * running round its rim and round lamps on top and underneath; a spike with a beacon in the middle of the top layer.
     * Ports go into the twenty outer slab cells (P) on any side, the buried middle of the slab is casing; a column of
     * three bay slots on the left side of the base (seen from the front), fixed by kind: parallel on top (p), speed in the
     * middle (s), no pause at the bottom (n). Over the slab only the base, the posts, the trunk, the head (its 5x5 without
     * the corners) and the spike are part of the structure.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js magnet): the casing turns into {@code multiblock_magnet_frame}.
     */
    public static final LateMultiblockPattern MAGNET = new LateMultiblockPattern(1,
            new String[]{".PPPPP.", "PCCCCCP", "PCCCCCP", "PCCCCCP", "PCCCCCP", "PCCCCCP", ".PPPPP."},
            new String[]{".......", ".C...C.", "..CKC..", "..CCn..", "..CCC..", ".C...C.", "......."},
            new String[]{".......", ".C...C.", "..CCC..", "..CCs..", "..CCC..", ".C...C.", "......."},
            new String[]{".......", ".......", "..CCC..", "..CCp..", "..CCC..", ".......", "......."},
            new String[]{".......", ".......", "...C...", "..CCC..", "...C...", ".......", "......."},
            new String[]{".......", ".......", "...C...", "..CCC..", "...C...", ".......", "......."},
            new String[]{".......", "..CCC..", ".CCCCC.", ".CCCCC.", ".CCCCC.", "..CCC..", "......."},
            new String[]{".......", "..CCC..", ".CCCCC.", ".CCCCC.", ".CCCCC.", "..CCC..", "......."},
            new String[]{".......", ".......", ".......", "...C...", ".......", ".......", "......."})
            .advancedTier()
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MULTIBLOCK_MAGNET_FRAME.get());

    /**
     * Cryo chamber «Three refrigerators» 7x5x5, of cryo casing; not a late machine: its own core
     * ({@link com.jykito.industrialcore.block.entity.CryoCoreBlockEntity}) with its own slots, tanks and depth only asks
     * this pattern. A long low vessel of two layers on a 7x5 plinth, the core in the middle of its front, frost grilles
     * along it and in its lid; three refrigerator towers on the lid, one cell each in the middle row, two layers high:
     * the lower block of each is a refrigeration chamber (F, one per stage of depth), the upper one casing. Ports go into
     * the twenty outer plinth cells (P) on any side; the chamber needs an input, an output, an energy and a heat port,
     * and takes everything through them (several heat ports add up); the buried middle of the plinth is casing. No bay:
     * the chamber takes no upgrade blocks. Over the lid only the towers are part of the structure.
     * Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js cryo): the casing and the refrigeration chambers turn into
     * {@code cryo_frame}.
     */
    public static final LateMultiblockPattern CRYO_CHAMBER = new LateMultiblockPattern(1,
            new String[]{"PPPPPPP", "PCCCCCP", "PCCCCCP", "PCCCCCP", "PPPPPPP"},
            new String[]{"CCCKCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC"},
            new String[]{"CCCCCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC"},
            new String[]{".......", ".......", ".F.F.F.", ".......", "......."},
            new String[]{".......", ".......", ".C.C.C.", ".......", "......."})
            .withBlocks(() -> com.jykito.industrialcore.block.ModBlocks.CRYO_CASING.get(), null)
            .fixed(() -> com.jykito.industrialcore.block.ModBlocks.REFRIGERATION_CHAMBER.get())
            .requiresHeat()
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.CRYO_FRAME.get());

    /**
     * Miner "On legs" 3x3x5, of miner casing; not a late machine: its own core
     * ({@link com.jykito.industrialcore.block.entity.MinerCoreBlockEntity}) with its own lens, upgrade slots, output and
     * drill fluid tank only asks this pattern. A 3x3 plinth with a well in its middle; a leg on each of its corners, one
     * layer high, the four cells between them air (the auger turns and steps down into the well there); on the legs the
     * drill house, three layers, with the core in the middle of its front at its foot. Ports go into the eight outer plinth
     * cells (P) on any side; the miner needs an input (drill fluid), an output and an energy port and takes everything
     * through them; the buried middle of the plinth (the well) is casing. No bay: the miner takes its upgrades in the four
     * slots of its window. Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js miner): the casing turns into {@code miner_frame}.
     */
    public static final LateMultiblockPattern MINER = new LateMultiblockPattern(2,
            new String[]{"PPP", "PCP", "PPP"},
            new String[]{"C.C", "...", "C.C"},
            new String[]{"CKC", "CCC", "CCC"},
            new String[]{"CCC", "CCC", "CCC"},
            new String[]{"CCC", "CCC", "CCC"})
            .withBlocks(() -> com.jykito.industrialcore.block.ModBlocks.MINER_CASING.get(), null)
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.MINER_FRAME.get());

    /**
     * Industrial miner "Tank on legs" 5x5x8, of industrial miner frame (the block players craft and place; its id is
     * older than the frame blocks of the formed machines); not a late machine: its own core
     * ({@link com.jykito.industrialcore.block.entity.IndustrialMinerCoreBlockEntity}) with its drill sites, nanite slot,
     * output and drill fluid tank only asks this pattern. A full 5x5 plinth with a well in its middle; a leg in the middle
     * of each of its sides, two layers high, the core at the foot of the front one, the rest of those two layers air (the
     * auger turns and steps down into the well there); on the legs the round tank, three layers, its 5x5 without the four
     * corners; on the tank's lid the receiver mast, two layers, the rest of the two top layers air. Ports go into the
     * sixteen outer plinth cells (P) on any side; the miner needs an input (drill fluid), an output and an energy port and
     * takes everything through them; the buried 3x3 middle of the plinth is frame. No bay: the miner's one upgrade, its
     * nanite strain, goes into its window. Formed, it is drawn piece by piece from the approved voxel model
     * (tools/late_models/machines_ref, export_late.js industrial_miner): the frame turns into {@code industrial_miner_shell}.
     */
    public static final LateMultiblockPattern INDUSTRIAL_MINER = new LateMultiblockPattern(1,
            new String[]{"PPPPP", "PCCCP", "PCCCP", "PCCCP", "PPPPP"},
            new String[]{"..K..", ".....", "C...C", ".....", "..C.."},
            new String[]{"..C..", ".....", "C...C", ".....", "..C.."},
            new String[]{".CCC.", "CCCCC", "CCCCC", "CCCCC", ".CCC."},
            new String[]{".CCC.", "CCCCC", "CCCCC", "CCCCC", ".CCC."},
            new String[]{".CCC.", "CCCCC", "CCCCC", "CCCCC", ".CCC."},
            new String[]{".....", ".....", "..C..", ".....", "....."},
            new String[]{".....", ".....", "..C..", ".....", "....."})
            .withBlocks(() -> com.jykito.industrialcore.block.ModBlocks.INDUSTRIAL_MINER_FRAME.get(), null)
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.INDUSTRIAL_MINER_SHELL.get());

    /**
     * Electromagnet (the magnet accelerator) "Clear cage" 5x5x7, of structural blocks; not a late machine: its own core
     * ({@link com.jykito.industrialcore.block.entity.ElectromagnetCoreBlockEntity}) with its slots, coil, instability,
     * resonance, field and quench only asks this pattern. A full 5x5 plinth; a post on each of its corners, five layers
     * high, holding the full 5x5 lid; in the lowest of those layers the 3x3 podium with the core on its walkway in front
     * of it; on the podium the lower coil holder (F), under the lid the upper one, in the middle; the rest of those five
     * layers air (the coil turns between the holders). Ports go into the sixteen outer plinth cells (P) on any side; the
     * magnet needs an input (items and fluids), an output and an energy port and takes everything through them; the
     * buried 3x3 middle of the plinth is casing. No bay: its one upgrade, Phase Lock, goes into its window, as its coil
     * does. Formed, it is drawn piece by piece from the approved voxel model (tools/late_models/machines_ref,
     * export_late.js electromagnet): the structural blocks and the coil holders turn into {@code electromagnet_frame}.
     */
    public static final LateMultiblockPattern ELECTROMAGNET = new LateMultiblockPattern(1,
            new String[]{"PPPPP", "PCCCP", "PCCCP", "PCCCP", "PPPPP"},
            new String[]{"C.K.C", ".CCC.", ".CCC.", ".CCC.", "C...C"},
            new String[]{"C...C", ".....", "..F..", ".....", "C...C"},
            new String[]{"C...C", ".....", ".....", ".....", "C...C"},
            new String[]{"C...C", ".....", ".....", ".....", "C...C"},
            new String[]{"C...C", ".....", "..F..", ".....", "C...C"},
            new String[]{"CCCCC", "CCCCC", "CCCCC", "CCCCC", "CCCCC"})
            .withBlocks(() -> com.jykito.industrialcore.block.ModBlocks.STRUCTURAL_BLOCK.get(), null)
            .fixed(() -> com.jykito.industrialcore.block.ModBlocks.COIL_HOLDER.get())
            .framed(() -> com.jykito.industrialcore.block.ModBlocks.ELECTROMAGNET_FRAME.get());
}
