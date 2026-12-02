package com.jykito.industrialcore.api;

/**
 * Entry point of the Voltex API for add-ons. Everything listed here stays compatible within Voltex 3.x;
 * {@link #VERSION} goes up when something is added. See API.md in the repository for examples.
 * <ul>
 *   <li>{@link VoltexNanites}: nanite classes, scientist topics, rare traits, chamber surroundings.</li>
 *   <li>{@link VoltexUpgrades}: shared machine upgrades (accelerator, parallel, pushers, pullers) in add-on machines.</li>
 *   <li>{@link VoltexWind}: wind turbine rotors (packs: the KubeJS startup event {@code ICStartupEvents.windRotor}).</li>
 *   <li>{@link WandAssemblable}: multiblocks the structure wand completes.</li>
 *   <li>{@code LateMachineCoreBlock} / {@code LateMachineCoreBlockEntity} / {@code LateMultiblockPattern}: machines on the
 *       late multiblock logic, with own frame blocks, sockets and concealed (model-drawn) structures.</li>
 *   <li>{@link VoltexUpgradeKinds} / {@link UpgradeKind}: add-on kinds of late multiblock upgrade blocks, made with
 *       {@code new MechanismUpgradeBlock(props, kind, tier)}, taken in an add-on pattern's own bay slots
 *       ({@code LateMultiblockPattern.bayKind} / {@code bayAny}), read with {@code Result.level(kind)} or
 *       {@code LateMachineCoreBlockEntity.upgradeLevel(kind)}, listed in the core window and shown as bay cards.</li>
 *   <li>{@link com.jykito.industrialcore.api.client.FramedMachines}: add-on late machines drawn piece by piece by the
 *       Voltex renderer, bay cards and tier lamps included (client).</li>
 *   <li>Multiblock ports, for add-on multiblocks that accept Voltex ports and for add-on port types:
 *       {@code block.custom.MultiblockPortBlock} (the role is {@code kind()}: INPUT, OUTPUT, ENERGY, HEAT; {@code CONCEALED}),
 *       {@code block.entity.ItemFluidPortBlockEntity} (input or output by {@code isOutput()}, {@code mode()},
 *       {@code getItems()} / {@code activeSlots()}, {@code tanks()} / {@code openTanks()} / {@code getTank(int)},
 *       {@code getFluids()} with the tank choice rule, {@code insertOutput}, {@code linkCore}, and the protected
 *       extension points {@code extraTick}, {@code initDefaults}, {@code tierChanged}, {@code extraFits}, {@code tankCount}),
 *       {@code block.entity.EnergyPortBlockEntity} ({@code getEnergy()}), {@code block.entity.HeatPortBlockEntity}
 *       ({@code getHeat()}), {@code item.upgrade.PortUpgradeItem} (the numbers per tier). A core finds its ports with
 *       {@code LateMultiblockPattern.validate}: {@code Result.inputs() / outputs() / energy() / heat()}; a multiblock of
 *       its own checks {@code MultiblockPortBlock.kind()} on the block and the block entity class at each position.</li>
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
     *    ({@code api.client.FramedMachines}).
     */
    public static final int VERSION = 3;

    private VoltexApi() {}
}
