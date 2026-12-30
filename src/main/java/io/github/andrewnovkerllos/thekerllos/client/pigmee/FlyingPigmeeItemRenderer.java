// SPDX-License-Identifier: LGPL-3.0-only
// Adapted from Pigmee Craft (GNU LGPL 3.0, AE2-Lightning-Tech-Reborn/Pigmee-Craft).
package io.github.andrewnovkerllos.thekerllos.client.pigmee;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

/**
 * 飞天猪咪物品自定义渲染器（用于物品栏、手持、掉落物及头顶穿戴时的动态翅膀绘制）。
 */
public final class FlyingPigmeeItemRenderer extends BlockEntityWithoutLevelRenderer {
    private FlyingPigmeeItemRenderer(final BlockEntityRenderDispatcher dispatcher, final EntityModelSet modelSet) {
        super(dispatcher, modelSet);
    }

    public static void initializeClient(final Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private FlyingPigmeeItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    final Minecraft mc = Minecraft.getInstance();
                    this.renderer = new FlyingPigmeeItemRenderer(
                            mc.getBlockEntityRenderDispatcher(),
                            mc.getEntityModels());
                }
                return this.renderer;
            }
        });
    }

    @Override
    public void renderByItem(final ItemStack stack, final ItemDisplayContext displayContext,
                             final PoseStack poseStack, final MultiBufferSource bufferSource,
                             final int packedLight, final int packedOverlay) {
        FlyingPigmeeRendererHelper.renderItem(displayContext, poseStack, bufferSource, packedLight, packedOverlay);
    }
}
