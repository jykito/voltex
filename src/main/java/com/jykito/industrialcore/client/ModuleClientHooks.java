package com.jykito.industrialcore.client;

import com.jykito.industrialcore.module.ArmorModule;
import com.jykito.industrialcore.module.ModuleData;
import com.jykito.industrialcore.module.SuitEnergy;
import com.jykito.industrialcore.networking.JetpackPacket;
import com.jykito.industrialcore.networking.ModMessages;
import com.jykito.industrialcore.screen.ModulePanelScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client side of the suit modules: the module panels, the jetpack's movement (the server only charges its energy, see
 * ArmorModuleEvents) and the vertical flight speed. Ticked from ClientForgeEvents.onClientTick.
 */
@OnlyIn(Dist.CLIENT)
public final class ModuleClientHooks {
    private ModuleClientHooks() {}

    // jetpack: upward push per tick and top speed at 100 %, the slow and the fast hover descent
    private static final double THRUST = 0.12, THRUST_MAX = 0.35, HOVER_FALL = -0.1, HOVER_FALL_FAST = -0.35;
    private static int lastState;

    public static void openHandPanel(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && ModulePanelScreen.hasRows(mc.player, hand)) mc.setScreen(new ModulePanelScreen(hand));
    }

    public static void openWornPanel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && ModulePanelScreen.hasRows(mc.player, null)) mc.setScreen(new ModulePanelScreen(null));
    }

    public static void clientTick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        if (mc.screen == null) while (ModKeyBindings.SUIT_PANEL.consumeClick()) openWornPanel();
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!ModuleData.isSuitPiece(chest)) { report(0); return; }
        verticalFlight(p, chest);
        report(jetpack(p, chest));
    }

    /** Creative-style flight (the Plasma suit): faster up and down with the vertical flight module. */
    private static void verticalFlight(LocalPlayer p, ItemStack chest) {
        if (!p.getAbilities().flying) return;
        int pct = ModuleData.value(chest, ArmorModule.VERTICAL_FLIGHT);
        if (pct <= 100) return;
        int dir = (p.input.jumping ? 1 : 0) - (p.input.shiftKeyDown ? 1 : 0);
        if (dir == 0) return;
        double extra = dir * p.getAbilities().getFlyingSpeed() * 3.0 * (pct / 100.0 - 1.0);
        p.setDeltaMovement(p.getDeltaMovement().add(0, extra, 0));
    }

    /** Moves the player with the Nexite jetpack and returns what it did: 0 nothing, 1 thrust, 2 hover. */
    private static int jetpack(LocalPlayer p, ItemStack chest) {
        if (!ModuleData.isNexite(chest)) return 0;
        int mode = ModuleData.value(chest, ArmorModule.JETPACK);
        if (mode < 1 || p.getAbilities().flying || p.onGround() || p.isPassenger() || p.isFallFlying() || p.isInWater()
                || SuitEnergy.get(chest) <= 0) return 0;
        int state = 0;
        if (p.input.jumping) state = 1;
        else if (mode == 2 && p.getDeltaMovement().y < 0) state = 2;
        if (state == 0) return 0;
        // the flight speed module also speeds up the jetpack's air control
        int horiz = ModuleData.value(chest, ArmorModule.FLIGHT_SPEED);
        if (horiz > 100) p.moveRelative(0.02f * (horiz / 100f - 1f), new Vec3(p.xxa, 0, p.zza));
        Vec3 d = p.getDeltaMovement();
        if (state == 1) {
            int vert = ModuleData.value(chest, ArmorModule.VERTICAL_FLIGHT);
            double max = THRUST_MAX * (vert > 0 ? vert / 100.0 : 1.0);
            if (d.y < max) p.setDeltaMovement(d.x, Math.min(max, d.y + THRUST), d.z);
        } else {
            double floor = p.input.shiftKeyDown ? HOVER_FALL_FAST : HOVER_FALL;
            if (d.y < floor) p.setDeltaMovement(d.x, floor, d.z);
        }
        p.resetFallDistance();
        return state;
    }

    /** Tells the server what the jetpack does: on every change and every half second while it works. */
    private static void report(int state) {
        Minecraft mc = Minecraft.getInstance();
        if (state != lastState || (state != 0 && mc.player != null && mc.player.tickCount % 10 == 0)) {
            ModMessages.sendToServer(new JetpackPacket(state));
            lastState = state;
        }
    }
}
