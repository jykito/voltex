package com.jykito.industrialcore.module;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What the suit modules do (Forge event bus). Server side: night vision, feeding, the jetpack's energy, flight speed,
 * run speed. Both sides: jump height and mining in the air (the client moves the player and computes dig speed too).
 * The jetpack's and the vertical flight's movement are in client/ModuleClientHooks. Also the drill filter (block
 * drops) and the anvil closed for drills.
 */
public class ArmorModuleEvents {

    private static final ResourceLocation RUN_SPEED_ID = ResourceLocation.fromNamespaceAndPath(com.jykito.industrialcore.IndustrialCore.MODID, "run_speed_module");
    private static final String NV_TAG = "voltex_module_nv", FLY_TAG = "voltex_module_fly";
    private static final float VANILLA_FLY_SPEED = 0.05f;
    /** Jetpack state per player, sent by the client: 1 thrust, 2 hover. */
    private static final Map<UUID, Integer> JETPACK = new HashMap<>();
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    /** Jump velocity for each height in tenths of a block, 10..30 (vanilla jump is 0.42 = 1.25 blocks). */
    private static final double[] JUMP_V = new double[31];

    static {
        for (int t = 10; t <= 30; t++) {
            double lo = 0.3, hi = 1.2, want = t / 10.0;
            for (int i = 0; i < 50; i++) { double m = (lo + hi) / 2; if (jumpHeight(m) < want) lo = m; else hi = m; }
            JUMP_V[t] = hi;
        }
    }

    /** Peak height of a jump starting at this upward speed, with the game's gravity and drag. */
    private static double jumpHeight(double v) {
        double y = 0, vy = v, max = 0;
        for (int t = 0; t < 100 && (vy > 0 || y >= max); t++) { y += vy; vy = (vy - 0.08) * 0.98; max = Math.max(max, y); }
        return max;
    }

