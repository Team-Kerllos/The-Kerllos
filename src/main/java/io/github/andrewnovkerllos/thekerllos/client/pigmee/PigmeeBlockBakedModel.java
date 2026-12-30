// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import io.github.andrewnovkerllos.thekerllos.pigmee.PigmeeFumoBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 方块烘焙模型包装器：静止时由区块网格渲染，旋转时隐藏静态网格交由 BER 流畅旋转。
 */
public final class PigmeeBlockBakedModel extends BakedModelWrapper<BakedModel> {
    public PigmeeBlockBakedModel(final BakedModel originalModel) {
        super(originalModel);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable final BlockState state, @Nullable final Direction side,
                                             @NotNull final RandomSource rand, @NotNull final ModelData extraData,
                                             @Nullable final RenderType renderType) {
        if (Boolean.TRUE.equals(extraData.get(PigmeeFumoBlockEntity.ANIMATED))) {
            return List.of();
        }
        return super.getQuads(state, side, rand, extraData, renderType);
    }
}
