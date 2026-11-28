package com.jykito.industrialcore.screen;

import com.jykito.industrialcore.module.ArmorModule;
import com.jykito.industrialcore.module.ArmorModuleItem;
import com.jykito.industrialcore.module.ModuleData;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.Locale;

/**
 * The module controls of the «Рейка» set, shared by the assembly table window and the module panel: a recessed rail
 * with a riveted knob (slider), a short rail (toggle), a three-stop rail (jetpack), level pips (drill modules), and a
 * recessed tray for every readout. Each control is drawn as base, then the lit part tinted to the module's colour up
 * to a width, then the knob. Sprite places are the same in both atlases (assembly_table_gui / module_panel_gui).
 */
@OnlyIn(Dist.CLIENT)
public final class ModuleControls {
    private ModuleControls() {}

    public static final int TEXT = 0xE0E0E0, LABEL = 0x9AA0A6, ON = 0x6BE06B, OFF = 0xA0A0A0;

    // control sprites (atlas 256x256)
    private static final int SL_U = 0, SL_V = 235, SL_W = 79, SL_LIT_V = 244, KNOB_U = 94;
    private static final int TG_U = 102, TG_W = 21, TG_LIT = 18, TG_TOP_OFF = 206, TG_TOP_ON = 214;
    private static final int SW_U = 124, SW_W = 37, SW_TOP = 222;
    private static final int PIP_U = 246, PIP_STEP = 6;
    private static final int[] SW_LIT = {0, 19, 34}, SW_TOP_X = {0, 15, 30};
    /** Readout tray: offset from the control origin and size. */
    public static final int TRAY_X = 83, TRAY_Y = -1, TRAY_W = 44, TRAY_H = 10;
    /** Clickable widths of the controls, from the control origin. */
    public static final int SLIDER_W = SL_W, TOGGLE_W = TG_W, SWITCH_W = SW_W, H = 8;

