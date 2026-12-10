# Voltex API

Voltex 3.0.4 opens a set of extension points for add-ons. Everything below stays compatible within Voltex 3.x.
The API version is `com.jykito.industrialcore.api.VoltexApi.VERSION` (1 for Voltex 3.0.4, 2 adds the multiblock ports
and the chemical ports, 3 adds add-on upgrade kinds for late multiblocks, add-on machines on the framed renderer,
add-on energy ports and inputs and outputs of the add-on's own in late machines, 4 adds socket faces of add-on port
blocks, 5 adds add-on upgrade items in the upgrade slots of Voltex's machines).

This is the NeoForge 1.21.1 edition. The Forge 1.20.1 build of Voltex has the same API with the 1.20.1 calls.

Add Voltex as a required dependency in `neoforge.mods.toml` (`modId = "industrial_core"`, `type = "required"`,
`versionRange = "[3.0.4,4)"`) and compile against the Voltex jar.
Call the registration methods during mod setup (common side) unless noted otherwise.

## Open without any API

- **Recipes.** All Voltex machine recipe types load from data packs (`industrial_core:machine_recipe` with a
  `machine_type`, `industrial_core:assembling`, and the others). KubeJS schemas exist for all of them.
- **Restructor catalysts.** The catalyst slot accepts any `item.custom.CatalystItem`; a restructor recipe names its
  catalyst by item id in the `catalyst` field. An add-on registers its own `CatalystItem` and puts recipes in a data pack.
- **Heat.** `heat.HeatCapability.HEAT` is a sided `BlockCapability` for `heat.IHeatHandler`. Register it for your block
  entity type in `RegisterCapabilitiesEvent`, and Voltex heat pipes connect to the block:
  `event.registerBlockEntity(HeatCapability.HEAT, MY_BE.get(), (be, side) -> be.heat())`.
- **Guide chapters.** Each `assets/industrial_core/guide/<lang>/<file>.json` from any mod is a chapter of the Voltex guide
  panel; chapters go in file name order (Voltex uses `01_` to `11_`). Start the file name with a number and your mod id,
  for example `50_mymod_reactor.json`, so it never replaces a chapter of Voltex or another add-on. Put
  `"addon": "My Mod"` into the chapter: its tab gets a mark and that name, and the name heads the chapter's entry list. A chapter missing in the
  player's language is taken from `en_us`, so an English-only chapter is seen by everyone.
- **Energy, items, fluids.** Standard NeoForge capabilities (`Capabilities.EnergyStorage.BLOCK`, `ItemHandler.BLOCK`,
  `FluidHandler.BLOCK`), registered by the add-on for its own block entity types: Voltex cables, hubs and ports work
  with add-on blocks.

## Nanites: `api.VoltexNanites`

**New nanite classes**, the way add-ons bring new bee species. A class says what feed makes a strain of it, what that
feed selects for, how far and how fast the selection goes. Voltex breeds it in the evolution chamber and lists it in the
atlas; the strain works in the add-on's own machines.

```java
NaniteGenome.Kind WATCHER = VoltexNanites.kind(ResourceLocation.fromNamespaceAndPath("mymod", "watcher"))
        .cap(1.0f)                        // cap on the sum of affinities
        .step(0.03f, 0.04f)               // selection step, plus this much per unit of chamber heat
        .knowledge()                      // affinity reads as 0..100% instead of +%
        .keepsFeed()                      // the sample is not eaten
        .feed(item -> item == MyItems.CORE_SAMPLE.get() ? "core" : null)
        .targetName(t -> Component.translatable("mymod.watcher_target." + t))
        .atlas(() -> List.of("core"), t -> MyItems.CORE_SAMPLE.get())
        .register();
```

Lang keys of a class mirror the built-in ones in the add-on namespace, for example `nanite_species.mymod.watcher`,
`tooltip.mymod.nanite_strain.kind.watcher`, `tooltip.mymod.nanite_strain.hint.watcher`,
`tooltip.mymod.nanite_strain.effect.watcher` (`%s` = affinity in percent), `gui.mymod.atlas.how.watcher`.

**Scientist topics.** `VoltexNanites.scientistTopic("reactor", 0.6f, ResourceLocation.fromNamespaceAndPath("mymod", "data_card_reactor"), 0x9BE57A)`.
Samples go into the item tag `industrial_core:nanite_research/reactor`, the name into `nanite_theme.industrial_core.reactor`.
The card item is an add-on `DataCardItem("reactor", props)`.

**Rare traits and chamber surroundings.**

```java
ResourceLocation NEAR_REACTOR = ResourceLocation.fromNamespaceAndPath("mymod", "near_reactor");
VoltexNanites.environment(NEAR_REACTOR, (level, chamber) -> MyReactors.runningNear(level, chamber, 8));
VoltexNanites.trait(ResourceLocation.fromNamespaceAndPath("mymod", "radioresistant"), 0xFF9BE57A, (genome, kind, target, env, counters) -> {
    if (env.has(NEAR_REACTOR.toString())) counters.putInt("gens", counters.getInt("gens") + 1);
    return counters.getInt("gens") >= 20;
});
```

Names come from `nanite_trait.mymod.radioresistant` plus `.how`, `.hint` and `.effect` for the atlas page.
Check a strain with `NaniteGenome.read(stack).hasTrait("mymod:radioresistant")`; the effect lives in the add-on's machines.

## Multiblocks

**Structure wand.** Implement `api.WandAssemblable` on the core block; the wand calls `buildWithWand` and reports what is
missing. Place blocks through `WandBuild.place`.

**Machines on the late multiblock logic.** Extend `LateMachineCoreBlock` and `LateMachineCoreBlockEntity`:

- the block returns its own block entity type from `blockEntityType()` and `newBlockEntity`;
- the block entity calls `super(MY_TYPE.get(), pos, state)` and gets ports, batches, recipes, the core GUI and the wand for free.
- the core itself exposes no capabilities (energy and items go through the Voltex ports), so nothing is registered for
  its block entity type.

`LateMultiblockPattern` takes the schema layer by layer: `C` casing (or any port), `G` glass, `M` mechanism,
`K` core, `.` anything, and `P` socket (a port, or casing as a blank plug).

- `.withBlocks(MyBlocks.FRAME, null)` uses the add-on's own frame block instead of the Voltex casing.
- `.concealed()` marks a machine drawn by one model from the core, like the industrial miner. Ports then go into sockets
  only and are hidden when the structure forms (`MultiblockPortBlock.CONCEALED`): not drawn, but solid, clickable and
  working. The core shows them again when the structure breaks or the core is removed.
- Override `onFormedChanged(level, formed)` in the block entity to hide or show the add-on's own frame blocks.
- Recipes can need and make more than items and fluids: see "Inputs and outputs of the add-on's own" below.
- The renderer reads `isFormedForRender()` and `socketPorts()` (the port block id in each socket in schema order, or `""`)
  to draw a matching hatch for each port.

**Ports.** The Voltex multiblock ports are part of the API (version 2): an add-on multiblock can take Voltex ports, and an
add-on can bring its own port types.

- A port is any `block.custom.MultiblockPortBlock`. Its role is `kind()`: `INPUT`, `OUTPUT`, `ENERGY` or `HEAT`.
  Item and fluid ports carry a `block.entity.ItemFluidPortBlockEntity` (`isOutput()` tells the direction), energy ports a
  block entity that implements `api.MultiblockEnergyPort` (Voltex's own is `EnergyPortBlockEntity`, see "Own energy
  ports" below), heat ports a `HeatPortBlockEntity` (`getHeat()`).
- Finding ports: a late multiblock core gets them from `LateMultiblockPattern.validate(level, corePos, facing)`, whose
  result lists `inputs()`, `outputs()`, `energy()` and `heat()` positions. A multiblock of its own checks the block at each
  position with `instanceof MultiblockPortBlock` and `kind()`, then takes the block entity. Call `linkCore(corePos)` on the
  ports you use (the ME pattern port names its machine in the AE2 terminal with it).
- Reading an input: `getItems()` with the open slots `0` to `activeSlots() - 1`, and `tanks()`, the open tanks, drained
  directly. `acceptsItems()` and `acceptsFluids()` follow the mode the player chose.
- Filling an output: `insertOutput(stack, simulate)` for items and `getFluids().fill(stack, action)` for fluids;
  simulate first to know the room.
- Tanks: 1 without an upgrade, 2 with the basic one, 4 with the advanced one (`PortUpgradeItem.tanks(tier)`), each
  `PortUpgradeItem.fluid(tier)` mB. Each tank holds one fluid: a fluid goes into the tank that already holds it, else into
  the first empty one, so a port never holds the same fluid in two tanks. Draining by fluid takes from the tank holding
  it, draining by amount from the first non-empty tank. A recipe input is the sum over all tanks of all input ports.

An own port type extends both classes and gets the window, the upgrade slot, the mode and auto-exchange buttons, saving
and what the item and fluid capabilities expose from them (the registration is the add-on's, see below):

```java
public class MyPortBlock extends MultiblockPortBlock {
    public MyPortBlock(Properties props) { super(Kind.INPUT, props); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MyPortBlockEntity(pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, MY_PORT_BE.get(), ItemFluidPortBlockEntity::serverTick);
    }
}

public class MyPortBlockEntity extends ItemFluidPortBlockEntity {
    public MyPortBlockEntity(BlockPos pos, BlockState state) { super(MY_PORT_BE.get(), pos, state); }

    @Override protected void extraTick(Level level) { /* own work every tick */ }
}
```

The extension points are `extraTick(level)`, `initDefaults(mode, auto)` (call it from the constructor), `tierChanged(tier)`,
`extraFits(tier)` (refuse taking the upgrade out while own contents would not fit) and `tankCount(tier)` (open fewer
tanks, the ME ports open one per slot row). The block inherits the `dark` and `concealed` block state properties, so its
blockstate file lists them. The block entity decides in `getCap(cap, side)` what pipes see (only its own mode and
direction); register that for the add-on's block entity type:

```java
event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MY_PORT_BE.get(), (be, side) -> be.getCap(Capabilities.ItemHandler.BLOCK, side));
event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MY_PORT_BE.get(), (be, side) -> be.getCap(Capabilities.FluidHandler.BLOCK, side));
```

**Own energy ports (API 3).** The cores of Voltex draw energy from the block entity of any `ENERGY` port that implements
`api.MultiblockEnergyPort`: `energyStored()`, `energyCapacity()` and `drawEnergy(max)`, which takes up to `max` FE and
returns how much it took. Voltex's own connector is one such port; an add-on port fed by something else (another mod's
power network, wireless energy) is another. The block extends `MultiblockPortBlock` with `Kind.ENERGY` and returns its
own block entity (and its ticker, if it ticks); the block entity may extend any class, it only implements the interface.
How the port fills itself is its own business. A multiblock of its own draws from its energy ports the same way.

```java
public class MyEnergyPortBlock extends MultiblockPortBlock {
    public MyEnergyPortBlock(Properties props) { super(Kind.ENERGY, props); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MyEnergyPortBlockEntity(pos, state); }
}

public class MyEnergyPortBlockEntity extends BlockEntity implements MultiblockEnergyPort {
    private int stored;   // filled by the port's own logic, saved by the add-on

    public MyEnergyPortBlockEntity(BlockPos pos, BlockState state) { super(MY_ENERGY_PORT_BE.get(), pos, state); }

    @Override public int energyStored()   { return stored; }
    @Override public int energyCapacity() { return 1_000_000; }

    @Override
    public int drawEnergy(int max) {
        int take = Math.min(max, stored);
        if (take > 0) { stored -= take; setChanged(); }
        return take;
    }
}
```

On use the base block opens the block entity's window when it is a `MenuProvider` (writing only the position into the
menu buffer), and when broken it drops the upgrade of Voltex's own connector. A port with a window of another kind, or
contents of its own, overrides `use` and `onRemove`.

**Chemical ports (with Mekanism).** `industrial_core:chemical_input_port` and `industrial_core:chemical_output_port`
carry Mekanism chemicals. Voltex depends on Mekanism optionally: the ports exist only when Mekanism is installed
(`compat.mekanism.ChemicalPorts.MEKANISM`), and their classes in `compat.mekanism` use the Mekanism API, so touch them only
from code that runs with Mekanism (an add-on that requires Mekanism, or a class of yours loaded only when it is present).

- The blocks are `compat.mekanism.ChemicalPortBlock`, a `MultiblockPortBlock` with the role `INPUT` or `OUTPUT` and
  `isChemical()` true. The block entity is `compat.mekanism.ChemicalPortBlockEntity`, an `ItemFluidPortBlockEntity` whose
  item and fluid side is closed (`acceptsItems()` and `acceptsFluids()` are false), so a core that reads items and fluids
  passes it by.
- Tanks: Mekanism chemical tanks, as many as the regular port has fluid tanks (`openTanks()`: 1, 2 or 4 by the port
  upgrade), each `PortUpgradeItem.chemical(tier)` mB (16 000, 64 000, 256 000), one chemical per tank with the same choice
  rule as the fluid tanks. Radioactive chemicals are refused, as in Mekanism's ordinary tanks.
- Outside, the ports expose Mekanism's chemical block capability (`mekanism:chemical_handler`, the same object as
  Mekanism's `Capabilities.CHEMICAL.block()`): the input only takes in, the output only gives out and pushes into its
  neighbours.

Voltex's own machines do not work with chemicals: a chemical port in their structure keeps it from forming, and the core
window says so (`LateMultiblockPattern.Problem.CHEMICAL_PORT`). An add-on machine opts in on its pattern, then finds the
chemical ports among its inputs and outputs:

```java
public static final LateMultiblockPattern MY_REACTOR = new LateMultiblockPattern(1, layers...)
        .acceptsChemicalPorts();

// in the core, with the formed result of MY_REACTOR.validate(level, corePos, facing)
for (BlockPos p : result.inputs())
    if (level.getBlockEntity(p) instanceof ChemicalPortBlockEntity port) {
        port.linkCore(corePos);
        for (IChemicalTank tank : port.chemicalTanks()) { /* read tank.getStack(), take with tank.extract(...) */ }
    }
for (BlockPos p : result.outputs())
    if (level.getBlockEntity(p) instanceof ChemicalPortBlockEntity port) {
        ChemicalStack rest = port.getChemicals().insertChemical(product, Action.SIMULATE);   // room check first
        if (rest.isEmpty()) port.getChemicals().insertChemical(product, Action.EXECUTE);
    }
```

Fill an output through `getChemicals()`, not tank by tank, so the tank rule holds. A multiblock of its own (not on
`LateMultiblockPattern`) checks `isChemical()` on the port block and decides itself.

**Inputs and outputs of the add-on's own (API 3).** A late machine runs a recipe from the items and fluid in its ports
and gives its item and fluid results. An add-on core adds requirements and results of its own (a chemical, data written
into an item, anything else in its ports) by overriding four methods of `LateMachineCoreBlockEntity`. By default they
change nothing, and Voltex's own machines leave them so. They run on the server and know the recipe by `recipe.id()`.

- `addonAvailable(level, recipe)`: how many operations the add-on's own inputs allow.
- `addonRoom(level, recipe)`: how many operations its own outputs have room for.
- `addonResult(recipe)`: true when the recipe makes something only in `onBatchDone`; otherwise the core skips a recipe
  with neither an item nor a fluid result.
- `onBatchDone(level, recipe, ops)`: the end of a batch of `ops` operations, after the recipe's items and fluid are taken
  and its results given. Take the add-on's own inputs and give its own outputs here.

The two counts are asked when a batch is looked for (only for a recipe whose items and fluid are there) and again when it
ends. A batch whose own inputs are gone by then is dropped, as when its items are taken out; one whose own outputs are
full waits, as with a full output port. Keep them cheap: an idle machine asks them for each candidate recipe twice a second.

`structure()` gives the last check of the structure (`formed()` and the port positions by role); `inputPortEntities()` and
`outputPortEntities()` give the block entities of the input and output ports of the formed structure, of every port
type. A machine that writes a record into a matrix in its inputs:

```java
public class MyRecorderEntity extends LateMachineCoreBlockEntity {
    static final int MAX = 64;

    public MyRecorderEntity(BlockPos pos, BlockState state) { super(MyBlockEntities.RECORDER.get(), pos, state); }

    static boolean records(LateRecipe recipe) { return recipe.id().getPath().startsWith("record/"); }

    static int written(ItemStack s) { return s.getOrDefault(MyComponents.RECORDS.get(), 0); }

    /** how many more records the matrices in the inputs can take */
    int matrixRoom() {
        int room = 0;
        for (BlockEntity be : inputPortEntities())
            if (be instanceof ItemFluidPortBlockEntity port)
                for (int i = 0; i < port.activeSlots(); i++) {
                    ItemStack s = port.getItems().getStackInSlot(i);
                    if (s.is(MyItems.MATRIX.get())) room += MAX - written(s);
                }
        return room;
    }

    @Override protected int addonAvailable(Level level, LateRecipe recipe) { return records(recipe) ? matrixRoom() : Integer.MAX_VALUE; }

    @Override protected boolean addonResult(LateRecipe recipe) { return records(recipe); }

    @Override
    protected void onBatchDone(Level level, LateRecipe recipe, int ops) {
        if (!records(recipe)) return;
        for (BlockEntity be : inputPortEntities())
            if (be instanceof ItemFluidPortBlockEntity port)
                for (int i = 0; i < port.activeSlots() && ops > 0; i++) {
                    ItemStack s = port.getItems().getStackInSlot(i);
                    if (!s.is(MyItems.MATRIX.get()) || written(s) >= MAX) continue;
                    int add = Math.min(ops, MAX - written(s));
                    ItemStack copy = s.copy();
                    copy.set(MyComponents.RECORDS.get(), written(s) + add);
                    port.getItems().setStackInSlot(i, copy);   // through the handler, so the port saves it
                    ops -= add;
                }
    }
}
```

- A chemical works the same way: count it in the `chemicalTanks()` of the `ChemicalPortBlockEntity` inputs in
  `addonAvailable`, check the room with `getChemicals().insertChemical(..., Action.SIMULATE)` in `addonRoom`, take and
  give it in `onBatchDone` (the pattern needs `acceptsChemicalPorts()`).
- A catalyst needs no hook. In a recipe the add-on builds in code (its own `LateRecipe.Source`), an item with count 0
  must be in the inputs and is never taken. A batch runs no more operations than there are such items in the inputs, so
  a machine with parallel upgrades wants one catalyst for each parallel operation.

**Upgrade kinds (API 3).** Voltex has three kinds of late multiblock upgrade blocks: parallel, speed and no pause
(`api.VoltexUpgradeKinds.PARALLEL`, `SPEED`, `NO_PAUSE`). An add-on registers kinds of its own, makes upgrade blocks of
them and takes them in the bay slots of its own machines. Register a kind before its blocks are made; a static field is
enough.

```java
public static final UpgradeKind EFFICIENCY = VoltexUpgradeKinds.register(
        ResourceLocation.fromNamespaceAndPath("mymod", "efficiency"), 3,                     // id, tiers 1 to 3
        ResourceLocation.fromNamespaceAndPath("mymod", "block/upgrade_sign_efficiency"),       // card sign
        ResourceLocation.fromNamespaceAndPath("mymod", "block/upgrade_sign_efficiency_glow"),  // its lit part, or null
        "upgrade_kind.mymod.efficiency");                                                      // name key

// one block per tier
BLOCKS.register("efficiency_upgrade_2",
        () -> new MechanismUpgradeBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), EFFICIENCY, 2));

// bay slot 'e' takes the add-on's kind, 'a' an upgrade of any kind; both take casing for an empty slot
public static final LateMultiblockPattern MY_REACTOR = new LateMultiblockPattern(1,
        new String[]{"PPP", "PCP", "PPP"},
        new String[]{"CKC", "CCe", "CCC"},
        new String[]{"CCC", "CCa", "CCC"})
        .bayKind('e', EFFICIENCY)
        .bayAny('a');

// the tier in the formed machine, 0 without one
int tier = result.level(EFFICIENCY);                 // from MY_REACTOR.validate(level, corePos, facing)
int same = coreBlockEntity.upgradeLevel(EFFICIENCY);  // in a LateMachineCoreBlockEntity subclass
```

- `bayKind(symbol, kinds...)` takes one or more kinds, `bayAny(symbol)` any registered kind, Voltex's included. Any
  symbol but the built-in ones (`C G M K . P U p s n F`) can be declared; a symbol of the schema left undeclared stops
  the pattern on first use.
- The built-in symbols keep their meaning: `M` and `U` take only Voltex's kinds, `p`, `s` and `n` one Voltex kind each.
  Voltex's own machines never take an add-on kind.
- A machine takes one upgrade of each kind; a second one keeps it from forming (`Problem.DUPLICATE_UPGRADE`).
- `Result.upgrades()` maps every kind in the machine to its tier, Voltex's kinds included. Voltex applies only its own
  kinds; the effect of an add-on kind is the add-on core's work.
- The block: `kind()` is null for an add-on kind, `upgradeKind()` gives the kind, `tier()` the tier. It hides inside a
  formed framed machine like Voltex's (`HIDDEN`). The item, the loot table, the mineable tag and the blockstate file (one
  `""` variant is enough) are the add-on's; override `appendHoverText` for a tooltip.
