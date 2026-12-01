// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.logging.LogUtils;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

/**
 * 魔力 HUD 位置调节界面：从模组列表的「配置」按钮进入。
 *
 * <p>X / Y 各有「-」「+」按钮与可直接输入的数值框，任何改动都会立即应用到内存中的配置，
 * HUD 下一帧就按新位置绘制；磁盘只在界面关闭时写一次。</p>
 */
public final class ManaHudConfigScreen extends Screen {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Vertical offset of the X / Y rows relative to the screen centre. */
    private static final int X_ROW_OFFSET = -48;
    private static final int Y_ROW_OFFSET = -18;

    private final Screen parent;
    private int offsetX;
    private int offsetY;
    private EditBox xField;
    private EditBox yField;
    private boolean dirty;

    public ManaHudConfigScreen(final Screen parent) {
        super(Component.literal("魔力 HUD 位置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.offsetX = TheKerllosConfig.HUD_X_OFFSET.get();
        this.offsetY = TheKerllosConfig.HUD_Y_OFFSET.get();
        final int centerX = this.width / 2;

        this.xField = this.addOffsetRow(centerX, this.height / 2 + X_ROW_OFFSET, this.offsetX, true);
        this.yField = this.addOffsetRow(centerX, this.height / 2 + Y_ROW_OFFSET, this.offsetY, false);

        this.addRenderableWidget(Button.builder(Component.literal("重置"), button -> {
            this.offsetX = 0;
            this.offsetY = 0;
            this.syncFields();
            this.apply();
        }).bounds(centerX - 64, this.height / 2 + 18, 60, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("完成"), button -> this.onClose())
                .bounds(centerX + 4, this.height / 2 + 18, 60, 20).build());
    }

    /** One row: [-] [editable value] [+], sharing the row layout for X and Y. */
    private EditBox addOffsetRow(final int centerX, final int rowY, final int initial, final boolean horizontal) {
        final Button minus = Button.builder(Component.literal("-"), button -> {
            if (horizontal) {
                this.offsetX = clamp(this.offsetX - 1);
            } else {
                this.offsetY = clamp(this.offsetY - 1);
            }
            this.syncFields();
            this.apply();
        }).bounds(centerX - 56, rowY, 20, 20).build();
        this.addRenderableWidget(minus);

        final EditBox field = new EditBox(this.font, centerX - 32, rowY, 64, 20, Component.literal("偏移"));
        field.setMaxLength(5);
        field.setFilter(text -> text.isEmpty() || text.equals("-") || text.matches("-?\\d{1,4}"));
        field.setValue(Integer.toString(initial));
        field.setResponder(text -> {
            final Integer value = parseInt(text);
            final int resolved = value == null ? 0 : clamp(value);
            if (horizontal) {
                this.offsetX = resolved;
            } else {
                this.offsetY = resolved;
            }
            this.apply();
        });
        this.addRenderableWidget(field);

        final Button plus = Button.builder(Component.literal("+"), button -> {
            if (horizontal) {
                this.offsetX = clamp(this.offsetX + 1);
            } else {
                this.offsetY = clamp(this.offsetY + 1);
            }
            this.syncFields();
            this.apply();
        }).bounds(centerX + 36, rowY, 20, 20).build();
        this.addRenderableWidget(plus);
        return field;
    }

    private void syncFields() {
        if (this.xField != null) {
            this.xField.setValue(Integer.toString(this.offsetX));
        }
        if (this.yField != null) {
            this.yField.setValue(Integer.toString(this.offsetY));
        }
    }

    private void apply() {
        // Live preview only: the HUD reads these values every frame. The disk write happens once, on close.
        TheKerllosConfig.HUD_X_OFFSET.set(this.offsetX);
        TheKerllosConfig.HUD_Y_OFFSET.set(this.offsetY);
        this.dirty = true;
    }

    private void saveSafely() {
        if (!this.dirty) {
            return;
        }
        this.dirty = false;
        try {
            TheKerllosConfig.CLIENT_SPEC.save();
        } catch (final RuntimeException exception) {
            LOGGER.warn("Failed to save client HUD config", exception);
        }
    }

    private static int clamp(final int value) {
        return Math.max(-2000, Math.min(2000, value));
    }

    private static Integer parseInt(final String text) {
        if (text == null || text.isEmpty() || "-".equals(text)) {
            return null;
        }
        try {
            return Integer.parseInt(text);
        } catch (final NumberFormatException ignored) {
            return null;
        }
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        this.renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        final int centerX = this.width / 2;
        graphics.drawCenteredString(this.font, this.title, centerX, this.height / 2 - 86, 0xFFFFFF);
        graphics.drawCenteredString(this.font, "相对快捷栏正右方的默认位置，正数向右 / 向下",
                centerX, this.height / 2 - 70, 0x777777);
        graphics.drawString(this.font, "X 偏移", centerX - 108, this.height / 2 + X_ROW_OFFSET + 6, 0xAAAAAA);
        graphics.drawString(this.font, "Y 偏移", centerX - 108, this.height / 2 + Y_ROW_OFFSET + 6, 0xAAAAAA);
    }

    @Override
    public void removed() {
        this.syncFields();
        this.saveSafely();
        super.removed();
    }

    @Override
    public void onClose() {
        // Persist exactly once when the screen closes, without blocking exit on disk errors.
        this.syncFields();
        this.saveSafely();
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
