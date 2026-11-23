package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.IndustrialCore;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Animated fill of the energy, heat and progress bars.
 * <p>
 * Texture 96x36: six frames of 6 px stacked. A bar longer than 96 px is built
 * by repeating the frame. The frame changes once every {@code frameTicks} screen render calls.
 */
public final class FillBar {

    public static final ResourceLocation ENERGY =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/energy_fill_6x_anim.png");
    public static final ResourceLocation HEAT =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/heat_fill_6x_anim.png");
    /** Chevrons: diagonal stripes move right by 1 px per frame. */
    public static final ResourceLocation PROGRESS =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/progress_fill_6x_anim.png");

    public static final int DEFAULT_FRAME_TICKS = 32;
    private static final int TILE_W = 96, FRAME_H = 6, TEX_H = 36, FRAMES = 6;

    private final int frameTicks;
    private int tick, frame;

    public FillBar(int frameTicks) { this.frameTicks = frameTicks; }

    /** Call once per render. Returns true when the frame changed. */
    public boolean advance() {
        if (++tick < frameTicks) return false;
        tick = 0;
        frame = (frame + 1) % FRAMES;
        return true;
    }

    /** Fill from left to right by {@code filled} px, bar height 6 px. */
    public void draw(GuiGraphics g, ResourceLocation tex, int x, int y, int filled) {
        draw(g, tex, x, y, filled, FRAME_H);
    }

    /** px per second each row of the energy and heat textures slides right: still walls, slow layers, a fast core (the plasma) */
    private static final int[] ENERGY_ROW_SPEED = {0, 12, 24, 24, 12, 0};

    /**
     * The energy bar as a smooth flow (his «Анимация может идти плавно? Щас она дергается», 2026-11-23; 24 px/s picked
     * on tools/texture_viewer/energy_bar_smooth.html): frame 0 of the texture, each row slid right a whole pixel at a
     * time by real time, so it runs the same at any FPS. The six frames stay in the texture for add-ons that flip them.
     * JEI draws the energy bar through here too.
     */
    public static void flow(GuiGraphics g, ResourceLocation tex, int x, int y, int filled, int h) {
        if (filled <= 0) return;
        long ms = net.minecraft.Util.getMillis();
        for (int r = 0; r < Math.min(h, FRAME_H); r++) {
            int off = (int) (ms * ENERGY_ROW_SPEED[r] / 1000 % TILE_W);
            int u = (TILE_W - off) % TILE_W;
            for (int dx = 0; dx < filled; ) {
                int w = Math.min(TILE_W - u, filled - dx);
                g.blit(tex, x + dx, y + r, u, r, w, 1, TILE_W, TEX_H);
                dx += w;
                u = 0;
            }
        }
    }

    public void draw(GuiGraphics g, ResourceLocation tex, int x, int y, int filled, int h) {
        if (filled <= 0) return;
        if (tex.equals(ENERGY) || tex.equals(HEAT)) {   // both drawn as the plasma (heat in its own reds, 2026-11-23)
            flow(g, tex, x, y, filled, h);
            return;
        }
        int v = frame * FRAME_H;
        for (int dx = x; dx < x + filled; dx += TILE_W)
            g.blit(tex, dx, y, 0, v, Math.min(TILE_W, x + filled - dx), h, TILE_W, TEX_H);
    }
}
