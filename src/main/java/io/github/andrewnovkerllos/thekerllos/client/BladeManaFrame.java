// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.mana.ManaSpectrum;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;

/** 边框复用原有面板和定位器，不占文字行，不取消其他模组的绘制。 */
@Mod.EventBusSubscriber(modid = TheKerllos.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public record BladeManaFrame(ManaSpectrum spectrum) implements TooltipComponent {
    @SubscribeEvent
    public static void register(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(BladeManaFrame.class, Renderer::new);
    }

    static final class Renderer implements ClientTooltipComponent {
        private static final int RADIUS = 4;
        private static final double ARC = Math.PI * RADIUS / 2;
        private final ManaSpectrum spectrum;
        private int width, height, offset;

        Renderer(BladeManaFrame frame) {
            spectrum = frame.spectrum();
        }

        void measure(List<ClientTooltipComponent> components, Font font) {
            width = height = offset = 0;
            for (var component : components) {
                if (component == this) {
                    // 标题后留两像素，最后一行的行距抵消这两像素。
                    offset = height + 2;
                } else {
                    width = Math.max(width, component.getWidth(font));
                    height += component.getHeight();
                }
            }
        }

        @Override public int getWidth(Font font) { return width; }
        @Override public int getHeight() { return 0; }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            if (width <= 0 || height <= 0) return;
            var pose = graphics.pose().last().pose();
            var buffer = graphics.bufferSource().getBuffer(RenderType.gui());
            double perimeter = 2.0 * (width + height) + 4 * ARC;
            double phase = (Util.getMillis() % 4800L) / 4800.0;
            double distance = 0;
            // 从左上圆角的上端沿顺时针绘制，直线和圆角共用实际弧长。
            float px = x, py = y - offset, nx = 0, ny = -1;
            int color = light(-phase);
            for (int side = 0; side < 4; side++) {
                int length = side % 2 == 0 ? width : height;
                float sx = px, sy = py;
                for (int step = 1; step <= length; step++) {
                    float ex = sx - ny * step, ey = sy + nx * step;
                    int next = light((distance + step) / perimeter - phase);
                    segment(buffer, pose, px, py, nx, ny, color, ex, ey, nx, ny, next);
                    px = ex;
                    py = ey;
                    color = next;
                }
                distance += length;
                for (int step = 1; step <= 8; step++) {
                    double angle = (side - 1 + step / 8.0) * Math.PI / 2;
                    float ax = (float) Math.cos(angle), ay = (float) Math.sin(angle);
                    int next = light((distance + step * ARC / 8) / perimeter - phase);
                    segment(buffer, pose, px, py, nx, ny, color, px, py, ax, ay, next);
                    nx = ax;
                    ny = ay;
                    color = next;
                }
                distance += ARC;
            }
            graphics.flush();
        }

        private int light(double t) {
            int base = spectrum.colorAt(t);
            double wave = 0.5 + 0.5 * Math.cos(2 * Math.PI * t);
            int shaded = FastColor.ARGB32.lerp((float) (0.32 * (1 - wave)), base, 0xFF000000);
            return FastColor.ARGB32.lerp((float) (0.52 * wave * wave * wave * wave), shaded, 0xFFFFFFFF);
        }

        // 以圆角中心和单位外法线定义截面，三条相邻色带分别绘制内晕、亮芯、外晕。
        private static void segment(VertexConsumer buffer, Matrix4f pose,
                                    float x, float y, float nx, float ny, int color,
                                    float ex, float ey, float ax, float ay, int next) {
            for (int band = 0; band < 3; band++) {
                float inner = band == 0 ? 1 : band == 1 ? 3.25F : 4.75F;
                float outer = band == 0 ? 3.25F : band == 1 ? 4.75F : 8;
                int a = band == 0 ? 0 : band == 1 ? 255 : 138;
                int b = band == 0 ? 110 : band == 1 ? 255 : 0;
                vertex(buffer, pose, x + nx * inner, y + ny * inner, color, a);
                vertex(buffer, pose, ex + ax * inner, ey + ay * inner, next, a);
                vertex(buffer, pose, ex + ax * outer, ey + ay * outer, next, b);
                vertex(buffer, pose, x + nx * outer, y + ny * outer, color, b);
            }
        }

        private static void vertex(VertexConsumer buffer, Matrix4f pose, float x, float y, int color, int alpha) {
            buffer.vertex(pose, x, y, 1).color((color & 0xFFFFFF) | (alpha << 24)).endVertex();
        }
    }
}
