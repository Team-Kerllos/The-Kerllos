// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 魔力 HUD 位置调节界面：从模组列表的「配置」按钮进入。
 * 每次点击都会立即写入客户端配置，HUD 下一帧就按新位置绘制。
 */
public final class ManaHudConfigScreen extends Screen {
    private final Screen parent;
    private int offsetX;
    private int offsetY;

    public ManaHudConfigScreen(final Screen parent) {
        super(Component.literal("魔力 HUD 位置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.offsetX = TheKerllosConfig.HUD_X_OFFSET.get();
        this.offsetY = TheKerllosConfig.HUD_Y_OFFSET.get();
        final int centerX = this.width / 2;
        final int top = this.height / 2 - 40;

        this.addRenderableWidget(Button.builder(Component.literal("X -10"), button -> this.nudge(-10, 0))
                .bounds(centerX - 100, top, 60, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("X +10"), button -> this.nudge(10, 0))
                .bounds(centerX - 30, top, 60, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Y -10"), button -> this.nudge(0, -10))
                .bounds(centerX - 100, top + 26, 60, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Y +10"), button -> this.nudge(0, 10))
                .bounds(centerX - 30, top + 26, 60, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("重置"), button -> {
            this.offsetX = 0;
            this.offsetY = 0;
            this.apply();
        }).bounds(centerX - 100, top + 56, 60, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("完成"), button -> this.onClose())
                .bounds(centerX - 30, top + 56, 60, 20).build());
    }

    private void nudge(final int deltaX, final int deltaY) {
        this.offsetX = Math.max(-2000, Math.min(2000, this.offsetX + deltaX));
        this.offsetY = Math.max(-2000, Math.min(2000, this.offsetY + deltaY));
        this.apply();
    }

    private void apply() {
        TheKerllosConfig.HUD_X_OFFSET.set(this.offsetX);
        TheKerllosConfig.HUD_Y_OFFSET.set(this.offsetY);
        TheKerllosConfig.CLIENT_SPEC.save();
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        this.renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 80, 0xFFFFFF);
        graphics.drawCenteredString(this.font, "X 偏移 " + this.offsetX + "    Y 偏移 " + this.offsetY,
                this.width / 2, this.height / 2 - 62, 0xAAAAAA);
        graphics.drawCenteredString(this.font, "相对快捷栏正右方的默认位置，正数向右 / 向下",
                this.width / 2, this.height / 2 + 14, 0x777777);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