- The core window lists the upgrades of add-on kinds by name, with the tier as a Roman numeral (none for a kind with one
  tier). Put the name key into the add-on's lang files.

**Framed add-on machines on the Voltex renderer (client, API 3).** A framed pattern (`LateMultiblockPattern.framed`)
can be drawn by the same renderer as Voltex's late machines: the pieces under hidden ports and upgrades, the moving light
and parts, the port faces, the bay cards and their tier lamps, and the formed view in the guide panel.

```java
// client setup
FramedMachines.register(MyBlocks.REACTOR_CORE.get(), MyPatterns.MY_REACTOR,
        ReactorPieces.SOCKET_PART, ReactorPieces.CARD_PART,
        ResourceLocation.fromNamespaceAndPath("mymod", "live/reactor.json"), 3, 4);   // reach sideways, up or down

// EntityRenderersEvent.RegisterRenderers
event.registerBlockEntityRenderer(MY_CORE_BE.get(), FramedMachines.renderer());
```

The core block is a `LateMachineCoreBlock` (it needs `FACING`, `FORMED` and `LIT`). `SOCKET_PART` and `CARD_PART` give,
for each place of the pattern (`LateMultiblockPattern.place`), the frame part drawn under a hidden port or upgrade there,
or -1. The card part is the bay piece without its floor and tier lamps: the card and the lamps fill that gap. In a guide
chapter, a structure whose `"model"` is the core block's id (`"mymod:reactor_core"`) shows the formed machine working.

