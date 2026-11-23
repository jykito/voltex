package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.item.upgrade.PortUpgradeItem;
import com.jykito.industrialcore.menu.ItemFluidPortMenu;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Arrays;
import java.util.List;

/**
 * Window of the item and fluid ports. Its gauge row ({@link #drawGauges}, {@link #gaugeAt}), the art and the button
 * sprite are shared with the chemical ports' window in {@code compat.mekanism}.
 */
public class ItemFluidPortScreen extends MachineScreen<ItemFluidPortMenu> {

    private static final ResourceLocation INPUT_TEX =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/multiblock_input_port_gui.png");
    private static final ResourceLocation OUTPUT_TEX =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/multiblock_output_port_gui.png");

    // grid cells on the art are 1 px left and up from the item
    private static final int CELL_X = ItemFluidPortMenu.GRID_X - 1, CELL_Y = ItemFluidPortMenu.GRID_Y - 1, CELL = 18;
    /** The tanks over the grid in fluid mode, window coordinates; the tank sprite under the window has a 1 px frame. */
    public static final int TANK_X = CELL_X, TANK_Y = CELL_Y, TANK_W = 162, TANK_H = 54;
    private static final int TANK_SRC_U = 0, TANK_SRC_V = 232;
    private static final int LOCK_SRC_U = 164, LOCK_SRC_V = 232;
    private static final int GLASS_W = TANK_W - 2, GLASS_H = TANK_H - 2;
    /** Wide tank glass in the liquefier style: a separate 160x52 sprite over the fluid. */
    private static final ResourceLocation TANK_GLASS =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/multiblock_port_tank_glass.png");
    /** Mode button, window coordinates, and the size of every button. */
    public static final int BTN_X = 47, BTN_Y = 93, BTN = 18;
    private static final int BTN_SRC_U = 184, BTN_HOVER_U = 204, BTN_SRC_V = 232;
    // auto-exchange button next to the mode button
    private static final int AUTO_X = 67, AUTO_Y = 93;
    // labels between the buttons and the upgrade slot
    private static final int INFO_X = 89, INFO_Y = 95;

    /** The contents of one gauge, drawn between its frame and its glass; x, y, w, h are the inside in screen coordinates. */
    @FunctionalInterface
    public interface GaugeFill {
        void draw(GuiGraphics g, int tank, int x, int y, int w, int h);
    }

    /** Window art of an input or output port. */
    public static ResourceLocation texture(boolean output) { return output ? OUTPUT_TEX : INPUT_TEX; }

    /** A button frame from the port art at (x, y) in screen coordinates; the icon goes on top. */
    public static void drawButton(GuiGraphics g, ResourceLocation texture, int x, int y, boolean hover) {
        g.blit(texture, x, y, hover ? BTN_HOVER_U : BTN_SRC_U, BTN_SRC_V, BTN, BTN, TEX_W, TEX_H);
    }
    // items + fluid: the tanks take the labels' place, in the row of the buttons and as tall as they are
    private static final int ROW_X = INFO_X, ROW_Y = BTN_Y, ROW_W = 98, ROW_H = BTN;

    private static final int C_LABEL = 0xFF9AA0A6, C_VALUE = 0xFFE0E0E0;

    private final ResourceLocation texture;

    public ItemFluidPortScreen(ItemFluidPortMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.texture = menu.isOutput() ? OUTPUT_TEX : INPUT_TEX;
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        int x = leftPos, y = topPos;
        g.blit(texture, x, y, 0, 0, imageWidth, imageHeight, TEX_W, TEX_H);

        if (menu.isFluidMode()) drawTanks(g, TANK_X, TANK_Y, TANK_W, TANK_H);
        else drawLockedCells(g, x, y);
        if (menu.isBothMode()) drawTanks(g, ROW_X, ROW_Y, ROW_W, ROW_H);

        boolean hover = inButton(mx, my);
        g.blit(texture, x + BTN_X, y + BTN_Y, hover ? BTN_HOVER_U : BTN_SRC_U, BTN_SRC_V, BTN, BTN, TEX_W, TEX_H);
        g.renderItem(new ItemStack(menu.isFluidMode() ? Items.BUCKET : Items.CHEST), x + BTN_X + 1, y + BTN_Y + 1);
        if (menu.isBothMode()) {   // mixed mode: a small bucket in the corner over the chest
            g.pose().pushPose(); g.pose().translate(x + BTN_X + 8, y + BTN_Y + 8, 100); g.pose().scale(0.55f, 0.55f, 1f);
            g.renderItem(new ItemStack(Items.WATER_BUCKET), 0, 0);
            g.pose().popPose();
        }

        boolean autoHover = inAuto(mx, my);
        g.blit(texture, x + AUTO_X, y + AUTO_Y, autoHover ? BTN_HOVER_U : BTN_SRC_U, BTN_SRC_V, BTN, BTN, TEX_W, TEX_H);
        g.renderItem(new ItemStack(Items.HOPPER), x + AUTO_X + 1, y + AUTO_Y + 1);
        // off: the hopper fades under the button's translucent fill
        if (!menu.isAuto()) g.fill(x + AUTO_X + 1, y + AUTO_Y + 1, x + AUTO_X + BTN - 1, y + AUTO_Y + BTN - 1, 200, 0xB0202020);

        drawInfo(g, x, y);
    }

