package com.jykito.industrialcore.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cryo chamber casing's block entity: it holds and exposes nothing.
 * <p>
 * The casing used to forward the core's heat, energy, fluids and items to pipes and cables on its faces. Since the
 * chamber takes everything through port blocks in its plinth sockets (like the late machines) nothing links it any
 * more; it stays registered so the casing of old worlds loads (their stored core link is dropped on the next save), and
 * so the wrench, which picks up blocks with a block entity, still takes the casing.
 */
public class CryoCasingBlockEntity extends BlockEntity {

    public CryoCasingBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRYO_CASING_BE.get(), pos, state);
    }
}
