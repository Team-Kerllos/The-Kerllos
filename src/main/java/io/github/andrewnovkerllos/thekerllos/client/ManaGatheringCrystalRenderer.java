// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.ManaGatheringCrystalBlock;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * 聚魔水晶无底座方块实体渲染器：复用原版末地水晶的 ModelLayers.END_CRYSTAL 几何与双层旋转编排，
 * 省略底座，只渲染纯玻璃双层外框与内部暖金符文虚无/末影核心方块。
 */
public final class ManaGatheringCrystalRenderer
        implements BlockEntityRenderer<ManaGatheringCrystalBlock.CrystalEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(TheKerllos.MODID, "textures/entity/mana_gathering_crystal.png");
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(TEXTURE);
    private static final float SIN_45 = (float) Math.sin(Math.PI / 4.0D);

    private final ModelPart glass;
    private final ModelPart cube;

    public ManaGatheringCrystalRenderer(final BlockEntityRendererProvider.Context context) {
        final ModelPart root = context.bakeLayer(ModelLayers.END_CRYSTAL);
        this.glass = root.getChild("glass");
        this.cube = root.getChild("cube");
    }

    @Override
    public void render(final ManaGatheringCrystalBlock.CrystalEntity entity, final float partialTick,
                       final PoseStack poseStack, final MultiBufferSource bufferSource,
                       final int packedLight, final int packedOverlay) {
        final long gameTime = entity.getLevel() != null ? entity.getLevel().getGameTime() : 0L;
        final BlockPos pos = entity.getBlockPos();
        final float phase = Math.floorMod(pos.hashCode(), 360);
        final float time = (gameTime % 24000L) + partialTick + phase;
        final float spin = time * 3.0F;
        final float bob = Mth.sin(time * 0.2F) * 0.08F;

        final VertexConsumer consumer = bufferSource.getBuffer(RENDER_TYPE);
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D + bob, 0.5D);
        poseStack.scale(1.0F, 1.0F, 1.0F);

        // 外层纯玻璃盒
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(new Quaternionf().setAngleAxis((float) (Math.PI / 3.0D), SIN_45, 0.0F, SIN_45));
        this.glass.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY);

        // 内层错位旋转纯玻璃盒
        poseStack.scale(0.875F, 0.875F, 0.875F);
        poseStack.mulPose(new Quaternionf().setAngleAxis((float) (Math.PI / 3.0D), SIN_45, 0.0F, SIN_45));
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        this.glass.render(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY);

        // 最内层自发光符文核心（左上虚无蓝 / 右下末影青 + 暖金符文）
        poseStack.scale(0.875F, 0.875F, 0.875F);
        poseStack.mulPose(new Quaternionf().setAngleAxis((float) (Math.PI / 3.0D), SIN_45, 0.0F, SIN_45));
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        this.cube.render(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

        poseStack.popPose();
    }
}
