package com.jykito.industrialcore.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The block entity of the electromagnet's structural blocks and coil holders. It used to be the old magnet's port: once
 * formed, the bottom platform passed pipes, cables and hubs through to the core. The magnet now takes everything
 * through the standard port blocks in its plinth sockets, so this stores nothing and exposes nothing (what old worlds
 * saved in it, the core's position, is ignored). It stays registered so blocks of old magnets load, and so the wrench,
 * which takes only blocks with a block entity, still takes these.
 */
public class MagnetPortBlockEntity extends BlockEntity {

    public MagnetPortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MAGNET_PORT_BE.get(), pos, state);
    }
}
