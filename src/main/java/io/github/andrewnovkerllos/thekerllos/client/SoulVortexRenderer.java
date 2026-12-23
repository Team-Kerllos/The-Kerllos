// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.SoulVortexEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 掌魂漩涡客户端渲染器：在脚下渲染半径 10 格的双层反向旋转虚无法阵，
 * 并在法阵正中心上方 5 格处渲染随蓄力脉动增强的虚无魂核光晕。
 */
public final class SoulVortexRenderer extends EntityRenderer<SoulVortexEntity> {
    private static final ResourceLocation SIGIL_TEX =
            new ResourceLocation(TheKerllos.MODID, "textures/particle/void_ritual_array_sigil_particle.png");
    private static final ResourceLocation CORE_TEX =
            new ResourceLocation(TheKerllos.MODID, "textures/particle/void_absorption_particle.png");

    public SoulVortexRenderer(final EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(final SoulVortexEntity vortex, final float yaw, final float partialTick,
                       final PoseStack pose, final MultiBufferSource buffers, final int packedLight) {
        final float age = vortex.tickCount + partialTick;
        final float expand = Mth.clamp(age / 10.0F, 0.08F, 1.0F);
        final float progress = Mth.clamp(age / (float) SoulVortexEntity.DURATION_TICKS, 0.0F, 1.0F);
        final float fade = Mth.clamp(age / 6.0F, 0.0F, 1.0F);
        final float pulse = 0.85F + 0.15F * Mth.sin(age * 0.35F);

        final VertexConsumer sigilBuffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(SIGIL_TEX));

        // 1. 地面主法阵（半径 10 格，顺时针旋转，深靛虚无色）
        pose.pushPose();
        pose.translate(0.0D, 0.05D, 0.0D);
        pose.mulPose(Axis.YP.rotationDegrees(-age * 2.2F));
        final float mainRadius = (float) SoulVortexEntity.RADIUS * expand;
        drawHorizontalQuad(pose, sigilBuffer, mainRadius, 0.22F, 0.26F, 0.86F, 0.82F * fade);
        pose.popPose();

        // 2. 地面内层反向旋转符文环（亮紫虚无辉光，临近引爆前更亮）
        pose.pushPose();
        pose.translate(0.0D, 0.09D, 0.0D);
        pose.mulPose(Axis.YP.rotationDegrees(age * 3.6F));
        final float innerRadius = (float) SoulVortexEntity.RADIUS * 0.72F * expand;
        drawHorizontalQuad(pose, sigilBuffer, innerRadius,
                0.56F + 0.16F * progress, 0.54F + 0.24F * progress, 0.98F, 0.65F * fade * pulse);
        pose.popPose();

        // 3. 正中心上方 5 格处的虚无魂核聚能光晕（朝向相机公告板）
        final VertexConsumer coreBuffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(CORE_TEX));
        pose.pushPose();
        pose.translate(0.0D, SoulVortexEntity.LIFT_HEIGHT, 0.0D);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.ZP.rotationDegrees(age * 6.0F));
        final float coreSize = (0.85F + 0.95F * progress) * pulse;
        drawBillboardQuad(pose, coreBuffer, coreSize, 0.58F, 0.84F, 1.0F, 0.88F * fade);
        pose.popPose();
    }

    private static void drawHorizontalQuad(final PoseStack pose, final VertexConsumer buffer,
                                           final float half, final float r, final float g, final float b, final float a) {
        final Matrix4f mat = pose.last().pose();
        final Matrix3f norm = pose.last().normal();
        // 正面（朝上）
        vertex(buffer, mat, norm, -half, 0.0F, -half, r, g, b, a, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F);
        vertex(buffer, mat, norm, -half, 0.0F, half, r, g, b, a, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F);
        vertex(buffer, mat, norm, half, 0.0F, half, r, g, b, a, 1.0F, 1.0F, 0.0F, 1.0F, 0.0F);
        vertex(buffer, mat, norm, half, 0.0F, -half, r, g, b, a, 1.0F, 0.0F, 0.0F, 1.0F, 0.0F);
        // 背面（朝下，避免仰视背面剔除）
        vertex(buffer, mat, norm, half, 0.0F, -half, r, g, b, a, 1.0F, 0.0F, 0.0F, -1.0F, 0.0F);
        vertex(buffer, mat, norm, half, 0.0F, half, r, g, b, a, 1.0F, 1.0F, 0.0F, -1.0F, 0.0F);
        vertex(buffer, mat, norm, -half, 0.0F, half, r, g, b, a, 0.0F, 1.0F, 0.0F, -1.0F, 0.0F);
        vertex(buffer, mat, norm, -half, 0.0F, -half, r, g, b, a, 0.0F, 0.0F, 0.0F, -1.0F, 0.0F);
    }

    private static void drawBillboardQuad(final PoseStack pose, final VertexConsumer buffer,
                                          final float half, final float r, final float g, final float b, final float a) {
        final Matrix4f mat = pose.last().pose();
        final Matrix3f norm = pose.last().normal();
        vertex(buffer, mat, norm, -half, -half, 0.0F, r, g, b, a, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F);
        vertex(buffer, mat, norm, -half, half, 0.0F, r, g, b, a, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F);
        vertex(buffer, mat, norm, half, half, 0.0F, r, g, b, a, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F);
        vertex(buffer, mat, norm, half, -half, 0.0F, r, g, b, a, 1.0F, 1.0F, 0.0F, 0.0F, 1.0F);
    }

    private static void vertex(final VertexConsumer buffer, final Matrix4f mat, final Matrix3f norm,
                               final float x, final float y, final float z,
                               final float r, final float g, final float b, final float a,
                               final float u, final float v,
                               final float nx, final float ny, final float nz) {
        buffer.vertex(mat, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, nx, ny, nz)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(final SoulVortexEntity entity) {
        return SIGIL_TEX;
    }
}
