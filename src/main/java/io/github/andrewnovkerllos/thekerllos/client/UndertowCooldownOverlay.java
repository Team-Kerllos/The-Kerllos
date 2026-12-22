// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.item.FateCrossbowItem;
import io.github.andrewnovkerllos.thekerllos.item.TidalOathItem;
import io.github.andrewnovkerllos.thekerllos.item.WindPerchBowItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 在快捷栏和物品栏绘制主动技能的原版样式冷却遮罩。 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UndertowCooldownOverlay {
    private UndertowCooldownOverlay() {
    }

    @SubscribeEvent
    public static void register(RegisterItemDecorationsEvent event) {
        net.minecraftforge.client.IItemDecorator overlay = (graphics, font, stack, x, y) -> {
            Minecraft minecraft = Minecraft.getInstance();
            var player = minecraft.player;
            if (player == null) return false;
            float partialTick = minecraft.getFrameTime();
            float progress;
            if (stack.is(TheKerllos.FATE_CROSSBOW.get())) {
                progress = FateCrossbowItem.cooldownProgress(player, partialTick);
            } else if (stack.is(TheKerllos.WIND_PERCH_BOW.get())) {
                progress = WindPerchBowItem.cooldownProgress(player, partialTick);
            } else {
                progress = TidalOathItem.cooldownProgress(player, partialTick);
            }
            if (progress <= 0) return false;
            int top = y + Mth.floor(16 * (1 - progress));
            graphics.fill(RenderType.guiOverlay(), x, top, x + 16, top + Mth.ceil(16 * progress), 0x7FFFFFFF);
            return true;
        };
        event.register(TheKerllos.TIDAL_OATH.get(), overlay);
        event.register(TheKerllos.WIND_PERCH_BOW.get(), overlay);
        event.register(TheKerllos.FATE_CROSSBOW.get(), overlay);
    }
}
