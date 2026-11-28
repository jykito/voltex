package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.item.custom.EnergyDrillItem;
import com.jykito.industrialcore.item.custom.IndustrialDrillItem;
import com.jykito.industrialcore.menu.AssemblyTableMenu;
import com.jykito.industrialcore.module.ArmorModule;
import com.jykito.industrialcore.module.ArmorModuleItem;
import com.jykito.industrialcore.module.DrillModule;
import com.jykito.industrialcore.module.DrillModuleItem;
import com.jykito.industrialcore.module.ModuleData;
import com.jykito.industrialcore.module.SuitEnergy;
import com.jykito.industrialcore.networking.ModMessages;
import com.jykito.industrialcore.networking.ModuleFilterPacket;
import com.jykito.industrialcore.networking.ModuleSettingPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * The assembly table window (frame «Стойка», controls «Рейка»). Left, the niche: one big slot showing the armor piece
 * or drill at double size with its charge under it. Right, one row per module slot of that item: the slot, the module's
 * name and its control. A drill's filter row opens nine ghost cells under it.
 * <p>
 * The niche is a normal menu slot hidden from the vanilla render (NicheSlot.customRender); this screen draws it large,
 * highlights the whole 32x32 and sends its clicks itself.
 */
@OnlyIn(Dist.CLIENT)
public class AssemblyTableScreen extends AbstractContainerScreen<AssemblyTableMenu> {

    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/assembly_table_gui.png");

    private static final int NICHE_X = 22, NICHE_Y = 32, NICHE_S = 32;
    private static final int ROW_Y = 24, ROW = 22, SLOT_X = 74, NAME_X = 96, RIGHT_X = 234;
    /** Filter ghost cells: first cell top-left and step. */
    public static final int GHOST_X = 72, GHOST_Y = 112, GHOST_STEP = 18;
    private static final int[] ACCENT_X = {7, 235, 7, 235}, ACCENT_Y = {7, 7, 137, 137};
    /** Placeholder sprite per drill slot (slots: fortune, efficiency, energy saving, filter). */
    private static final int[] PLACEHOLDER = {0, 1, 3, 2};

    /** The slider being dragged: its module slot, or -1. */
    private int dragging = -1;

    public AssemblyTableScreen(AssemblyTableMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 244;
        imageHeight = 233;
        menu.nicheSlot.customRender = true;
    }

    private int rowY(int k) { return ROW_Y + ROW * k; }

    private boolean inNiche(double mx, double my) {
        return mx >= leftPos + NICHE_X && mx < leftPos + NICHE_X + NICHE_S && my >= topPos + NICHE_Y && my < topPos + NICHE_Y + NICHE_S;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);   // draws the background (renderBg) itself in 1.21
        ItemStack host = menu.host();
        if (inNiche(mx, my) && menu.getCarried().isEmpty() && !host.isEmpty()) g.renderTooltip(font, host, mx, my);
        else renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        g.blit(TEX, x, y, 0, 0, 244, 146);
        g.blit(TEX, x + 34, y + 146, 34, 146, 176, 87);
        ItemStack host = menu.host();
        int n = menu.moduleCount();
        boolean drill = ModuleData.isDrill(host);

        // suit colour in the corners
        if (!host.isEmpty()) {
            int au = drill ? 24 : ModuleData.isNexite(host) ? 18 : 21;
            for (int i = 0; i < 4; i++) g.blit(TEX, x + ACCENT_X[i], y + ACCENT_Y[i], au, 210, 2, 2);
        }

