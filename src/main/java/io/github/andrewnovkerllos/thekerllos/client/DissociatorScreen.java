// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.DissociatorMenu;
import io.github.andrewnovkerllos.thekerllos.block.entity.DissociatorBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

public final class DissociatorScreen extends AbstractContainerScreen<DissociatorMenu> {
    private static ResourceLocation sprite(String name) {
        return new ResourceLocation(TheKerllos.MODID, "textures/gui/dissociator/" + name + ".png");
    }
    private static final ResourceLocation PANEL = sprite("panel");
    private static final ResourceLocation TANK = new ResourceLocation(TheKerllos.MODID,
            "textures/gui/mana_fill_construct.png");
    private static final ResourceLocation PULSE = sprite("pulse");
    private static final ResourceLocation DRIVE = sprite("drive");

    public DissociatorScreen(DissociatorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 184;
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.blit(PANEL, x, y, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
        int amount = menu.stored();
        if (amount > 0) {
            // 与魔力透镜共用 128×8 的流沙帧和玩家时钟，旋转后从槽底向上裁切。
            int frame = (minecraft.player.tickCount / 2) % 12;
            int height = Mth.ceil(47f * amount / DissociatorBlockEntity.CAPACITY);
            g.pose().pushPose();
            g.pose().translate(x + 78, y + 67, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-90));
            // 横向使用原像素，第二段镜像拼接以免纹理接缝，末段只取四列。
            g.blit(TANK, 0, 0, 0, frame * 8, height, 8, 128, 96);
            for (int row = 0; row < 8; row++) {
                g.blit(TANK, 0, 8 + row, 0, frame * 8 + 7 - row, height, 1, 128, 96);
            }
            g.blit(TANK, 0, 16, 0, frame * 8, height, 4, 128, 96);
            g.pose().popPose();
        }
        int tick = minecraft.player.tickCount;
        if (menu.grinding() > 0) {
            g.blit(DRIVE, x + 10, y + 44, 0, tick % 48 * 23, 62, 23, 62, 1104);
        }
        if (menu.fusing() > 0) {
            g.blit(PULSE, x + 103, y + 36, 0, tick % 24 * 42, 58, 42, 58, 1008);
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        renderBackground(g);
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
        if (menu.getCarried().isEmpty() && isHovering(73, 14, 30, 59, x, y)) {
            g.renderTooltip(font, Component.translatable("gui.thekerllos.stored", menu.stored()), x, y);
        }
    }
}
