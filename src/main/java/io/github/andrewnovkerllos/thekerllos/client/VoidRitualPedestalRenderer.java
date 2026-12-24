// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidRitualPedestalBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 虚无仪式基座上的悬浮物品渲染：与虚无献祭台一致的轻柔起伏与自转效果。
 */
public class VoidRitualPedestalRenderer implements BlockEntityRenderer<VoidRitualPedestalBlockEntity> {
    /** 悬浮高度：台面 1.0 上方约 0.37 格。 */
    private static final double HOVER_Y = 1.37d;
    /** 物品每刻自转角度。 */
    private static final float SPIN_DEGREES_PER_TICK = 1.8f;

    private final ItemRenderer itemRenderer;

    public VoidRitualPedestalRenderer(final BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(final VoidRitualPedestalBlockEntity pedestal, final float partialTick,
                       final PoseStack poseStack, final MultiBufferSource buffers, final int packedLight,
                       final int packedOverlay) {
        renderStack(pedestal, pedestal.getHeld(), partialTick, poseStack, buffers, packedLight, packedOverlay);
    }

    public static BlockEntityRenderer<DemoCraftingBlockEntity> table(BlockEntityRendererProvider.Context context) {
        var renderer = new VoidRitualPedestalRenderer(context);
        return (table, partial, pose, buffers, light, overlay) ->
                renderer.renderStack(table, table.getResult(), partial, pose, buffers, light, overlay);
    }

    private void renderStack(BlockEntity pedestal, ItemStack stack, float partialTick, PoseStack poseStack,
                             MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (stack.isEmpty()) {
            return;
        }
        final float time = (pedestal.getLevel() == null
                ? 0.0f : (float) (pedestal.getLevel().getGameTime() % 72000L)) + partialTick;

        poseStack.pushPose();
        float lift = pedestal instanceof VoidRitualPedestalBlockEntity stand
                ? Mth.sin(stand.finishPhase(partialTick) * Mth.PI) * 0.32F : 0;
        poseStack.translate(0.5d, HOVER_Y + lift + Mth.sin(time * 0.05f) * 0.04d, 0.5d);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * SPIN_DEGREES_PER_TICK % 360.0f));
        poseStack.scale(0.5f, 0.5f, 0.5f);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, buffers, pedestal.getLevel(), 0);
        poseStack.popPose();
    }
}