        // the niche: the item at double size, or the ghost outline and the hint
        if (host.isEmpty()) {
            g.blit(TEX, x + NICHE_X, y + NICHE_Y, 0, 148, 32, 32);
            centred(g, Component.translatable("gui.industrial_core.modules.empty_1"), x + 38, y + 72, ModuleControls.LABEL);
            centred(g, Component.translatable("gui.industrial_core.modules.empty_2"), x + 38, y + 82, ModuleControls.LABEL);
        } else {
            g.pose().pushPose();
            g.pose().translate(x + NICHE_X, y + NICHE_Y, 0);
            g.pose().scale(2f, 2f, 1f);
            g.renderItem(host, 0, 0);
            g.pose().popPose();
            int stored = drill ? EnergyDrillItem.getStoredEnergy(host) : SuitEnergy.get(host);
            int cap = drill ? ((EnergyDrillItem) host.getItem()).getCapacity() : SuitEnergy.capacity(host);
            centred(g, Component.literal(ModuleControls.energy(stored)), x + 38, y + 99, com.jykito.industrialcore.ModStyle.ENERGY);
            centred(g, Component.translatable("gui.industrial_core.modules.of", ModuleControls.energy(cap)), x + 38, y + 109, ModuleControls.LABEL);
            float f = cap > 0 ? Math.min(1f, stored / (float) cap) : 0f;
            g.blit(TEX, x + 20, y + 120, 162, 235, 1 + Math.round(f * 41), 8);
            if (host.getItem() instanceof IndustrialDrillItem) {   // the industrial drill's mode, shown (switched with its key)
                ModuleControls.toggle(g, TEX, x + 22, y + 70, IndustrialDrillItem.getMode(host) == 1, DrillModule.FILTER.tint);
                g.drawString(font, "3×3", x + 46, y + 70, ModuleControls.TEXT, false);
            }
        }
        if (inNiche(mx, my)) g.fill(x + NICHE_X, y + NICHE_Y, x + NICHE_X + NICHE_S, y + NICHE_Y + NICHE_S, 0x80FFFFFF);

        // module slots, the drill's dim placeholders, the filter's ghost row
        for (int k = 0; k < n; k++) {
            g.blit(TEX, x + SLOT_X, y + rowY(k), 212, 148, 18, 18);
            if (drill && ModuleData.get(host, k).isEmpty()) {
                int ph = PLACEHOLDER[k];   // atlas order: fortune, efficiency, filter, energy saving
                g.blit(TEX, x + SLOT_X + 1, y + rowY(k) + 1, ph % 2 == 0 ? 212 : 230, ph < 2 ? 168 : 186, 16, 16);
            }
        }
        if (filterOpen()) {
            ItemStack filter = ModuleData.get(host, DrillModule.FILTER.slot);
            for (int i = 0; i < DrillModule.FILTER_CELLS; i++) {
                int gx = x + GHOST_X + GHOST_STEP * i, gy = y + GHOST_Y;
                g.blit(TEX, gx, gy, 232, 148, 18, 18);
                ItemStack ghost = ModuleData.filterCell(filter, i);
                if (!ghost.isEmpty()) g.renderFakeItem(ghost, gx + 1, gy + 1);
            }
        }

