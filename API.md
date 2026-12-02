# Voltex API

Voltex 3.0.4 opens a set of extension points for add-ons. Everything below stays compatible within Voltex 3.x.
The API version is `com.jykito.industrialcore.api.VoltexApi.VERSION` (1 for Voltex 3.0.4, 2 adds the multiblock ports,
3 adds add-on upgrade kinds for late multiblocks and add-on machines on the framed renderer).

This is the Forge 1.20.1 edition. The NeoForge 1.21.1 edition is `API.md` on the `neoforge-1.21.1` branch.

Add Voltex as a required dependency in `mods.toml` (`modId = "industrial_core"`, `mandatory = true`,
`versionRange = "[3.0.4,4)"`) and compile against the Voltex jar.
Call the registration methods during mod setup (common side) unless noted otherwise.

## Open without any API

- **Recipes.** All Voltex machine recipe types load from data packs (`industrial_core:machine_recipe` with a
  `machine_type`, `industrial_core:assembling`, and the others). KubeJS schemas exist for all of them.
- **Restructor catalysts.** The catalyst slot accepts any `item.custom.CatalystItem`; a restructor recipe names its
  catalyst by item id in the `catalyst` field. An add-on registers its own `CatalystItem` and puts recipes in a data pack.
- **Heat.** `heat.HeatCapability.HEAT` with `heat.IHeatHandler`: blocks exposing it connect to Voltex heat pipes.
- **Guide chapters.** Each `assets/industrial_core/guide/<lang>/<file>.json` from any mod is a chapter of the Voltex guide
  panel; chapters go in file name order (Voltex uses `01_` to `11_`). Start the file name with a number and your mod id,
  for example `50_mymod_reactor.json`, so it never replaces a chapter of Voltex or another add-on. Put
  `"addon": "My Mod"` into the chapter: its tab gets a mark and that name, and the name heads the chapter's entry list. A chapter missing in the
  player's language is taken from `en_us`, so an English-only chapter is seen by everyone.
- **Energy, items, fluids.** Standard Forge capabilities: Voltex cables, hubs and ports work with add-on blocks.

## Nanites: `api.VoltexNanites`

**New nanite classes**, the way add-ons bring new bee species. A class says what feed makes a strain of it, what that
feed selects for, how far and how fast the selection goes. Voltex breeds it in the evolution chamber and lists it in the
atlas; the strain works in the add-on's own machines.

