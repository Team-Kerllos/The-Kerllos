// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ConstructAssemblyCoreBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;

/**
 * 衍构装配核心渲染器：
 * 1. 下层储罐玻璃仓内按 0..16000 mB 实时渲染衍构魔力流体液面；
 * 2. 上方以严格 1:1 标准像素渲染 6×6×6 对称红晶正方体与两层互相垂直缓慢旋转的 1 像素截面金属方环。
 */
public final class ConstructAssemblyCoreRenderer
        implements BlockEntityRenderer<ConstructAssemblyCoreBlock.CoreEntity> {
    /** 32×32 专用 1:1 标准像素图集（(0,0)-(6,6) 对称晶体面；y=8/10/12/14 分别为 12/10/8/1 像素方环条）。 */
    private static final ResourceLocation FLOATING_TEX =
            new ResourceLocation(TheKerllos.MODID, "textures/block/construct_assembly_core_floating.png");
    private static final float TEX_SIZE = 32.0F;
    private static final float PX = 1.0F / 16.0F;

    public ConstructAssemblyCoreRenderer(final BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(final ConstructAssemblyCoreBlock.CoreEntity core, final float partialTick,
                       final PoseStack poseStack, final MultiBufferSource buffers,
                       final int packedLight, final int packedOverlay) {
        renderFluid(core, poseStack, buffers, packedLight);
        renderFloatingAssembly(core, partialTick, poseStack, buffers, packedLight);
    }

    private static void renderFluid(final ConstructAssemblyCoreBlock.CoreEntity core,
                                    final PoseStack poseStack, final MultiBufferSource buffers,
                                    final int packedLight) {
        final FluidStack fluid = core.getFluid();
        if (fluid.isEmpty()) {
            return;
        }
        final IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
        final ResourceLocation still = extensions.getStillTexture(fluid);
        if (still == null) {
            return;
        }
        final TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(still);
        if (sprite == null) {
            return;
        }
        final int tint = extensions.getTintColor(fluid);
        final int alpha = (tint >>> 24) == 0 ? 255 : (tint >>> 24);
        final int red = (tint >> 16) & 0xFF;
        final int green = (tint >> 8) & 0xFF;
        final int blue = tint & 0xFF;

        final float eps = 0.002F;
        final float min = ConstructAssemblyCoreBlock.INNER_MIN + eps;
        final float max = ConstructAssemblyCoreBlock.INNER_MAX - eps;
        final float bottom = ConstructAssemblyCoreBlock.BOTTOM;
        final float top = core.fluidSurfaceY();
        final float u0 = sprite.getU0();
        final float u1 = sprite.getU1();
        final float v0 = sprite.getV0();
        final float v1 = sprite.getV1();

        final VertexConsumer consumer = buffers.getBuffer(RenderType.translucent());
        final PoseStack.Pose pose = poseStack.last();

        vertex(consumer, pose, min, top, min, u0, v0, red, green, blue, alpha, packedLight, 0, 1, 0);
        vertex(consumer, pose, min, top, max, u0, v1, red, green, blue, alpha, packedLight, 0, 1, 0);
        vertex(consumer, pose, max, top, max, u1, v1, red, green, blue, alpha, packedLight, 0, 1, 0);
        vertex(consumer, pose, max, top, min, u1, v0, red, green, blue, alpha, packedLight, 0, 1, 0);

        vertex(consumer, pose, max, top, min, u1, v0, red, green, blue, alpha, packedLight, 0, -1, 0);
        vertex(consumer, pose, max, top, max, u1, v1, red, green, blue, alpha, packedLight, 0, -1, 0);
        vertex(consumer, pose, min, top, max, u0, v1, red, green, blue, alpha, packedLight, 0, -1, 0);
        vertex(consumer, pose, min, top, min, u0, v0, red, green, blue, alpha, packedLight, 0, -1, 0);

        side(consumer, pose, min, bottom, min, max, bottom, min, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 0, 0, -1);
        side(consumer, pose, max, bottom, max, min, bottom, max, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 0, 0, 1);
        side(consumer, pose, max, bottom, min, max, bottom, max, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 1, 0, 0);
        side(consumer, pose, min, bottom, max, min, bottom, min, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, -1, 0, 0);
    }

    private static void renderFloatingAssembly(final ConstructAssemblyCoreBlock.CoreEntity core,
                                               final float partialTick, final PoseStack poseStack,
                                               final MultiBufferSource buffers, final int packedLight) {
        final long gameTime = core.getLevel() != null ? core.getLevel().getGameTime() : 0L;
        final BlockPos pos = core.getBlockPos();
        final float phase = Math.floorMod(pos.hashCode(), 360);
        final float time = (gameTime % 24000L) + partialTick + phase;
        final float bob = Mth.sin(time * 0.08F) * 0.04F;

        final VertexConsumer buf = buffers.getBuffer(RenderType.entityCutoutNoCull(FLOATING_TEX));

        poseStack.pushPose();
        poseStack.translate(0.5D, 1.50D + bob, 0.5D);

        // 1. 中央 6×6×6 标准像素对称衍构红晶正方体
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 1.8F));
        final float cHalf = 3.0F * PX; // 6px 立方体（±3/16 格）
        drawSymmetricCube(buf, poseStack.last(), cHalf, 0, 0, 6, LightTexture.FULL_BRIGHT);
        poseStack.popPose();

        final int ringLight = core.amount() > 0 ? LightTexture.FULL_BRIGHT : packedLight;

        // 2. 外层 12×12 标准像素金属方环（截面 1×1 像素，横条 12×1、竖条 1×10）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 1.1F));
        poseStack.mulPose(Axis.XP.rotationDegrees(15.0F));
        drawStandardSquareRing(buf, poseStack.last(), 12, 8, 10, ringLight);
        poseStack.popPose();

        // 3. 内层 10×10 垂直标准像素金属方环（截面 1×1 像素，横条 10×1、竖条 1×8）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-time * 1.4F + 90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(-18.0F));
        drawStandardSquareRing(buf, poseStack.last(), 10, 10, 12, ringLight);
        poseStack.popPose();

        poseStack.popPose();
    }

    /** 绘制严格 1:1 像素的对称正方体（6 个面全部映射至图集 (px,py)..(px+size,py+size)）。 */
    private static void drawSymmetricCube(final VertexConsumer buf, final PoseStack.Pose pose,
                                          final float h, final int px, final int py, final int size,
                                          final int light) {
        final float u0 = px / TEX_SIZE;
        final float v0 = py / TEX_SIZE;
        final float u1 = (px + size) / TEX_SIZE;
        final float v1 = (py + size) / TEX_SIZE;
        // North (-Z)
        quadUv(buf, pose, h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h, u0, v0, u1, v1, 0, 0, -1, light);
        // South (+Z)
        quadUv(buf, pose, -h, -h, h, h, -h, h, h, h, h, -h, h, h, u0, v0, u1, v1, 0, 0, 1, light);
        // West (-X)
        quadUv(buf, pose, -h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h, u0, v0, u1, v1, -1, 0, 0, light);
        // East (+X)
        quadUv(buf, pose, h, -h, h, h, -h, -h, h, h, -h, h, h, h, u0, v0, u1, v1, 1, 0, 0, light);
        // Up (+Y)
        quadUv(buf, pose, -h, h, h, h, h, h, h, h, -h, -h, h, -h, u0, v0, u1, v1, 0, 1, 0, light);
        // Down (-Y)
        quadUv(buf, pose, -h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, u0, v0, u1, v1, 0, -1, 0, light);
    }

    /**
     * 绘制外径 {@code outerPx}×{@code outerPx}、截厚 1 像素的标准方环，
     * 横杆（outerPx×1×1）与竖杆（1×(outerPx-2)×1）每一面均保持严格 1:1 像素比例。
     */
    private static void drawStandardSquareRing(final VertexConsumer buf, final PoseStack.Pose pose,
                                               final int outerPx, final int horizTexY, final int vertTexY,
                                               final int light) {
        final float halfSpan = (outerPx * 0.5F) * PX;
        final float inner = halfSpan - PX;
        final float halfZ = 0.5F * PX;
        final int vertLen = outerPx - 2;

        // 顶横杆与底横杆：宽 outerPx 像素、高 1 像素、厚 1 像素
        drawHorizBar(buf, pose, -halfSpan, inner, -halfZ, halfSpan, halfSpan, halfZ, outerPx, horizTexY, light);
        drawHorizBar(buf, pose, -halfSpan, -halfSpan, -halfZ, halfSpan, -inner, halfZ, outerPx, horizTexY, light);
        // 左竖杆与右竖杆：宽 1 像素、高 vertLen 像素、厚 1 像素
        drawVertBar(buf, pose, -halfSpan, -inner, -halfZ, -inner, inner, halfZ, vertLen, vertTexY, light);
        drawVertBar(buf, pose, inner, -inner, -halfZ, halfSpan, inner, halfZ, vertLen, vertTexY, light);
    }

    private static void drawHorizBar(final VertexConsumer buf, final PoseStack.Pose pose,
                                     final float x0, final float y0, final float z0,
                                     final float x1, final float y1, final float z1,
                                     final int lenPx, final int texY, final int light) {
        final float u0 = 0.0F;
        final float u1 = lenPx / TEX_SIZE;
        final float v0 = texY / TEX_SIZE;
        final float v1 = (texY + 1) / TEX_SIZE;
        final float cu0 = 0.0F;
        final float cu1 = 1.0F / TEX_SIZE;
        final float cv0 = 14.0F / TEX_SIZE;
        final float cv1 = 15.0F / TEX_SIZE;

        // North/South/Up/Down: lenPx × 1
        quadUv(buf, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, u0, v0, u1, v1, 0, 0, -1, light);
        quadUv(buf, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 0, 1, light);
        quadUv(buf, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, u0, v0, u1, v1, 0, 1, 0, light);
        quadUv(buf, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, -1, 0, light);
        // West/East end caps: 1 × 1
        quadUv(buf, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, cu0, cv0, cu1, cv1, -1, 0, 0, light);
        quadUv(buf, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, cu0, cv0, cu1, cv1, 1, 0, 0, light);
    }

    private static void drawVertBar(final VertexConsumer buf, final PoseStack.Pose pose,
                                    final float x0, final float y0, final float z0,
                                    final float x1, final float y1, final float z1,
                                    final int lenPx, final int texY, final int light) {
        final float u0 = 0.0F;
        final float u1 = lenPx / TEX_SIZE;
        final float v0 = texY / TEX_SIZE;
        final float v1 = (texY + 1) / TEX_SIZE;
        final float cu0 = 0.0F;
        final float cu1 = 1.0F / TEX_SIZE;
        final float cv0 = 14.0F / TEX_SIZE;
        final float cv1 = 15.0F / TEX_SIZE;

        // 四周 1 × lenPx 侧面：将横条 UV 旋转 90° 沿竖向铺展，确保 1:1 标准像素无拉伸
        quadUvRot90(buf, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, u0, v0, u1, v1, 0, 0, -1, light);
        quadUvRot90(buf, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 0, 1, light);
        quadUvRot90(buf, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, u0, v0, u1, v1, -1, 0, 0, light);
        quadUvRot90(buf, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, u0, v0, u1, v1, 1, 0, 0, light);
        // Up/Down end caps: 1 × 1
        quadUv(buf, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, cu0, cv0, cu1, cv1, 0, 1, 0, light);
        quadUv(buf, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, cu0, cv0, cu1, cv1, 0, -1, 0, light);
    }

    private static void quadUv(final VertexConsumer buf, final PoseStack.Pose pose,
                               final float x0, final float y0, final float z0,
                               final float x1, final float y1, final float z1,
                               final float x2, final float y2, final float z2,
                               final float x3, final float y3, final float z3,
                               final float u0, final float v0, final float u1, final float v1,
                               final float nx, final float ny, final float nz, final int light) {
        vertex(buf, pose, x0, y0, z0, u0, v1, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x1, y1, z1, u1, v1, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x2, y2, z2, u1, v0, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x3, y3, z3, u0, v0, 255, 255, 255, 255, light, nx, ny, nz);
    }

    private static void quadUvRot90(final VertexConsumer buf, final PoseStack.Pose pose,
                                    final float x0, final float y0, final float z0,
                                    final float x1, final float y1, final float z1,
                                    final float x2, final float y2, final float z2,
                                    final float x3, final float y3, final float z3,
                                    final float u0, final float v0, final float u1, final float v1,
                                    final float nx, final float ny, final float nz, final int light) {
        // 底部 (0->1) 对应横条左端 u0，顶部 (3->2) 对应横条右端 u1
        vertex(buf, pose, x0, y0, z0, u0, v1, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x1, y1, z1, u0, v0, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x2, y2, z2, u1, v0, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x3, y3, z3, u1, v1, 255, 255, 255, 255, light, nx, ny, nz);
    }

    private static void side(final VertexConsumer consumer, final PoseStack.Pose pose,
                             final float x0, final float y0, final float z0,
                             final float x1, final float y1, final float z1,
                             final float top, final int red, final int green, final int blue,
                             final int alpha, final int packedLight,
                             final float u0, final float u1, final float v0, final float v1,
                             final float nx, final float ny, final float nz) {
        vertex(consumer, pose, x0, y0, z0, u0, v1, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x1, y1, z1, u1, v1, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x1, top, z1, u1, v0, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x0, top, z0, u0, v0, red, green, blue, alpha, packedLight, nx, ny, nz);

        vertex(consumer, pose, x0, top, z0, u0, v0, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
        vertex(consumer, pose, x1, top, z1, u1, v0, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
        vertex(consumer, pose, x1, y1, z1, u1, v1, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
        vertex(consumer, pose, x0, y0, z0, u0, v1, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
    }

    private static void vertex(final VertexConsumer consumer, final PoseStack.Pose pose,
                               final float x, final float y, final float z,
                               final float u, final float v,
                               final int red, final int green, final int blue, final int alpha,
                               final int packedLight, final float nx, final float ny, final float nz) {
        consumer.vertex(pose.pose(), x, y, z)
                .color(red, green, blue, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(pose.normal(), nx, ny, nz)
                .endVertex();
    }
}
