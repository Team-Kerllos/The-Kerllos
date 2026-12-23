// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTalent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** The talent follows the player's capacity (max mana) pool. */
@GameTestHolder(io.github.andrewnovkerllos.thekerllos.TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class TalentGameTests {
    private TalentGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void talentPoolSuite(final GameTestHelper helper) {
        checkEmptyingTheCapacityClearsTheTalent(helper);
        checkZeroTalentIsNotDisturbed(helper);
        checkReforgeRewritesCapacityNotCurrentMana(helper);
        helper.succeed();
    }

    private static void checkEmptyingTheCapacityClearsTheTalent(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "talent-pool"));
        final CompoundTag tag = ManaStorage.playerMaxTag(player);

        ManaStorage.set(tag, ManaAttribute.MANA1, 120);
        ManaReforge.setTalent(player, ManaTalent.SOURCE);
        ManaReforge.clearTalentIfPoolEmpty(player);
        helper.assertTrue(ManaReforge.getTalent(player) == ManaTalent.SOURCE.id(),
                "A non-empty capacity pool must keep the talent");

        ManaStorage.set(tag, ManaAttribute.MANA1, 0);
        ManaReforge.clearTalentIfPoolEmpty(player);
        helper.assertTrue(ManaReforge.getTalent(player) == ManaTalent.NONE.id(),
                "An all-zero capacity pool must clear the talent");

        player.discard();
    }

    private static void checkZeroTalentIsNotDisturbed(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "talent-none"));
        ManaReforge.clearTalentIfPoolEmpty(player);
        helper.assertTrue(ManaReforge.getTalent(player) == ManaTalent.NONE.id(),
                "Clearing an unset talent must be a no-op");
        player.discard();
    }

    private static void checkReforgeRewritesCapacityNotCurrentMana(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "talent-roll"));
        final CompoundTag current = ManaStorage.playerTag(player);
        ManaStorage.set(current, ManaAttribute.MANA1, 77);

        helper.assertTrue(ManaReforge.reforge(player), "A fresh player must reforge successfully");

        final CompoundTag capacity = ManaStorage.peekPlayerMaxTag(player);
        final int m1 = ManaStorage.get(capacity, ManaAttribute.MANA1);
        final int m2 = ManaStorage.get(capacity, ManaAttribute.MANA2);
        final int m3 = ManaStorage.get(capacity, ManaAttribute.MANA3);
        helper.assertTrue(m1 + m2 + m3 == ManaReforge.REFORGE_TOTAL,
                "The three capacities must add up to the reforge budget");
        helper.assertTrue(m1 >= ManaReforge.REFORGE_MIN && m2 >= ManaReforge.REFORGE_MIN
                        && m3 >= ManaReforge.REFORGE_MIN,
                "Each reforged capacity must respect the 100-point floor");
        helper.assertTrue(m1 != m2 && m2 != m3 && m1 != m3,
                "The three capacities must be distinct");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA1) == m1,
                "First badge use must fill the current pool up to the new capacity");
        helper.assertTrue(ManaStorage.get(current, ManaAttribute.MANA3) == m3,
                "Every attribute is topped up to its capacity");

        final ManaTalent expected = m1 > m2 ? (m1 > m3 ? ManaTalent.SOURCE : ManaTalent.CONSTRUCT)
                : (m2 > m3 ? ManaTalent.VOID : ManaTalent.CONSTRUCT);
        helper.assertTrue(ManaReforge.getTalent(player) == expected.id(),
                "The highest capacity must decide the talent");

        player.discard();
    }
}
