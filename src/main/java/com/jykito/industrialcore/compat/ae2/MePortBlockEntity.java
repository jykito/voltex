package com.jykito.industrialcore.compat.ae2;
import net.minecraft.core.HolderLookup;

import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.StorageHelper;
import com.jykito.industrialcore.block.entity.ItemFluidPortBlockEntity;
import com.jykito.industrialcore.block.entity.MePortAccess;
import com.jykito.industrialcore.block.entity.ModBlockEntities;
import com.jykito.industrialcore.item.upgrade.PortUpgradeItem;
import com.jykito.industrialcore.menu.MePortMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;


/**
 * Shared by the ME ports: an AE2 grid node (needs a channel), the node life cycle, status for the window and
 * exchange with network storage paid with network energy. The exchange itself is in {@link #meWork}, once every {@link #INTERVAL} ticks.
 * <p>
 * The mode is always "items + fluid", no auto-exchange with neighbours: the port works with the network. Tanks up to {@link #maxTanks()}:
 * as many are open as there are open slot rows (9 slots one tank, 18 two, 27 three), each one's volume from the upgrade
 * (see {@link #tankCount}; the tanks are the base port's).
 */
abstract class MePortBlockEntity extends ItemFluidPortBlockEntity implements IInWorldGridNodeHost, IActionHost, MePortAccess {

    protected static final int INTERVAL = 5;

    protected final IManagedGridNode node;
    private final IActionSource source = IActionSource.ofMachine(this);
    private int timer;
    /** On the client the status arrives with the block: there is no node there. */
    private boolean clientOnline;

    protected MePortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ME_PORT_BE.get(), pos, state);
        node = GridHelper.createManagedNode(this, Listener.INSTANCE)
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .setIdlePowerUsage(2)
                .setInWorldNode(true)
                .setVisualRepresentation(state.getBlock())
                .setTagName("me_node");
        initDefaults(MODE_BOTH, false);
    }

    protected abstract void meWork(IGrid grid);

    /**
     * Open tanks: one per open slot row, up to {@link #maxTanks()}. The tanks themselves, their volume, the fill rule and the
     * "the upgrade comes out only if the closing tanks are empty" check are the base port's.
     */
    @Override public int tankCount(int tier) { return Math.max(1, Math.min(maxTanks(), PortUpgradeItem.slots(tier) / 9)); }

    /** An ME port's mode is fixed. */
    @Override public boolean toggleMode() { return false; }

    @Override
    protected void extraTick(Level level) {
        if (++timer < INTERVAL) return;
        timer = 0;
        IGrid grid = node.getGrid();
        if (grid != null && node.isActive()) meWork(grid);
    }

    /** Take from the network, paying with network energy; returns how much was actually taken. */
    protected long extract(IGrid grid, AEKey key, long amount) {
        if (amount <= 0) return 0;
        return StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(), key, amount, source, Actionable.MODULATE);
    }

    /** Put into the network, paying with network energy; returns how much was accepted. */
    protected long insert(IGrid grid, AEKey key, long amount) {
        if (amount <= 0) return 0;
        return StorageHelper.poweredInsert(grid.getEnergyService(), grid.getStorageService().getInventory(), key, amount, source, Actionable.MODULATE);
    }

    // ── window ──

    @Nullable @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new MePortMenu(id, inv, this);
    }

    @Override
    public int meStatus() {
        boolean online = level != null && !level.isClientSide ? node.isActive() : clientOnline;
        return online ? 2 : 1;
    }

    // ── node ──

    @Override public IGridNode getGridNode(Direction dir) { return node.getNode(); }
    @Override public IGridNode getActionableNode() { return node.getNode(); }

    @Override
    public void onLoad() {
        super.onLoad();
        GridHelper.onFirstTick(this, be -> be.node.create(be.getLevel(), be.getBlockPos()));
    }

    @Override public void setRemoved() { super.setRemoved(); node.destroy(); }
    @Override public void onChunkUnloaded() { super.onChunkUnloaded(); node.destroy(); }

    // ── saving and sync: the status; tanks of old saves ──

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        node.saveToNBT(tag);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        node.loadFromNBT(tag);
        clientOnline = tag.getBoolean("meOnline");
        initDefaults(MODE_BOTH, false);   // the mode is fixed, even if the save says otherwise
        // ME ports saved before the base port had several tanks kept their second and third tank in "meTanks"
        if (!tag.contains("extraTanks") && tag.contains("meTanks")) {
            ListTag list = tag.getList("meTanks", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size() && i + 1 < PortUpgradeItem.MAX_TANKS; i++) getTank(i + 1).readFromNBT(registries, list.getCompound(i));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag t = super.getUpdateTag(registries);
        t.putBoolean("meOnline", node.isActive());
        return t;
    }

    private static final class Listener implements IGridNodeListener<MePortBlockEntity> {
        static final Listener INSTANCE = new Listener();
        @Override public void onSaveChanges(MePortBlockEntity be, IGridNode n) { be.setChanged(); }
        @Override public void onStateChanged(MePortBlockEntity be, IGridNode n, IGridNodeListener.State state) { be.sync(); }
    }
}
