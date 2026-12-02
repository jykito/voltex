package com.jykito.industrialcore.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Miner casing's block entity: it holds and exposes nothing.
 * <p>
 * The casing used to forward the core's energy, drill fluid and output to pipes and cables on its faces. Since the
 * miner takes everything through port blocks in its plinth sockets (like the late machines) it stays only so the casing
 * of old worlds loads and so the wrench, which picks up blocks with a block entity, still takes the casing.
 */
public class MinerCasingBlockEntity extends BlockEntity {

    public MinerCasingBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MINER_CASING_BE.get(), pos, state);
    }
}
