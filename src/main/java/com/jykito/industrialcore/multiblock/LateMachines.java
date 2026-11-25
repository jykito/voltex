package com.jykito.industrialcore.multiblock;

/**
 * Late multiblock shapes. The source is the author's builds, captured with the structure wand.
 * Layers bottom to top, rows from the face inwards, symbols left to right (see {@link LateMultiblockPattern}).
 */
public final class LateMachines {

    private LateMachines() {}

    /**
     * Industrial macerator «Tower 4» 3x3x5 (trial on NeoForge): all 45 cells solid. Ports go into the eight outer plinth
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
     * Tier 2 blast furnace "Tunnel" 7x5x4: a long furnace, the roof meets at a glass ridge,
     * the core in the front between two glass blocks. 20 mechanisms, advanced casing and glass, needs a heat port.
     * Shape chosen by the author 2026-10-06 from the render (variant G), not captured with the wand.
     */
    public static final LateMultiblockPattern BLAST_FURNACE = new LateMultiblockPattern(1,
            new String[]{"CCCCCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC"},
            new String[]{"CGGKGGC", "CMMMMMC", "CMMMMMC", "CMMMMMC", "CCCCCCC"},
            new String[]{".......", "CCCCCCC", "CMMMMMC", "CCCCCCC", "......."},
            new String[]{".......", ".......", "CGGGGGC", ".......", "......."}).advancedTier().requiresHeat();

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
     * Late magnet 7x9x7, tier two: a slab with cut corners, on it a plinth with the core and four posts
     * at the corners, a thin trunk with glass and a spine of mechanisms, a crosspiece, a 3x3 head of mechanisms under a glass
     * dome, a crown of teeth. The slab sticks out two blocks in front of the core. 13 mechanisms.
     * The shape is the author's build captured with the wand (2026-10-04), with posts from variant V3.
     */
    public static final LateMultiblockPattern MAGNET = new LateMultiblockPattern(1,
            new String[]{".CCCCC.", "CCCCCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC", "CCCCCCC", ".CCCCC."},
            new String[]{".......", ".C...C.", "..CKC..", "..CCC..", "..CCC..", ".C...C.", "......."},
            new String[]{".......", ".G...G.", "...G...", "..GMG..", "...G...", ".G...G.", "......."},
            new String[]{".......", ".C...C.", "...G...", "..GMG..", "...G...", ".C...C.", "......."},
            new String[]{".......", ".......", "...C...", "..CMC..", "...C...", ".......", "......."},
            new String[]{".......", "...C...", "...C...", ".CCMCC.", "...C...", "...C...", "......."},
            new String[]{".......", "..CCC..", ".CMMMC.", ".CMMMC.", ".CMMMC.", "..CCC..", "......."},
            new String[]{".......", "..C.C..", ".CGGGC.", "..GGG..", ".CGGGC.", "..C.C..", "......."},
            new String[]{".......", "..C.C..", ".C...C.", ".......", ".C...C.", "..C.C..", "......."}).advancedTier();
}
