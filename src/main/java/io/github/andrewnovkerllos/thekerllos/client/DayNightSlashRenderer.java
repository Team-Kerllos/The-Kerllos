// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.DayNightSlash;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 交替渲染昼夜轮生主动状态下的淡金日辉 / 深蓝月华深弯钩月剑气。 */
public final class DayNightSlashRenderer extends EntityRenderer<DayNightSlash> {
    private static final ResourceLocation TEXTURE_SUN =
            new ResourceLocation(TheKerllos.MODID, "textures/entity/day_night_slash_sun.png");
    private static final ResourceLocation TEXTURE_MOON =
            new ResourceLocation(TheKerllos.MODID, "textures/entity/day_night_slash_moon.png");
    private static final int SEGMENTS = 20;
    private static final float ARC_DEPTH = 1.15F;
    private static final float TRAIL_LENGTH = 1.55F;

    public DayNightSlashRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(DayNightSlash slash, float yaw, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        float age = slash.tickCount + partial;
        float alpha = DayNightSlash.alphaAt(age);
        if (alpha <= 0.01F) return;

        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        pose.pushPose();
        // 对齐剑气飞行方向（MC 默认 +Z 对应 yaw=0，pitch 向上为负）。
        pose.mulPose(Axis.YP.rotationDegrees(-slash.slashYaw()));
        pose.mulPose(Axis.XP.rotationDegrees(slash.slashPitch()));
        pose.mulPose(Axis.ZP.rotationDegrees(slash.slashRoll()));

        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(getTextureLocation(slash)));
        PoseStack.Pose last = pose.last();
        int fullBright = LightTexture.FULL_BRIGHT;

        for (int i = 0; i < SEGMENTS; i++) {
            float u0 = i / (float) SEGMENTS;
            float u1 = (i + 1) / (float) SEGMENTS;
            // 正面
            emitQuad(out, last, u0, u1, a, fullBright, false);
            // 反面（防止从下方或背后观察时背面剔除消失）
            emitQuad(out, last, u0, u1, a, fullBright, true);
        }
        pose.popPose();
    }

    private static void emitQuad(VertexConsumer out, PoseStack.Pose pose, float u0, float u1,
                                 int alpha, int light, boolean reverse) {
        float x0 = (2.0F * u0 - 1.0F) * DayNightSlash.HALF_WIDTH;
        float x1 = (2.0F * u1 - 1.0F) * DayNightSlash.HALF_WIDTH;
        float curve0 = Mth.sin(Mth.PI * u0);
        float curve1 = Mth.sin(Mth.PI * u1);
        float zFront0 = ARC_DEPTH * curve0;
        float zFront1 = ARC_DEPTH * curve1;
        float zBack0 = zFront0 - TRAIL_LENGTH * (0.35F + 0.65F * curve0);
        float zBack1 = zFront1 - TRAIL_LENGTH * (0.35F + 0.65F * curve1);
        float yLift0 = 0.08F * curve0;
        float yLift1 = 0.08F * curve1;
        float ny = reverse ? -1.0F : 1.0F;

        if (!reverse) {
            vertex(out, pose, x0, yLift0, zFront0, u0, 0.0F, alpha, light, ny);
            vertex(out, pose, x1, yLift1, zFront1, u1, 0.0F, alpha, light, ny);
            vertex(out, pose, x1, 0.0F, zBack1, u1, 1.0F, alpha, light, ny);
            vertex(out, pose, x0, 0.0F, zBack0, u0, 1.0F, alpha, light, ny);
        } else {
            vertex(out, pose, x0, 0.0F, zBack0, u0, 1.0F, alpha, light, ny);
            vertex(out, pose, x1, 0.0F, zBack1, u1, 1.0F, alpha, light, ny);
            vertex(out, pose, x1, yLift1, zFront1, u1, 0.0F, alpha, light, ny);
            vertex(out, pose, x0, yLift0, zFront0, u0, 0.0F, alpha, light, ny);
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, int alpha, int light, float ny) {
        out.vertex(pose.pose(), x, y, z)
                .color(255, 255, 255, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(pose.normal(), 0.0F, ny, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(DayNightSlash entity) {
        return entity.isSolar() ? TEXTURE_SUN : TEXTURE_MOON;
    }
}
