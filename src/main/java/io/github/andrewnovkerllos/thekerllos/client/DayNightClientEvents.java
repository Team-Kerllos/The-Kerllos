// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.network.DomainNetwork;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 客户端空挥左键监听：手持昼夜轮生挥空时向服务端请求释放平衡剑气（由服务端最终校验状态与间隔）。 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class DayNightClientEvents {
    private DayNightClientEvents() {
    }

    @SubscribeEvent
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (io.github.andrewnovkerllos.thekerllos.item.DayNightCycleItem.isBalanced(event.getEntity())
                && event.getItemStack().is(TheKerllos.DAY_NIGHT_CYCLE.get())) {
            DomainNetwork.requestDayNightSlash();
        }
    }
}
