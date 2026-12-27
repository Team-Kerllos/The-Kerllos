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
            g.blit(TANK, 0, 0, height, 20, 0f, frame * 8f, height, 8, 128, 96);
            g.pose().popPose();
        }
        if (menu.grinding() > 0) {
            int frame = menu.grinding() * 10 / DissociatorBlockEntity.GRIND_TIME;
            g.blit(DRIVE, x + 13, y + 47, 0, frame * 16, 58, 16, 58, 160);
        }
        if (menu.fusing() > 0) {
            g.blit(PULSE, x + 103, y + 36, 0, menu.fusing() * 26, 48, 26, 48, 1040);
        }
        String value = amount + "/2000";
        g.drawString(font, value, x + 88 - font.width(value) / 2, y + 78, 0xffffd484, false);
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
