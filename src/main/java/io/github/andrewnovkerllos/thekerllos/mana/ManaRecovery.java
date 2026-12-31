// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.etching.CastStats;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.item.DayNightCycleItem;
import io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 自然恢复：玩家每隔 {@link #getRate} 个 tick 触发一次恢复，有效上限大于 0 的各属性分别恢复
 * 「基础保底 + 有效上限百分比」，且不超过各自有效上限与全局总上限。
 * 恢复间隔按玩家保存在持久化数据里，默认 {@link #DEFAULT_RATE}（20 tick = 1 秒 1 次）。
 */
public final class ManaRecovery {
    /** Persistent-data key holding the recovery interval in ticks. */
    public static final String RATE_KEY = "thekerllos:mana_recover";
    /** 昼夜轮生平衡状态 +50% 本源自然恢复时的 0.5 点余量标记，确保低恢复量也能精确提升 50%。 */
    private static final String SOURCE_HALF_CARRY_KEY = "thekerllos:source_recover_half_carry";
    /** 食用源质果/虚无魂晶/衍构魔力单元后的 10 秒三倍恢复加速截止刻前缀。 */
    private static final String BOOST_UNTIL_PREFIX = "thekerllos:mana_recover_boost_until_";
    /** 三倍魔力恢复速率持续时长（10 秒 = 200 刻）。 */
    public static final int BOOST_DURATION_TICKS = 200;
    /** 食用三系加速物品后的恢复速率倍率。 */
    public static final int BOOST_MULTIPLIER = 3;
    /** 20 ticks per point, i.e. one point per second. */
    public static final int DEFAULT_RATE = 20;

    private ManaRecovery() {
    }

    private static String boostKey(final ManaAttribute attribute) {
        return BOOST_UNTIL_PREFIX + attribute.id();
    }

    /** 开启或刷新指定属性 10 秒内的三倍自然恢复速率（不叠加倍率，仅取较晚的截止刻）。 */
    public static void activateTripleRecovery(final ServerPlayer player, final ManaAttribute attribute) {
        final long until = player.level().getGameTime() + BOOST_DURATION_TICKS;
        final long existing = player.getPersistentData().getLong(boostKey(attribute));
        player.getPersistentData().putLong(boostKey(attribute), Math.max(existing, until));
    }

    /** 判断指定属性当前是否处于三倍恢复加速期内。 */
    public static boolean hasTripleRecovery(final ServerPlayer player, final ManaAttribute attribute) {
        return remainingBoostTicks(player, attribute) > 0L;
    }

    /** 返回指定属性剩余的三倍恢复加速刻数，未激活或已过期时返回 0。 */
    public static long remainingBoostTicks(final ServerPlayer player, final ManaAttribute attribute) {
        final long until = player.getPersistentData().getLong(boostKey(attribute));
        final long remaining = until - player.level().getGameTime();
        return Math.max(0L, remaining);
    }

    /** 跨维克隆时保留剩余加速时间，死亡重生时清除。 */
    public static void copyBoosts(final ServerPlayer original, final ServerPlayer target, final boolean wasDeath) {
        if (wasDeath) {
            return;
        }
        final CompoundTag source = original.getPersistentData();
        final CompoundTag dest = target.getPersistentData();
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            final String key = boostKey(attribute);
            if (source.contains(key, Tag.TAG_ANY_NUMERIC)) {
                final long until = source.getLong(key);
                if (until > original.level().getGameTime()) {
                    dest.putLong(key, until);
                }
            }
        }
    }

    public static void clearSourceHalfCarry(final Player player) {
        player.getPersistentData().remove(SOURCE_HALF_CARRY_KEY);
    }

    public static int getRate(final ServerPlayer player) {
        final CompoundTag data = player.getPersistentData();
        if (!data.contains(RATE_KEY, Tag.TAG_ANY_NUMERIC)) {
            return DEFAULT_RATE;
        }
        final int rate = data.getInt(RATE_KEY);
        return rate <= 0 ? DEFAULT_RATE : rate;
    }

    public static void setRate(final ServerPlayer player, final int ticks) {
        player.getPersistentData().putInt(RATE_KEY, Math.max(1, ticks));
    }

    /** Carries the recovery rate over to a new player instance (respawn clone). */
    public static void copyRate(final ServerPlayer original, final ServerPlayer target) {
        final CompoundTag source = original.getPersistentData();
        if (source.contains(RATE_KEY, Tag.TAG_ANY_NUMERIC)) {
            final int rate = source.getInt(RATE_KEY);
            if (rate > 0) {
                target.getPersistentData().putInt(RATE_KEY, rate);
            }
        }
    }

    /** 计算单属性单次自然恢复的点数：有效上限 <= 0 时返回 0，否则为基础保底 + 向下取整的上限比例。 */
    public static int recoveryAmountFor(final int effectiveCapacity) {
        if (effectiveCapacity <= 0) {
            return 0;
        }
        final int base = Math.max(0, TheKerllosConfig.MANA_RECOVERY_BASE.get());
        final double percent = Math.max(0.0d, TheKerllosConfig.MANA_RECOVERY_PERCENT.get());
        final long raw = (long) base + (long) Math.floor(effectiveCapacity * percent);
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, raw));
    }

    /**
     * Restores each attribute with positive effective capacity by {@link #recoveryAmountFor(int)},
     * clamped to that attribute's effective capacity and the global {@code playerMax} sum cap.
     *
     * @return true when at least one attribute actually gained mana
     */
    public static boolean restoreOne(final ServerPlayer player) {
        final int[] capacities = EquipmentManaBonusService.effectiveCapacities(player);
        long totalCap = 0L;
        for (final int cap : capacities) {
            totalCap += Math.max(0, cap);
        }
        if (totalCap <= 0L) {
            return false;
        }
        final CompoundTag peek = ManaStorage.peekPlayerTag(player);
        long currentTotal = ManaStorage.total(peek);
        final long poolMax = ManaStorage.playerMax();
        if (currentTotal >= poolMax) {
            return false;
        }
        CompoundTag current = null;
        boolean changed = false;
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (currentTotal >= poolMax) {
                break;
            }
            final int cap = capacities[attribute.ordinal()];
            final int value = ManaStorage.get(peek, attribute);
            if (value < cap) {
                int step = recoveryAmountFor(cap);
                boolean boostedSource = attribute == ManaAttribute.MANA1 && DayNightCycleItem.isBalanced(player);
                boolean nextCarry = false;
                if (boostedSource && step > 0) {
                    boolean hadCarry = player.getPersistentData().getBoolean(SOURCE_HALF_CARRY_KEY);
                    long doubled = (long) step * 3L + (hadCarry ? 1L : 0L);
                    step = (int) Math.min(Integer.MAX_VALUE, doubled / 2L);
                    nextCarry = (doubled & 1L) != 0L;
                }
                step = CastStats.recover(player, attribute, step);
                if (step > 0 && hasTripleRecovery(player, attribute)) {
                    step = (int) Math.min(Integer.MAX_VALUE, (long) step * BOOST_MULTIPLIER);
                }
                final int gain = (int) Math.min(step, Math.min(cap - value, poolMax - currentTotal));
                if (gain > 0) {
                    if (current == null) {
                        current = ManaStorage.playerTag(player);
                    }
                    ManaStorage.set(current, attribute, value + gain);
                    currentTotal += gain;
                    changed = true;
                    if (boostedSource) {
                        if (nextCarry) {
                            player.getPersistentData().putBoolean(SOURCE_HALF_CARRY_KEY, true);
                        } else {
                            player.getPersistentData().remove(SOURCE_HALF_CARRY_KEY);
                        }
                    }
                }
            }
        }
        return changed;
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        public static void onPlayerTick(final TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                    || !player.isAlive()) {
                return;
            }
            if (player.tickCount > 0 && player.tickCount % 10 == 0) {
                ManaStorage.clampToCapacity(player);
            }
            final int rate = getRate(player);
            if (player.tickCount <= 0 || player.tickCount % rate != 0) {
                return;
            }
            restoreOne(player);
        }
    }
}
