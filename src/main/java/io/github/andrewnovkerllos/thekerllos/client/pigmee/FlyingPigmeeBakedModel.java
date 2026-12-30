// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import net.minecraft.client.resources.model.BakedModel;

/**
 * 飞天猪咪物品模型包装器：继承头顶旋转并交由自定义 BEWLR 绘制动态翅膀。
 */
final class FlyingPigmeeBakedModel extends SpinningPigmeeBakedModel {
    FlyingPigmeeBakedModel(final BakedModel originalModel) {
        super(originalModel);
    }

    @Override
    public boolean isCustomRenderer() {
        return true;
    }
}