The live data (`live/<machine>.json` in the add-on's assets) is what the model exporter writes:

```json
{
  "texture": "mymod:block/reactor_formed/live",
  "atlas": [256, 256],
  "groups": {
    "card": { "period": 16,
              "quads": [{ "cell": 23, "dir": "west", "p": [-0.8125, 1.9375, -0.8125, ...], "uv": [0, 0, 10, 10] }],
              "kinds": { "efficiency_upgrade_1": [[50, 54, 60, 54], [70, 54, 80, 54]] } },
    "lamp": { "period": 8,
              "quads": [{ "cell": 23, "dir": "west", "p": [...], "uv": [0, 0, 2, 3] }],
              "kinds": { "mechanism_parallel_1": [[243, 226, 249, 226]], "mechanism_parallel_2": [...], "mechanism_parallel_3": [...] } }
  }
}
```

- `texture` is the live atlas on the block atlas, `atlas` its size in texels.
- A quad is four corners `p` in the core's block coordinates for the machine facing south (top left, bottom left, bottom
  right, top right as seen from outside), its face `dir`, the place of its `cell` and its texel rectangle `uv` in the
  group's tile.
- A frame is the atlas position of the base tile (drawn in the cell's light) and of the glow tile (drawn at full light),
  -1 for a tile the frame does not have. A list of frames is the working frames in order, then the stopped one.
- For a hidden upgrade in a quad's cell the renderer takes the frames under the block's full id, then under its path.
  An add-on kind without frames still shows: in a group whose name starts with `card` its quad shows the kind's sign
  texture stretched over it (and the glow texture at full light); in a group whose name starts with `lamp` its lamps
  take the parallel frames of its tier (`mechanism_parallel_1` to `_3`, a tier above 3 as 3), so the lamp group should
  carry those. Draw the card as one quad over the whole tile and keep the sign opaque: it covers the slot's recess.
  Voltex's own kinds have no such fallback: a slot that takes them (`U`, `p`, `s`, `n`, `bayAny`) needs their frames in
  the export (`mechanism_parallel_1` to `_3`, `mechanism_speed_1` to `_3`, `mechanism_no_pause`), as Voltex's machines have.
- Groups with `frames` instead of `kinds` are the moving light, drawn whatever stands in the cells; a moving part adds
  `sets` and `steps`.

**Socket faces of add-on port blocks (client, API 4).** A port block of an add-on standing concealed in a socket of a
formed machine on the framed renderer (Voltex's late machines, the cryo chamber, the miners, the electromagnet, and
add-on machines on `FramedMachines`) shows the face of its role unless the machine's live data has a face for it.
`api.client.PortFaces` gives the block a face of its own there, on every such machine:

```java
// client setup (FMLClientSetupEvent)
PortFaces.register(
        ResourceLocation.fromNamespaceAndPath("mymod", "advanced_input_port"),             // the port block's full id
        ResourceLocation.fromNamespaceAndPath("mymod", "block/advanced_input_port"),       // its face
        ResourceLocation.fromNamespaceAndPath("mymod", "block/advanced_input_port_glow")); // its lit part, or null
```

- The renderer takes the face registered for the block's full id first, then the machine's live data for the block,
  then the face of its role. Exception: in the add-on's own machines (live data whose texture is in the port block's
  namespace) a face the export already drew for that port stays, so registering for Voltex's machines does not change
  them.
