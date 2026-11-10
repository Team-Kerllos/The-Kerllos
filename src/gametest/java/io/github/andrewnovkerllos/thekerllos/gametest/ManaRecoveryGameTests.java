// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Natural recovery, capacity clamping and the deducter item. */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class ManaRecoveryGameTests {
    private ManaRecoveryGameTests() {
    }

    private static FakePlayer newPlayer(final GameTestHelper helper, final String name) {
        return new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void recoveryGainsOnePerAttributeUpToCapacity(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "recovery");
        final CompoundTag current = ManaStorage.playerTag(player);
        final CompoundTag capacity = ManaStorage.playerMaxTag(player);
        ManaStorage.set(capacity, ManaAttribute.MANA1, 2);
        ManaStorage.set(capacity, ManaAttribute.MANA2, 1);
        ManaStorage.set(capacity, ManaAttribute.MANA3, 0);
        ManaStorage.set(capacity, ManaAttribute.MANA4, 5);

        helper.assertTrue(ManaRecovery.restoreOne(player), "Recovery must report a change");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == 1, "mana1 gains 1");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA2) == 1, "mana2 gains 1");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA3) == 0,
                "mana3 is capped at 0 and must not grow");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA4) == 1, "mana4 gains 1");

        ManaRecovery.restoreOne(player);
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA2) == 1,
                "mana2 must stop at its capacity");

        player.discard();
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void loweringCapacityTrimsCurrentMana(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "clamp");
        final CompoundTag current = ManaStorage.playerTag(player);
        final CompoundTag capacity = ManaStorage.playerMaxTag(player);
        ManaStorage.set(capacity, ManaAttribute.MANA1, 500);
        ManaStorage.set(current, ManaAttribute.MANA1, 400);

        ManaStorage.set(capacity, ManaAttribute.MANA1, 120);
        ManaStorage.clampToCapacity(player);

        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == 120,
                "Current mana must be trimmed to the lowered capacity");

        player.discard();
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void deducterRemovesOneFromEachAttribute(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "deducter");
        final CompoundTag current = ManaStorage.playerTag(player);
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            ManaStorage.set(current, attribute, 5);
        }

        helper.assertTrue(ManaRecovery.deductOne(player), "The deducter must report a change");
        for (final ManaAttribute attribute : ManaAttribute.values()) {
            helper.assertTrue(ManaStorage.get(current, attribute) == 4,
                    "Every attribute must lose exactly one point");
        }

        player.discard();
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void recoveryRateDefaultsToTwentyTicks(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "rate");
        helper.assertTrue(ManaRecovery.getRate(player) == ManaRecovery.DEFAULT_RATE,
                "A fresh player recovers one point per 20 ticks");
        ManaRecovery.setRate(player, 5);
        helper.assertTrue(ManaRecovery.getRate(player) == 5, "The rate must be settable per player");
        player.discard();
        helper.succeed();
    }
}
