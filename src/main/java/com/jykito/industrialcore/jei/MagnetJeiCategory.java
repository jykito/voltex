package com.jykito.industrialcore.jei;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.item.ModItems;
import com.jykito.industrialcore.item.custom.MagnetCoilItem;
import com.jykito.industrialcore.recipe.AcceleratorRecipe;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;

/**
 * JEI category of the magnet-accelerator: 8 inputs in a ring -> output; the coils the recipe takes in a cell under the ring
 * (a catalyst slot), the gate and the x2 band, FE/t and the time at 1x beside it, the energy bar under them. The card is
 * the window's c3 look (tools/texture_viewer/windows/magnet/build.js).
 */
public class MagnetJeiCategory implements IRecipeCategory<AcceleratorRecipe> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/jei/jei_magnet.png");
    private static final ResourceLocation PROG_ANIM =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/progress_bar_magnet_anim.png");
    private static final int TEX_W = 154, TEX_H = 220, VIS_W = 154, VIS_H = 146;

    // 8 inputs in a ring + the output in the centre
    private static final int[][] IN = {
            {69,18},{46,27},{33,48},{46,69},
            {92,27},{105,48},{92,69},{69,78} };
    private static final int OUT_X = 69, OUT_Y = 48;
    private static final int EBAR_X = 22, EBAR_Y = 125, EBAR_W = 110;
    private static final int PROG_X = 46, PROG_Y = 25, PROG_FRAME = 64, PROG_FRAMES = 18; // 64x64 shape, centred on the output (+1,+1)
    private static final int COIL_X = 11, COIL_Y = 102;                                  // the coil cell (its frame is in the background)
    private static final int TXT_X = 33, TXT_R = 142, TXT_Y = 103, TXT_LINE = 10;        // gate and x2 left, FE/t and the time right-aligned

    private final RecipeType<AcceleratorRecipe> recipeType;
    private final IDrawable background, icon;
    private final Component title;
    private final JeiGui.Anim eAnim = new JeiGui.Anim();
    private int pTick = 0, pFrame = 0;

    public MagnetJeiCategory(IGuiHelper helper, RecipeType<AcceleratorRecipe> type, ItemStack iconStack, Component title) {
        this.recipeType = type;
        this.title = title;
        this.background = helper.drawableBuilder(TEXTURE, 0, 0, VIS_W, VIS_H).setTextureSize(TEX_W, TEX_H).build();
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK, iconStack);
    }

    @Override public RecipeType<AcceleratorRecipe> getRecipeType() { return recipeType; }
    @Override public Component getTitle()      { return title; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon()       { return icon; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AcceleratorRecipe recipe, IFocusGroup focuses) {
        var ings = recipe.getIngredients();
        int[] counts = recipe.getCounts();
        for (int i = 0; i < ings.size() && i < IN.length; i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, IN[i][0], IN[i][1])
                   .addItemStacks(withCount(ings.get(i).getItems(), i < counts.length ? counts[i] : 1));
        }
        RegistryAccess ra = Minecraft.getInstance().level != null
                ? Minecraft.getInstance().level.registryAccess() : RegistryAccess.EMPTY;
        builder.addSlot(RecipeIngredientRole.OUTPUT, OUT_X, OUT_Y).addItemStack(recipe.getResultItem(ra));
        // the coils that run it: its tier and above
        List<ItemStack> coils = java.util.stream.Stream.of(ModItems.MAGNET_COPPER_COIL.get(), ModItems.MAGNET_SUPERCONDUCTOR_COIL.get(), ModItems.MAGNET_GRAVITON_COIL.get())
                .filter(i -> i instanceof MagnetCoilItem m && m.getTier() >= recipe.getMinTier())
                .map(ItemStack::new).toList();
        if (!coils.isEmpty()) builder.addSlot(RecipeIngredientRole.CATALYST, COIL_X, COIL_Y).addItemStacks(coils);
    }

    @Override
    public void draw(AcceleratorRecipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
        if (++pTick >= 4) { pTick = 0; pFrame = (pFrame + 1) % PROG_FRAMES; }           // progress shape (animation frames)
        g.blit(PROG_ANIM, PROG_X, PROG_Y, 0, pFrame * PROG_FRAME, PROG_FRAME, PROG_FRAME, PROG_FRAME, PROG_FRAME * PROG_FRAMES);

        eAnim.advance();                                                                // energy bar (animated fill)
        JeiGui.tileFill(g, JeiGui.ENERGY_FILL, EBAR_X, EBAR_Y, EBAR_W, eAnim.frame());

        var font = Minecraft.getInstance().font;                                        // parameters at 1x, beside the coil cell
        g.drawString(font, Component.translatable("jei.industrial_core.magnet.gate_short", (int) recipe.getMinInstab()), TXT_X, TXT_Y, 0xFFFFD24A, false);
        if (recipe.getBandHi() > recipe.getBandLo())
            g.drawString(font, Component.translatable("jei.industrial_core.magnet.x2_short", (int) recipe.getBandLo(), (int) recipe.getBandHi()), TXT_X, TXT_Y + TXT_LINE, 0xFF6BE06B, false);
        String fe = JeiGui.fe(recipe.getEnergyPerTick()) + " FE/t", secs = JeiGui.secs(recipe.getProcessingTime());
        g.drawString(font, fe, TXT_R - (font.width(fe) - 1), TXT_Y, 0xFF000000 | JeiGui.ENERGY, false);
        g.drawString(font, secs, TXT_R - (font.width(secs) - 1), TXT_Y + TXT_LINE, 0xFFB0B0B0, false);
    }

    @Override
    public List<Component> getTooltipStrings(AcceleratorRecipe recipe, IRecipeSlotsView view, double mx, double my) {
        if (mx >= EBAR_X && mx < EBAR_X + EBAR_W && my >= EBAR_Y && my < EBAR_Y + JeiGui.FILL_H) {
            return List.of(Component.literal(JeiGui.fe(recipe.getEnergyPerTick()) + " FE/t").withStyle(ChatFormatting.GRAY));
        }
        return List.of();
    }

    private static List<ItemStack> withCount(ItemStack[] stacks, int count) {
        return Arrays.stream(stacks).map(s -> { ItemStack c = s.copy(); c.setCount(Math.max(1, count)); return c; }).toList();
    }
}
