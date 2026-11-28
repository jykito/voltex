package com.jykito.industrialcore.compat.mekanism.client;

import com.jykito.industrialcore.compat.mekanism.ChemicalPortContent;
import com.jykito.industrialcore.compat.mekanism.ChemicalPortMenu;
import com.jykito.industrialcore.item.upgrade.PortUpgradeItem;
import com.jykito.industrialcore.screen.FluidGauge;
import com.jykito.industrialcore.screen.ItemFluidPortScreen;
import com.jykito.industrialcore.screen.MachineScreen;
import com.mojang.blaze3d.systems.RenderSystem;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.List;

/**
 * Chemical port window on the art of the regular port window: the chemical gauges over the slot grid (the same gauge row as
 * the fluid tanks, the chemical drawn with its Mekanism icon in its tint), the auto-exchange button in the first button
 * place, the upgrade slot where it always is.
 */
public class ChemicalPortScreen extends MachineScreen<ChemicalPortMenu> {

    private static final int TANK_X = ItemFluidPortScreen.TANK_X, TANK_Y = ItemFluidPortScreen.TANK_Y,
            TANK_W = ItemFluidPortScreen.TANK_W, TANK_H = ItemFluidPortScreen.TANK_H;
    private static final int BTN = ItemFluidPortScreen.BTN;
    private static final int AUTO_X = ItemFluidPortScreen.BTN_X, AUTO_Y = ItemFluidPortScreen.BTN_Y;
    // labels between the button and the upgrade slot
    private static final int INFO_X = AUTO_X + BTN + 4, INFO_Y = AUTO_Y + 2;

    private static final int C_LABEL = 0xFF9AA0A6, C_VALUE = 0xFFE0E0E0;

    private final ResourceLocation texture;

    public ChemicalPortScreen(ChemicalPortMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        // own window since 2026-11-28 (the author's pick «Шкала давления»): the item/fluid port layout, gas-tank gauges
        this.texture = ResourceLocation.fromNamespaceAndPath(com.jykito.industrialcore.IndustrialCore.MODID,
                menu.isOutput() ? "textures/gui/chemical_output_port_gui.png" : "textures/gui/chemical_input_port_gui.png");
    }

    /** Called from the client setup only when Mekanism is installed. */
    public static void register(RegisterMenuScreensEvent event) {
        event.register(ChemicalPortContent.CHEMICAL_PORT_MENU.get(), ChemicalPortScreen::new);
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        int x = leftPos, y = topPos;
        g.blit(texture, x, y, 0, 0, imageWidth, imageHeight, TEX_W, TEX_H);

        long cap = menu.getCapacity();
        ItemFluidPortScreen.drawGauges(g, texture, x + TANK_X, y + TANK_Y, TANK_W, TANK_H, menu.openTanks(),
                (gg, t, gx, gy, w, h) -> drawChemical(gg, menu.blockEntity.getChemicalTank(t).getStack(), cap, gx, gy, w, h));

        ItemFluidPortScreen.drawButton(g, texture, x + AUTO_X, y + AUTO_Y, inAuto(mx, my));
        g.renderItem(new ItemStack(Items.HOPPER), x + AUTO_X + 1, y + AUTO_Y + 1);
        // off: the hopper fades under the button's translucent fill
        if (!menu.isAuto()) g.fill(x + AUTO_X + 1, y + AUTO_Y + 1, x + AUTO_X + BTN - 1, y + AUTO_Y + BTN - 1, 200, 0xB0202020);

        drawScaled(g, Component.translatable("gui.industrial_core.port.chemicals").getString(), x + INFO_X, y + INFO_Y, C_LABEL, 0.8f);
        drawScaled(g, Component.translatable("gui.industrial_core.port.tanks", menu.openTanks(), PortUpgradeItem.MAX_TANKS).getString(),
                x + INFO_X, y + INFO_Y + 9, C_VALUE, 0.8f);
    }

    /** A chemical fills the gauge from the bottom: its Mekanism icon from the block atlas in the chemical's tint. */
    private static void drawChemical(GuiGraphics g, ChemicalStack stack, long capacity, int x, int y, int w, int h) {
        if (stack.isEmpty() || capacity <= 0) return;
        int fillH = (int) Math.min(h, (double) stack.getAmount() / capacity * h);
        if (fillH <= 0) return;
        Chemical chemical = stack.getChemical();
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(chemical.getIcon());
        FluidGauge.fill(g, sprite, chemical.getTint(), fillH, x, y, w, h);
    }

    @Override
    protected void renderTooltips(GuiGraphics g, int mx, int my) {
        int t = ItemFluidPortScreen.gaugeAt(mx, my, leftPos + TANK_X, topPos + TANK_Y, TANK_W, TANK_H, menu.openTanks());
        if (t >= 0) {
            ChemicalStack stack = menu.blockEntity.getChemicalTank(t).getStack();
            long cap = menu.getCapacity();
            g.renderTooltip(font, stack.isEmpty()
                    ? Component.translatable("gui.industrial_core.empty").append(": 0 / " + cap + " mB")
                    : Component.literal("").append(stack.getTextComponent()).append(": " + stack.getAmount() + " / " + cap + " mB"), mx, my);
        }

        if (inAuto(mx, my)) {
            Component state = Component.translatable(menu.isAuto() ? "gui.industrial_core.port.auto_on" : "gui.industrial_core.port.auto_off");
            Component what = Component.translatable(menu.isOutput() ? "gui.industrial_core.port.auto_push" : "gui.industrial_core.port.auto_pull")
                    .withStyle(ChatFormatting.GRAY);
            g.renderComponentTooltip(font, List.of(state, what), mx, my);
        }

        if (menu.getSlot(0).getItem().isEmpty() && in(mx, my, ChemicalPortMenu.UPGRADE_X, ChemicalPortMenu.UPGRADE_Y, 16, 16))
            g.renderTooltip(font, Component.translatable("gui.industrial_core.port.upgrade_slot"), mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0 && inAuto(mx, my) && minecraft != null && minecraft.gameMode != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ChemicalPortMenu.BTN_AUTO);
            return true;
        }
        return super.mouseClicked(mx, my, btn);
    }

    private boolean inAuto(double mx, double my) { return in(mx, my, AUTO_X, AUTO_Y, BTN, BTN); }

    private boolean in(double mx, double my, int rx, int ry, int w, int h) {
        return mx >= leftPos + rx && mx < leftPos + rx + w && my >= topPos + ry && my < topPos + ry + h;
    }

    private void drawScaled(GuiGraphics g, String txt, float x, float y, int col, float s) {
        g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale(s, s, 1f);
        g.drawString(font, txt, 0, 0, col, false);
        g.pose().popPose();
    }
}
