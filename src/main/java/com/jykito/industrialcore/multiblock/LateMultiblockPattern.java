package com.jykito.industrialcore.multiblock;

import com.jykito.industrialcore.api.UpgradeKind;
import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.custom.MechanismUpgradeBlock;
import com.jykito.industrialcore.block.custom.MultiblockPortBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fixed late multiblock shape in core axes: d inwards from the face, s sideways, h up.
 * The core stands where the schema has K (usually the first row; rows before it stick out forward), so one schema
 * fits any rotation.
 * <p>
 * Schema symbols: C casing (any port can stand in its place), G an add-on's own glass ({@link #withBlocks};
 * Voltex has no structural glass since 2026-11, so without one a G cell takes the casing),
 * M mechanism block (an upgrade block can stand in its place), K core, "." not checked,
 * P socket: a port, or casing as a blank plug, U bay slot: an upgrade block, or casing for an empty slot;
 * p, s, n: a bay slot of one kind (parallel, speed, no pause), that kind of upgrade or casing;
 * F: the machine's own fixed block ({@link #fixed}), such as the cryo chamber's refrigeration chambers;
 * any other symbol: an add-on's bay slot ({@link #bayKind}, {@link #bayAny}).
 * There are no other substitutions: the shape is fixed.
 * <p>
 * A machine takes at most one upgrade of each kind ({@link UpgradeKind}), in mechanism cells and bay slots alike: a
 * second one keeps it from forming ({@link Problem#DUPLICATE_UPGRADE}). M, U, p, s and n take only Voltex's built-in
 * kinds ({@link MechanismUpgradeBlock#kind()} not null).
 * <p>
 * Add-on upgrade kinds (API, {@link com.jykito.industrialcore.api.VoltexUpgradeKinds}): an add-on pattern declares its
 * own bay slot symbols after the constructor. {@link #bayKind} makes a symbol a bay slot that takes upgrades of the given
 * kinds (or casing for an empty slot), {@link #bayAny} one that takes an upgrade of any kind, built-in or an add-on's
 * (or casing). A symbol the constructor does not know waits for such a declaration; one still undeclared when the
 * pattern is first used is an error. {@link Result#level} reads the tier of each kind in the formed machine.
 * <p>
 * Other mods can build their own machines on this pattern (API): {@link #withBlocks} swaps the casing and glass for
 * their own frame blocks, {@link #concealed()} marks a machine that hides its blocks when formed and is drawn by one
 * model from the core. In a concealed machine ports go only into sockets, so the model knows where to draw each one
 * ({@link Result#sockets()}), and the ports in them are hidden too ({@link com.jykito.industrialcore.block.custom.MultiblockPortBlock#CONCEALED}).
 * <p>
 * {@link #framed}: a concealed machine drawn piece by piece, as the add-on Voltex:Nuclear draws its own. Formed, the core
 * turns the casing of every C, P and U cell (and the fixed block of every F cell) into the machine's frame block, which
 * shows that cell's piece of the model ({@link com.jykito.industrialcore.block.custom.LateFrameBlock}); the frame block
 * counts as what it stands for in its own cell ({@link #standsFor}). Such a schema is a full grid (every layer and row of
 * the same size), and its cells are numbered by {@link #place}. {@link #syncFrame} does the swap for the core.
 * <p>
 * {@link #advancedTier()}: a tier two machine, advanced casing instead of the regular one.
 * {@link #requiresHeat()}: the machine needs at least one heat port.
 * <p>
 * Chemical ports ({@link MultiblockPortBlock#isChemical()}, with Mekanism) are refused by default: Voltex's own machines
 * do not work with chemicals, and a chemical port in their structure is {@link Problem#CHEMICAL_PORT}. An add-on machine
 * that reads chemicals opts in with {@link #acceptsChemicalPorts()}; its chemical ports then come in
 * {@link Result#inputs()} and {@link Result#outputs()} like any other.
 */
public final class LateMultiblockPattern {

    /**
     * Schema cells. The ordinal goes to the client GUI, so new values go at the end. {@link #PLAIN} is never in a schema:
     * it is what a concealed machine reports for a casing cell, where a port does not count.
     */
    public enum Cell { CASING, GLASS, MECHANISM, CORE, ANY, SOCKET, BAY, PLAIN, BAY_PARALLEL, BAY_SPEED, BAY_NO_PAUSE, FIXED,
        /** A bay slot of an add-on pattern's own symbol ({@link #bayKind}): an upgrade of its kinds, or casing. */
        BAY_KIND,
        /** A bay slot of an add-on pattern's own symbol ({@link #bayAny}): an upgrade of any kind, or casing. */
        BAY_ANY }

    /**
     * What is wrong with the structure. The ordinal goes to the client GUI, so new values go at the end.
     * {@link #CHEMICAL_PORT}: a chemical port stands in a machine that does not opt in to them ({@link Result#at()} is where).
     * {@link #DUPLICATE_UPGRADE}: a second upgrade of one kind ({@link Result#at()} is the second one).
     */
    public enum Problem { NONE, WRONG_BLOCK, NO_INPUT, NO_OUTPUT, NO_ENERGY, NO_HEAT, CHEMICAL_PORT, DUPLICATE_UPGRADE }

    /** A socket cell in schema order and the port standing in it, or null for a blank plug. */
    public record Socket(BlockPos pos, @org.jetbrains.annotations.Nullable Block port) {}

    /**
     * The check's outcome. The upgrades: {@code parallelBonus} operations over the base, {@code speedTier} 0 (none) to 3,
     * {@code noPause} whether the no-pause block stands in the machine; {@code upgrades} the tier of every kind that
     * stands in the machine, built-in and add-on kinds alike, in schema order ({@link #level}).
     */
    public record Result(Problem problem, Cell expected, BlockPos at,
                         List<BlockPos> inputs, List<BlockPos> outputs, List<BlockPos> energy, List<BlockPos> heat,
                         int parallelBonus, int speedTier, boolean noPause, List<Socket> sockets,
                         Map<UpgradeKind, Integer> upgrades) {

        /** The outcome without upgrade levels, as before API 3. */
        public Result(Problem problem, Cell expected, BlockPos at,
                      List<BlockPos> inputs, List<BlockPos> outputs, List<BlockPos> energy, List<BlockPos> heat,
                      int parallelBonus, int speedTier, boolean noPause, List<Socket> sockets) {
            this(problem, expected, at, inputs, outputs, energy, heat, parallelBonus, speedTier, noPause, sockets, Map.of());
        }

        public boolean formed() { return problem == Problem.NONE; }

        /** The tier of the upgrade of this kind in the machine, 0 without one (or when it did not form). */
        public int level(UpgradeKind kind) { return upgrades.getOrDefault(kind, 0); }
    }

    private final Cell[][][] cells;   // [layer][d][s]; null for a symbol still waiting for bayKind or bayAny
    private final char[][][] symbols; // the schema's symbols, the same shape
    private final int coreLayer, coreRow, half;
    /** Symbols in the schema the constructor did not know and no bayKind or bayAny has declared yet. */
    private final Set<Character> pending = new LinkedHashSet<>();
    /** The kinds each {@link #bayKind} symbol takes. */
    private final Map<Character, Set<UpgradeKind>> bayKinds = new HashMap<>();
    private final Set<Character> bayAny = new HashSet<>();
    private boolean advanced, needsHeat, concealed, chemical;
    private @org.jetbrains.annotations.Nullable java.util.function.Supplier<Block> casingBlock, glassBlock, frameBlock, fixedBlock;

    /**
     * @param coreLayer index of the layer (from the bottom) the core is in
     * @param layers    layers bottom to top; within a layer rows from the face inwards, symbols left to right.
     *                  The core is in the coreLayer row that has K; rows before it stick out in front of the core (the magnet slab).
     */
    public LateMultiblockPattern(int coreLayer, String[]... layers) {
        this.coreLayer = coreLayer;
        int kRow = 0, k = -1;
        for (int d = 0; d < layers[coreLayer].length && k < 0; d++) {
            k = layers[coreLayer][d].indexOf('K');
            if (k >= 0) kRow = d;
        }
        this.coreRow = kRow;
        this.half = k >= 0 ? k : layers[0][0].length() / 2;
        this.cells = new Cell[layers.length][][];
        this.symbols = new char[layers.length][][];
        for (int h = 0; h < layers.length; h++) {
            cells[h] = new Cell[layers[h].length][];
            symbols[h] = new char[layers[h].length][];
            for (int d = 0; d < layers[h].length; d++) {
                String row = layers[h][d];
                cells[h][d] = new Cell[row.length()];
                symbols[h][d] = row.toCharArray();
                for (int s = 0; s < row.length(); s++) {
                    cells[h][d][s] = parse(row.charAt(s));
                    if (cells[h][d][s] == null) pending.add(row.charAt(s));
                }
            }
        }
    }

    /**
     * Declares {@code symbol} a bay slot of this pattern that takes an upgrade of one of {@code kinds} (API, for add-on
     * kinds), or casing for an empty slot. Any symbol but the built-in ones (C G M K . P U p s n F).
     *
     * @throws IllegalArgumentException for a built-in symbol, one already declared, or no kinds
     */
    public LateMultiblockPattern bayKind(char symbol, UpgradeKind... kinds) {
        if (kinds.length == 0) throw new IllegalArgumentException("bay slot '" + symbol + "' takes no kind");
        declare(symbol, Cell.BAY_KIND);
        bayKinds.put(symbol, Set.of(kinds));
        return this;
    }

    /**
     * Declares {@code symbol} a bay slot of this pattern that takes an upgrade of any registered kind, built-in or an
     * add-on's (API), or casing for an empty slot.
     *
     * @throws IllegalArgumentException for a built-in symbol or one already declared
     */
    public LateMultiblockPattern bayAny(char symbol) {
        declare(symbol, Cell.BAY_ANY);
        bayAny.add(symbol);
        return this;
    }

    private void declare(char symbol, Cell cell) {
        if (parse(symbol) != null) throw new IllegalArgumentException("schema symbol '" + symbol + "' is built in");
        if (bayKinds.containsKey(symbol) || bayAny.contains(symbol))
            throw new IllegalArgumentException("schema symbol '" + symbol + "' is already declared");
        for (int h = 0; h < cells.length; h++)
            for (int d = 0; d < cells[h].length; d++)
                for (int s = 0; s < cells[h][d].length; s++)
                    if (symbols[h][d][s] == symbol) cells[h][d][s] = cell;
        pending.remove(symbol);
    }

    /** A symbol of the schema is still undeclared: the pattern cannot be used. */
    private void requireDeclared() {
        if (!pending.isEmpty())
            throw new IllegalStateException("unknown schema symbol(s) " + pending + ": declare them with bayKind or bayAny");
    }

    /** The kinds the bay slot at a schema cell takes if it is a {@link #bayKind} symbol, else null. */
    private @org.jetbrains.annotations.Nullable Set<UpgradeKind> slotKinds(int h, int d, int s) {
        return bayKinds.isEmpty() ? null : bayKinds.get(symbols[h][d][s]);
    }

    /** Tier two: advanced casing. */
    public LateMultiblockPattern advancedTier() { advanced = true; return this; }

    /** Without a heat port the structure is not formed. */
    public LateMultiblockPattern requiresHeat() { needsHeat = true; return this; }

    public boolean needsHeat() { return needsHeat; }

    /** Own frame blocks instead of the Voltex casing; glass fills the G cells (null: G cells take the casing). */
    public LateMultiblockPattern withBlocks(java.util.function.Supplier<Block> casing, @org.jetbrains.annotations.Nullable java.util.function.Supplier<Block> glass) {
        this.casingBlock = casing; this.glassBlock = glass; return this;
    }

    /** The block of the schema's F cells (one kind per machine): only it, or the machine's own frame, stands there. */
    public LateMultiblockPattern fixed(java.util.function.Supplier<Block> block) {
        this.fixedBlock = block; return this;
    }

    /** Formed, the machine hides its blocks and ports and the core's renderer draws it; ports go into sockets only. */
    public LateMultiblockPattern concealed() { concealed = true; return this; }
    public boolean isConcealed() { return concealed; }

    /**
     * Concealed and drawn piece by piece: formed, the casing of the C, P and U cells turns into {@code frame}, a
     * {@link com.jykito.industrialcore.block.custom.LateFrameBlock} whose part is the cell's {@link #place}.
     */
    public LateMultiblockPattern framed(java.util.function.Supplier<Block> frame) {
        for (Cell[][] layer : cells)
            for (Cell[] row : layer)
                if (layer.length != cells[0].length || row.length != cells[0][0].length)
                    throw new IllegalArgumentException("a framed schema is a full grid");
        this.frameBlock = frame; this.concealed = true; return this;
    }
    public boolean isFramed() { return frameBlock != null; }
    /** The frame block of a framed pattern, else null. */
    public @org.jetbrains.annotations.Nullable Block frame() { return frameBlock == null ? null : frameBlock.get(); }
    /** The casing this pattern is built of (the regular, the advanced or an add-on's own). */
    public Block casingBlock() { return casing(); }
    /**
     * The block a frame in {@code place} stands for: the fixed block in an F cell, else the casing (also for the extra
     * pieces past the places, which never stand in the world).
     */
    public Block standsFor(int place) {
        return place >= 0 && place < places() && cellAt(place) == Cell.FIXED && fixedBlock != null ? fixedBlock.get() : casing();
    }

    /** The number of a cell in a framed (full grid) schema: layer by layer, row by row from the face, left to right. */
    public int place(int h, int d, int s) { return (h * cells[0].length + d) * cells[0][0].length + s; }
    /** How many places a framed schema has. */
    public int places() { return cells.length * cells[0].length * cells[0][0].length; }
    /** {h, d, s} of a place. */
    public int[] cellOf(int place) {
        int w = cells[0][0].length, rows = cells[0].length;
        return new int[]{place / (w * rows), (place / w) % rows, place % w};
    }
    /** The schema symbol at a place. */
    public Cell cellAt(int place) { requireDeclared(); int[] c = cellOf(place); return cells[c[0]][c[1]][c[2]]; }
    /** World position of a place. */
    public BlockPos toWorld(BlockPos core, Direction facing, int place) { int[] c = cellOf(place); return toWorld(core, facing, c[0], c[1], c[2]); }
    /** Where the core stands for a block at {@code pos} in place {@code place} of a machine facing {@code facing}. */
    public BlockPos coreOf(BlockPos pos, Direction facing, int place) { return pos.subtract(toWorld(BlockPos.ZERO, facing, place)); }

    /** This pattern's own frame in this very place and facing: a neighbouring machine's frame never counts. */
    private boolean ownFrame(BlockState st, Direction facing, int place) {
        return frameBlock != null && st.is(frameBlock.get())
                && st.getBlock() instanceof com.jykito.industrialcore.block.custom.LateFrameBlock f
                && f.partOf(st) == place && st.getValue(com.jykito.industrialcore.block.custom.LateFrameBlock.FACING) == facing;
    }

    /**
     * The machine takes chemical ports (API, for add-on machines on Mekanism's chemicals). Without this a chemical port
     * in the structure keeps it from forming with {@link Problem#CHEMICAL_PORT}. The core reads such a port through
     * {@code compat.mekanism.ChemicalPortBlockEntity}.
     */
    public LateMultiblockPattern acceptsChemicalPorts() { chemical = true; return this; }
    public boolean takesChemicalPorts() { return chemical; }

    /** A port this pattern does not take: a chemical port without the opt-in. */
    private boolean refuses(MultiblockPortBlock port) { return port.isChemical() && !chemical; }

    private Block casing() { return casingBlock != null ? casingBlock.get() : advanced ? ModBlocks.MULTIBLOCK_CASING_ADVANCED.get() : ModBlocks.MULTIBLOCK_CASING.get(); }
    private Block glass()  { return glassBlock != null ? glassBlock.get() : casing(); }
    private @org.jetbrains.annotations.Nullable Block fixedOrNull() { return fixedBlock == null ? null : fixedBlock.get(); }

    private static Cell parse(char c) {
        return switch (c) {
            case 'C' -> Cell.CASING;
            case 'G' -> Cell.GLASS;
            case 'M' -> Cell.MECHANISM;
            case 'K' -> Cell.CORE;
            case '.' -> Cell.ANY;
            case 'P' -> Cell.SOCKET;
            case 'U' -> Cell.BAY;
            case 'p' -> Cell.BAY_PARALLEL;
            case 's' -> Cell.BAY_SPEED;
            case 'n' -> Cell.BAY_NO_PAUSE;
            case 'F' -> Cell.FIXED;
            default -> null;   // an add-on's bay slot symbol, declared after the constructor (bayKind, bayAny)
        };
    }

    /** World position of a schema cell. The "right" s axis is taken looking out of the machine, as for the cryo chamber. */
    public BlockPos toWorld(BlockPos core, Direction facing, int h, int d, int s) {
        return core.relative(facing.getOpposite(), d - coreRow).relative(facing.getClockWise(), s - half).above(h - coreLayer);
    }

    public Result validate(Level level, BlockPos core, Direction facing) {
        requireDeclared();
        List<BlockPos> inputs = new ArrayList<>(), outputs = new ArrayList<>(), energy = new ArrayList<>(), heat = new ArrayList<>();
        List<Socket> sockets = new ArrayList<>();
        int parallelBonus = 0, speedTier = 0;
        boolean noPause = false;
        // the tier of each kind that stands in the machine, in schema order; a kind seen twice is a duplicate
        Map<UpgradeKind, Integer> seen = new LinkedHashMap<>();
        for (int h = 0; h < cells.length; h++) {
            for (int d = 0; d < cells[h].length; d++) {
                for (int s = 0; s < cells[h][d].length; s++) {
                    Cell want = cells[h][d][s];
                    if (want == Cell.ANY || want == Cell.CORE) continue;
                    BlockPos p = toWorld(core, facing, h, d, s);
                    if (!level.isLoaded(p)) return fail(want, p);
                    BlockState st = level.getBlockState(p);
                    Block b = st.getBlock();
                    boolean frame = frameBlock != null && ownFrame(st, facing, place(h, d, s));
                    if (b instanceof MultiblockPortBlock port && refuses(port) && (want == Cell.SOCKET || want == Cell.CASING))
                        return new Result(Problem.CHEMICAL_PORT, want, p, List.of(), List.of(), List.of(), List.of(), 0, 0, false, List.of(), Map.of());
                    boolean ok = switch (want) {
                        case SOCKET -> {
                            if (b instanceof MultiblockPortBlock port) {
                                addPort(port, p, inputs, outputs, energy, heat);
                                sockets.add(new Socket(p, b));
                                yield true;
                            }
                            if (b != casing() && !frame) yield false;
                            sockets.add(new Socket(p, null));
                            yield true;
                        }
                        case CASING -> {
                            if (b instanceof MultiblockPortBlock port && !concealed) {
                                switch (port.kind()) {
                                    case INPUT  -> inputs.add(p);
                                    case OUTPUT -> outputs.add(p);
                                    case ENERGY -> energy.add(p);
                                    case HEAT   -> heat.add(p);
                                }
                                yield true;
                            }
                            yield b == casing() || frame;
                        }
                        case BAY, BAY_PARALLEL, BAY_SPEED, BAY_NO_PAUSE, BAY_KIND, BAY_ANY -> {
                            if (b instanceof MechanismUpgradeBlock up) yield slotTakes(want, up, slotKinds(h, d, s));
                            yield b == casing() || frame;
                        }
                        case GLASS -> b == glass();
                        case MECHANISM -> mechanismTakes(b);
                        case FIXED -> b == fixedOrNull() || frame;
                        default -> true;
                    };
                    if (!ok) return fail(want == Cell.CASING && concealed ? Cell.PLAIN : want, p);
                    // an upgrade that stands where it may: one of each kind
                    if (b instanceof MechanismUpgradeBlock up) {
                        if (seen.putIfAbsent(up.upgradeKind(), up.tier()) != null)
                            return new Result(Problem.DUPLICATE_UPGRADE, Cell.ANY, p, List.of(), List.of(), List.of(), List.of(), 0, 0, false, List.of(), Map.of());
                        if (up.kind() != null) switch (up.kind()) {
                            case PARALLEL -> parallelBonus = up.parallelBonus();
                            case SPEED -> speedTier = up.tier();
                            case NO_PAUSE -> noPause = true;
                        }
                    }
                }
            }
        }
        Problem missing = inputs.isEmpty() ? Problem.NO_INPUT : outputs.isEmpty() ? Problem.NO_OUTPUT
                : energy.isEmpty() ? Problem.NO_ENERGY : needsHeat && heat.isEmpty() ? Problem.NO_HEAT : Problem.NONE;
        return new Result(missing, Cell.ANY, null, inputs, outputs, energy, heat, parallelBonus, speedTier, noPause, sockets,
                java.util.Collections.unmodifiableMap(seen));
    }

    /**
     * Whether a bay slot takes this upgrade: a slot of one built-in kind (p, s, n) only that kind, U any built-in kind,
     * a {@link #bayKind} symbol only its kinds, a {@link #bayAny} symbol any kind at all.
     *
     * @param kinds the kinds of a {@link Cell#BAY_KIND} slot, else unused
     */
    private static boolean slotTakes(Cell slot, MechanismUpgradeBlock up, @org.jetbrains.annotations.Nullable Set<UpgradeKind> kinds) {
        MechanismUpgradeBlock.Kind kind = up.kind();
        return switch (slot) {
            case BAY_PARALLEL -> kind == MechanismUpgradeBlock.Kind.PARALLEL;
            case BAY_SPEED -> kind == MechanismUpgradeBlock.Kind.SPEED;
            case BAY_NO_PAUSE -> kind == MechanismUpgradeBlock.Kind.NO_PAUSE;
            case BAY_KIND -> kinds != null && kinds.contains(up.upgradeKind());
            case BAY_ANY -> true;
            default -> kind != null;   // U: any built-in kind, never an add-on's
        };
    }

    /** A mechanism cell: the mechanism block, or an upgrade of a built-in kind in its place. */
    private static boolean mechanismTakes(Block b) {
        return (b instanceof MechanismUpgradeBlock up && up.kind() != null) || b == ModBlocks.MECHANISM_BLOCK.get();
    }

    private static void addPort(MultiblockPortBlock port, BlockPos p, List<BlockPos> inputs, List<BlockPos> outputs, List<BlockPos> energy, List<BlockPos> heat) {
        switch (port.kind()) {
            case INPUT  -> inputs.add(p);
            case OUTPUT -> outputs.add(p);
            case ENERGY -> energy.add(p);
            case HEAT   -> heat.add(p);
        }
    }

    /** Positions of the socket cells in schema order (the order of {@link Result#sockets()}). */
    public List<BlockPos> socketPositions(BlockPos core, Direction facing) {
        List<BlockPos> out = new ArrayList<>();
        forEach(core, facing, (cell, p) -> { if (cell == Cell.SOCKET) out.add(p); });
        return out;
    }

    /** Every checked cell of the structure with its world position (core and "." cells skipped), for hiding a frame. */
    public void forEach(BlockPos core, Direction facing, java.util.function.BiConsumer<Cell, BlockPos> action) {
        requireDeclared();
        for (int h = 0; h < cells.length; h++)
            for (int d = 0; d < cells[h].length; d++)
                for (int s = 0; s < cells[h][d].length; s++) {
                    Cell c = cells[h][d][s];
                    if (c != Cell.ANY && c != Cell.CORE) action.accept(c, toWorld(core, facing, h, d, s));
                }
    }

    /**
     * Completes the structure around the core. Places only into empty (replaceable) cells and leaves correct ones alone:
     * ports in place of casing and upgrades in place of mechanisms stay. It does not place ports, that is the player's choice.
     * In creative the blocks are free, otherwise they are taken from the inventory one by one.
     */
    public void build(Level level, BlockPos core, Direction facing, WandBuild wb) {
        requireDeclared();
        for (int h = 0; h < cells.length; h++) {
            for (int d = 0; d < cells[h].length; d++) {
                for (int s = 0; s < cells[h][d].length; s++) {
                    Cell want = cells[h][d][s];
                    if (want == Cell.ANY || want == Cell.CORE) continue;
                    BlockPos p = toWorld(core, facing, h, d, s);
                    if (!level.isLoaded(p)) continue;
                    if (matches(want, level.getBlockState(p), facing, h, d, s)) continue;
                    Block put = switch (want) {
                        case GLASS -> glass();
                        case MECHANISM -> ModBlocks.MECHANISM_BLOCK.get();
                        case FIXED -> fixedOrNull() != null ? fixedOrNull() : casing();
                        default -> casing();
                    };
                    wb.place(level, p, put.defaultBlockState());
                }
            }
        }
    }

    /**
     * The same criterion as {@link #validate}: a port is fine instead of casing, an upgrade instead of a mechanism or in a
     * bay slot, the machine's own frame instead of casing.
     * A refused chemical port does not match, so the wand counts its cell as occupied.
     */
    private boolean matches(Cell want, BlockState st, Direction facing, int h, int d, int s) {
        Block b = st.getBlock();
        if (b instanceof MultiblockPortBlock port && refuses(port)) return false;
        boolean frame = frameBlock != null && ownFrame(st, facing, place(h, d, s));
        return switch (want) {
            case CASING -> (b instanceof MultiblockPortBlock && !concealed) || b == casing() || frame;
            case SOCKET -> b instanceof MultiblockPortBlock || b == casing() || frame;
            case BAY, BAY_PARALLEL, BAY_SPEED, BAY_NO_PAUSE, BAY_KIND, BAY_ANY ->
                    (b instanceof MechanismUpgradeBlock up && slotTakes(want, up, slotKinds(h, d, s))) || b == casing() || frame;
            case GLASS -> b == glass();
            case MECHANISM -> mechanismTakes(b);
            case FIXED -> b == fixedOrNull() || frame;
            default -> true;
        };
    }

    /**
     * A framed machine ({@link #framed}) as the world shows it, formed or not. Formed: what each cell's frame stands for
     * ({@link #standsFor}: the casing, or the fixed block of an F cell) turns into the frame block with that cell's piece,
     * the ports and the upgrades hide (the core's renderer draws them) and the core shows its own piece (its
     * {@code formed} state, {@link com.jykito.industrialcore.block.custom.LateMachineCoreBlock#FORMED}). Not formed: this
     * machine's own frames turn back into what they stand for and everything shows again. Idempotent: it only changes
     * what differs. Returns the core's state as it is afterwards.
     *
     * @param coreState the core's state, for its facing
     */
    public BlockState syncFrame(Level level, BlockPos core, BlockState coreState, boolean formed) {
        Direction facing = coreState.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
        com.jykito.industrialcore.block.custom.LateFrameBlock frame = (com.jykito.industrialcore.block.custom.LateFrameBlock) frame();
        for (int place = 0; place < places(); place++) {
            Cell cell = cellAt(place);
            if (cell == Cell.ANY || cell == Cell.CORE) continue;
            BlockPos p = toWorld(core, facing, place);
            if (!level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p), want = s;
            if (formed) {
                if (s.is(standsFor(place))) want = frame.placed(place, facing);
                else if (s.getBlock() instanceof MultiblockPortBlock) want = s.setValue(MultiblockPortBlock.CONCEALED, true);
                else if (s.getBlock() instanceof MechanismUpgradeBlock) want = s.setValue(MechanismUpgradeBlock.HIDDEN, true);
            } else {
                if (s.is(frame) && frame.partOf(s) == place && s.getValue(com.jykito.industrialcore.block.custom.LateFrameBlock.FACING) == facing)
                    want = frame.casingState(level, p, place);
                else if (s.getBlock() instanceof MultiblockPortBlock) want = s.setValue(MultiblockPortBlock.CONCEALED, false);
                else if (s.getBlock() instanceof MechanismUpgradeBlock) want = s.setValue(MechanismUpgradeBlock.HIDDEN, false);
            }
            if (want != s) level.setBlock(p, want, Block.UPDATE_ALL);
        }
        // the world's state, not the one the tick started with: setting a frame may have updated the core's neighbours
        BlockState now = level.getBlockState(core);
        net.minecraft.world.level.block.state.properties.BooleanProperty formedProp = com.jykito.industrialcore.block.custom.LateMachineCoreBlock.FORMED;
        if (now.hasProperty(formedProp) && now.getValue(formedProp) != formed) {
            now = now.setValue(formedProp, formed);
            level.setBlock(core, now, Block.UPDATE_CLIENTS);
        }
        return now;
    }

    private static Result fail(Cell want, BlockPos p) {
        return new Result(Problem.WRONG_BLOCK, want, p, List.of(), List.of(), List.of(), List.of(), 0, 0, false, List.of(), Map.of());
    }
}