        // names, controls and readouts
        for (int k = 0; k < n; k++) {
            ItemStack m = ModuleData.get(host, k);
            if (m.isEmpty()) continue;
            int ry = y + rowY(k);
            if (m.getItem() instanceof ArmorModuleItem) ModuleControls.armorRow(g, font, TEX, m, x + NAME_X, ry, x + RIGHT_X);
            else if (m.getItem() instanceof DrillModuleItem d) drillRow(g, host, d, x + NAME_X, ry);
        }
    }

    private void drillRow(GuiGraphics g, ItemStack host, DrillModuleItem d, int nx, int ry) {
        Component name = Component.translatable("gui.industrial_core.drill_module." + d.kind.id);
        int right = leftPos + RIGHT_X;
        if (d.kind.maxLevel > 1) {
            g.drawString(font, name, nx, ry + 1, ModuleControls.TEXT, false);
            Component lvl = Component.translatable("enchantment.level." + d.level);
            g.drawString(font, lvl, right - font.width(lvl), ry + 1, ModuleControls.TEXT, false);
            ModuleControls.pips(g, TEX, nx, ry + 10, d.level, d.kind.maxLevel, d.kind.tint);
        } else {
            g.drawString(font, name, nx, ry + 5, ModuleControls.TEXT, false);
            if (d.kind == DrillModule.FILTER) {
                Component c = Component.translatable("gui.industrial_core.modules.filter_count",
                        ModuleData.filterCount(ModuleData.get(host, DrillModule.FILTER.slot)), DrillModule.FILTER_CELLS);
                g.drawString(font, c, right - font.width(c), ry + 5, ModuleControls.TEXT, false);
            }
        }
    }

    private void centred(GuiGraphics g, Component c, int cx, int y, int color) {
        g.drawString(font, c, cx - font.width(c) / 2, y, color, false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, (imageWidth - font.width(title)) / 2, 11, ModuleControls.TEXT, false);
    }

    /** True when a drill with a filter module lies in the niche (the ghost row is shown). */
    public boolean filterOpen() {
        ItemStack host = menu.host();
        return ModuleData.isDrill(host) && !ModuleData.get(host, DrillModule.FILTER.slot).isEmpty();
    }

    // ── input ──

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (inNiche(mx, my)) {
            slotClicked(menu.nicheSlot, menu.nicheSlot.index, button, hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP);
            return true;
        }
        if (button == 0 && controlClick(mx, my, false)) return true;
        int cell = ghostCell(mx, my);
        if (cell >= 0) {
            ItemStack carried = menu.getCarried();
            setFilter(cell, button == 1 ? ItemStack.EMPTY : carried);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging >= 0 && button == 0) { controlClick(mx, my, true); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging >= 0 && button == 0) { dragging = -1; return true; }
        return super.mouseReleased(mx, my, button);
    }

    /** Handles a press (or a drag of the held slider) on a module control. */
    private boolean controlClick(double mx, double my, boolean drag) {
        ItemStack host = menu.host();
        int n = menu.moduleCount();
        for (int k = 0; k < n; k++) {
            if (drag && k != dragging) continue;
            ItemStack m = ModuleData.get(host, k);
            if (!(m.getItem() instanceof ArmorModuleItem a)) continue;
            int ox = leftPos + NAME_X, oy = topPos + rowY(k) + 10;
            double rx = mx - ox;
            boolean onRow = drag || (my >= oy - 1 && my < oy + ModuleControls.H + 1);
            if (!onRow) continue;
            ArmorModule t = a.type;
            switch (t.control) {
                case TOGGLE -> {
                    if (rx >= 0 && rx < ModuleControls.TRAY_X + ModuleControls.TRAY_W) { send(k, 0, ModuleData.isOn(m) ? 0 : 1); return true; }
                }
                case SWITCH -> {
                    if (rx >= 0 && rx < ModuleControls.SWITCH_W) { send(k, 1, ModuleControls.switchMode(rx)); return true; }
                    if (rx >= ModuleControls.TRAY_X && rx < ModuleControls.TRAY_X + ModuleControls.TRAY_W) { send(k, 1, (ModuleData.value(m) + 1) % 3); return true; }
                }
                case SLIDER -> {
                    if (drag || (rx >= -2 && rx < ModuleControls.SLIDER_W + 2)) {
                        dragging = k;
                        int v = ModuleControls.sliderValue(t, rx);
                        if (v != ModuleData.value(m)) send(k, 1, v);
                        return true;
                    }
                }
                default -> {}
            }
        }
        return false;
    }

    /** Applies the change here at once and sends it to the server, which does the same. */
    private void send(int slot, int op, int value) {
        menu.applySetting(slot, op, value);
        ModMessages.sendToServer(new ModuleSettingPacket(ModuleSettingPacket.TABLE, 0, slot, op, value));
    }

    public void setFilter(int cell, ItemStack stack) {
        ItemStack ghost = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        menu.applyFilter(cell, ghost);
        ModMessages.sendToServer(new ModuleFilterPacket(cell, ghost));
    }

    private int ghostCell(double mx, double my) {
        if (!filterOpen()) return -1;
        double rx = mx - leftPos - GHOST_X, ry = my - topPos - GHOST_Y;
        if (ry < 0 || ry >= 18 || rx < 0) return -1;
        int i = (int) (rx / GHOST_STEP);
        return i < DrillModule.FILTER_CELLS ? i : -1;
    }
}
