// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AssemblyMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class AssemblyScreen extends AbstractContainerScreen<AssemblyMenu> {
    private static final ResourceLocation PANEL = new ResourceLocation(TheKerllos.MODID,
            "textures/gui/construct_assembly_panel.png");

    public AssemblyScreen(AssemblyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 222;
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        int frame = minecraft.player.tickCount % 24;
        graphics.blit(PANEL, leftPos, topPos, frame%6*176, frame/6*222, 176, 222, 1056, 888);
    }

    @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
        renderBackground(graphics);
        super.render(graphics, x, y, partial);
        renderTooltip(graphics, x, y);
    }
}
