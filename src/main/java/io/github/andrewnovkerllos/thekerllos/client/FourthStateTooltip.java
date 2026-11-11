// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 未标记玩家看向第四态物品时，名称之外的所有悬浮窗说明替换成乱码。
 * 用 LOWEST 优先级，确保其它模组追加的说明也一起被覆盖。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class FourthStateTooltip {
    /** 原版 §k 混淆效果：字形每帧随机滚动，底层字符串只决定长度。 */
    private static final String GARBLE_LINE_1 = "thekerllos";
    private static final String GARBLE_LINE_2 = "fourth_state";

    private FourthStateTooltip() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(final ItemTooltipEvent event) {
        if (ClientFourthState.isKnown() || !FourthState.isFourthStateItem(event.getItemStack())) {
            return;
        }
        final List<Component> tooltip = event.getToolTip();
        tooltip.clear();
        tooltip.add(event.getItemStack().getHoverName());
        tooltip.add(Component.literal(GARBLE_LINE_1)
                .withStyle(ChatFormatting.OBFUSCATED, ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal(GARBLE_LINE_2)
                .withStyle(ChatFormatting.OBFUSCATED, ChatFormatting.DARK_GRAY));
    }
}