- The face is a 16 x 16 texture on the block atlas (anything under the add-on's `textures/block/` is there by itself).
  Its inner 14 x 14 texels fill the socket's 14 x 14 recess texel for texel, upright as seen from outside, in the cell's
  light with the face shade; the outer ring is under the socket's frame, so the port block's own texture serves as it
  is. The glow texture is drawn over it at full light. It stands still whether the machine works or not, like Voltex's
  port faces, and keeps its own colours (Voltex's faces are recoloured to each machine's casing by the export).
- Registering again with the same face changes nothing; a different face replaces it with a warning. Voltex's own port
  blocks cannot be given another face. The class holds only ids, so the call is harmless on a dedicated server.

**Guide panel models (client).** `api.client.GuideModels.register("mymod:reactor", coreBlockId, (pose, buffers, ticks) -> ...)`
and use `"model": "mymod:reactor"` in the structure element of the add-on's guide chapter.

## Equipment and machines

**Power suit.** Implement `api.PowerSuitArmor` on armour drawn with `client.armor.PowerSuitModel.forSlot(slot)`:
Voltex hides the player's head under the helmet and draws the suit arm in first person. Energy shows in the armour HUD by
itself for any armour with the item energy capability (`Capabilities.EnergyStorage.ITEM`, registered by the add-on).

**Shared upgrades.** `VoltexUpgrades.allow(UpgradeTargets.Shared.ACCELERATOR, MyBlocks.PRESS)`: the machine's upgrade
slots check `UpgradeTargets.works`, the machine applies the effect itself (for example with `MachineUpgrades.scan`),
and the upgrade tooltip lists the machine.

**Add-on upgrades in Voltex's machines (API 5).** An item of the add-on that implements `api.AddonUpgrade` goes into
the upgrade slots of every Voltex machine it names, and the machine reads it there with its own upgrades. Nothing has to
be registered.

```java
public class WaterCardItem extends Item implements AddonUpgrade {
    public static final ResourceLocation PURITY = ResourceLocation.fromNamespaceAndPath("mymod", "purity");

    @Override
    public boolean worksIn(Block machine) {                       // which machines take it
        return machine == ModBlocks.ORE_WASHER.get() || machine == MyBlocks.WASHER.get();
    }

    @Override
    public void apply(ItemStack stack, UpgradeEffects effects) {  // what one stack gives
        effects.endlessFluid(Fluids.WATER)                        // input tanks that take water stay full
               .multiplyEnergy(1.1f)                              // as an accelerator does; also multiplyTime, parallel
               .add(PURITY, stack.getCount());                    // a value of the add-on's own
    }

    @Override
    public void tick(ItemStack stack, ServerLevel level, BlockPos pos, BlockEntity machine) {
        // anything else, on the machine's server tick
    }
}
```

- The machines with upgrade slots take it: the processing machines, the electric furnace, the phase splitter, the rod
  fabricator, the capsule filler, the fluid enricher, the liquefier, the crystallizer, the ore washer, the cultivators,
  the stone generator, the bioreactor, the blast furnace, the fluid generators and the miner core. The restructors and
  the matter fabricator have no such slots.
- Speed, energy and parallels add to Voltex's own: time and energy multiply, of the parallels the most is taken.
  `apply` is called once per stack (also on the client for the window); read `stack.getCount()` for a stack that adds up.
- An endless fluid keeps every input tank of the machine that takes it full: the ore washer, the cultivators and the
  bioreactor (water), the stone generator (water and lava), the capsule filler, the fluid enricher and the crystallizer
  (their input tank), the miner core (drilling fluid). An endless tank never feeds a pipe: these tanks only take fluid
  in, and the crystallizer, whose tank pipes can drain, shuts it to them while it holds an endless fluid.
- Values of the add-on's own are summed over the stacks; Voltex's machines read none of them. An add-on machine that
  takes its snapshot with `MachineUpgrades.scan` reads them with `value(id)`, checks `endless(fluid)`, and calls
  `keepFull(tank)` and `tickAddons(level, pos, this)` itself; a machine with its own slot rules asks
  `UpgradeTargets.addon(block, stack)`.
- `tick` runs every server tick of the machine, working or not, for every stack in its slots. The tooltip is the
  add-on's.

**Wind turbine rotors.** Voltex has one rotor; any item can become another. It goes into the nacelle the same way, gets
a tooltip with its numbers and is drawn on the turbine with the Voltex blades, so no model is needed.

```java
VoltexWind.rotor(ResourceLocation.fromNamespaceAndPath("mymod", "steel_rotor"), 1.5f, 3f, 0xB0C4DE);
```

From a pack, in a KubeJS startup script (the item itself can be a KubeJS item):

```js
ICStartupEvents.windRotor(event => {
  event.register('kubejs:steel_rotor', { output: 1.5, radius: 3, tint: 0xB0C4DE })
})
```

- `output` multiplies the turbine output and its cap (the basic rotor 1, cap 500 FE/t). Clamped to 0.01..1000.
- `radius` is the blade length in blocks (the basic rotor 2.5). The free room the nacelle needs and the drawn blades grow
  with it: up to 2.5 needs 5×5, 3.5 needs 7×7 and so on. Clamped to 1..6.
- `tint` is an RGB colour over the blades; `texture` (optional) is a full texture path with the layout of
  `industrial_core:textures/block/wind_turbine.png` for own blade colours.

The base grows its buffer and output with the inflow, so strong rotors do not lose energy there.

**Covers.** A block that should hide inside a cover like Voltex cables adds the `Covers.COVERED` property, a block entity
implementing `CoverHolder`, and the `Covers` helpers for shape, light and mining. The client model wrapper and the tint
handler pick such blocks up by the property.
