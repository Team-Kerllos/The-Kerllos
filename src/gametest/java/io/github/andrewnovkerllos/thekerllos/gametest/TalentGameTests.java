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

/** Talent must disappear once the player's mana pool is emptied. */
@GameTestHolder(io.github.andrewnovkerllos.thekerllos.TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class TalentGameTests {
    private TalentGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void emptyingThePoolClearsTheTalent(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "talent-pool"));
        final CompoundTag tag = ManaStorage.playerTag(player);

        ManaStorage.set(tag, ManaAttribute.MANA1, 120);
        ManaReforge.setTalent(player, ManaTalent.SOURCE);
        ManaReforge.clearTalentIfPoolEmpty(player);
        helper.assertTrue(ManaReforge.getTalent(player) == ManaTalent.SOURCE.id(),
                "A non-empty pool must keep the talent");

        ManaStorage.set(tag, ManaAttribute.MANA1, 0);
        ManaReforge.clearTalentIfPoolEmpty(player);
        helper.assertTrue(ManaReforge.getTalent(player) == ManaTalent.NONE.id(),
                "An all-zero pool must clear the talent");

        player.discard();
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void zeroTalentIsNotDisturbed(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "talent-none"));
        ManaReforge.clearTalentIfPoolEmpty(player);
        helper.assertTrue(ManaReforge.getTalent(player) == ManaTalent.NONE.id(),
                "Clearing an unset talent must be a no-op");
        player.discard();
        helper.succeed();
    }
}
