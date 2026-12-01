// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 自然恢复：玩家每隔 {@link #getRate} 个 tick 恢复 1 点魔力，四个属性各自恢复、且不超过各自的上限。
 * 恢复速率按玩家保存在持久化数据里，默认 {@link #DEFAULT_RATE}（20 tick = 1 秒 1 点）。
 */
public final class ManaRecovery {
    /** Persistent-data key holding the recovery interval in ticks. */
    public static final String RATE_KEY = "thekerllos:mana_recover";
    /** 20 ticks per point, i.e. one point per second. */
    public static final int DEFAULT_RATE = 20;

    private ManaRecovery() {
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

    /**
     * Restores one point to each of the four attributes, clamped to that attribute's capacity
     * and the global {@code playerMax} sum cap.
     *
     * @return true when at least one attribute actually gained a point
     */
    public static boolean restoreOne(final ServerPlayer player) {
        final CompoundTag capacity = ManaStorage.peekPlayerMaxTag(player);
        if (capacity.isEmpty() || ManaStorage.total(capacity) <= 0L) {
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
            final int cap = ManaStorage.get(capacity, attribute);
            final int value = ManaStorage.get(peek, attribute);
            if (value < cap) {
                if (current == null) {
                    current = ManaStorage.playerTag(player);
                }
                ManaStorage.set(current, attribute, value + 1);
                currentTotal++;
                changed = true;
            }
        }
        return changed;
    }

    /** Removes one point from each of the four attributes, never below the configured minimum. */
    public static boolean deductOne(final ServerPlayer player) {
        final CompoundTag current = ManaStorage.playerTag(player);
        final int floor = ManaStorage.playerMin();
        boolean changed = false;
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            final int value = ManaStorage.get(current, attribute);
            if (value > floor) {
                ManaStorage.set(current, attribute, value - 1);
                changed = true;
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
            final int rate = getRate(player);
            if (player.tickCount % rate != 0) {
                return;
            }
            restoreOne(player);
        }
    }
}
