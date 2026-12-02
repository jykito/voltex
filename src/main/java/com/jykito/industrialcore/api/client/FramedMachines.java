package com.jykito.industrialcore.api.client;

import com.jykito.industrialcore.block.entity.LateMachineCoreBlockEntity;
import com.jykito.industrialcore.client.LateFramedRenderer;
import com.jykito.industrialcore.multiblock.LateMultiblockPattern;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Add-on late machines drawn piece by piece by the Voltex renderer (client only, API 3), like Voltex's own: the pieces
 * under hidden ports and upgrades, the moving light and parts, the port faces and the bay cards with their tier lamps,
 * the guide panel's formed view included.
 * <p>
 * The machine is a framed pattern ({@code LateMultiblockPattern.framed}) whose core block is a
 * {@code LateMachineCoreBlock} (FACING, FORMED, LIT). Register it during client setup, and the renderer for the core's
 * block entity type in {@code EntityRenderersEvent.RegisterRenderers}:
 * {@code event.registerBlockEntityRenderer(MY_CORE_BE.get(), FramedMachines.renderer())}.
 * <p>
 * Forge 1.20.1 asks the block entity for the render box: a core block entity that is a {@code LateMachineCoreBlockEntity}
 * (or a subclass) takes the reach given here; a core block entity of another class overrides
 * {@code getRenderBoundingBox()} itself, or the machine vanishes when the core leaves the view.
 */
public final class FramedMachines {

    private FramedMachines() {}

    /**
     * @param core       the machine's core block
     * @param pattern    its framed pattern
     * @param socketPart for each place of the pattern the frame part drawn under a hidden port there, -1 for none
     *                   (the exporter's {@code SOCKET_PART})
     * @param cardPart   for each place the frame part drawn under a hidden upgrade there (the bay piece without its floor
     *                   and tier lamps), -1 for none (the exporter's {@code CARD_PART})
     * @param live       the live data, {@code <modid>:live/<machine>.json} (see API.md for what it holds)
     * @param reachH     how far the machine reaches from the core sideways, in blocks, for every facing
     * @param reachV     how far it reaches up or down
     */
    public static void register(Block core, LateMultiblockPattern pattern, int[] socketPart, int[] cardPart,
                                ResourceLocation live, int reachH, int reachV) {
        if (!pattern.isFramed()) throw new IllegalArgumentException("the pattern of " + core + " is not framed");
        if (socketPart.length < pattern.places() || cardPart.length < pattern.places())
            throw new IllegalArgumentException("socketPart and cardPart need an entry for each of the " + pattern.places() + " places");
        LateFramedRenderer.registerAddon(core, new LateFramedRenderer.Machine(pattern, socketPart, cardPart, live));
        LateMachineCoreBlockEntity.addonReach(core, reachH, reachV);
    }

    /** The renderer for the core's block entity type. */
    public static <T extends BlockEntity> BlockEntityRendererProvider<T> renderer() {
        return LateFramedRenderer::new;
    }
}
