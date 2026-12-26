// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.item;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.DayNightSlash;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaService;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaRegistry;
import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 05 · 昼夜轮生（双刃剑）：基础伤害 8，攻击速度 1.6。
 *
 * <p>被动「日养月息」：白昼近战额外造成随机 5%~30% 伤害并积累日辉；夜晚每次有效攻击吸收造成伤害的随机
 * 5%~30% 生命并积累月华；黎明与黄昏有 10% 概率同时触发双效。日辉与月华跨昼夜独立储存，每 5 次有效攻击
 * 获得 1 层，各自最多储存 20 层。</p>
 *
 * <p>主动「日月同辉」：右键消耗 150 本源及日辉、月华各一层，进入不可刷新的 6 秒平衡状态：同时获得昼夜强化、
 * 15% 移动速度增益、本源魔力自然恢复速度提高 50%，且攻击交替释放射程 12 格的日辉与月华贯穿剑气，间隔至少 8 刻。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class DayNightCycleItem extends SwordItem {
    public static final int HITS_PER_LAYER = 5;
    public static final int MAX_LAYERS = 20;
    public static final int BALANCE_DURATION_TICKS = 120;
    public static final double BALANCE_SPEED_BONUS = 0.15d;
    public static final float MIN_RATIO = 0.05F;
    public static final float MAX_RATIO = 0.30F;
    public static final float TWILIGHT_DUAL_CHANCE = 0.10F;
    public static final long SLASH_INTERVAL_TICKS = 8L;

    private static final String TAG_SUN_HITS = "thekerllos:sun_hits";
    private static final String TAG_SUN_LAYERS = "thekerllos:sun_layers";
    private static final String TAG_MOON_HITS = "thekerllos:moon_hits";
    private static final String TAG_MOON_LAYERS = "thekerllos:moon_layers";
    private static final String TAG_BALANCE_UNTIL = "thekerllos:day_night_balance_until";
    private static final String TAG_SLASH_PARITY = "thekerllos:day_night_slash_parity";

    private static final UUID BALANCE_SPEED_UUID = UUID.fromString("4d6b0c78-8e44-4c69-b2d4-941a647a2f15");

    private static final DustParticleOptions SUN_DUST =
            new DustParticleOptions(new Vector3f(0.99F, 0.89F, 0.56F), 0.95F);
    private static final DustParticleOptions MOON_DUST =
            new DustParticleOptions(new Vector3f(0.18F, 0.36F, 0.72F), 0.95F);
    private static final DustParticleOptions SOURCE_DUST =
            new DustParticleOptions(new Vector3f(0.13F, 0.89F, 0.64F), 1.0F);

    private record PendingHit(int targetId, long gameTime, boolean sun, boolean moon) {
    }

    private static final Map<UUID, PendingHit> PENDING_HITS = new HashMap<>();
    private static final Map<UUID, Long> LAST_SLASH_TICK = new HashMap<>();

    // 玩家基础伤害 1 + 钻石工具等级加成 3 + 剑修饰 4 = 8；攻速 4.0 - 2.4 = 1.6。
    public DayNightCycleItem() {
        super(Tiers.DIAMOND, 4, -2.4F, new Properties());
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(this);
    }

    public static int sunLayers(ItemStack stack) {
        return stack.hasTag() ? Mth.clamp(stack.getTag().getInt(TAG_SUN_LAYERS), 0, MAX_LAYERS) : 0;
    }

    public static int moonLayers(ItemStack stack) {
        return stack.hasTag() ? Mth.clamp(stack.getTag().getInt(TAG_MOON_LAYERS), 0, MAX_LAYERS) : 0;
    }

    public static int sunHits(ItemStack stack) {
        return stack.hasTag() ? Mth.clamp(stack.getTag().getInt(TAG_SUN_HITS), 0, HITS_PER_LAYER - 1) : 0;
    }

    public static int moonHits(ItemStack stack) {
        return stack.hasTag() ? Mth.clamp(stack.getTag().getInt(TAG_MOON_HITS), 0, HITS_PER_LAYER - 1) : 0;
    }

    public static void setLayers(ItemStack stack, int sun, int moon) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(TAG_SUN_LAYERS, Mth.clamp(sun, 0, MAX_LAYERS));
        tag.putInt(TAG_MOON_LAYERS, Mth.clamp(moon, 0, MAX_LAYERS));
    }

    public static void recordSunHit(ItemStack stack) {
        int layers = sunLayers(stack);
        if (layers >= MAX_LAYERS) {
            if (stack.hasTag()) stack.getTag().putInt(TAG_SUN_HITS, 0);
            return;
        }
        int hits = sunHits(stack) + 1;
        CompoundTag tag = stack.getOrCreateTag();
        if (hits >= HITS_PER_LAYER) {
            layers = Math.min(MAX_LAYERS, layers + 1);
            tag.putInt(TAG_SUN_LAYERS, layers);
            tag.putInt(TAG_SUN_HITS, layers >= MAX_LAYERS ? 0 : hits - HITS_PER_LAYER);
        } else {
            tag.putInt(TAG_SUN_HITS, hits);
        }
    }

    public static void recordMoonHit(ItemStack stack) {
        int layers = moonLayers(stack);
        if (layers >= MAX_LAYERS) {
            if (stack.hasTag()) stack.getTag().putInt(TAG_MOON_HITS, 0);
            return;
        }
        int hits = moonHits(stack) + 1;
        CompoundTag tag = stack.getOrCreateTag();
        if (hits >= HITS_PER_LAYER) {
            layers = Math.min(MAX_LAYERS, layers + 1);
            tag.putInt(TAG_MOON_LAYERS, layers);
            tag.putInt(TAG_MOON_HITS, layers >= MAX_LAYERS ? 0 : hits - HITS_PER_LAYER);
        } else {
            tag.putInt(TAG_MOON_HITS, hits);
        }
    }

    /** 按 24000 刻日周期判断白昼（[0, 12000) 为白昼，[12000, 24000) 为夜晚）。 */
    public static boolean isDay(Level level) {
        long timeOfDay = Math.floorMod(level.getDayTime(), 24000L);
        return timeOfDay < 12000L;
    }

    /** 黎明（23000..23999 与 0..999）与黄昏（11000..12999）。 */
    public static boolean isTwilight(Level level) {
        long timeOfDay = Math.floorMod(level.getDayTime(), 24000L);
        return timeOfDay >= 23000L || timeOfDay < 1000L || (timeOfDay >= 11000L && timeOfDay < 13000L);
    }

    public static long balanceUntil(Player player) {
        return player.getPersistentData().getLong(TAG_BALANCE_UNTIL);
    }

    public static boolean isBalanced(Player player) {
        if (!player.isAlive() || player.isSpectator()) return false;
        return player.getPersistentData().getLong(TAG_BALANCE_UNTIL) > player.level().getGameTime();
    }

    public static long balanceRemainingTicks(Player player) {
        if (!player.isAlive() || player.isSpectator()) return 0L;
        return Math.max(0L, player.getPersistentData().getLong(TAG_BALANCE_UNTIL) - player.level().getGameTime());
    }

    public static void setBalanceUntil(Player player, long untilTick) {
        if (untilTick <= player.level().getGameTime()) {
            player.getPersistentData().remove(TAG_BALANCE_UNTIL);
            player.getPersistentData().remove("thekerllos:balance_stats");
            if (!player.level().isClientSide) ManaRecovery.clearSourceHalfCarry(player);
        } else {
            player.getPersistentData().putLong(TAG_BALANCE_UNTIL, untilTick);
        }
        if (!player.level().isClientSide) syncSpeedModifier(player);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isAlive() || player.isSpectator()) {
            return InteractionResultHolder.fail(stack);
        }
        if (isBalanced(player)) return InteractionResultHolder.fail(stack);
        int sun = sunLayers(stack);
        int moon = moonLayers(stack);
        if (sun < 1 || moon < 1) {
            if (!level.isClientSide) EquipmentManaService.notifyFailure(player, "message.thekerllos.day_night_cycle.no_layers");
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            var stats=CastStats.of(stack);
            if (!EquipmentManaService.tryConsume(player, stack, EquipmentManaRegistry.DAY_NIGHT_CYCLE)) {
                return InteractionResultHolder.fail(stack);
            }
            setLayers(stack, sun - 1, moon - 1);
            stats.saveBalance(player);
            setBalanceUntil(player, level.getGameTime() + stats.ticks("duration",BALANCE_DURATION_TICKS));
            level.playSound(null, player, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7F, 1.35F);
            level.playSound(null, player, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.15F);
            if (level instanceof ServerLevel serverLevel) {
                spawnActivationRing(serverLevel, player);
            }
            if (player instanceof ServerPlayer serverPlayer) {
                ManaSyncService.sendIfChanged(serverPlayer);
                DomainNetwork.flashWeapon(serverPlayer, 0x22E2A2);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** 平衡状态下每次使用昼夜轮生攻击时释放贯穿双色剑气（带最短间隔去重）。 */
    public static boolean tryLaunchSlash(Player player) {
        Level level = player.level();
        if (level.isClientSide || !player.isAlive() || player.isSpectator()) return false;
        if (!isBalanced(player) || !player.getMainHandItem().is(TheKerllos.DAY_NIGHT_CYCLE.get())) return false;
        long now = level.getGameTime();
        Long last = LAST_SLASH_TICK.get(player.getUUID());
        if (last != null && now - last < SLASH_INTERVAL_TICKS) return false;
        LAST_SLASH_TICK.put(player.getUUID(), now);

        boolean solar = !player.getPersistentData().getBoolean(TAG_SLASH_PARITY);
        player.getPersistentData().putBoolean(TAG_SLASH_PARITY, solar);
        float roll = solar ? -18.0F : 18.0F;
        DayNightSlash slash = new DayNightSlash(player, roll, solar);
        CastStats.balance(player).attach(slash);
        if (!level.addFreshEntity(slash)) return false;
        level.playSound(null, player, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.85F, 1.25F);
        return true;
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        if (isBalanced(player) && player.getMainHandItem().is(TheKerllos.DAY_NIGHT_CYCLE.get())) {
            tryLaunchSlash(player);
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0.0F || !target.isAlive()) return;
        var source = event.getSource();
        if (!(source.getEntity() instanceof Player player) || source.getDirectEntity() != player
                || !source.is(DamageTypes.PLAYER_ATTACK)) {
            return;
        }
        if (!player.getMainHandItem().is(TheKerllos.DAY_NIGHT_CYCLE.get())) return;

        Level level = target.level();
        boolean triggerSun;
        boolean triggerMoon;
        if (isBalanced(player)) {
            triggerSun = true;
            triggerMoon = true;
        } else if (isTwilight(level) && player.getRandom().nextFloat() < TWILIGHT_DUAL_CHANCE) {
            triggerSun = true;
            triggerMoon = true;
        } else {
            boolean day = isDay(level);
            triggerSun = day;
            triggerMoon = !day;
        }

        if (triggerSun) {
            float bonusRatio = MIN_RATIO + player.getRandom().nextFloat() * (MAX_RATIO - MIN_RATIO);
            event.setAmount(event.getAmount() * (1.0F + bonusRatio));
        }
        PENDING_HITS.put(player.getUUID(),
                new PendingHit(target.getId(), level.getGameTime(), triggerSun, triggerMoon));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamage(LivingDamageEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0.0F) return;
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;
        var source = event.getSource();
        if (!(source.getEntity() instanceof Player player) || source.getDirectEntity() != player
                || !source.is(DamageTypes.PLAYER_ATTACK)) {
            return;
        }
        PendingHit pending = PENDING_HITS.remove(player.getUUID());
        if (pending == null || pending.targetId() != target.getId()
                || pending.gameTime() != target.level().getGameTime()) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        if (!weapon.is(TheKerllos.DAY_NIGHT_CYCLE.get())) return;

        ServerLevel serverLevel = target.level() instanceof ServerLevel sl ? sl : null;
        if (pending.sun()) {
            recordSunHit(weapon);
            if (serverLevel != null) {
                serverLevel.sendParticles(SUN_DUST, target.getX(), target.getY(0.6), target.getZ(),
                        5, 0.25, 0.25, 0.25, 0.02);
            }
        }
        if (pending.moon()) {
            float leachRatio = MIN_RATIO + player.getRandom().nextFloat() * (MAX_RATIO - MIN_RATIO);
            // 过量伤害也计入吸血，不以目标剩余生命封顶。
            float healAmount = event.getAmount() * leachRatio;
            if (healAmount > 0.0F && player.isAlive()) {
                player.heal(healAmount);
            }
            recordMoonHit(weapon);
            if (serverLevel != null) {
                serverLevel.sendParticles(MOON_DUST, target.getX(), target.getY(0.5), target.getZ(),
                        5, 0.25, 0.25, 0.25, 0.02);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        if (player.level().isClientSide) return;

        boolean active = isBalanced(player);
        syncSpeedModifier(player);
        if (!active) {
            if (player.getPersistentData().contains(TAG_BALANCE_UNTIL)) {
                player.getPersistentData().remove(TAG_BALANCE_UNTIL);
            player.getPersistentData().remove("thekerllos:balance_stats");
                ManaRecovery.clearSourceHalfCarry(player);
            }
            return;
        }
        if (player.tickCount % 4 == 0 && player.level() instanceof ServerLevel serverLevel) {
            double angle = (player.tickCount * 0.35d) % (Math.PI * 2.0d);
            double r = 0.65d;
            double sx = player.getX() + Math.cos(angle) * r;
            double sz = player.getZ() + Math.sin(angle) * r;
            double mx = player.getX() - Math.cos(angle) * r;
            double mz = player.getZ() - Math.sin(angle) * r;
            double y = player.getY() + 0.35d;
            serverLevel.sendParticles(SUN_DUST, sx, y, sz, 1, 0.02, 0.02, 0.02, 0.0);
            serverLevel.sendParticles(MOON_DUST, mx, y, mz, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        PENDING_HITS.remove(id);
        LAST_SLASH_TICK.remove(id);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING_HITS.clear();
        LAST_SLASH_TICK.clear();
    }

    private static void syncSpeedModifier(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        AttributeModifier old = speed.getModifier(BALANCE_SPEED_UUID);
        if (isBalanced(player)) {
            if (old == null) {
                speed.addTransientModifier(new AttributeModifier(
                        BALANCE_SPEED_UUID, "日月同辉", BALANCE_SPEED_BONUS, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        } else if (old != null) {
            speed.removeModifier(BALANCE_SPEED_UUID);
        }
    }

    private static void spawnActivationRing(ServerLevel level, Player player) {
        double cx = player.getX();
        double cy = player.getY() + 0.9d;
        double cz = player.getZ();
        for (int i = 0; i < 16; i++) {
            double a = i * (Math.PI * 2.0d / 16.0d);
            double x = cx + Math.cos(a) * 0.95d;
            double z = cz + Math.sin(a) * 0.95d;
            DustParticleOptions dust = (i % 4 == 0) ? SOURCE_DUST : (i % 2 == 0 ? SUN_DUST : MOON_DUST);
            level.sendParticles(dust, x, cy, z, 1, 0.04, 0.06, 0.04, 0.0);
        }
    }
}
