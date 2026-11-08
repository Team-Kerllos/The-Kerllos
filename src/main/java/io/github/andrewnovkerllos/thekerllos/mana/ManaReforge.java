// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/**
 * The primal badge reforge: mana1/mana2/mana3 are re-rolled to three distinct values whose sum is
 * exactly {@link #REFORGE_TOTAL}. The highest of the three decides the player's talent.
 */
public final class ManaReforge {
    /** Fixed budget shared by the three natures; mana4 is never touched. */
    public static final int REFORGE_TOTAL = 200;
    private static final String TALENT_KEY = "thekerllos:talent";
    private static final int MAX_ATTEMPTS = 64;

    private ManaReforge() {
    }

    public static int getTalent(final ServerPlayer player) {
        return player.getPersistentData().getInt(TALENT_KEY);
    }

    public static void setTalent(final ServerPlayer player, final ManaTalent talent) {
        player.getPersistentData().putInt(TALENT_KEY, talent.id());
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
     * Applies a reforge. Returns false (and explains why) when the pool rules cannot accommodate it,
     * so the badge is not consumed.
     */
    public static boolean reforge(final ServerPlayer player) {
        if (getTalent(player) != ManaTalent.NONE.id()) {
            player.sendSystemMessage(Component.literal("您已确定资质方向，每个存档只能使用一次；"
                    + "需先用 /mana talent reset <玩家> 重置天赋后才能再次使用"));
            return false;
        }
        final CompoundTag tag = ManaStorage.playerTag(player);
        final int minimum = ManaStorage.playerMin();
        final int poolMax = ManaStorage.playerMax();
        final int fourth = ManaStorage.get(tag, ManaAttribute.MANA4);

        final int budget = REFORGE_TOTAL - minimum * 3;
        if (budget < 3) {
            player.sendSystemMessage(Component.literal("无法重铸：最低值配置过高，三项无法互不相等"));
            return false;
        }
        if (fourth + REFORGE_TOTAL > poolMax) {
            player.sendSystemMessage(Component.literal("无法重铸：第四态之力已占用过多额度（上限 "
                    + poolMax + "），先降低它再试"));
            return false;
        }

        final int[] rolled = rollDistinct(player.getRandom(), budget);
        final ManaAttribute[] attributes = {ManaAttribute.MANA1, ManaAttribute.MANA2, ManaAttribute.MANA3};
        int best = -1;
        int bestValue = -1;
        for (int i = 0; i < attributes.length; i++) {
            final int value = rolled[i] + minimum;
            ManaStorage.set(tag, attributes[i], value);
            if (value > bestValue) {
                bestValue = value;
                best = i;
            }
        }

        final ManaTalent talent = ManaTalent.byAttribute(attributes[best]);
        setTalent(player, talent);
        player.sendSystemMessage(Component.literal("您为")
                .append(talent.coloredName())
                .append(Component.literal("庇佑者")));
        player.sendSystemMessage(Component.literal("本源之力 " + ManaStorage.get(tag, ManaAttribute.MANA1)
                + " / 虚无之力 " + ManaStorage.get(tag, ManaAttribute.MANA2)
                + " / 衍构之力 " + ManaStorage.get(tag, ManaAttribute.MANA3)));
        return true;
    }
}
