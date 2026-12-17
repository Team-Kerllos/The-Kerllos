// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.mana.ManaAttribute;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.joml.Matrix4f;

/**
 * 物品悬浮窗魔力行的发光字体渲染组件：
 * 在原版深色悬浮窗底板上先铺一层柔和渐变底辉，再按 8 方向双层半透明字形光晕叠加微呼吸高亮正文，
 * 使本源、虚无、衍构、第四态四类魔力数值具备清晰的晶莹发光质感，且虚无蓝在深底上同样醒目易读。
 */
public final class GlowingManaTooltip implements ClientTooltipComponent {
    /** 四属性对应的 (正文基色, 正文呼吸高光, 外层光晕, 内层亮晕, 底板氛围辉光)。 */
    private static final Palette[] PALETTES = {
            // MANA1 本源之力 (#22E2A2 翠绿晶光)
            new Palette(0x22E2A2, 0x70FAD0, 0x22E2A2, 0x8CFFE0, 0x22E2A2),
            // MANA2 虚无之力 (#000080 深蓝核 + #5E6FC9 提亮星辉光晕，呼应 HUD 虚无提亮规范)
            new Palette(0x283CC0, 0x6B7EE0, 0x4E60D4, 0x99A8FF, 0x4E60D4),
            // MANA3 衍构之力 (#E33D3D 绯红燃辉)
            new Palette(0xE33D3D, 0xFF8282, 0xE33D3D, 0xFFA6A6, 0xE33D3D),
            // MANA4 第四态之力 (#FFFFFF 纯白星芒)
            new Palette(0xEEF5FF, 0xFFFFFF, 0xB8DCFF, 0xFFFFFF, 0xCFE6FF),
    };

    private static final float OUTER_OFFSET = 1.15f;
    private static final float INNER_OFFSET = 0.60f;
    private static final float[][] OUTER_OFFSETS = {
            {-OUTER_OFFSET, 0.0f}, {OUTER_OFFSET, 0.0f},
            {0.0f, -OUTER_OFFSET}, {0.0f, OUTER_OFFSET},
    };
    private static final float[][] INNER_OFFSETS = {
            {-INNER_OFFSET, -INNER_OFFSET}, {INNER_OFFSET, -INNER_OFFSET},
            {-INNER_OFFSET, INNER_OFFSET}, {INNER_OFFSET, INNER_OFFSET},
    };

    private final FormattedCharSequence boldText;
    private final Palette palette;
    private final float phaseOffset;

    public GlowingManaTooltip(final Data data) {
        // 不在 Style 中写死颜色，让 drawInBatch 的 argb 参数同时精确控制各层光晕 RGB 与 Alpha。
        this.boldText = Component.literal(data.attribute().displayName() + ":" + data.value())
                .withStyle(ChatFormatting.BOLD)
                .getVisualOrderText();
        this.palette = PALETTES[data.attribute().ordinal()];
        this.phaseOffset = data.lineOrdinal() * 0.75f;
    }

    @Override
    public int getHeight() {
        return 10;
    }

    @Override
    public int getWidth(final Font font) {
        return font.width(this.boldText) + 2;
    }

    @Override
    public void renderImage(final Font font, final int x, final int y, final GuiGraphics guiGraphics) {
        final float pulse = 0.5f + 0.5f * Mth.sin((Util.getMillis() % 120_000L) * 0.0032f + this.phaseOffset);
        final int textWidth = font.width(this.boldText);

        // 1. 文本后方柔和羽化底辉（先刷出 RenderType.gui，确保严格位于字体下方不被合批顺序遮盖）
        final int ambientAlpha = Math.round(Mth.lerp(pulse, 0.07f, 0.14f) * 255.0f);
        final int ambientMid = (ambientAlpha << 24) | this.palette.ambientRgb;
        final int ambientZero = this.palette.ambientRgb; // alpha = 0
        final int left = x - 2;
        final int right = x + textWidth + 2;
        guiGraphics.fillGradient(left, y - 1, right, y + 2, ambientZero, ambientMid);
        guiGraphics.fill(left, y + 2, right, y + 7, ambientMid);
        guiGraphics.fillGradient(left, y + 7, right, y + 10, ambientMid, ambientZero);
        guiGraphics.flush();

        // 2. 8 方向双层字形发光光晕 + 呼吸高亮粗体正文（同属 RenderType.text，按提交顺序从底到顶叠混）
        final Matrix4f matrix = guiGraphics.pose().last().pose();
        final MultiBufferSource.BufferSource buffer = guiGraphics.bufferSource();

        final int outerAlpha = Math.round(Mth.lerp(pulse, 0.18f, 0.30f) * 255.0f);
        final int outerArgb = (outerAlpha << 24) | this.palette.outerGlowRgb;
        for (final float[] offset : OUTER_OFFSETS) {
            font.drawInBatch(this.boldText, x + offset[0], y + offset[1], outerArgb, false,
                    matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }

        final int innerAlpha = Math.round(Mth.lerp(pulse, 0.32f, 0.48f) * 255.0f);
        final int innerArgb = (innerAlpha << 24) | this.palette.innerGlowRgb;
        for (final float[] offset : INNER_OFFSETS) {
            font.drawInBatch(this.boldText, x + offset[0], y + offset[1], innerArgb, false,
                    matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }

        final int coreRgb = lerpRgb(this.palette.coreBaseRgb, this.palette.corePeakRgb, pulse);
        final int coreArgb = 0xFF000000 | coreRgb;
        // 关闭原版右下暗影，避免暗影压盖右下侧光晕，保证 360° 对称发光质感。
        font.drawInBatch(this.boldText, (float) x, (float) y, coreArgb, false,
                matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        guiGraphics.flush();
    }

    private static int lerpRgb(final int a, final int b, final float t) {
        final int r = Math.round(Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF));
        final int g = Math.round(Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF));
        final int bl = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return (r << 16) | (g << 8) | bl;
    }

    private record Palette(int coreBaseRgb, int corePeakRgb, int outerGlowRgb, int innerGlowRgb, int ambientRgb) {
    }

    /** 供 {@link net.minecraftforge.client.event.RenderTooltipEvent.GatherComponents} 传递的单行魔力发光数据。 */
    public record Data(ManaAttribute attribute, int value, int lineOrdinal) implements TooltipComponent {
    }
}
