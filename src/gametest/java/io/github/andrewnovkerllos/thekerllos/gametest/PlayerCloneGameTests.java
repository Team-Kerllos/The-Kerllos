// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.PrimalBadgeItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaRecovery;
import io.github.andrewnovkerllos.thekerllos.mana.ManaReforge;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTalent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Forge's respawn path drops every persistent-data root key except PlayerPersisted;
 * ManaCloneEvents must carry all four keys across to the new player instance.
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class PlayerCloneGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();

    private PlayerCloneGameTests() {
    }

    @GameTest(template = "tiny", timeoutTicks = 20)
    public static void playerCloneAndPrimalBadgeSuite(final GameTestHelper helper) {
        checkPrimalBadgeOnlyOnFirstLogin(helper);
        checkExistingPlayerGetsNoPrimalBadge(helper);
        checkRespawnCloneCarriesAllManaKeys(helper);
        checkRealRespawnCarriesAllManaKeys(helper);
        helper.succeed();
    }

    private static void checkPrimalBadgeOnlyOnFirstLogin(final GameTestHelper helper) {
        final var profile = new GameProfile(UUID.randomUUID(), "badge-first");
        final var first = new FakePlayer(helper.getLevel(), profile);
        PrimalBadgeItem.grantOnFirstLogin(first);
        helper.assertTrue(first.getInventory().countItem(TheKerllos.PRIMAL_BADGE.get()) == 1,
                "首次进入应获得一枚徽章");
        first.getInventory().clearContent();
        final var returning = new FakePlayer(helper.getLevel(), profile);
        returning.load(first.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
        PrimalBadgeItem.grantOnFirstLogin(returning);
        helper.assertTrue(returning.getInventory().isEmpty(), "失去徽章后存档重登不应补发");
        first.discard();
        returning.discard();
    }

    private static void checkExistingPlayerGetsNoPrimalBadge(final GameTestHelper helper) {
        final var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "badge-old"));
        player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), 100);
        PrimalBadgeItem.grantOnFirstLogin(player);
        helper.assertTrue(player.getInventory().isEmpty(), "已有游玩记录的旧档玩家不应补领");
        player.discard();
    }

    /** Unit path: the event handler itself, with the exact Forge constructor order. */
    private static void checkRespawnCloneCarriesAllManaKeys(final GameTestHelper helper) {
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
    }

    /**
     * Integration path: drive the REAL {@code PlayerList.respawn()} production call, so vanilla
     * creates the replacement player, Forge's restoreFrom fires the clone event and the whole
     * ForgeEventFactory chain runs exactly as it would after an in-game death.
     */
    private static void checkRealRespawnCarriesAllManaKeys(final GameTestHelper helper) {
        try {
            runRealRespawn(helper);
        } catch (final Throwable throwable) {
            LOGGER.error("real-respawn path threw", throwable);
            final StringBuilder frames = new StringBuilder();
            for (final StackTraceElement frame : throwable.getStackTrace()) {
                if (frames.length() > 0) {
                    frames.append(" <- ");
                }
                frames.append(frame);
            }
            helper.fail("real-respawn path threw " + throwable + " @" + frames);
            return;
        }
    }

    private static void runRealRespawn(final GameTestHelper helper) {
        final var playerList = helper.getLevel().getServer().getPlayerList();
        final FakePlayer original = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "respawn-test"));
        // getPlayers() is unmodifiable in 1.20.1 and respawn only needs the player removed from
        // the list (a no-op when absent), so the original is never added to the list.

        ManaStorage.set(ManaStorage.playerTag(original), ManaAttribute.MANA1, 77);
        ManaStorage.set(ManaStorage.playerMaxTag(original), ManaAttribute.MANA1, 200);
        ManaReforge.setTalent(original, ManaTalent.SOURCE);
        ManaRecovery.setRate(original, 5);

        PrimalBadgeItem.grantOnFirstLogin(original);
        original.getInventory().clearContent();
        final ServerPlayer reborn = playerList.respawn(original, false);
        helper.assertTrue(reborn != null, "respawn must produce a replacement player");
        PrimalBadgeItem.grantOnFirstLogin(reborn);
        helper.assertTrue(reborn.getInventory().countItem(TheKerllos.PRIMAL_BADGE.get()) == 0,
                "死亡重生后再登录不应补发徽章");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerTag(reborn), ManaAttribute.MANA1) == 77,
                "mana must survive the real respawn path");
        helper.assertTrue(ManaStorage.get(ManaStorage.peekPlayerMaxTag(reborn), ManaAttribute.MANA1) == 200,
                "max mana must survive the real respawn path");
        helper.assertTrue(ManaReforge.getTalent(reborn) == ManaTalent.SOURCE.id(),
                "talent must survive the real respawn path");
        helper.assertTrue(ManaRecovery.getRate(reborn) == 5,
                "recovery rate must survive the real respawn path");

        // Respawn re-added the replacement player: take it back out through the public API.
        playerList.remove(reborn);
        original.discard();
    }
}