    private static void tint(GuiGraphics g, int rgb) {
        g.setColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 1f);
    }

    private static void untint(GuiGraphics g) { g.setColor(1f, 1f, 1f, 1f); }

    public static void slider(GuiGraphics g, ResourceLocation tex, int x, int y, float f, int tint) {
        int c = 3 + Math.round(Math.max(0, Math.min(1, f)) * 72);
        g.blit(tex, x, y, SL_U, SL_V, SL_W, H);
        tint(g, tint);
        g.blit(tex, x, y, SL_U, SL_LIT_V, c + 1, H);
        untint(g);
        g.blit(tex, x + c - 3, y, KNOB_U, SL_V, 7, H);
    }

    public static void toggle(GuiGraphics g, ResourceLocation tex, int x, int y, boolean on, int tint) {
        g.blit(tex, x, y, TG_U, SL_V, TG_W, H);
        if (on) { tint(g, tint); g.blit(tex, x, y, TG_U, SL_LIT_V, TG_LIT, H); untint(g); }
        g.blit(tex, x + (on ? 14 : 0), y, on ? TG_TOP_ON : TG_TOP_OFF, SL_V, 7, H);
    }

    public static void switch3(GuiGraphics g, ResourceLocation tex, int x, int y, int mode, int tint) {
        int m = Math.max(0, Math.min(2, mode));
        g.blit(tex, x, y, SW_U, SL_V, SW_W, H);
        if (SW_LIT[m] > 0) { tint(g, tint); g.blit(tex, x, y, SW_U, SL_LIT_V, SW_LIT[m], H); untint(g); }
        g.blit(tex, x + SW_TOP_X[m], y, SW_TOP + 8 * m, SL_V, 7, H);
    }

    public static void pips(GuiGraphics g, ResourceLocation tex, int x, int y, int level, int max, int tint) {
        for (int i = 0; i < max; i++) g.blit(tex, x + PIP_STEP * i, y, PIP_U, SL_V, 6, H);
        tint(g, tint);
        for (int i = 0; i < Math.min(level, max); i++) g.blit(tex, x + PIP_STEP * i, y, PIP_U, SL_LIT_V, 6, H);
        untint(g);
    }

    /** A recessed tray at the control origin's readout place with the text centred in it. */
    public static void tray(GuiGraphics g, Font font, int x, int y, Component text, int color) {
        int tx = x + TRAY_X, ty = y + TRAY_Y;
        g.fill(tx, ty, tx + TRAY_W, ty + TRAY_H, 0xFF0F0F0F);
        g.fill(tx, ty, tx + TRAY_W, ty + 1, 0xFF1B1B1B);
        g.fill(tx, ty, tx + 1, ty + TRAY_H, 0xFF1B1B1B);
        g.fill(tx, ty + TRAY_H - 1, tx + TRAY_W, ty + TRAY_H, 0xFF3A3A3A);
        g.fill(tx + TRAY_W - 1, ty, tx + TRAY_W, ty + TRAY_H, 0xFF3A3A3A);
        g.drawString(font, text, tx + (TRAY_W - font.width(text)) / 2 + 1, ty + 1, color, false);
    }

    // ── one armor module row: name, then its control and readout (or a one-line row with the value on the right) ──

    /**
     * Draws a module's name and control. (nameX, y) is the row's top-left text spot; the control sits at
     * (nameX, y + 10); one-line rows put the value right-aligned to rightX.
     */
    public static void armorRow(GuiGraphics g, Font font, ResourceLocation tex, ItemStack module, int nameX, int y, int rightX) {
        if (!(module.getItem() instanceof ArmorModuleItem a)) return;
        ArmorModule t = a.type;
        Component name = Component.translatable(t.nameKey());
        int cx = nameX, cy = y + 10;
        switch (t.control) {
            case NONE -> {
                g.drawString(font, name, nameX, y + 5, TEXT, false);
                Component v = Component.translatable("gui.industrial_core.modules.battery");
                g.drawString(font, v, rightX - font.width(v), y + 5, ON, false);
            }
            case TOGGLE -> {
                boolean on = ModuleData.isOn(module);
                g.drawString(font, name, nameX, y + 1, TEXT, false);
                toggle(g, tex, cx, cy, on, t.tint);
                tray(g, font, cx, cy, Component.translatable(on ? "gui.industrial_core.modules.on" : "gui.industrial_core.modules.off"), on ? ON : OFF);
            }
            case SWITCH -> {
                int mode = ModuleData.value(module);
                g.drawString(font, name, nameX, y + 1, TEXT, false);
                switch3(g, tex, cx, cy, mode, t.tint);
                tray(g, font, cx, cy, Component.translatable("gui.industrial_core.modules.jetpack." + mode), TEXT);
            }
            case SLIDER -> {
                int v = ModuleData.value(module);
                g.drawString(font, name, nameX, y + 1, TEXT, false);
                slider(g, tex, cx, cy, (v - t.min) / (float) (t.max - t.min), t.tint);
                tray(g, font, cx, cy, valueText(t, v), TEXT);
            }
        }
    }

    public static Component valueText(ArmorModule t, int v) {
        return switch (t) {
            case RUN_SPEED -> Component.literal("+" + v + "%");
            case JUMP -> Component.translatable("gui.industrial_core.modules.blocks", String.format(Locale.ROOT, "%.1f", v / 10f));
            default -> Component.literal(v + "%");
        };
    }

    /** The slider value under a mouse x measured from the control origin. */
    public static int sliderValue(ArmorModule t, double relX) {
        double f = Math.max(0, Math.min(1, (relX - 3) / 72.0));
        return t.clamp((int) Math.round(t.min + f * (t.max - t.min)));
    }

    /** The jetpack stop under a mouse x measured from the control origin. */
    public static int switchMode(double relX) {
        return relX < 12 ? 0 : relX < 26 ? 1 : 2;
    }

    /** «286k», «2.5k», «1.0M». */
    public static String energy(int v) {
        if (v >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", v / 1_000_000f);
        if (v >= 10_000) return (v / 1000) + "k";
        if (v >= 1_000) return String.format(Locale.ROOT, "%.1fk", v / 1000f);
        return Integer.toString(v);
    }
}
