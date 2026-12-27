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
    private static final ResourceLocation TANK = sprite("tank");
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
            int frame = (int) (minecraft.level.getGameTime() % 32);
            int height = Mth.ceil(47f * amount / DissociatorBlockEntity.CAPACITY);
            int top = 67 - height;
            g.blit(TANK, x + 78, y + top, 0, frame * 47 + 47 - height, 20, height, 20, 47 * 32);
            g.fill(x + 78, y + top, x + 98, y + top + 1, 0xffffba50);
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
        if (menu.getCarried().isEmpty()) {
            if (isHovering(73, 14, 30, 59, x, y)) {
                g.renderTooltip(font, Component.translatable("gui.thekerllos.stored", menu.stored()), x, y);
            } else if (hoveredSlot != null && !hoveredSlot.hasItem()) {
                switch (hoveredSlot.index) {
                    case 0 -> g.renderTooltip(font, Component.translatable("gui.thekerllos.dissociation"), x, y);
                    case 1 -> g.renderTooltip(font, TheKerllos.SOURCE_CRYSTAL.get().getDescription(), x, y);
                    case 2 -> g.renderTooltip(font, TheKerllos.REDGLOW_MIXED_DUST.get().getDescription(), x, y);
                    case 3 -> g.renderTooltip(font, Component.translatable("gui.thekerllos.fusion"), x, y);
                }
            }
        }
    }
}