    /** One gauge per open tank in the box (window coordinates), see {@link #drawGauges}. */
    private void drawTanks(GuiGraphics g, int bx, int by, int bw, int bh) {
        drawGauges(g, texture, leftPos + bx, topPos + by, bw, bh, menu.openTanks(), (gg, t, x, y, w, h) ->
                FluidGauge.draw(gg, menu.blockEntity.getTank(t).getFluid(), menu.getFluidCapacity(), x, y, w, h));
    }

    /** Tooltip of the gauge under the cursor: the fluid, amount and volume of that tank. */
    private void tankTooltips(GuiGraphics g, int mx, int my, int bx, int by, int bw, int bh) {
        int t = gaugeAt(mx, my, leftPos + bx, topPos + by, bw, bh, menu.openTanks());
        if (t < 0) return;
        FluidStack fluid = menu.blockEntity.getTank(t).getFluid();
        int cap = menu.getFluidCapacity();
        g.renderTooltip(font, fluid.isEmpty()
                ? Component.translatable("gui.industrial_core.empty").append(": 0 / " + cap + " mB")
                : FluidGauge.text(fluid, cap), mx, my);
    }

    /**
     * {@code n} gauges side by side in the box (screen coordinates), frames touching: the frame from the port art, the
     * contents from {@code fill}, the glass on top. With one tank it is the old single gauge; with more each gets a share
     * of the width, the spare pixels going to the middle ones.
     */
    public static void drawGauges(GuiGraphics g, ResourceLocation texture, int bx, int by, int bw, int bh, int n, GaugeFill fill) {
        int[] widths = split(bw, n);
        int cx = bx;
        for (int t = 0; t < widths.length; t++) {
            int w = widths[t];
            piece(g, texture, cx, by, w, bh, TANK_SRC_U, TANK_SRC_V, TANK_W, TANK_H, TEX_W, TEX_H);
            fill.draw(g, t, cx + 1, by + 1, w - 2, bh - 2);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            piece(g, TANK_GLASS, cx + 1, by + 1, w - 2, bh - 2, 0, 0, GLASS_W, GLASS_H, GLASS_W, GLASS_H);
            RenderSystem.disableBlend();
            cx += w;
        }
    }

    /** The gauge under the cursor in a row drawn by {@link #drawGauges} with the same box (screen coordinates), or -1. */
    public static int gaugeAt(double mx, double my, int bx, int by, int bw, int bh, int n) {
        if (my < by || my >= by + bh) return -1;
        int[] widths = split(bw, n);
        int cx = bx;
        for (int t = 0; t < widths.length; t++) {
            if (mx >= cx && mx < cx + widths[t]) return t;
            cx += widths[t];
        }
        return -1;
    }

    /** {@code total} px into {@code n} widths; the spare pixels go to the middle ones, so the row stays mirror-symmetric. */
    private static int[] split(int total, int n) {
        int[] w = new int[n];
        Arrays.fill(w, total / n);
        int rem = total % n;
        for (int k = 0; k < rem; k++) w[(n - rem) / 2 + k]++;
        return w;
    }

    /**
     * A w x h part of a sprite with a plain middle, put together from its four corners: the frame and the glass highlights
     * stay where they are on the full sprite, only the middle gets shorter. w and h are at most the sprite size.
     */
    private static void piece(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h,
                              int u, int v, int sw, int sh, int texW, int texH) {
        int lw = (w + 1) / 2, rw = w - lw, th = (h + 1) / 2, bh = h - th;
        g.blit(tex, x, y, u, v, lw, th, texW, texH);
        if (rw > 0) g.blit(tex, x + lw, y, u + sw - rw, v, rw, th, texW, texH);
        if (bh > 0) g.blit(tex, x, y + th, u, v + sh - bh, lw, bh, texW, texH);
        if (rw > 0 && bh > 0) g.blit(tex, x + lw, y + th, u + sw - rw, v + sh - bh, rw, bh, texW, texH);
    }

