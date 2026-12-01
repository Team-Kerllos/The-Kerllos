// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Appends the four mana lines to any item that carries mana values. */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class ManaTooltip {
    private ManaTooltip() {
    }

    @SubscribeEvent
    public static void onItemTooltip(final ItemTooltipEvent event) {
        event.getToolTip().addAll(ManaTooltipText.buildLines(
                ManaStorage.peekItemTag(event.getItemStack()),
                ClientFourthState.isKnown()));
    }
}
