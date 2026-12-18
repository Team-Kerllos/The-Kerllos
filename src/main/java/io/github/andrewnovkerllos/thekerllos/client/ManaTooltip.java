// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.datafixers.util.Either;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 保留所有物品的魔力文字，仅为含魔冰之刃追加一行图标。 */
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

    @SubscribeEvent
    public static void gatherBladeIcons(final RenderTooltipEvent.GatherComponents event) {
        final var stack = event.getItemStack();
        if (!stack.is(TheKerllos.KERLLOS_BLADE.get())) return;
        final boolean known = ClientFourthState.isKnown();
        if (!known && FourthState.isFourthStateItem(stack)) return;
        final var icons = ManaTooltipText.visibleAttributes(ManaStorage.peekItemTag(stack), known);
        if (icons.isEmpty()) return;
        final var elements = event.getTooltipElements();
        if (elements.isEmpty()) return;
        for (final var element : elements) {
            if (element.right().orElse(null) instanceof BladeManaIcons) return;
        }
        // 与原版物品图形一样放在标题下，不改动文字行或其他模组的组件。
        elements.add(1, Either.right(new BladeManaIcons(icons)));
    }
}