```java
NaniteGenome.Kind WATCHER = VoltexNanites.kind(new ResourceLocation("mymod", "watcher"))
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

**Scientist topics.** `VoltexNanites.scientistTopic("reactor", 0.6f, new ResourceLocation("mymod", "data_card_reactor"), 0x9BE57A)`.
Samples go into the item tag `industrial_core:nanite_research/reactor`, the name into `nanite_theme.industrial_core.reactor`.
The card item is an add-on `DataCardItem("reactor", props)`.

**Rare traits and chamber surroundings.**

```java
ResourceLocation NEAR_REACTOR = new ResourceLocation("mymod", "near_reactor");
VoltexNanites.environment(NEAR_REACTOR, (level, chamber) -> MyReactors.runningNear(level, chamber, 8));
VoltexNanites.trait(new ResourceLocation("mymod", "radioresistant"), 0xFF9BE57A, (genome, kind, target, env, counters) -> {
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

`LateMultiblockPattern` takes the schema layer by layer: `C` casing (or any port), `G` glass, `M` mechanism,
`K` core, `.` anything, and `P` socket (a port, or casing as a blank plug).

- `.withBlocks(MyBlocks.FRAME, null)` uses the add-on's own frame block instead of the Voltex casing.
- `.concealed()` marks a machine drawn by one model from the core, like the industrial miner. Ports then go into sockets
  only and are hidden when the structure forms (`MultiblockPortBlock.CONCEALED`): not drawn, but solid, clickable and
  working. The core shows them again when the structure breaks or the core is removed.
- Override `onFormedChanged(level, formed)` in the block entity to hide or show the add-on's own frame blocks.
- The renderer reads `isFormedForRender()` and `socketPorts()` (the port block id in each socket in schema order, or `""`)
  to draw a matching hatch for each port.

**Ports.** The Voltex multiblock ports are part of the API (version 2): an add-on multiblock can take Voltex ports, and an
add-on can bring its own port types.

- A port is any `block.custom.MultiblockPortBlock`. Its role is `kind()`: `INPUT`, `OUTPUT`, `ENERGY` or `HEAT`.
  Item and fluid ports carry a `block.entity.ItemFluidPortBlockEntity` (`isOutput()` tells the direction), energy ports an
  `EnergyPortBlockEntity` (`getEnergy()`), heat ports a `HeatPortBlockEntity` (`getHeat()`).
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
and the item and fluid capabilities from them:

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
blockstate file lists them.

**Upgrade kinds (API 3).** Voltex has three kinds of late multiblock upgrade blocks: parallel, speed and no pause
(`api.VoltexUpgradeKinds.PARALLEL`, `SPEED`, `NO_PAUSE`). An add-on registers kinds of its own, makes upgrade blocks of
them and takes them in the bay slots of its own machines. Register a kind before its blocks are made; a static field is
enough.

```java
public static final UpgradeKind EFFICIENCY = VoltexUpgradeKinds.register(
        new ResourceLocation("mymod", "efficiency"), 3,                       // id, tiers 1 to 3
        new ResourceLocation("mymod", "block/upgrade_sign_efficiency"),       // card sign
        new ResourceLocation("mymod", "block/upgrade_sign_efficiency_glow"),  // its lit part, or null
        "upgrade_kind.mymod.efficiency");                                     // name key

// one block per tier
BLOCKS.register("efficiency_upgrade_2",
        () -> new MechanismUpgradeBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK), EFFICIENCY, 2));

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
        new ResourceLocation("mymod", "live/reactor.json"), 3, 4);   // reach sideways, up or down

// EntityRenderersEvent.RegisterRenderers
event.registerBlockEntityRenderer(MY_CORE_BE.get(), FramedMachines.renderer());
```

The core block is a `LateMachineCoreBlock` (it needs `FACING`, `FORMED` and `LIT`). `SOCKET_PART` and `CARD_PART` give,
for each place of the pattern (`LateMultiblockPattern.place`), the frame part drawn under a hidden port or upgrade there,
or -1. The card part is the bay piece without its floor and tier lamps: the card and the lamps fill that gap. In a guide
chapter, a structure whose `"model"` is the core block's id (`"mymod:reactor_core"`) shows the formed machine working.

Forge 1.20.1 asks the block entity for the render box. A core block entity that is a `LateMachineCoreBlockEntity` or a
subclass takes the reach given to `register`; a core block entity of another class overrides `getRenderBoundingBox()`
with that reach itself, or the machine disappears as soon as its core leaves the view.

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

**Guide panel models (client).** `api.client.GuideModels.register("mymod:reactor", coreBlockId, (pose, buffers, ticks) -> ...)`
and use `"model": "mymod:reactor"` in the structure element of the add-on's guide chapter.

## Equipment and machines

**Power suit.** Implement `api.PowerSuitArmor` on armour drawn with `client.armor.PowerSuitModel.forSlot(slot)`:
Voltex hides the player's head under the helmet and draws the suit arm in first person. Energy shows in the armour HUD by
itself for any armour with the energy capability.

**Shared upgrades.** `VoltexUpgrades.allow(UpgradeTargets.Shared.ACCELERATOR, MyBlocks.PRESS)`: the machine's upgrade
slots check `UpgradeTargets.works`, the machine applies the effect itself (for example with `MachineUpgrades.scan`),
and the upgrade tooltip lists the machine.

**Wind turbine rotors.** Voltex has one rotor; any item can become another. It goes into the nacelle the same way, gets
a tooltip with its numbers and is drawn on the turbine with the Voltex blades, so no model is needed.

```java
VoltexWind.rotor(new ResourceLocation("mymod", "steel_rotor"), 1.5f, 3f, 0xB0C4DE);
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
