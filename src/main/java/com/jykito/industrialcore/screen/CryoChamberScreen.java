package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.ModStyle;
import com.jykito.industrialcore.block.entity.CryoCoreBlockEntity;
import com.jykito.industrialcore.menu.CryoChamberMenu;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.ArrayList;
import java.util.List;

/**
 * Cryo chamber window (picked by the author 2026-11-27; generator tools/texture_viewer/windows/cryo/build.js, "6final").
 * <p>
 * Top field: three readouts spread evenly over the field (snowflake + depth, target mark + the recipe's depth, flame +
 * heat inflow), and under them the frost slider: a track split into the stage zones I, II, III on the same piecewise
 * scale as depth (each zone fills from the previous stage's depth to its own), filled up to the current depth, an ice
 * crystal riding the fill's edge, the recipe's target at the end of the zone it needs (white tick, triangle, the zone
 * underlined, its numeral white) and the yellow inflow tick: depth follows inflow, so a tick right of the fill means
 * still going deeper.
 * <p>
 * Middle: coolant on the left, the process (input, the snowflake progress, output, depth module, rods), spent coolant
 * and product on the right. Energy bar at the bottom.
 */
public class CryoChamberScreen extends MachineScreen<CryoChamberMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/cryo_chamber_gui.png");

    private static final int WINDOW_H = 240;

    // tanks: coolant in on the left, spent coolant and product out on the right
    private static final int TANK_W = 16, TANK_H = 64, TANK_Y = 65;
    private static final int COOLANT_X = 23, HOT_X = 198, PRODUCT_X = 219;
    private static final int GLASS_U = 34, GLASS_V = 242;

    /** A rod in its slot: teal corners over the slot's grey ones (sprite 20x20, the cell in it starts at 1, 1). */
    private static final int FRAME_W = 20, FRAME_H = 20, FRAME_Y = 109;
    private static final int[] FRAME_X = {86, 109, 132};
    private static final int FRAME_SRC_U = 155, FRAME_SRC_V = 268;

    // energy bar with the bolt
    private static final int BAR_W = 110, BAR_H = 6, ENERGY_X = 72, ENERGY_Y = 136;

    /**
     * Progress: a snowflake between the input and the output. The dim flake is in the texture; the six arms light up
     * clockwise from the top, each growing out of the centre over a sixth of the run. Per arm: its box relative to
     * the centre (x, y, w, h), its sprite (u, v) and where it points (x and y sign; 0 = vertical arm).
     */
    private static final int SNOW_X = 118, SNOW_Y = 71;
    private static final int[][] ARMS = {
            { -3, -11, 7, 10, 184, 246,  0, -1},
            {  2,  -6, 9,  6, 192, 246,  1, -1},
            {  2,   1, 9,  6, 202, 246,  1,  1},
            { -3,   2, 7, 10, 212, 246,  0,  1},
            {-10,   1, 9,  6, 220, 246, -1,  1},
            {-10,  -6, 9,  6, 230, 246, -1, -1},
    };
    private static final int PROG_STEPS = 1000;

    // top line: three groups with equal gaps and equal margins over the field's inside
    private static final int LINE_X0 = 17, LINE_X1 = 238, LINE_ICON_Y = 17, LINE_TEXT_Y = 16, ICON_GAP = 2;
    private static final int ICON_V = 258, ICON_SNOW_U = 184, ICON_TARGET_U = 190, ICON_FLAME_U = 196;

    // frost slider
    private static final int TRACK_X = 50, TRACK_Y = 30, TRACK_H = 6, TRACK_W = 155;
    private static final int[] ZONE_X = {50, 98, 146}, ZONE_W = {47, 47, 59};
    private static final int FILL_U = 60, FILL_V = 292;
    private static final int KNOB_U = 246, KNOB_V = 278, KNOB_W = 5, KNOB_H = 11;
    private static final int ZONE_LABEL_Y = 41;

    private static final int DEPTH_COLOR  = 0x40BEC7;
    private static final int INFLOW_COLOR = 0xFFC24A;
    private static final int WHITE = 0xFFFFFF, ZONE_LIT = 0x8AF4FF, ZONE_OFF = 0x3E5058;

    public CryoChamberScreen(CryoChamberMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageHeight = WINDOW_H;
    }

    @Override
    protected void renderTooltips(GuiGraphics g, int mx, int my) {
        Bars.energy(g, font, mx, my, leftPos + ENERGY_X, topPos + ENERGY_Y, BAR_W, BAR_H,
                menu.getEnergyStored(), menu.getMaxEnergy());
        depthTooltip(g, mx, my);
        tankTooltip(g, mx, my, COOLANT_X, menu.blockEntity.coolantTank, "gui.industrial_core.cryo.tank.coolant");
        tankTooltip(g, mx, my, HOT_X,     menu.blockEntity.hotTank,     "gui.industrial_core.cryo.tank.hot");
        tankTooltip(g, mx, my, PRODUCT_X, menu.blockEntity.productTank, "gui.industrial_core.cryo.tank.product");
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        int x = leftPos, y = topPos;

        g.blit(TEXTURE, x, y, 0, 0, imageWidth, imageHeight, TEX_W, TEX_H);

        tank(g, x + COOLANT_X, y + TANK_Y, menu.blockEntity.coolantTank);
        tank(g, x + HOT_X,     y + TANK_Y, menu.blockEntity.hotTank);
        tank(g, x + PRODUCT_X, y + TANK_Y, menu.blockEntity.productTank);

        // the corners light up when a rod is in the slot
        var h = menu.blockEntity.getItemHandler();
        for (int r = 0; r < FRAME_X.length; r++)
            if (!h.getStackInSlot(2 + r).isEmpty())
                g.blit(TEXTURE, x + FRAME_X[r], y + FRAME_Y, FRAME_SRC_U, FRAME_SRC_V, FRAME_W, FRAME_H, TEX_W, TEX_H);

        bars.draw(g, FillBar.ENERGY, x + ENERGY_X, y + ENERGY_Y, menu.getScaledEnergy(BAR_W));

        snowflake(g, x, y, menu.getScaledProgress(PROG_STEPS) / (float) PROG_STEPS);
        topLine(g, x, y);
        slider(g, x, y);
    }

    // ---- progress ----

    private void snowflake(GuiGraphics g, int x, int y, float p) {
        if (p <= 0) return;
        int cx = x + SNOW_X, cy = y + SNOW_Y;
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF8AF4FF);
        g.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
        for (int k = 0; k < ARMS.length; k++) {
            float f = Math.max(0f, Math.min(1f, p * ARMS.length - k));
            if (f <= 0) break;
            int[] a = ARMS[k];
            int w = a[6] != 0 ? (int) Math.ceil(f * a[2]) : a[2];
            int hh = (int) Math.ceil(f * a[3]);
            int sx = a[6] < 0 ? a[2] - w : 0, sy = a[7] < 0 ? a[3] - hh : 0;   // keep the part next to the centre
            g.blit(TEXTURE, cx + a[0] + sx, cy + a[1] + sy, a[4] + sx, a[5] + sy, w, hh, TEX_W, TEX_H);
        }
    }

    // ---- top line ----

    private void topLine(GuiGraphics g, int x, int y) {
        int req = menu.getRequiredStage();
        String depth  = String.valueOf(menu.getDepth());
        String target = req > 0 ? String.valueOf(CryoCoreBlockEntity.depthForStage(req)) : "-";
        String inflow = menu.getHeatInflow() + "/t";
        int[] w = {5 + ICON_GAP + textW(depth), 5 + ICON_GAP + textW(target), 4 + ICON_GAP + textW(inflow)};
        int[] gx = evenX(w, LINE_X0, LINE_X1);

        g.blit(TEXTURE, x + gx[0], y + LINE_ICON_Y, ICON_SNOW_U, ICON_V, 5, 5, TEX_W, TEX_H);
        g.drawString(font, depth, x + gx[0] + 5 + ICON_GAP, y + LINE_TEXT_Y, DEPTH_COLOR, false);
        g.blit(TEXTURE, x + gx[1], y + LINE_ICON_Y, ICON_TARGET_U, ICON_V, 5, 5, TEX_W, TEX_H);
        g.drawString(font, target, x + gx[1] + 5 + ICON_GAP, y + LINE_TEXT_Y, WHITE, false);
        g.blit(TEXTURE, x + gx[2], y + LINE_ICON_Y, ICON_FLAME_U, ICON_V, 4, 6, TEX_W, TEX_H);
        g.drawString(font, inflow, x + gx[2] + 4 + ICON_GAP, y + LINE_TEXT_Y, INFLOW_COLOR, false);
    }

    /** Visible width of a string: the font counts one spacing pixel after the last glyph. */
    private int textW(String s) { return Math.max(0, font.width(s) - 1); }

    /**
     * Left edges of groups spread over [x0, x1] with equal gaps and equal margins (the author's symmetric spacing).
     * Leftover pixels go to the inner gaps nearest the middle, so the two margins always stay equal.
     */
    public static int[] evenX(int[] w, int x0, int x1) {
        int n = w.length, total = 0;
        for (int v : w) total += v;
        int free = x1 - x0 + 1 - total;
        int base = Math.floorDiv(free, n + 1), extra = free - base * (n + 1);
        int[] gaps = new int[n + 1];
        java.util.Arrays.fill(gaps, base);
        List<Integer> inner = new ArrayList<>();
        for (int i = 1; i < n; i++) inner.add(i);
        inner.sort((a, b) -> Double.compare(Math.abs(a - n / 2.0), Math.abs(b - n / 2.0)));
        for (int i = 0; extra > 0 && !inner.isEmpty(); i++, extra--) gaps[inner.get(i % inner.size())]++;
        int[] out = new int[n];
        int cx = x0 + gaps[0];
        for (int i = 0; i < n; i++) { out[i] = cx; cx += w[i] + gaps[i + 1]; }
        return out;
    }

    // ---- frost slider ----

    /** Depth to px from the track's left edge: linear inside each zone, a zone per stage. */
    public static int trackPx(int d, int trackX, int[] zoneX, int[] zoneW, int trackW) {
        int prev = 0;
        for (int k = 0; k < zoneX.length; k++) {
            int next = CryoCoreBlockEntity.depthForStage(k + 1);
            if (d < next)
                return Math.max(0, Math.round(zoneX[k] - trackX + (float) (d - prev) / Math.max(1, next - prev) * zoneW[k]));
            prev = next;
        }
        return trackW;
    }

    private void slider(GuiGraphics g, int x, int y) {
        int tx = x + TRACK_X, ty = y + TRACK_Y;
        int px = trackPx(menu.getDepth(), TRACK_X, ZONE_X, ZONE_W, TRACK_W);
        if (px > 0) g.blit(TEXTURE, tx, ty, FILL_U, FILL_V, px, TRACK_H, TEX_W, TEX_H);

        int ipx = Math.min(trackPx(menu.getHeatInflow(), TRACK_X, ZONE_X, ZONE_W, TRACK_W), TRACK_W - 1);
        g.fill(tx + ipx, ty, tx + ipx + 1, ty + TRACK_H, 0xFF000000 | INFLOW_COLOR);

        int req = menu.getRequiredStage();
        if (req >= 1 && req <= ZONE_X.length) target(g, x, ty, req);

        g.blit(TEXTURE, tx + px - 2, ty - 2, KNOB_U, KNOB_V, KNOB_W, KNOB_H, TEX_W, TEX_H);

        int stage = menu.getStage();
        for (int k = 0; k < ZONE_X.length; k++) {
            int color = k == req - 1 ? WHITE : k < stage ? ZONE_LIT : ZONE_OFF;
            Component mark = Component.translatable("gui.industrial_core.cryo.stage_mark." + (k + 1));
            float cx = ZONE_X[k] + (ZONE_W[k] - 1) / 2f;
            g.drawString(font, mark, x + Math.round(cx - textW(mark.getString()) / 2f), y + ZONE_LABEL_Y, color, false);
        }
    }

    /** The recipe's target: the needed zone underlined, a white tick with a triangle at its end. */
    private void target(GuiGraphics g, int x, int ty, int req) {
        int za = x + ZONE_X[req - 1], zb = za + ZONE_W[req - 1] - 1;
        int tpx = trackPx(CryoCoreBlockEntity.depthForStage(req), TRACK_X, ZONE_X, ZONE_W, TRACK_W);
        int bx = x + TRACK_X + tpx - 1, c = 0xFF000000 | WHITE;
        g.fill(za, ty + 8, zb + 1, ty + 9, c);
        g.fill(bx, ty - 2, bx + 1, ty + 8, c);
        g.fill(bx - 2, ty - 5, bx + 3, ty - 4, c);
        g.fill(bx - 1, ty - 4, bx + 2, ty - 3, c);
        g.fill(bx, ty - 3, bx + 1, ty - 2, c);
    }

    // ---- tanks and tooltips ----

    private void tank(GuiGraphics g, int x, int y, FluidTank t) {
        FluidGauge.draw(g, t.getFluid(), t.getCapacity(), x, y, TANK_W, TANK_H);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(TEXTURE, x, y, GLASS_U, GLASS_V, TANK_W, TANK_H, TEX_W, TEX_H);
    }

    /**
     * The tank role goes first. Three identical glass tanks without labels read as three inputs, and the first thing
     * the player does is try to fill the wrong one.
     */
    private void tankTooltip(GuiGraphics g, int mx, int my, int tankX, FluidTank t, String roleKey) {
        int x = leftPos + tankX, y = topPos + TANK_Y;
        if (mx < x || mx >= x + TANK_W || my < y || my >= y + TANK_H) return;
        FluidStack fluid = t.getFluid();
        Component role = Component.translatable(roleKey).withStyle(ModStyle.ENERGY_STYLE);
        Component body = fluid.isEmpty()
                ? Component.translatable("gui.industrial_core.empty").withStyle(ChatFormatting.GRAY)
                : Component.literal("").append(fluid.getDisplayName())
                        .append(": " + fluid.getAmount() + " / " + t.getCapacity() + " mB")
                        .withStyle(ChatFormatting.GRAY);
        g.renderTooltip(font, List.of(role.getVisualOrderText(), body.getVisualOrderText()), mx, my);
    }

    /** Over the top line and the slider: depth, stage, inflow, and the module cap if the module stops the chamber. */
    private void depthTooltip(GuiGraphics g, int mx, int my) {
        int x = leftPos + LINE_X0, y = topPos + 14;
        if (mx < x || mx > leftPos + LINE_X1 || my < y || my > topPos + ZONE_LABEL_Y + 8) return;

        Component head = Component.translatable("gui.industrial_core.cryo.depth",
                menu.getDepth(), CryoCoreBlockEntity.MAX_DEPTH).withStyle(ModStyle.ENERGY_STYLE);
        Component stageLine = Component.translatable("gui.industrial_core.cryo.stage", menu.getStage())
                .withStyle(ChatFormatting.GRAY);
        Component flow = Component.translatable("gui.industrial_core.cryo.inflow", menu.getHeatInflow())
                .withStyle(ChatFormatting.GOLD);

        List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>(
                List.of(head.getVisualOrderText(), stageLine.getVisualOrderText(), flow.getVisualOrderText()));
        int allowed = menu.getAllowedStage();
        if (allowed < 3)
            lines.add(Component.translatable("gui.industrial_core.cryo.module_cap", allowed)
                    .withStyle(ChatFormatting.RED).getVisualOrderText());
        g.renderTooltip(font, lines, mx, my);
    }
}
