package com.jykito.industrialcore.api;

/**
 * Entry point of the Voltex API for add-ons. Everything listed here stays compatible within Voltex 3.x;
 * {@link #VERSION} goes up when something is added. See API.md in the repository for examples.
 * <ul>
 *   <li>{@link VoltexNanites}: nanite classes, scientist topics, rare traits, chamber surroundings.</li>
 *   <li>{@link VoltexUpgrades}: shared machine upgrades (accelerator, parallel, pushers, pullers) in add-on machines.</li>
 *   <li>{@link AddonUpgrade} / {@link UpgradeEffects}: upgrade items of an add-on in the upgrade slots of Voltex's
 *       machines: speed, energy, parallels, endless input fluids, values of the add-on's own and a tick of its own.</li>
 *   <li>{@link VoltexWind}: wind turbine rotors (packs: the KubeJS startup event {@code ICStartupEvents.windRotor}).</li>
 *   <li>{@link WandAssemblable}: multiblocks the structure wand completes.</li>
 *   <li>{@code LateMachineCoreBlock} / {@code LateMachineCoreBlockEntity} / {@code LateMultiblockPattern}: machines on the
 *       late multiblock logic, with own frame blocks, sockets and concealed (model-drawn) structures, and recipes that
 *       need and make things of the add-on's own (the core's {@code addonAvailable}, {@code addonRoom},
 *       {@code addonResult} and {@code onBatchDone}).</li>
 *   <li>{@link VoltexUpgradeKinds} / {@link UpgradeKind}: add-on kinds of late multiblock upgrade blocks, made with
 *       {@code new MechanismUpgradeBlock(props, kind, tier)}, taken in an add-on pattern's own bay slots
 *       ({@code LateMultiblockPattern.bayKind} / {@code bayAny}), read with {@code Result.level(kind)} or
 *       {@code LateMachineCoreBlockEntity.upgradeLevel(kind)}, listed in the core window and shown as bay cards.</li>
 *   <li>{@link com.jykito.industrialcore.api.client.FramedMachines}: add-on late machines drawn piece by piece by the
 *       Voltex renderer, bay cards and tier lamps included (client).</li>
 *   <li>{@link com.jykito.industrialcore.api.client.PortFaces}: socket faces of an add-on's port blocks in the formed
 *       machines of the Voltex renderer, Voltex's own included (client).</li>
 *   <li>Multiblock ports, for add-on multiblocks that accept Voltex ports and for add-on port types:
 *       {@code block.custom.MultiblockPortBlock} (the role is {@code kind()}: INPUT, OUTPUT, ENERGY, HEAT; {@code CONCEALED}),
 *       {@code block.entity.ItemFluidPortBlockEntity} (input or output by {@code isOutput()}, {@code mode()},
 *       {@code getItems()} / {@code activeSlots()}, {@code tanks()} / {@code openTanks()} / {@code getTank(int)},
 *       {@code getFluids()} with the tank choice rule, {@code insertOutput}, {@code linkCore}, and the protected
 *       extension points {@code extraTick}, {@code initDefaults}, {@code tierChanged}, {@code extraFits}, {@code tankCount}),
 *       {@link MultiblockEnergyPort} (what a core draws energy from: Voltex's {@code block.entity.EnergyPortBlockEntity}
 *       or the block entity of an add-on energy port), {@code block.entity.HeatPortBlockEntity}
 *       ({@code getHeat()}), {@code item.upgrade.PortUpgradeItem} (the numbers per tier). A core finds its ports with
 *       {@code LateMultiblockPattern.validate}: {@code Result.inputs() / outputs() / energy() / heat()}; a multiblock of
 *       its own checks {@code MultiblockPortBlock.kind()} on the block and the block entity class at each position.</li>
 *   <li>Chemical ports, registered only when Mekanism is installed (use them only from code that needs Mekanism):
 *       {@code compat.mekanism.ChemicalPortBlock} (an input or output port with {@code isChemical()} true) and
 *       {@code compat.mekanism.ChemicalPortBlockEntity} ({@code chemicalTanks()} / {@code getChemicalTank(int)}, Mekanism
 *       merged chemical tanks counted by the port upgrade, each holding one chemical of any kind; {@code insertChemical}
 *       and the typed handlers {@code getGases()}, {@code getInfusions()}, {@code getPigments()}, {@code getSlurries()}
 *       with the tank choice rule; {@code chemicalCapacity()}). Voltex's own machines refuse them; an add-on pattern
 *       takes them with {@code LateMultiblockPattern.acceptsChemicalPorts()}. {@code compat.mekanism.ChemicalPorts.MEKANISM}
 *       tells whether they exist.</li>
 *   <li>{@link PowerSuitArmor}: armour drawn with the Voltex power suit model.</li>
 *   <li>{@link com.jykito.industrialcore.api.client.GuideModels}: formed multiblock models in the guide panel (client).</li>
 *   <li>{@code block.custom.cover.Covers} / {@code CoverHolder}: blocks that can hide inside a cover, like cables.</li>
 *   <li>{@link RestructorRecipeRegistry}, {@code api.solar.SolarPanelRegistry}: restructor recipes and solar panels.</li>
 * </ul>
 * Open without any API: Voltex recipe types in data packs, restructor catalysts (any {@code CatalystItem}), the heat
 * capability ({@code heat.HeatCapability}), guide chapters from any mod ({@code assets/industrial_core/guide/<lang>/}).
 */
public final class VoltexApi {
    /**
     * 1: first public API (Voltex 3.0.4).
     * 2: multiblock ports in the API (port block and block entity, input/output role, finding ports) and ports with
     *    up to four tanks by upgrade, one fluid per tank.
     * 3: add-on upgrade kinds for late multiblocks ({@link VoltexUpgradeKinds}, {@link UpgradeKind}, upgrade blocks of any
     *    kind, the pattern's {@code bayKind} / {@code bayAny} slots, {@code Result.level}, the core's {@code upgradeLevel}),
     *    listed in the core window and drawn as bay cards; add-on machines on the Voltex framed renderer
     *    ({@code api.client.FramedMachines}); add-on energy ports, whose block entity implements {@link MultiblockEnergyPort};
 *    inputs and outputs of the add-on's own in late machines (the core's {@code addonAvailable}, {@code addonRoom},
 *    {@code addonResult}, {@code onBatchDone}, {@code structure()} and the port block entities).
     *    On Forge 1.20.1 also the chemical input and output ports (with Mekanism),
     *    which a late pattern takes only with {@code acceptsChemicalPorts()}; the NeoForge 1.21.1 build has them since 2.
     * 4: socket faces of an add-on's port blocks in formed late machines ({@code api.client.PortFaces}, client).
     * 5: add-on upgrade items in the upgrade slots of Voltex's machines ({@link AddonUpgrade}, {@link UpgradeEffects};
     *    {@code MachineUpgrades.addons()}, {@code endless}, {@code value}, {@code keepFull}, {@code tickAddons};
     *    {@code UpgradeTargets.addon}).
     */
    public static final int VERSION = 5;

    private VoltexApi() {}
}
