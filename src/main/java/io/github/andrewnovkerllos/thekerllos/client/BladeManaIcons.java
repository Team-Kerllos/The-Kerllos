// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/** 图集从左到右按 ManaAttribute 顺序排列，快照只含当前玩家可见的属性。 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public record BladeManaIcons(List<ManaAttribute> attributes) implements TooltipComponent {
    @SubscribeEvent
    public static void register(final RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(BladeManaIcons.class, Renderer::new);
    }

    /** 由 Forge 或 Modern UI 测量和定位，绘制不依赖 Color 事件或屏幕绝对坐标。 */
    private record Renderer(BladeManaIcons icons) implements ClientTooltipComponent {
        private static final ResourceLocation ATLAS =
                new ResourceLocation(TheKerllos.MODID, "textures/gui/blade_mana_icons.png");
        private static final int SIZE = 12;
        private static final int GAP = 2;
        private static final int WIDTH = SIZE * ManaAttribute.values().length;

        @Override
        public int getWidth(final Font font) {
            return icons.attributes.size() * (SIZE + GAP) - GAP;
        }

        @Override
        public int getHeight() {
            return SIZE + 4;
        }

        @Override
        public void renderImage(final Font font, final int x, final int y, final GuiGraphics graphics) {
            for (int i = 0; i < icons.attributes.size(); i++) {
                final int u = icons.attributes.get(i).ordinal() * SIZE;
                graphics.blit(ATLAS, x + i * (SIZE + GAP), y + 2, (float) u, 0F, SIZE, SIZE, WIDTH, SIZE);
            }
        }
    }
}
