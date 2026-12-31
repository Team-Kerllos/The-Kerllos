// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 重生数据交接：Forge 的 respawn 只携带 PlayerPersisted 子标签，而我们全部四把钥匙
 * （当前魔力、魔力上限、天赋、恢复速率）都存在 persistent data 根节点上。
 * 这里在 {@link PlayerEvent.Clone} 时把四者从旧玩家原样拷贝到新玩家，否则死亡重生会清零。
 * 独立成类，避免与其他窗口正在改写的 TheKerllos.java 冲突。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID)
public final class ManaCloneEvents {
    private ManaCloneEvents() {
    }

    @SubscribeEvent
    public static void onPlayerClone(final PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer newPlayer
                && event.getOriginal() instanceof ServerPlayer original) {
            ManaStorage.copyPlayerPools(original, newPlayer);
            ManaReforge.copyTalent(original, newPlayer);
            ManaRecovery.copyRate(original, newPlayer);
            ManaRecovery.copyBoosts(original, newPlayer, event.isWasDeath());
        }
    }
}
