package com.jykito.industrialcore.client.miner;

import com.jykito.industrialcore.block.ModBlocks;
import com.jykito.industrialcore.block.custom.DrillBeaconBlock;
import com.jykito.industrialcore.item.custom.MinerLensItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Drill beacon as an item: the block as it stands, stopped (the block model, then the answer lamps at their stopped
 * frame and the Overworld lens in the socket, as the mock-up's slot icon shows it, from {@link DrillBeaconBER}). It
 * faces east: the slot's display rotation (30, 225, 0) shows the east face on the left and the north face on the right,
 * so the lens is on the left, as in the mock-up. The model is two blocks tall; its middle is moved to the item's
 * middle, and the size in the slot, in hand and on the ground is set by display in models/item/drill_beacon.json. The
 * faces are shaded the way the overworld shades a chunk, as the guide's model view shades the framed machines.
 */
public final class DrillBeaconItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static final Direction[] SIDES = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static DrillBeaconItemRenderer instance;

    public static DrillBeaconItemRenderer get() {
        if (instance == null) instance = new DrillBeaconItemRenderer();
        return instance;
    }

    private DrillBeaconItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        BlockState state = ModBlocks.DRILL_BEACON.get().defaultBlockState().setValue(DrillBeaconBlock.FACING, Direction.EAST);
        ps.pushPose();
        ps.translate(0, -0.5, 0);
        // the block model first: its buffer is closed when the live faces take theirs
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        VertexConsumer solid = buf.getBuffer(RenderType.solid());
        RandomSource rand = RandomSource.create();
        for (Direction side : SIDES) {
            rand.setSeed(42L);
            for (BakedQuad q : model.getQuads(state, side, rand, ModelData.EMPTY, null)) {
                float s = q.isShade() ? shade(q.getDirection()) : 1f;
                solid.putBulkData(ps.last(), q, s, s, s, 1f, light, OverlayTexture.NO_OVERLAY);
            }
        }
        DrillBeaconBER.drawLive(ps, buf, Direction.EAST, DrillBeaconBER.STOPPED, MinerLensItem.LensType.OVERWORLD, light,
                DrillBeaconItemRenderer::shade);
        ps.popPose();
    }

    /** The face shade of the overworld's chunks. */
    private static float shade(Direction face) {
        return switch (face) {
            case DOWN -> 0.5f;
            case UP -> 1f;
            case NORTH, SOUTH -> 0.8f;
            case WEST, EAST -> 0.6f;
        };
    }
}
