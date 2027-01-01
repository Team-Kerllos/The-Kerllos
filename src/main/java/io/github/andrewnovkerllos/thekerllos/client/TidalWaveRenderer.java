// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.entity.TidalWave;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class TidalWaveRenderer extends EntityRenderer<TidalWave> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(TheKerllos.MODID, "textures/entity/tidal_wave.png");
    // 从浪底沿弯曲的水面到向前翻卷的白沫。
    private static final float[] DEPTH = {-1.45F, -0.7F, -0.36F, -0.28F, 0.08F, 0.71F, 1.05F};
    private static final float[] HEIGHT = {0, 0.13F, 0.37F, 0.66F, 0.92F, 1, 0.84F};

    public TidalWaveRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(TidalWave wave, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = wave.tickCount + partial;
        float height = TidalWave.heightAt(age);
        if (height <= 0) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-wave.getYRot()));
        pose.scale(wave.extent() / TidalWave.HALF_WIDTH * TidalWave.VISUAL_SCALE, TidalWave.VISUAL_SCALE, 1F);
        var out = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        for (int i = 0; i < 24; i++) {
            for (int row = 0; row < HEIGHT.length - 1; row++) {
                point(out, pose.last(), i, row, age, height, light);
                point(out, pose.last(), i + 1, row, age, height, light);
                point(out, pose.last(), i + 1, row + 1, age, height, light);
                point(out, pose.last(), i, row + 1, age, height, light);
            }
        }
        pose.popPose();
    }

    private static void point(VertexConsumer out, PoseStack.Pose pose, int column, int row,
                              float age, float height, int light) {
        float u = column / 24F;
        float side = 2 * u - 1;
        float ripple = Mth.sin(column * 1.2F - age * 0.65F);
        float y = height * HEIGHT[row] * (1 - 0.12F * side * side + 0.04F * Math.abs(side) * (ripple - 1));
        float z = DEPTH[row] - side * side * 0.35F + ripple * 0.06F;
        out.vertex(pose.pose(), side * TidalWave.HALF_WIDTH, y, z).color(255, 255, 255, 255)
                .uv(u, 1 - row / 6F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), 0, 0.6F, 0.8F).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(TidalWave entity) {
        return TEXTURE;
    }
}
