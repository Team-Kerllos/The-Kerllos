// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllosConfig;
import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.client.model.BakedModelWrapper;

/**
 * 物品烘焙模型包装器：当佩戴于头部且开启头顶猪咪旋转（猪蜻蜓）时，每刻匀速旋转 6 度。
 */
public class SpinningPigmeeBakedModel extends BakedModelWrapper<BakedModel> {
    public SpinningPigmeeBakedModel(final BakedModel originalModel) {
        super(originalModel);
    }

    @Override
    public BakedModel applyTransform(final ItemDisplayContext transformType, final PoseStack poseStack,
                                     final boolean applyLeftHandTransform) {
        this.originalModel.applyTransform(transformType, poseStack, applyLeftHandTransform);
        if (transformType == ItemDisplayContext.HEAD && TheKerllosConfig.headPigmeeSpin()) {
            final Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                final float partialTick = mc.getFrameTime();
                final float angle = ((mc.level.getGameTime() % 60L) + partialTick)
                        * PigmeeFumoBlockEntity.SPIN_DEGREES_PER_TICK;
                poseStack.mulPose(Axis.YP.rotationDegrees(angle));
            }
        }
        return this;
    }
}
