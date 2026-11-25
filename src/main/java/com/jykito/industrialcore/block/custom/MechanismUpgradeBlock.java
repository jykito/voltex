package com.jykito.industrialcore.block.custom;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;

/**
 * Late multiblock upgrade block: stands in a mechanism cell of a late machine, or in its bay slot of that kind.
 * It has no logic of its own; the core reads these blocks when checking the structure. A machine takes at most one
 * block of each kind: a second one keeps it from forming.
 * <ul>
 *   <li>{@link Kind#PARALLEL}, tiers I to III: more operations per batch ({@link #PARALLEL_BONUS} over the base).</li>
 *   <li>{@link Kind#SPEED}, tiers I to III: a shorter batch ({@link #SPEED_TIME_PERCENT}); the batch's energy is the
 *   recipe's times a surcharge ({@link #SPEED_ENERGY_PERMILLE}), drawn over the shorter batch, so FE/t rises.</li>
 *   <li>{@link Kind#NO_PAUSE}, one block: no pause before the next batch after a finished one.</li>
 * </ul>
 * In a machine drawn piece by piece it is {@link #HIDDEN} while the machine is formed: the core's renderer draws its card
 * in the bay instead. It stays solid and keeps its own drop.
 */
public class MechanismUpgradeBlock extends Block {

    public enum Kind { PARALLEL, SPEED, NO_PAUSE }

    /** Not drawn: the formed machine shows it as a card in its bay. Set and cleared by the core. */
    public static final BooleanProperty HIDDEN = BooleanProperty.create("hidden");

    /** Parallel operations a parallel block adds to the base, by tier I, II, III (64 base: 128, 192, 256 in all). */
    public static final int[] PARALLEL_BONUS = {64, 128, 192};
    /** A batch's length in percent of the recipe's time, by speed tier I, II, III; 0 is a single tick. */
    public static final int[] SPEED_TIME_PERCENT = {50, 20, 0};
    /** A batch's energy in per mille of the recipe's (FE/t times operations times time), by speed tier I, II, III. */
    public static final int[] SPEED_ENERGY_PERMILLE = {1100, 1250, 1500};

    private final Kind kind;
    private final int tier;

    /** @param tier 1 to 3 for parallel and speed; 1 for the no-pause block */
    public MechanismUpgradeBlock(Properties props, Kind kind, int tier) {
        super(props);
        this.kind = kind;
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(HIDDEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(HIDDEN);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(HIDDEN) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    public Kind kind() { return kind; }
    public int tier() { return tier; }

    /** Operations this block adds to the base parallel; 0 for other kinds. */
    public int parallelBonus() { return kind == Kind.PARALLEL ? PARALLEL_BONUS[tier - 1] : 0; }

    /** A batch's length in percent of the recipe's time with a speed block of this tier (0 = one tick); 100 without. */
    public static int timePercent(int speedTier) { return speedTier <= 0 ? 100 : SPEED_TIME_PERCENT[speedTier - 1]; }

    /** A batch's energy in per mille of the recipe's with a speed block of this tier; 1000 without. */
    public static int energyPermille(int speedTier) { return speedTier <= 0 ? 1000 : SPEED_ENERGY_PERMILLE[speedTier - 1]; }

    /** A per mille value as a plain multiplier, 1250 -> "1.25". */
    public static String multiplier(int permille) { return BigDecimal.valueOf(permille, 3).stripTrailingZeros().toPlainString(); }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tip, TooltipFlag flag) {
        String key = "tooltip.industrial_core.mechanism_upgrade.";
        switch (kind) {
            case PARALLEL -> tip.add(Component.translatable(key + "parallel_total", parallelBonus(),
                    com.jykito.industrialcore.block.entity.LateMachineCoreBlockEntity.BASE_PARALLEL + parallelBonus()).withStyle(ChatFormatting.GRAY));
            case SPEED -> {
                int pct = timePercent(tier);
                tip.add((pct == 0 ? Component.translatable(key + "speed_tick") : Component.translatable(key + "speed_time", pct))
                        .withStyle(ChatFormatting.GRAY));
                tip.add(Component.translatable(key + "speed_energy", multiplier(energyPermille(tier))).withStyle(ChatFormatting.GRAY));
            }
            case NO_PAUSE -> tip.add(Component.translatable(key + "no_pause").withStyle(ChatFormatting.GRAY));
        }
        tip.add(Component.translatable(key + "one_each").withStyle(ChatFormatting.DARK_GRAY));
    }
}
