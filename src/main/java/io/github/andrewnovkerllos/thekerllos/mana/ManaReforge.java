// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.network.ManaSyncService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * The primal badge reforge: mana1/mana2/mana3 are <b>overwritten</b> (never added to) with three
 * distinct values whose sum is exactly {@link #REFORGE_TOTAL}. The highest one decides the talent.
 */
public final class ManaReforge {
    /** Fixed budget shared by the three natures; mana4 is never touched. */
    public static final int REFORGE_TOTAL = 1000;
    /** Minimum guaranteed base capacity for each of mana1..3 on badge reforge. */
    public static final int REFORGE_MIN = 100;
    /** Radius of the punishment blast when the badge cannot take effect. */
    public static final float FAILURE_EXPLOSION_RADIUS = 4.0f;
    private static final String TALENT_KEY = "thekerllos:talent";
    private static final int MAX_ATTEMPTS = 64;
    private static final ManaAttribute[] REFORGED = {
            ManaAttribute.MANA1, ManaAttribute.MANA2, ManaAttribute.MANA3};

    private ManaReforge() {
    }

    public static int getTalent(final ServerPlayer player) {
        return player.getPersistentData().getInt(TALENT_KEY);
    }

    public static void setTalent(final ServerPlayer player, final ManaTalent talent) {
        player.getPersistentData().putInt(TALENT_KEY, talent.id());
    }

    /** Carries the talent over to a new player instance (respawn clone). */
    public static void copyTalent(final ServerPlayer original, final ServerPlayer target) {
        final CompoundTag source = original.getPersistentData();
        if (source.contains(TALENT_KEY)) {
            target.getPersistentData().putInt(TALENT_KEY, source.getInt(TALENT_KEY));
        }
    }

    /**
     * A player whose four capacity values are all zero loses the talent: there is nothing left to
     * be aligned with. Call this after anything that can empty the capacity pool.
     */
    public static void clearTalentIfPoolEmpty(final ServerPlayer player) {
        if (ManaTalent.byId(getTalent(player)) != ManaTalent.NONE
                && ManaStorage.total(ManaStorage.peekPlayerMaxTag(player)) <= 0L) {
            setTalent(player, ManaTalent.NONE);
        }
    }

    /**
     * Three distinct values that add up to {@code total}.
     * Falls back to a fixed split if the random draw keeps colliding.
     */
    public static int[] rollDistinct(final RandomSource random, final int total) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            final int a = random.nextInt(total + 1);
            final int b = random.nextInt(total - a + 1);
            final int c = total - a - b;
            if (a != b && b != c && a != c) {
                return new int[]{a, b, c};
            }
        }
        return new int[]{0, 1, total - 1};
    }

    /**
     * Overwrites mana1..3 with the rolled values (plus the configured minimum) and returns the
     * talent of the highest one. Existing values are replaced, never incremented.
     */
    public static ManaTalent applyRoll(final CompoundTag tag, final int[] rolled, final int minimum) {
        int bestIndex = 0;
        int bestValue = Integer.MIN_VALUE;
        for (int i = 0; i < REFORGED.length; i++) {
            final int value = rolled[i] + minimum;
            ManaStorage.set(tag, REFORGED[i], value);
            if (value > bestValue) {
                bestValue = value;
                bestIndex = i;
            }
        }
        return ManaTalent.byAttribute(REFORGED[bestIndex]);
    }

    /**
     * Applies a reforge. The badge overwrites the player's <b>capacity</b> pool (max mana) and the
     * talent follows the largest capacity. When it cannot take effect the player is blown up on
     * the spot instead of receiving a chat error.
     */
    public static boolean reforge(final ServerPlayer player) {
        if (ManaTalent.byId(getTalent(player)) != ManaTalent.NONE) {
            detonate(player);
            return false;
        }
        final CompoundTag tag = ManaStorage.playerMaxTag(player);
        final long floor = Math.max(REFORGE_MIN, ManaStorage.playerMin());
        final long poolMax = ManaStorage.playerMax();
        final long fourth = Math.max(0L, ManaStorage.get(tag, ManaAttribute.MANA4));

        final long budget = (long) REFORGE_TOTAL - floor * 3L;
        if (budget < 3L || budget > Integer.MAX_VALUE || fourth + REFORGE_TOTAL > poolMax
                || floor + budget > Integer.MAX_VALUE) {
            detonate(player);
            return false;
        }

        final ManaTalent talent = applyRoll(tag, rollDistinct(player.getRandom(), (int) budget), (int) floor);
        setTalent(player, talent);
        // First use also tops the current pool up to the freshly rolled capacities.
        final CompoundTag current = ManaStorage.playerTag(player);
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            ManaStorage.set(current, attribute, ManaStorage.get(tag, attribute));
        }
        ManaSyncService.send(player);
        player.sendSystemMessage(Component.literal("您为")
                .append(talent.coloredName())
                .append(Component.literal("庇佑者")));
        player.sendSystemMessage(Component.literal("本源上限 " + ManaStorage.get(tag, ManaAttribute.MANA1)
                + " / 虚无上限 " + ManaStorage.get(tag, ManaAttribute.MANA2)
                + " / 衍构上限 " + ManaStorage.get(tag, ManaAttribute.MANA3)
                + "，魔力已回满"));
        return true;
    }

    /** Punishment for using the badge when it cannot take effect. */
    private static void detonate(final ServerPlayer player) {
        final ServerLevel level = player.serverLevel();
        level.explode(player, player.getX(), player.getY() + 0.5d, player.getZ(),
                FAILURE_EXPLOSION_RADIUS, false, Level.ExplosionInteraction.MOB);
    }
}