    public static void setJetpack(ServerPlayer player, int state) {
        if (state == 0) JETPACK.remove(player.getUUID()); else JETPACK.put(player.getUUID(), state);
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;
        ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD), chest = p.getItemBySlot(EquipmentSlot.CHEST),
                legs = p.getItemBySlot(EquipmentSlot.LEGS);
        if (p.tickCount % 20 == 0) {
            nightVision(p, head);
            feeding(p, head);
        }
        jetpack(p, chest);
        if (p.tickCount % 10 == 0) {
            flightSpeed(p, chest);
            runSpeed(p, legs);
        }
    }

    private static void nightVision(Player p, ItemStack head) {
        CompoundTag pd = p.getPersistentData();
        boolean on = ModuleData.isSuitPiece(head) && ModuleData.active(head, ArmorModule.NIGHT_VISION)
                && SuitEnergy.drain(head, ArmorModule.NIGHT_VISION_FE_PER_SECOND);
        if (on) {
            // 13 s and refreshed every second, so it never reaches the flicker of the last 10 s
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, true));
            pd.putBoolean(NV_TAG, true);
        } else if (pd.getBoolean(NV_TAG)) {
            MobEffectInstance e = p.getEffect(MobEffects.NIGHT_VISION);
            if (e != null && e.isAmbient() && e.getDuration() <= 260) p.removeEffect(MobEffects.NIGHT_VISION);
            pd.remove(NV_TAG);
        }
    }

    private static void feeding(Player p, ItemStack head) {
        if (!ModuleData.isSuitPiece(head) || !ModuleData.active(head, ArmorModule.FEEDING)) return;
        int missing = 20 - p.getFoodData().getFoodLevel();
        if (missing < ArmorModule.FEEDING_HUNGER_GAP || SuitEnergy.get(head) < ArmorModule.FEEDING_FE_PER_ITEM) return;
        Inventory inv = p.getInventory();
        int best = -1, bestFill = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            FoodProperties fp = plainFood(p, s);
            if (fp == null) continue;
            // prefer the food that fills the most without waste, else the smallest one
            int n = fp.nutrition();
            int score = n <= missing ? n * 100 : 10_000 - n;
            if (best < 0 || score > bestFill) { best = i; bestFill = score; }
        }
        if (best < 0) return;
        ItemStack food = inv.getItem(best);
        p.eat(p.level(), food, plainFood(p, food));
        SuitEnergy.drain(head, ArmorModule.FEEDING_FE_PER_ITEM);
    }

    /** Food with no effects and nothing left after eating (no stews, no golden apples, nothing harmful). */
    private static FoodProperties plainFood(Player p, ItemStack s) {
        if (s.isEmpty() || s.hasCraftingRemainingItem()) return null;
        FoodProperties fp = s.getFoodProperties(p);
        return fp != null && fp.nutrition() > 0 && fp.effects().isEmpty() && fp.usingConvertsTo().isEmpty() ? fp : null;
    }

    private static void jetpack(Player p, ItemStack chest) {
        Integer st = JETPACK.get(p.getUUID());
        if (st == null) return;
        boolean fits = ModuleData.isNexite(chest) && ModuleData.value(chest, ArmorModule.JETPACK) >= 1 && !p.getAbilities().flying;
        int cost = st == 1 ? ArmorModule.JETPACK_THRUST_FE_PER_TICK : ArmorModule.JETPACK_HOVER_FE_PER_TICK;
        if (fits && SuitEnergy.drain(chest, cost)) p.resetFallDistance();
        else JETPACK.remove(p.getUUID());
    }

    private static void flightSpeed(Player p, ItemStack chest) {
        CompoundTag pd = p.getPersistentData();
        int pct = ModuleData.isSuitPiece(chest) ? ModuleData.value(chest, ArmorModule.FLIGHT_SPEED) : -1;
        if (pct < 0 && !pd.getBoolean(FLY_TAG)) return;   // never touch a speed we did not set
        float want = VANILLA_FLY_SPEED;
        if (pct > 0) {
            int perTick = pct > 100 ? Math.round(ArmorModule.FLIGHT_SPEED_MAX_FE_PER_TICK * (pct - 100) / 150f) : 0;
            boolean paid = !p.getAbilities().flying || perTick == 0 || SuitEnergy.drain(chest, perTick * 10);
            if (paid) want = VANILLA_FLY_SPEED * pct / 100f;
            pd.putBoolean(FLY_TAG, true);
        } else {
            pd.remove(FLY_TAG);
        }
        if (Math.abs(p.getAbilities().getFlyingSpeed() - want) > 1e-5f) {
            p.getAbilities().setFlyingSpeed(want);
            p.onUpdateAbilities();
        }
    }

    private static void runSpeed(Player p, ItemStack legs) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        int pct = ModuleData.isSuitPiece(legs) ? ModuleData.value(legs, ArmorModule.RUN_SPEED) : -1;
        Vec3 now = p.position(), last = LAST_POS.put(p.getUUID(), now);
        boolean moving = last != null && last.distanceToSqr(now) > 0.25;   // half a block in the last 10 ticks
        boolean powered = pct > 0 && SuitEnergy.get(legs) > 0;
        if (powered && moving) {
            int cost = Math.round(ArmorModule.RUN_SPEED_MAX_FE_PER_TICK * pct / 60f) * 10;
            powered = SuitEnergy.drain(legs, cost);
        }
        double amount = powered ? pct / 100.0 : 0;
        AttributeModifier cur = speed.getModifier(RUN_SPEED_ID);
        if (cur != null && cur.amount() == amount) return;
        if (cur != null) speed.removeModifier(RUN_SPEED_ID);
        if (amount > 0) speed.addTransientModifier(new AttributeModifier(RUN_SPEED_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @SubscribeEvent
    public void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        ItemStack feet = p.getItemBySlot(EquipmentSlot.FEET);
        if (!ModuleData.isSuitPiece(feet)) return;
        int tenths = ModuleData.value(feet, ArmorModule.JUMP);
        if (tenths < 10 || SuitEnergy.get(feet) < ArmorModule.JUMP_FE) return;
        double v = JUMP_V[Math.min(30, tenths)];
        Vec3 d = p.getDeltaMovement();
        if (v <= d.y) return;
        p.setDeltaMovement(d.x, v, d.z);
        if (!p.level().isClientSide()) SuitEnergy.drain(feet, ArmorModule.JUMP_FE);
    }

    @SubscribeEvent
    public void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player p = event.getEntity();
        if (p.onGround()) return;
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        if (ModuleData.isSuitPiece(chest) && ModuleData.active(chest, ArmorModule.AIR_MINING))
            event.setNewSpeed(event.getNewSpeed() * 5f);   // undoes the x5 slowdown of digging in the air
    }

    /** The drill filter module: listed items are deleted right when the block drops them (the 3x3 drops with the drill too). */
    @SubscribeEvent
    public void onBlockDrops(BlockDropsEvent event) {
        ItemStack tool = event.getTool();
        if (ModuleData.isDrill(tool)) event.getDrops().removeIf(e -> ModuleData.filtered(tool, e.getItem()));
    }

    /** Efficiency V on the industrial drill: it breaks instantly what is no harder than cobblestone (and it can mine). */
    @SubscribeEvent
    public void onDrillSpeed(PlayerEvent.BreakSpeed event) {
        Player p = event.getEntity();
        ItemStack tool = p.getMainHandItem();
        if (!(tool.getItem() instanceof com.jykito.industrialcore.item.custom.IndustrialDrillItem)
                || ModuleData.level(tool, DrillModule.EFFICIENCY) < 5 || !tool.isCorrectToolForDrops(event.getState())) return;
        event.getPosition().ifPresent(pos -> {
            float hardness = event.getState().getDestroySpeed(p.level(), pos);
            if (hardness >= 0 && hardness <= DrillModule.INSTANT_HARDNESS)
                event.setNewSpeed(Math.max(event.getNewSpeed(), hardness * 30f + 1f));   // the game breaks a block at once from hardness x 30
        });
    }

    /** Drills take no books and no merging on the anvil: their enchantments come from modules. */
    @SubscribeEvent
    public void onAnvil(AnvilUpdateEvent event) {
        if (ModuleData.isDrill(event.getLeft()) && !event.getRight().isEmpty()) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        JETPACK.remove(event.getEntity().getUUID());
        LAST_POS.remove(event.getEntity().getUUID());
    }
}
