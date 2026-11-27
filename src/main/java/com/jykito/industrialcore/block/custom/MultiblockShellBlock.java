package com.jykito.industrialcore.block.custom;
import com.mojang.serialization.MapCodec;

import com.jykito.industrialcore.block.entity.MagnetPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The blocks the electromagnet is built of: the structural block and the coil holder. Plain blocks: once the magnet
 * forms, its core turns them into {@link ElectromagnetFrameBlock}, which shows their pieces of the model (a holder's
 * piece takes the coil in and out), and back when it comes apart.
 * <p>
 * The block entity is kept, though it no longer does anything: blocks of old magnets carry it in their saves, and the
 * wrench takes only blocks with one. Old worlds load blocks the old magnet hid ({@code formed=true}) as plain blocks.
 */
public class MultiblockShellBlock extends BaseEntityBlock {

    /** 1.21: block codec. Vanilla does not call it for mod blocks; there is one block instance, so unit is exact. */
    @Override
    protected MapCodec<? extends MultiblockShellBlock> codec() { return MapCodec.unit(this); }

    public MultiblockShellBlock(Properties props) {
        super(props);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MagnetPortBlockEntity(pos, state);   // inert, kept for old saves and the wrench
    }
}
