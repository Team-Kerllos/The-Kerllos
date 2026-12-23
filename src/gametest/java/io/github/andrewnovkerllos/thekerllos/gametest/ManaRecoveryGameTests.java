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

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void manaRecoverySuite(final GameTestHelper helper) {
        checkRecoveryGainsOnePerAttributeUpToCapacity(helper);
        checkLoweringCapacityTrimsCurrentMana(helper);
        checkDeducterRemovesOneFromEachAttribute(helper);
        checkRecoveryRateDefaultsToTwentyTicks(helper);
        helper.succeed();
    }

    private static void checkRecoveryGainsOnePerAttributeUpToCapacity(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "recovery");
        final CompoundTag current = ManaStorage.playerTag(player);
        final CompoundTag capacity = ManaStorage.playerMaxTag(player);
        ManaStorage.set(capacity, ManaAttribute.MANA1, 2000);
        ManaStorage.set(capacity, ManaAttribute.MANA2, 1);
        ManaStorage.set(capacity, ManaAttribute.MANA3, 0);
        ManaStorage.set(capacity, ManaAttribute.MANA4, 800);

        helper.assertTrue(ManaRecovery.restoreOne(player), "Recovery must report a change");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == 6,
                "mana1 (cap 2000) gains base 1 + 0.25% (5) = 6");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA2) == 1,
                "mana2 (cap 1) must clamp to its capacity");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA3) == 0,
                "mana3 is capped at 0 and must not grow");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA4) == 3,
                "mana4 (cap 800) gains base 1 + 0.25% (2) = 3");

        ManaRecovery.restoreOne(player);
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == 12,
                "Second recovery must add another 6 points to mana1");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA2) == 1,
                "mana2 must stop at its capacity");

        player.discard();
    }

    private static void checkLoweringCapacityTrimsCurrentMana(final GameTestHelper helper) {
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
    }

    private static void checkDeducterRemovesOneFromEachAttribute(final GameTestHelper helper) {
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
    }

    private static void checkRecoveryRateDefaultsToTwentyTicks(final GameTestHelper helper) {
        final FakePlayer player = newPlayer(helper, "rate");
        helper.assertTrue(ManaRecovery.getRate(player) == ManaRecovery.DEFAULT_RATE,
                "A fresh player recovers one point per 20 ticks");
        ManaRecovery.setRate(player, 5);
        helper.assertTrue(ManaRecovery.getRate(player) == 5, "The rate must be settable per player");

        // Wrong-typed or zero rate must fall back to DEFAULT_RATE instead of recovering every tick.
        player.getPersistentData().putString(ManaRecovery.RATE_KEY, "invalid");
        helper.assertTrue(ManaRecovery.getRate(player) == ManaRecovery.DEFAULT_RATE,
                "Non-numeric rate NBT must fall back to DEFAULT_RATE");
        player.getPersistentData().putInt(ManaRecovery.RATE_KEY, 0);
        helper.assertTrue(ManaRecovery.getRate(player) == ManaRecovery.DEFAULT_RATE,
                "Zero rate NBT must fall back to DEFAULT_RATE");

        // Restoring on a player with no capacity must not dirty persistent mana NBT.
        final FakePlayer emptyPlayer = newPlayer(helper, "empty-recovery");
        helper.assertFalse(ManaRecovery.restoreOne(emptyPlayer), "No capacity means no restore");
        helper.assertFalse(emptyPlayer.getPersistentData().contains(ManaStorage.TAG_KEY),
                "restoreOne must not create an empty mana tag on untouched players");
        emptyPlayer.discard();
        player.discard();
    }
}
