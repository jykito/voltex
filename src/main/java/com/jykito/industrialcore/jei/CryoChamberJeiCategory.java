package com.jykito.industrialcore.jei;

import com.jykito.industrialcore.IndustrialCore;
import com.jykito.industrialcore.block.entity.CryoCoreBlockEntity;
import com.jykito.industrialcore.fluid.ModFluids;
import com.jykito.industrialcore.item.ModItems;
import com.jykito.industrialcore.recipe.CryoRecipe;
import com.jykito.industrialcore.screen.CryoChamberScreen;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Arrays;
import java.util.List;

/**
 * Cryo chamber in JEI, in the look of its window (generator tools/texture_viewer/windows/cryo/build.js, "6final").
 * <p>
 * The main thing the card must say is at which STAGE the recipe works: a stage is a state of the installation the
 * player pays for with minutes of heat supply. So the frost track is filled exactly to the needed depth, the needed
 * zone is underlined and its numeral white, and the top line gives the needed depth next to FE/t and the time. The
 * depth module that stage needs is shown as a catalyst, as are the rods.
 */
public class CryoChamberJeiCategory implements IRecipeCategory<CryoRecipe> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(IndustrialCore.MODID, "textures/gui/jei/jei_cryo_chamber.png");

    private static final int TEX_W = 176, TEX_H = 220, VIS_W = 176, VIS_H = 151;

    // tanks: coolant in on the left, spent coolant and product out on the right
    private static final int TANK_W = 16, TANK_H = 64, TANK_Y = 66;
    private static final int COOLANT_X = 12, HOT_X = 130, PRODUCT_X = 151;
    private static final int GLASS_U = 2, GLASS_V = 155;

    private static final int IN_X = 44, OUT_X = 100, SLOT_Y = 68;
    private static final int MODULE_X = 72, MODULE_Y = 90;

    private static final int ROD_Y = 112;
    private static final int[] ROD_X = {49, 72, 95};
    private static final int FRAME_Y = 110, FRAME_W = 20, FRAME_H = 20;
    private static final int[] FRAME_X = {47, 70, 93};
    private static final int FRAME_SRC_U = 60, FRAME_SRC_V = 155;

    private static final int BAR_W = 110, BAR_H = 6, ENERGY_X = 33, ENERGY_Y = 137;

    /** The snowflake progress, as in the window: box (x, y, w, h) from the centre, sprite (u, v), direction signs. */
    private static final int SNOW_X = 79, SNOW_Y = 72;
    private static final int[][] ARMS = {
            { -3, -11, 7, 10, 24, 192,  0, -1},
            {  2,  -6, 9,  6, 32, 192,  1, -1},
            {  2,   1, 9,  6, 42, 192,  1,  1},
            { -3,   2, 7, 10, 52, 192,  0,  1},
            {-10,   1, 9,  6, 60, 192, -1,  1},
            {-10,  -6, 9,  6, 70, 192, -1, -1},
    };
    private static final int PROG_CYCLE_TICKS = 40;

    // top line: the needed depth (target mark), FE/t, time, spread evenly
    private static final int LINE_X0 = 9, LINE_X1 = 166, LINE_ICON_Y = 12, LINE_TEXT_Y = 11, ICON_GAP = 2;
    private static final int TARGET_U = 150, TARGET_V = 155;

    // frost track, filled to the needed depth
    private static final int TRACK_X = 30, TRACK_Y = 26, TRACK_H = 6, TRACK_W = 115;
    private static final int[] ZONE_X = {30, 66, 102}, ZONE_W = {35, 35, 43};
    private static final int FILL_U = 24, FILL_V = 182;
    private static final int KNOB_U = 140, KNOB_V = 155, KNOB_W = 5, KNOB_H = 11;
    private static final int ZONE_LABEL_Y = 38;
    private static final int WHITE = 0xFFFFFF, ZONE_LIT = 0x8AF4FF, ZONE_OFF = 0x3E5058, TIME_COLOR = 0xB0B0B0;

    private final RecipeType<CryoRecipe> recipeType;
    private final IDrawable background;
    private final IDrawable icon;
    private final Component title;
    private final JeiGui.Anim anim = new JeiGui.Anim();

    public CryoChamberJeiCategory(IGuiHelper helper, RecipeType<CryoRecipe> type,
                                  ItemStack iconStack, Component title) {
        this.recipeType = type;
        this.title = title;
        this.background = helper.drawableBuilder(TEXTURE, 0, 0, VIS_W, VIS_H)
                .setTextureSize(TEX_W, TEX_H)
                .build();
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK, iconStack);
    }

    @Override public RecipeType<CryoRecipe> getRecipeType() { return recipeType; }
    @Override public Component getTitle()      { return title; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon()       { return icon; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CryoRecipe recipe, IFocusGroup focuses) {
        int stage = recipe.getRequiredStage();
        int coolant = CryoCoreBlockEntity.coolantPerTick(stage) * recipe.getProcessingTime();

        // coolant for the whole run, not per tick: the player cares what one batch costs
        fluidSlot(builder, RecipeIngredientRole.INPUT, COOLANT_X,
                new FluidStack(ModFluids.SOURCE_COOLANT.get(), coolant));
        fluidSlot(builder, RecipeIngredientRole.OUTPUT, HOT_X,
                new FluidStack(ModFluids.SOURCE_HOT_COOLANT.get(), coolant));
        if (recipe.hasFluidResult())
            fluidSlot(builder, RecipeIngredientRole.OUTPUT, PRODUCT_X, recipe.makeFluidResult());

        builder.addSlot(RecipeIngredientRole.INPUT, IN_X, SLOT_Y)
               .addItemStacks(withCount(recipe.getIngredient().getItems(), recipe.getIngredientCount()));

        if (recipe.hasItemResult())
            builder.addSlot(RecipeIngredientRole.OUTPUT, OUT_X, SLOT_Y)
                   .addItemStack(recipe.getResult().copy());

        // The depth module lets the chamber go deeper than stage 1: stage 2 takes module II or III, stage 3 module III.
        if (stage >= 2) {
            IRecipeSlotBuilder module = builder.addSlot(RecipeIngredientRole.CATALYST, MODULE_X, MODULE_Y);
            if (stage == 2) module.addItemStack(new ItemStack(ModItems.DEPTH_MODULE_2.get()));
            module.addItemStack(new ItemStack(ModItems.DEPTH_MODULE_3.get()));
        }

        // Rods are not an ingredient but an accelerator, hence a catalyst rather than an input.
        for (int r = 0; r < ROD_X.length; r++)
            builder.addSlot(RecipeIngredientRole.CATALYST, ROD_X[r], ROD_Y)
                   .addItemStack(new ItemStack(ModItems.CRYO_ROD.get()))
                   .addItemStack(new ItemStack(ModItems.CRYO_ROD_T2.get()))
                   .addItemStack(new ItemStack(ModItems.CRYO_ROD_T3.get()));
    }

    private void fluidSlot(IRecipeLayoutBuilder builder, RecipeIngredientRole role, int x, FluidStack fs) {
        IRecipeSlotBuilder slot = builder.addSlot(role, x, TANK_Y);
        if (fs.isEmpty()) return;
        slot.setCustomRenderer(NeoForgeTypes.FLUID_STACK,
                    new FluidTankRenderer(TANK_W, TANK_H, TEXTURE, GLASS_U, GLASS_V, TEX_W, TEX_H))
            .addFluidStack(fs.getFluid(), fs.getAmount());
    }

    @Override
    public void draw(CryoRecipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        int stage = recipe.getRequiredStage();

        // the snowflake builds up over a 40-tick cycle, as the progress does in the window
        float p = (net.minecraft.Util.getMillis() / 50 % PROG_CYCLE_TICKS) / (float) PROG_CYCLE_TICKS;
        snowflake(g, p);

        // rod corners are always lit: on the card the slots are never empty
        for (int r = 0; r < FRAME_X.length; r++)
            g.blit(TEXTURE, FRAME_X[r], FRAME_Y, FRAME_SRC_U, FRAME_SRC_V, FRAME_W, FRAME_H, TEX_W, TEX_H);

        anim.advance();
        JeiGui.tileFill(g, JeiGui.ENERGY_FILL, ENERGY_X, ENERGY_Y, BAR_W, anim.frame());

        // top line
        String need = String.valueOf(CryoCoreBlockEntity.depthForStage(stage));
        String fe = JeiGui.fe(recipe.getEnergyCostPerTick()) + " FE/t";
        String time = JeiGui.secs(recipe.getProcessingTime());
        int[] w = {5 + ICON_GAP + textW(font, need), textW(font, fe), textW(font, time)};
        int[] gx = CryoChamberScreen.evenX(w, LINE_X0, LINE_X1);
        g.blit(TEXTURE, gx[0], LINE_ICON_Y, TARGET_U, TARGET_V, 5, 5, TEX_W, TEX_H);
        g.drawString(font, need, gx[0] + 5 + ICON_GAP, LINE_TEXT_Y, WHITE, false);
        g.drawString(font, fe, gx[1], LINE_TEXT_Y, JeiGui.ENERGY, false);
        g.drawString(font, time, gx[2], LINE_TEXT_Y, TIME_COLOR, false);

        // frost track filled to the needed depth, the needed zone marked
        int px = CryoChamberScreen.trackPx(CryoCoreBlockEntity.depthForStage(stage), TRACK_X, ZONE_X, ZONE_W, TRACK_W);
        if (px > 0) g.blit(TEXTURE, TRACK_X, TRACK_Y, FILL_U, FILL_V, px, TRACK_H, TEX_W, TEX_H);
        if (stage >= 1 && stage <= ZONE_X.length) {
            int za = ZONE_X[stage - 1], zb = za + ZONE_W[stage - 1] - 1, bx = TRACK_X + px - 1, c = 0xFF000000 | WHITE;
            g.fill(za, TRACK_Y + 8, zb + 1, TRACK_Y + 9, c);
            g.fill(bx, TRACK_Y - 2, bx + 1, TRACK_Y + 8, c);
            g.fill(bx - 2, TRACK_Y - 5, bx + 3, TRACK_Y - 4, c);
            g.fill(bx - 1, TRACK_Y - 4, bx + 2, TRACK_Y - 3, c);
            g.fill(bx, TRACK_Y - 3, bx + 1, TRACK_Y - 2, c);
        }
        g.blit(TEXTURE, TRACK_X + px - 2, TRACK_Y - 2, KNOB_U, KNOB_V, KNOB_W, KNOB_H, TEX_W, TEX_H);
        for (int k = 0; k < ZONE_X.length; k++) {
            int color = k == stage - 1 ? WHITE : k < stage ? ZONE_LIT : ZONE_OFF;
            Component mark = Component.translatable("gui.industrial_core.cryo.stage_mark." + (k + 1));
            float cx = ZONE_X[k] + (ZONE_W[k] - 1) / 2f;
            g.drawString(font, mark, Math.round(cx - textW(font, mark.getString()) / 2f), ZONE_LABEL_Y, color, false);
        }
    }

    private void snowflake(GuiGraphics g, float p) {
        if (p <= 0) return;
        g.fill(SNOW_X - 1, SNOW_Y - 1, SNOW_X + 2, SNOW_Y + 2, 0xFF8AF4FF);
        g.fill(SNOW_X, SNOW_Y, SNOW_X + 1, SNOW_Y + 1, 0xFFFFFFFF);
        for (int k = 0; k < ARMS.length; k++) {
            float f = Math.max(0f, Math.min(1f, p * ARMS.length - k));
            if (f <= 0) break;
            int[] a = ARMS[k];
            int w = a[6] != 0 ? (int) Math.ceil(f * a[2]) : a[2];
            int h = (int) Math.ceil(f * a[3]);
            int sx = a[6] < 0 ? a[2] - w : 0, sy = a[7] < 0 ? a[3] - h : 0;
            g.blit(TEXTURE, SNOW_X + a[0] + sx, SNOW_Y + a[1] + sy, a[4] + sx, a[5] + sy, w, h, TEX_W, TEX_H);
        }
    }

    private static int textW(Font font, String s) { return Math.max(0, font.width(s) - 1); }

    @Override
    public List<Component> getTooltipStrings(CryoRecipe recipe, IRecipeSlotsView view, double mx, double my) {
        if (inRect(mx, my, TRACK_X - 3, TRACK_Y - 5, TRACK_W + 6, ZONE_LABEL_Y + 8 - (TRACK_Y - 5))) {
            return List.of(
                    Component.translatable("jei.industrial_core.cryo.stage", recipe.getRequiredStage())
                            .withStyle(com.jykito.industrialcore.ModStyle.ENERGY_STYLE),
                    Component.translatable("jei.industrial_core.cryo.depth_needed",
                            CryoCoreBlockEntity.depthForStage(recipe.getRequiredStage())).withStyle(ChatFormatting.GRAY),
                    Component.translatable("jei.industrial_core.cryo.heat_needed",
                            CryoCoreBlockEntity.depthForStage(recipe.getRequiredStage())).withStyle(ChatFormatting.GOLD));
        }
        if (inRect(mx, my, ENERGY_X, ENERGY_Y, BAR_W, BAR_H)) {
            return List.of(
                    Component.translatable("jei.industrial_core.energy").withStyle(com.jykito.industrialcore.ModStyle.ENERGY_STYLE),
                    Component.literal(JeiGui.fe(recipe.getEnergyCostPerTick()) + " FE/t").withStyle(ChatFormatting.GRAY),
                    Component.translatable("jei.industrial_core.time", recipe.getProcessingTime() / 20)
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
        return List.of();
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static List<ItemStack> withCount(ItemStack[] stacks, int count) {
        return Arrays.stream(stacks)
                .map(s -> { ItemStack c = s.copy(); c.setCount(count); return c; })
                .toList();
    }
}
