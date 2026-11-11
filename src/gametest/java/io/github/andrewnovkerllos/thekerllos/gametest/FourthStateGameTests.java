// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.gametest;

import com.mojang.authlib.GameProfile;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.network.FourthStateSyncPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * 第四态保密机制的服务端部分：玩家标记默认关闭、可在克隆时交接、同步包可往返。
 * JEI 隐藏与悬浮窗乱码是客户端行为，需进游戏验收。
 */
@GameTestHolder(TheKerllos.MODID)
@PrefixGameTestTemplate(false)
public final class FourthStateGameTests {
    private FourthStateGameTests() {
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void flagDefaultsUnknownAndSurvivesClone(final GameTestHelper helper) {
        final FakePlayer player = new FakePlayer(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "fourth-state-test"));
        helper.assertFalse(FourthState.isKnown(player), "A new player must not know the fourth state");

        FourthState.setKnown(player, true);
        helper.assertTrue(FourthState.isKnown(player), "The flag must persist on the player");

        final FakePlayer respawned = new FakePlayer(helper.getLevel(),
                new GameProfile(player.getUUID(), player.getGameProfile().getName()));
        FourthState.copy(player, respawned);
        helper.assertTrue(FourthState.isKnown(respawned), "The flag must be handed to the respawned player");

        player.discard();
        respawned.discard();
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void unknownItemIsNotTagged(final GameTestHelper helper) {
        helper.assertFalse(FourthState.isFourthStateItem(
                        new net.minecraft.world.item.ItemStack(TheKerllos.SOURCE_MANA_LENS.get())),
                "The empty fourth-state tag must not match ordinary items");
        helper.assertFalse(FourthState.isFourthStateItem(net.minecraft.world.item.ItemStack.EMPTY),
                "An empty stack is never a fourth-state item");
        helper.succeed();
    }

    @GameTest(template = "ability_arena", timeoutTicks = 20)
    public static void syncPacketRoundTrips(final GameTestHelper helper) {
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            FourthStateSyncPacket.encode(new FourthStateSyncPacket(true), buffer);
            FourthStateSyncPacket.encode(new FourthStateSyncPacket(false), buffer);
            helper.assertTrue(FourthStateSyncPacket.decode(buffer).known(),
                    "The known=true flag must survive encoding");
            helper.assertFalse(FourthStateSyncPacket.decode(buffer).known(),
                    "The known=false flag must survive encoding");
            helper.assertFalse(buffer.isReadable(), "Decoder must consume exactly both packets");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }
}
