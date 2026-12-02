package com.jykito.industrialcore.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Industrial miner frame's block entity: it holds and exposes nothing.
 * <p>
 * The frame used to remember its core and forward the core's energy, drill fluid and output to pipes and cables on its
 * faces. Since the miner takes everything through port blocks in its plinth sockets (like the late machines) it stays
 * only so the frames of old worlds load and so the wrench, which picks up blocks with a block entity, still takes the
 * frame. The core position old worlds saved is ignored.
 */
public class IndustrialMinerFrameBlockEntity extends BlockEntity {

    public IndustrialMinerFrameBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INDUSTRIAL_MINER_FRAME_BE.get(), pos, state);
    }
}
