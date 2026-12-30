// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 头顶猪咪旋转（猪蜻蜓）快捷键，默认未绑定，玩家可在控制设置中自行绑定。
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class PigmeeClientKeybinds {
    public static final KeyMapping TOGGLE_HEAD_SPIN = new KeyMapping(
            "key.thekerllos.toggle_head_spin",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            "key.categories.thekerllos");

    private PigmeeClientKeybinds() {
    }

    @Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void registerKeys(final RegisterKeyMappingsEvent event) {
            event.register(TOGGLE_HEAD_SPIN);
        }
    }

    @SubscribeEvent
    public static void onClientTick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        while (TOGGLE_HEAD_SPIN.consumeClick()) {
            final boolean enabled = TheKerllosConfig.toggleHeadPigmeeSpin();
            final Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.displayClientMessage(
                        Component.translatable(enabled
                                ? "message.thekerllos.head_spin.on"
                                : "message.thekerllos.head_spin.off"),
                        true);
            }
        }
    }
}
