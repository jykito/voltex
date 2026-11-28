package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.module.ArmorModule;
import com.jykito.industrialcore.module.ArmorModuleItem;
import com.jykito.industrialcore.module.ModuleData;
import com.jykito.industrialcore.module.SuitEnergy;
import com.jykito.industrialcore.networking.ModMessages;
import com.jykito.industrialcore.networking.ModuleSettingPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * The module panel: only the controls of installed suit modules, no slots and no inventory (modules go in and out at
 * the assembly table). Opened by Shift+RMB with a piece in hand (that piece), or by the suit key (every worn piece).
 * The stacks are read live from the player each frame, so the server's sync and our own prediction both show at once.
 */
@OnlyIn(Dist.CLIENT)
public class ModulePanelScreen extends Screen {

    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/module_panel_gui.png");
    private static final int W = 178, TOP = 24, ROW = 22, BOTTOM = 30, NAME_X = 40, PIC_X = 18, RIGHT_X = 167;
    /** Right end of the charge recess (40..159, it stops clear of the corner plate) plus one. */
    private static final int CHARGE_RIGHT = 160;
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** The hand whose piece is shown, or null for the worn suit. */
    private final InteractionHand hand;
    private int left, top, dragging = -1;

    /** One row: where the piece is (a hand, or a worn armor slot) and which module slot of it. */
    private record Row(int where, int sub, int slot) {}

    public ModulePanelScreen(InteractionHand hand) {
        super(Component.empty());
        this.hand = hand;
    }

    private Player player() { return Minecraft.getInstance().player; }

    private ItemStack hostOf(Row r) {
        Player p = player();
        return r.where == ModuleSettingPacket.HAND ? p.getItemInHand(InteractionHand.values()[r.sub]) : p.getItemBySlot(WORN[r.sub]);
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        Player p = player();
        if (p == null) return out;
        if (hand != null) {
            ItemStack host = p.getItemInHand(hand);
            if (ModuleData.isSuitPiece(host))
                for (int k = 0; k < ModuleData.slotCount(host); k++)
                    if (!ModuleData.get(host, k).isEmpty()) out.add(new Row(ModuleSettingPacket.HAND, hand.ordinal(), k));
        } else {
            for (int i = 0; i < WORN.length; i++) {
                ItemStack host = p.getItemBySlot(WORN[i]);
                if (!ModuleData.isSuitPiece(host)) continue;
                for (int k = 0; k < ModuleData.slotCount(host); k++)
                    if (!ModuleData.get(host, k).isEmpty()) out.add(new Row(ModuleSettingPacket.WORN, i, k));
            }
        }
        return out;
    }

    /** True when there is anything to show: the hand piece or any worn piece has a module. */
    public static boolean hasRows(Player p, InteractionHand hand) {
        if (hand != null) return ModuleData.isSuitPiece(p.getItemInHand(hand)) && ModuleData.hasAny(p.getItemInHand(hand));
        for (EquipmentSlot s : WORN) if (ModuleData.isSuitPiece(p.getItemBySlot(s)) && ModuleData.hasAny(p.getItemBySlot(s))) return true;
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);   // the blurred background first (1.21 draws it in Screen.render)
        List<Row> rows = rows();
        if (rows.isEmpty()) { onClose(); return; }
        int n = rows.size(), h = TOP + ROW * n + BOTTOM;
        left = (width - W) / 2;
        top = (height - h) / 2;
        g.blit(TEX, left, top, 0, 0, W, TOP);
        for (int k = 0; k < n; k++) g.blit(TEX, left, top + TOP + ROW * k, 0, 24, W, ROW);
        int ye = top + TOP + ROW * n;
        g.blit(TEX, left, ye, 0, 46, W, BOTTOM);

        // title and suit colour (taken from the first piece shown)
        ItemStack first = hostOf(rows.get(0));
        Component title = hand != null ? first.getHoverName() : Component.translatable("gui.industrial_core.modules.suit");
        g.drawString(font, title, left + (W - font.width(title)) / 2, top + 11, ModuleControls.TEXT, false);
        int au = ModuleData.isNexite(first) ? 168 : 171;
        int[][] corners = {{7, 7}, {169, 7}, {7, h - 9}, {169, h - 9}};
        for (int[] c : corners) g.blit(TEX, left + c[0], top + c[1], au, 80, 2, 2);

