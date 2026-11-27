package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.ModStyle;
import com.jykito.industrialcore.menu.ElectromagnetMenu;
import com.jykito.industrialcore.networking.MagnetThrottlePacket;
import com.jykito.industrialcore.networking.ModMessages;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.Locale;

/**
 * Electromagnet window "coil and resonance bays" (the author's pick, 2026-11-27; drawn by
 * tools/texture_viewer/windows/magnet/build.js, variant c3). The slot ring, the output, his three bars and his progress
 * shape stay where they were; the two side bays hold the coil (slot, tier lights, speed, status) and the resonance
 * (Phase Lock, charge, x2, quench threshold). Text at scale 1 or 2 only, so it lands on whole pixels.
 */
public class ElectromagnetScreen extends MachineScreen<ElectromagnetMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/electromagnet_gui.png");

    /** Energy: the author's bar with a bolt on the left, like the other machines. */
    private static final int BAR_X = 73, BAR_Y = 122, BAR_H = 6;

    // Resonance/power. The tracks are drawn in the texture; the code draws the slider sprites + the target icon + the animated fill.
    private static final int RES_X = 73, RES_Y = 102, RES_W = 110, RES_H = 6;   // resonance bar (the window slider catches the target icon)
    private static final int THR_X = 73, THR_Y = 112, THR_W = 110, THR_H = 6;   // power bar (animated fill + slider)
    // Sprites in the main texture (UV): resonance slider 96,264 (5x6, window 3x4); target icon 133,263 (3x6); power slider 74,264 (5x6);
    // the quench tick 150,262 (3x10), drawn over the resonance bar at the threshold.
    private static final int QUENCH_U = 150, QUENCH_V = 262;
    private static final ResourceLocation THROTTLE_FILL = ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/trottling_bar_anim.png");
    private static final int THR_FILL_H = 6, THR_ANIM_H = 60, THR_FRAMES = 10;  // animated power fill 110x60 = 10 frames of 6px
    // Progress: the author's animated shape (strip 64x1152 = 18 frames of 64x64), the frame is picked by progress, centred on the output (128,60)
    private static final ResourceLocation PROGRESS_ANIM = ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/progress_bar_magnet_anim.png");
    private static final int PROG_FRAME = 64, PROG_FRAMES = 18, PROG_PX = 97, PROG_PY = 29;

    // The bays (x 22..79 and 176..233 in the texture): their middles, the room inside them for a line of text
    private static final double BAY_L = 51.0, BAY_R = 205.0;
    private static final int BAY_TEXT_W = 56;
    private static final int[] TIER_X = {41, 49, 57};
    private static final int TIER_Y = 50;                                       // coil tier lights 4x4 (sockets in the texture)
    private static final int CHARGE_X = 196, CHARGE_Y = 51, CHARGE_W = 18;      // resonance charge 18x2 (socket in the texture)
    private static final int VALUE_X = 187;                                     // numbers right of the three bars
    /** Tier light colours (dark, main, light) for copper, superconductor, graviton. */
    private static final int[][] TIER_COL = {
            {0xFF9A5A2A, 0xFFD9884A, 0xFFFFD0A8},
            {0xFF7D5CD6, 0xFFA77BFF, 0xFFE2D4FF},
            {0xFF4FB8C8, 0xFF8FF0FF, 0xFFE6FFFF}};
    private static final int C_LABEL = 0xFF9AA0A6, C_VALUE = 0xFFE0E0E0, C_OK = 0xFF6BE06B, C_WARN = 0xFFFFD24A,
            C_BAD = 0xFFFF7A6B, C_IDLE = 0xFFA0A0A0, C_CHARGE = 0xFF3FE0C8;

    private int thrAnimFrame = 0;
    private float throttleLocal = 0f;         // client power value (instant response while dragging)
    private boolean draggingThrottle = false;

    public ElectromagnetScreen(ElectromagnetMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageHeight = 234;
    }

    @Override
    protected void onBarFrame() {
        thrAnimFrame = (thrAnimFrame + 1) % THR_FRAMES;
    }

    @Override
    protected void renderTooltips(GuiGraphics g, int mouseX, int mouseY) {
        Bars.energy(g, font, mouseX, mouseY, leftPos + BAR_X, topPos + BAR_Y, 110, BAR_H, menu.getEnergyStored(), menu.getMaxEnergy());   // the energy bar's tooltip, as in the furnace's window
        if (isHover(mouseX, mouseY, RES_X, RES_Y - 1, RES_W, RES_H + 4))
            g.renderComponentTooltip(font, java.util.List.of(
                    Component.translatable("gui.industrial_core.magnet.resonance"),
                    Component.translatable("gui.industrial_core.magnet.resonance_info", menu.getResonanceTarget(), menu.getResonanceCharge())),
                    mouseX, mouseY);
        else if (isHover(mouseX, mouseY, THR_X, THR_Y - 2, THR_W, THR_H + 4))
            g.renderTooltip(font, Component.translatable("gui.industrial_core.magnet.throttle_info", Math.round(throttleLocal * 100f)), mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        g.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 315);

        bars.draw(g, FillBar.ENERGY, leftPos + BAR_X, topPos + BAR_Y, menu.getScaledEnergy(), BAR_H);

        if (!draggingThrottle) throttleLocal = menu.getThrottle() / 100f; // sync from the server while the slider is not being dragged
        drawResonance(g);
        drawThrottle(g);
        drawProgress(g);
        drawBays(g);
        drawValues(g);
    }

    // ── text at scale 1 or 2, centred on the glyphs (the font's width counts one trailing pixel) ──

    private void text(GuiGraphics g, Component t, int x, int y, int color) {
        g.drawString(font, t, leftPos + x, topPos + y, color, false);
    }

    private void centred(GuiGraphics g, Component t, double cx, int y, int color, int scale) {
        int w = (font.width(t) - 1) * scale;
        int x = (int) Math.floor(cx - w / 2.0 + 0.5);
        if (scale == 1) { text(g, t, x, y, color); return; }
        g.pose().pushPose();
        g.pose().translate(leftPos + x, topPos + y, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, t, 0, 0, color, false);
        g.pose().popPose();
    }

    /** The colour of the instability number: red right at the threshold, yellow within 10 % of it, green below. */
    private int instabColor() {
        int instab = menu.getInstability(), q = menu.getQuench();
        return instab >= q - 3 ? C_BAD : instab >= q - 10 ? C_WARN : C_OK;
    }

    /** Coil bay (left) and resonance bay (right). */
    private void drawBays(GuiGraphics g) {
        int instab = menu.getInstability(), q = menu.getQuench(), tier = menu.getCoilTier();

        // coil: title, tier lights, speed, status
        centred(g, Component.translatable("gui.industrial_core.magnet.coil"), BAY_L, 17, C_LABEL, 1);
        if (tier > 0) {
            int[] c = TIER_COL[Math.min(tier, 3) - 1];
            for (int i = 0; i < Math.min(tier, 3); i++) {
                int x = leftPos + TIER_X[i], y = topPos + TIER_Y;
                g.fill(x, y, x + 4, y + 4, c[0]);
                g.fill(x, y, x + 3, y + 3, c[1]);
                g.fill(x, y, x + 1, y + 1, c[2]);
            }
        }
        centred(g, Component.translatable("gui.industrial_core.magnet.speed"), BAY_L, 59, C_LABEL, 1);
        float speed = menu.getCoilSpeed();
        centred(g, Component.literal(speed > 0f ? String.format(Locale.ROOT, "×%.1f", speed) : "-"), BAY_L, 69, speed > 0f ? C_VALUE : C_IDLE, 1);
        boolean critical = q <= 100 && instab > 0 && instab >= q - 10;
        Component status = critical ? Component.translatable("gui.industrial_core.magnet.critical")
                : menu.isWorking() ? Component.translatable("gui.industrial_core.magnet.working")
                : Component.translatable("gui.industrial_core.magnet.idle");
        centred(g, status, BAY_L, 85, critical ? C_BAD : menu.isWorking() ? C_OK : C_IDLE, 1);

        // resonance: title, charge, x2, quench threshold
        centred(g, Component.translatable("gui.industrial_core.magnet.resonance"), BAY_R, 17, C_LABEL, 1);
        int charge = Math.max(0, Math.min(100, menu.getResonanceCharge()));
        if (charge > 0) g.fill(leftPos + CHARGE_X, topPos + CHARGE_Y, leftPos + CHARGE_X + Math.round(CHARGE_W * charge / 100f), topPos + CHARGE_Y + 2, C_CHARGE);
        boolean doubling = menu.isDoubling();
        centred(g, Component.literal(doubling ? "×2" : "×1"), BAY_R, 59, doubling ? C_OK : C_IDLE, 2);
        if (q > 100) {
            centred(g, Component.translatable("gui.industrial_core.magnet.quench_none"), BAY_R, 85, C_LABEL, 1);
        } else {
            Component label = Component.translatable("gui.industrial_core.magnet.quench");
            String value = q + "%";
            int lw = font.width(label) + font.width(" "), vw = font.width(value) - 1;
            if (lw + vw > BAY_TEXT_W) {                                          // a long label (some languages): the number alone
                centred(g, Component.literal(value), BAY_R, 85, C_BAD, 1);
            } else {
                int x0 = (int) Math.floor(BAY_R - (lw + vw) / 2.0 + 0.5);
                text(g, label, x0, 85, C_LABEL);
                text(g, Component.literal(value), x0 + lw, 85, C_BAD);
            }
        }
    }

    /** Numbers right of the bars: instability, power, the energy stored. */
    private void drawValues(GuiGraphics g) {
        text(g, Component.literal(menu.getInstability() + "%"), VALUE_X, RES_Y - 1, instabColor());
        text(g, Component.literal(Math.round(throttleLocal * 100f) + "%"), VALUE_X, THR_Y - 1, C_VALUE);
        text(g, Component.literal(shortEnergy(menu.getEnergyStored())), VALUE_X, BAR_Y - 1, ModStyle.ENERGY);
    }

    private static String shortEnergy(int fe) {
        if (fe >= 1_000_000) return (fe / 1_000_000) + "M";
        if (fe >= 1_000) return (fe / 1_000) + "k";
        return Integer.toString(fe);
    }

    /**
     * Resonance bar: drifting target icon + instability window slider (catch the target in the window). The target turns
     * green with charge. The quench threshold: the stretch past it reddish, a red tick on it (above 100 % there is none).
     */
    private void drawResonance(GuiGraphics g) {
        int x = leftPos + RES_X, y = topPos + RES_Y;
        int instab = menu.getInstability();
        int target = menu.getResonanceTarget();
        int charge = menu.getResonanceCharge();
        int q = menu.getQuench();
        int qx = x + Math.round(q / 100f * RES_W);
        boolean quenchOnBar = q > 0 && q <= 100;
        if (quenchOnBar && qx < x + RES_W) g.fill(qx, y, x + RES_W, y + RES_H, 0x38FF4040);
        boolean caught = target > 0 && Math.abs(instab - target) <= 3;                    // caught the target in the window (±3%)
        if (target > 0) {                                                                 // the target icon is drawn UNDER the slider (visible in the 3x4 window)
            int tx = Math.max(x, Math.min(x + Math.round(target / 100f * RES_W) - 1, x + RES_W - 3)); // clamp to the bar bounds
            if (caught) { float k = charge / 100f; g.setColor(1f - 0.55f * k, 1f, 1f - 0.55f * k, 1f); } // white -> green by charge
            g.blit(TEXTURE, tx, y, 133, 263, 3, 6, 256, 315);
            g.setColor(1f, 1f, 1f, 1f);
        }
        int hx = Math.max(x, Math.min(x + Math.round(instab / 100f * RES_W) - 2, x + RES_W - 5)); // window slider, clamped to the bar
        g.blit(TEXTURE, hx, y, 96, 264, 5, 6, 256, 315);
        if (quenchOnBar) g.blit(TEXTURE, Math.min(qx, x + RES_W - 1) - 1, y - 2, QUENCH_U, QUENCH_V, 3, 10, 256, 315);
    }

    /** Power bar: animated fill from the left edge to the slider + a slider sprite (dragged with the mouse -> packet to the server). */
    private void drawThrottle(GuiGraphics g) {
        int x = leftPos + THR_X, y = topPos + THR_Y;
        int fillW = Math.round(throttleLocal * THR_W);
        if (fillW > 0)                                                                    // animated fill (110x60, 10 frames)
            g.blit(THROTTLE_FILL, x, y, 0, thrAnimFrame * THR_FILL_H, fillW, THR_H, THR_W, THR_ANIM_H);
        int hx = Math.max(x, Math.min(x + fillW - 2, x + THR_W - 5));                     // slider at the end of the fill, clamped to the bar
        g.blit(TEXTURE, hx, y, 74, 264, 5, 6, 256, 315);
    }

    /** Craft progress: a frame of the author's shape by progress fraction, centred on the output slot (his contour is in the texture). */
    private void drawProgress(GuiGraphics g) {
        int max = menu.getMaxProgress();
        if (max <= 1) return;                                                             // only while crafting
        float p = Math.max(0f, Math.min(1f, menu.getProgress() / (float) max));
        int frame = Math.min(PROG_FRAMES - 1, Math.round(p * (PROG_FRAMES - 1)));
        g.blit(PROGRESS_ANIM, leftPos + PROG_PX, topPos + PROG_PY, 0, frame * PROG_FRAME,
                PROG_FRAME, PROG_FRAME, PROG_FRAME, PROG_FRAME * PROG_FRAMES);
    }

    private boolean isHover(int mx, int my, int rx, int ry, int rw, int rh) {
        return mx >= leftPos + rx && mx < leftPos + rx + rw && my >= topPos + ry && my < topPos + ry + rh;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && overThrottle(mx, my)) { draggingThrottle = true; setThrottleFromMouse(mx); return true; }
        return super.mouseClicked(mx, my, button);
    }
    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingThrottle && button == 0) { setThrottleFromMouse(mx); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }
    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (draggingThrottle && button == 0) { draggingThrottle = false; return true; }
        return super.mouseReleased(mx, my, button);
    }
    private boolean overThrottle(double mx, double my) {
        int x = leftPos + THR_X, y = topPos + THR_Y;
        return mx >= x - 2 && mx <= x + THR_W + 2 && my >= y - 3 && my <= y + THR_H + 3;
    }
    private void setThrottleFromMouse(double mx) {
        float t = (float) ((mx - (leftPos + THR_X)) / THR_W);
        t = Math.max(0f, Math.min(1f, t));
        if (Math.abs(t - throttleLocal) < 0.005f) return;
        throttleLocal = t;
        ModMessages.sendToServer(new MagnetThrottlePacket(menu.blockEntity.getBlockPos(), t));
    }

}
