// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTalent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Forge's respawn path drops every persistent-data root key except PlayerPersisted;
 * ManaCloneEvents must carry all four keys across to the new player instance.
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class PlayerCloneGameTests {
    private PlayerCloneGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void respawnCloneCarriesAllManaKeys(final GameTestHelper helper) {
        final FakePlayer original = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "clone-old"));
        final FakePlayer reborn = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "clone-new"));

        ManaStorage.set(ManaStorage.playerTag(original), ManaAttribute.MANA1, 77);
        ManaStorage.set(ManaStorage.playerMaxTag(original), ManaAttribute.MANA1, 200);
        ManaReforge.setTalent(original, ManaTalent.SOURCE);
        ManaRecovery.setRate(original, 5);

        // Constructor order is (newPlayer, original, wasDeath): getEntity() is the reborn player.
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(reborn, original, true));

        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(reborn), ManaAttribute.MANA1) == 77,
                "The current mana pool must survive the respawn clone");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerMaxTag(reborn), ManaAttribute.MANA1) == 200,
                "The capacity pool must survive the respawn clone");
        helper.assertTrue(ManaReforge.getTalent(reborn) == ManaTalent.SOURCE.id(),
                "The talent must survive the respawn clone");
        helper.assertTrue(ManaRecovery.getRate(reborn) == 5,
                "The recovery rate must survive the respawn clone");

        original.discard();
        reborn.discard();
        helper.succeed();
    }
}
