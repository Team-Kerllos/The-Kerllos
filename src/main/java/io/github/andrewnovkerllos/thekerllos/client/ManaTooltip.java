// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.datafixers.util.Either;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.FourthState;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import io.github.andrewnovkerllos.thekerllos.mana.ManaStorage;
import io.github.andrewnovkerllos.thekerllos.mana.ManaTooltipText;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 为携带魔力的物品追加悬浮窗魔力行，并在渲染阶段原位升级为带柔和发光与微呼吸光晕的
 * {@link GlowingManaTooltip} 组件；保留文本行生成路径以确保搜索索引与第四态保密机制一致生效。
 */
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
    public static void onGatherTooltipComponents(final RenderTooltipEvent.GatherComponents event) {
        final ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        // 未解锁第四态时，第四态物品说明已被 FourthStateTooltip 替换为乱码，绝不插入或还原任何魔力行。
        final boolean showFourthState = ClientFourthState.isKnown();
        if (!showFourthState && FourthState.isFourthStateItem(stack)) {
            return;
        }
        final CompoundTag tag = ManaStorage.peekItemTag(stack);
        if (tag.isEmpty() || ManaStorage.total(tag) <= 0L) {
            return;
        }

        final List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        final ManaAttribute[] attributes = ManaAttribute.values();
        int lineOrdinal = 0;
        for (int i = 0; i < attributes.length; i++) {
            final ManaAttribute attribute = attributes[i];
            if (!showFourthState && attribute == ManaAttribute.MANA4) {
                continue;
            }
            final int value = ManaStorage.get(tag, attribute);
            if (value <= 0) {
                continue;
            }
            final String expectedText = attribute.displayName() + ":" + value;
            final int expectedRgb = ManaTooltipText.colorOf(i);
            for (int idx = 0; idx < elements.size(); idx++) {
                final FormattedText formatted = elements.get(idx).left().orElse(null);
                if (formatted instanceof Component component && matchesManaLine(component, expectedText, expectedRgb)) {
                    elements.set(idx, Either.right(new GlowingManaTooltip.Data(attribute, value, lineOrdinal)));
                    break;
                }
            }
            lineOrdinal++;
        }
    }

    private static boolean matchesManaLine(final Component component, final String expectedText,
                                           final int expectedRgb) {
        if (!component.getStyle().isBold()) {
            return false;
        }
        final TextColor color = component.getStyle().getColor();
        return color != null && color.getValue() == expectedRgb && expectedText.equals(component.getString());
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientModEvents {
        private ClientModEvents() {
        }

        @SubscribeEvent
        public static void onRegisterTooltipFactories(final RegisterClientTooltipComponentFactoriesEvent event) {
            event.register(GlowingManaTooltip.Data.class, GlowingManaTooltip::new);
        }
    }
}
