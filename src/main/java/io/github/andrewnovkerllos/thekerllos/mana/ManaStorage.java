// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Mana storage shared by players and items.
 *
 * <p>Players keep the compound in Forge persistent data, items keep it in their own tag, so both
 * survive a save/load and a stack can carry its own values. All values are integers.</p>
 */
public final class ManaStorage {
    public static final String TAG_KEY = "thekerllos:mana";
    /** Player-only capacity pool; items never carry it. */
    public static final String MAX_TAG_KEY = "thekerllos:max_mana";

    private ManaStorage() {
    }

    public static CompoundTag playerTag(final Player player) {
        final CompoundTag root = player.getPersistentData();
        if (!root.contains(TAG_KEY, Tag.TAG_COMPOUND)) {
            root.put(TAG_KEY, new CompoundTag());
        }
        return root.getCompound(TAG_KEY);
    }

    /** Read-only view of the current pool: a player without the tag reports zeros. */
    public static CompoundTag peekPlayerTag(final Player player) {
        final CompoundTag root = player.getPersistentData();
        if (!root.contains(TAG_KEY, Tag.TAG_COMPOUND)) {
            return new CompoundTag();
        }
        return root.getCompound(TAG_KEY);
    }

    /** Writable capacity pool. Players are the only holders of max mana. */
    public static CompoundTag playerMaxTag(final Player player) {
        final CompoundTag root = player.getPersistentData();
        if (!root.contains(MAX_TAG_KEY, Tag.TAG_COMPOUND)) {
            root.put(MAX_TAG_KEY, new CompoundTag());
        }
        return root.getCompound(MAX_TAG_KEY);
    }

    /** Read-only capacity view: a player without the tag reports zeros. */
    public static CompoundTag peekPlayerMaxTag(final Player player) {
        final CompoundTag root = player.getPersistentData();
        if (!root.contains(MAX_TAG_KEY, Tag.TAG_COMPOUND)) {
            return new CompoundTag();
        }
        return root.getCompound(MAX_TAG_KEY);
    }

    /** Read-only view: an item without the tag simply reports zeros. */
    public static CompoundTag peekItemTag(final ItemStack stack) {
        if (stack.isEmpty()) {
            return new CompoundTag();
        }
        final CompoundTag root = stack.getTag();
        if (root == null || !root.contains(TAG_KEY, Tag.TAG_COMPOUND)) {
            return new CompoundTag();
        }
        return root.getCompound(TAG_KEY);
    }

    public static CompoundTag itemTag(final ItemStack stack) {
        if (stack.isEmpty()) {
            return new CompoundTag();
        }
        final CompoundTag root = stack.getOrCreateTag();
        if (!root.contains(TAG_KEY, Tag.TAG_COMPOUND)) {
            root.put(TAG_KEY, new CompoundTag());
        }
        return root.getCompound(TAG_KEY);
    }

    public static int get(final CompoundTag tag, final ManaAttribute attribute) {
        return tag.getInt(attribute.id());
    }

    public static void set(final CompoundTag tag, final ManaAttribute attribute, final int value) {
        tag.putInt(attribute.id(), value);
    }

    /** Base persistent capacity of one attribute for a player, excluding worn equipment bonuses. */
    public static int baseCapacityOf(final Player player, final ManaAttribute attribute) {
        return get(peekPlayerMaxTag(player), attribute);
    }

    /** Effective capacity of one attribute for a player (base capacity + worn fixed equipment bonus). */
    public static int capacityOf(final Player player, final ManaAttribute attribute) {
        return io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService
                .effectiveCapacityOf(player, attribute);
    }

    /**
     * Copies both player-side pools to a new player instance. Forge's respawn only carries the
     * {@code PlayerPersisted} sub-tag, so without this every death wipes mana and capacities.
     */
    public static void copyPlayerPools(final Player original, final Player target) {
        final CompoundTag source = original.getPersistentData();
        final CompoundTag destination = target.getPersistentData();
        if (source.contains(TAG_KEY, Tag.TAG_COMPOUND)) {
            destination.put(TAG_KEY, source.getCompound(TAG_KEY).copy());
        }
        if (source.contains(MAX_TAG_KEY, Tag.TAG_COMPOUND)) {
            destination.put(MAX_TAG_KEY, source.getCompound(MAX_TAG_KEY).copy());
        }
    }

    /**
     * Current mana may never sit above its effective capacity, so lowering max mana or removing
     * capacity-boosting equipment trims the pool without dirtying untouched players.
     */
    public static boolean clampToCapacity(final Player player) {
        final CompoundTag peek = peekPlayerTag(player);
        if (peek.isEmpty()) {
            return false;
        }
        final int[] capacities = io.github.andrewnovkerllos.thekerllos.mana.equipment.EquipmentManaBonusService
                .effectiveCapacities(player);
        CompoundTag current = null;
        boolean trimmed = false;
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            final int cap = capacities[attribute.ordinal()];
            if (get(peek, attribute) > cap) {
                if (current == null) {
                    current = playerTag(player);
                }
                set(current, attribute, cap);
                trimmed = true;
            }
        }
        return trimmed;
    }

    public static long total(final CompoundTag tag) {
        long sum = 0L;
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            sum += Math.max(0L, get(tag, attribute));
        }
        return sum;
    }

    /** Sum of every attribute except {@code excluded}, used when validating a single change. */
    public static long totalExcept(final CompoundTag tag, final ManaAttribute excluded) {
        long sum = 0L;
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            if (attribute != excluded) {
                sum += Math.max(0L, get(tag, attribute));
            }
        }
        return sum;
    }

    public static int playerMin() {
        return TheKerllosConfig.PLAYER_MANA_MIN.get();
    }

    public static int playerMax() {
        return TheKerllosConfig.PLAYER_MANA_MAX.get();
    }

    /** Negative means the item pool is uncapped, which is the default. */
    public static int itemMin() {
        return TheKerllosConfig.ITEM_MANA_MIN.get();
    }

    private static volatile Integer testItemMaxOverride;

    /** 仅用于测试在内存中临时覆盖物品魔力上限，避免修改磁盘配置触发 NightConfig 异步重载竞态。 */
    public static void setTestItemMaxOverride(final Integer override) {
        testItemMaxOverride = override;
    }

    public static int itemMax() {
        final Integer override = testItemMaxOverride;
        return override != null ? override : TheKerllosConfig.ITEM_MANA_MAX.get();
    }

    public static boolean itemCapped() {
        return itemMax() >= 0;
    }

    /**
     * Validates a single-attribute write against the configured range and the pool cap.
     *
     * @return null when the write is allowed, otherwise a human readable reason
     */
    public static String reject(final CompoundTag tag, final ManaAttribute attribute, final int value,
                                final int min, final int max, final boolean capped) {
        if (value < min) {
            return attribute.displayName() + " 不能低于 " + min;
        }
        if (value > max && max >= 0) {
            return attribute.displayName() + " 不能高于 " + max;
        }
        if (capped) {
            final long others = totalExcept(tag, attribute);
            if (others + value > max) {
                return "总和会超过上限 " + max + "（其余三项已占 " + others + "，最多还能给 "
                        + Math.max(0L, (long) max - others) + "）";
            }
        }
        return null;
    }
}
