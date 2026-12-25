// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.EtchingTableGuiBridge;
import io.github.andrewnovkerllos.thekerllos.block.RedglowCrystalGrindstoneGuiBridge;
import io.github.andrewnovkerllos.thekerllos.demo.DemoGuiBridge;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * 为仪式台界面补上与原版箱子/附魔台一致的全屏暗化背景。
 *
 * <p>LDLib2 的 {@code ModularUIContainerScreen} 默认不会调用
 * {@link net.minecraft.client.gui.screens.Screen#renderBackground}，因此在画面渲染前
 * 通过 {@link ScreenEvent.Render.Pre} 仅对仪式台菜单调用一次原版暗化渐变
 * （{@code 0xC0101010 -> 0xD0101010} 并触发 {@code BackgroundRendered} 事件）。</p>
 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT)
public final class VoidRitualTableScreenEvents {
    private VoidRitualTableScreenEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenRenderPre(final ScreenEvent.Render.Pre event) {
        if (!ModList.get().isLoaded("ldlib2")) {
            return;
        }
        if (event.getScreen() instanceof AbstractContainerScreen<?> containerScreen) {
            final var menu = containerScreen.getMenu();
            if (DemoGuiBridge.isRitualTableMenu(menu)) {
                DemoGuiBridge.updatePanelFrame(net.minecraft.Util.getMillis());
                containerScreen.renderBackground(event.getGuiGraphics());
            } else if (EtchingTableGuiBridge.isEtchingTableMenu(menu)) {
                EtchingTableGuiBridge.updateBarFrame(menu, net.minecraft.Util.getMillis());
                containerScreen.renderBackground(event.getGuiGraphics());
            } else if (RedglowCrystalGrindstoneGuiBridge.isGrindstoneMenu(menu)) {
                containerScreen.renderBackground(event.getGuiGraphics());
            }
        }
    }
}