    private void drawLockedCells(GuiGraphics g, int x, int y) {
        for (int i = menu.activeSlots(); i < PortUpgradeItem.MAX_SLOTS; i++)
            g.blit(texture, x + CELL_X + (i % 9) * CELL, y + CELL_Y + (i / 9) * CELL, LOCK_SRC_U, LOCK_SRC_V, CELL, CELL, TEX_W, TEX_H);
    }

    private void drawInfo(GuiGraphics g, int x, int y) {
        if (menu.isBothMode()) return;   // the tank row stands here; the open slots show on the grid
        String label, value;
        if (menu.isFluidMode()) {
            label = Component.translatable("gui.industrial_core.port.fluid").getString();
            value = Component.translatable("gui.industrial_core.port.tanks", menu.openTanks(), PortUpgradeItem.MAX_TANKS).getString();
        } else {
            label = Component.translatable("gui.industrial_core.port.items").getString();
            value = Component.translatable("gui.industrial_core.port.slots", menu.activeSlots(), PortUpgradeItem.MAX_SLOTS).getString();
        }
        drawScaled(g, label, x + INFO_X, y + INFO_Y, C_LABEL, 0.8f);
        drawScaled(g, value, x + INFO_X, y + INFO_Y + 9, C_VALUE, 0.8f);
    }

    @Override
    protected void renderTooltips(GuiGraphics g, int mx, int my) {
        if (menu.isFluidMode()) tankTooltips(g, mx, my, TANK_X, TANK_Y, TANK_W, TANK_H);
        if (menu.isBothMode()) tankTooltips(g, mx, my, ROW_X, ROW_Y, ROW_W, ROW_H);

        if (inButton(mx, my)) {
            Component mode = Component.translatable(menu.isBothMode() ? "gui.industrial_core.port.both"
                    : menu.isFluidMode() ? "gui.industrial_core.port.fluid" : "gui.industrial_core.port.items");
            Component hint = menu.blockEntity.isEmpty()
                    ? Component.translatable("gui.industrial_core.port.toggle").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("gui.industrial_core.port.toggle_blocked").withStyle(ChatFormatting.RED);
            g.renderComponentTooltip(font, List.of(Component.translatable("gui.industrial_core.port.mode", mode), hint), mx, my);
        }

        if (inAuto(mx, my)) {
            Component state = Component.translatable(menu.isAuto() ? "gui.industrial_core.port.auto_on" : "gui.industrial_core.port.auto_off");
            Component what = Component.translatable(menu.isOutput() ? "gui.industrial_core.port.auto_push" : "gui.industrial_core.port.auto_pull")
                    .withStyle(ChatFormatting.GRAY);
            g.renderComponentTooltip(font, List.of(state, what), mx, my);
        }

        if (menu.getSlot(PortUpgradeItem.MAX_SLOTS).getItem().isEmpty()
                && in(mx, my, ItemFluidPortMenu.UPGRADE_X, ItemFluidPortMenu.UPGRADE_Y, 16, 16))
            g.renderTooltip(font, Component.translatable("gui.industrial_core.port.upgrade_slot"), mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0 && minecraft != null && minecraft.gameMode != null) {
            int id = inButton(mx, my) ? ItemFluidPortMenu.BTN_MODE : inAuto(mx, my) ? ItemFluidPortMenu.BTN_AUTO : -1;
            if (id >= 0) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
                return true;
            }
        }
        return super.mouseClicked(mx, my, btn);
    }

    private boolean inButton(double mx, double my) { return in(mx, my, BTN_X, BTN_Y, BTN, BTN); }
    private boolean inAuto(double mx, double my)   { return in(mx, my, AUTO_X, AUTO_Y, BTN, BTN); }

    private boolean in(double mx, double my, int rx, int ry, int w, int h) {
        return mx >= leftPos + rx && mx < leftPos + rx + w && my >= topPos + ry && my < topPos + ry + h;
    }

    private void drawScaled(GuiGraphics g, String txt, float x, float y, int col, float s) {
        g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale(s, s, 1f);
        g.drawString(font, txt, 0, 0, col, false);
        g.pose().popPose();
    }
}