        for (int k = 0; k < n; k++) {
            Row r = rows.get(k);
            ItemStack module = ModuleData.get(hostOf(r), r.slot);
            int ry = top + TOP + ROW * k;
            g.renderItem(module, left + PIC_X, ry + 1);
            ModuleControls.armorRow(g, font, TEX, module, left + NAME_X, ry, left + RIGHT_X);
        }

        // charge: the piece in hand, or all worn suit pieces together
        long stored = 0, cap = 0;
        if (hand != null) { stored = SuitEnergy.get(first); cap = SuitEnergy.capacity(first); }
        else for (EquipmentSlot s : WORN) {
            ItemStack p = player().getItemBySlot(s);
            if (ModuleData.isSuitPiece(p)) { stored += SuitEnergy.get(p); cap += SuitEnergy.capacity(p); }
        }
        g.drawString(font, Component.translatable("gui.industrial_core.modules.charge"), left + NAME_X, ye + 1, ModuleControls.LABEL, false);
        String v = ModuleControls.energy((int) Math.min(Integer.MAX_VALUE, stored)) + " / " + ModuleControls.energy((int) Math.min(Integer.MAX_VALUE, cap));
        // the value ends where the charge bar ends (x 159), so the label, the number and the bar line up
        g.drawString(font, v, left + CHARGE_RIGHT - font.width(v), ye + 1, com.jykito.industrialcore.ModStyle.ENERGY, false);
        float f = cap > 0 ? Math.min(1f, stored / (float) cap) : 0f;
        g.blit(TEX, left + NAME_X, ye + 10, 0, 200, 1 + Math.round(f * 118), 8);   // recess 40..159, clear of the corner plate
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && control(mx, my, false)) return true;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging >= 0 && button == 0) { control(mx, my, true); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging >= 0 && button == 0) { dragging = -1; return true; }
        return super.mouseReleased(mx, my, button);
    }

    private boolean control(double mx, double my, boolean drag) {
        List<Row> rows = rows();
        for (int k = 0; k < rows.size(); k++) {
            if (drag && k != dragging) continue;
            Row r = rows.get(k);
            ItemStack host = hostOf(r), m = ModuleData.get(host, r.slot);
            if (!(m.getItem() instanceof ArmorModuleItem a)) continue;
            int ox = left + NAME_X, oy = top + TOP + ROW * k + 10;
            double rx = mx - ox;
            if (!drag && (my < oy - 1 || my >= oy + ModuleControls.H + 1)) continue;
            ArmorModule t = a.type;
            switch (t.control) {
                case TOGGLE -> {
                    if (rx >= 0 && rx < ModuleControls.TRAY_X + ModuleControls.TRAY_W) { send(r, host, 0, ModuleData.isOn(m) ? 0 : 1); return true; }
                }
                case SWITCH -> {
                    if (rx >= 0 && rx < ModuleControls.SWITCH_W) { send(r, host, 1, ModuleControls.switchMode(rx)); return true; }
                    if (rx >= ModuleControls.TRAY_X && rx < ModuleControls.TRAY_X + ModuleControls.TRAY_W) { send(r, host, 1, (ModuleData.value(m) + 1) % 3); return true; }
                }
                case SLIDER -> {
                    if (drag || (rx >= -2 && rx < ModuleControls.SLIDER_W + 2)) {
                        dragging = k;
                        int v = ModuleControls.sliderValue(t, rx);
                        if (v != ModuleData.value(m)) send(r, host, 1, v);
                        return true;
                    }
                }
                default -> {}
            }
        }
        return false;
    }

    /** Applies the change to our copy at once and sends it to the server. */
    private void send(Row r, ItemStack host, int op, int value) {
        ModuleSettingPacket.apply(host, r.slot, op, value);
        ModMessages.sendToServer(new ModuleSettingPacket(r.where, r.sub, r.slot, op, value));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (minecraft != null && (minecraft.options.keyInventory.matches(key, scan)
                || com.jykito.industrialcore.client.ModKeyBindings.SUIT_PANEL.matches(key, scan))) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
