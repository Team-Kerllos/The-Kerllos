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
 * 1. 下层玻璃仓内按 0..16000 mB 实时渲染衍构魔力流体液面；
 * 2. 上方渲染悬浮自发光衍构红棱柱晶体与两层互相垂直缓慢旋转的暗灰/黄铜方环。
 */
public final class ConstructAssemblyCoreRenderer
        implements BlockEntityRenderer<ConstructAssemblyCoreBlock.CoreEntity> {
    private static final ResourceLocation CRYSTAL_TEX =
            new ResourceLocation(TheKerllos.MODID, "textures/block/construct_assembly/crystal.png");
    private static final ResourceLocation RING_TEX =
            new ResourceLocation(TheKerllos.MODID, "textures/block/construct_assembly/ring.png");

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
        final float bob = Mth.sin(time * 0.08F) * 0.045F;

        poseStack.pushPose();
        poseStack.translate(0.5D, 1.68D + bob, 0.5D);

        // 1. 中央自发光衍构红棱柱晶体
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 1.8F));
        final VertexConsumer crystalBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(CRYSTAL_TEX));
        drawBox(crystalBuf, poseStack.last(), -0.105F, -0.25F, -0.105F, 0.105F, 0.25F, 0.105F,
                LightTexture.FULL_BRIGHT);
        poseStack.popPose();

        final VertexConsumer ringBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(RING_TEX));
        final int ringLight = core.amount() > 0 ? LightTexture.FULL_BRIGHT : packedLight;

        // 2. 外层金属方环（缓慢旋转 + 轻倾角）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 1.1F));
        poseStack.mulPose(Axis.XP.rotationDegrees(15.0F));
        drawSquareRing(ringBuf, poseStack.last(), 0.41F, 0.045F, ringLight);
        poseStack.popPose();

        // 3. 内层垂直金属方环（反向错位旋转）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-time * 1.4F + 90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(-18.0F));
        drawSquareRing(ringBuf, poseStack.last(), 0.32F, 0.038F, ringLight);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static void drawSquareRing(final VertexConsumer buf, final PoseStack.Pose pose,
                                       final float halfSpan, final float halfThick, final int light) {
        final float inner = halfSpan - halfThick * 2.0F;
        // 顶杆、底杆、左杆、右杆
        drawBox(buf, pose, -halfSpan, inner, -halfThick, halfSpan, halfSpan, halfThick, light);
        drawBox(buf, pose, -halfSpan, -halfSpan, -halfThick, halfSpan, -inner, halfThick, light);
        drawBox(buf, pose, -halfSpan, -inner, -halfThick, -inner, inner, halfThick, light);
        drawBox(buf, pose, inner, -inner, -halfThick, halfSpan, inner, halfThick, light);
    }

    private static void drawBox(final VertexConsumer buf, final PoseStack.Pose pose,
                                final float x0, final float y0, final float z0,
                                final float x1, final float y1, final float z1, final int light) {
        // North (-Z)
        quad(buf, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, light);
        // South (+Z)
        quad(buf, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, light);
        // West (-X)
        quad(buf, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, light);
        // East (+X)
        quad(buf, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, light);
        // Up (+Y)
        quad(buf, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, light);
        // Down (-Y)
        quad(buf, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, light);
    }

    private static void quad(final VertexConsumer buf, final PoseStack.Pose pose,
                             final float x0, final float y0, final float z0,
                             final float x1, final float y1, final float z1,
                             final float x2, final float y2, final float z2,
                             final float x3, final float y3, final float z3,
                             final float nx, final float ny, final float nz, final int light) {
        vertex(buf, pose, x0, y0, z0, 0, 1, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x1, y1, z1, 1, 1, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x2, y2, z2, 1, 0, 255, 255, 255, 255, light, nx, ny, nz);
        vertex(buf, pose, x3, y3, z3, 0, 0, 255, 255, 255, 255, light, nx, ny, nz);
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
