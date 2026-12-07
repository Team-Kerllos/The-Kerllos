// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 献祭台上的悬浮物品渲染（虚无汇聚粒子由 {@link VoidSacrificeAltarBlockEntity#clientTick} 生成，
 * 避免在光影阴影 Pass 或预览世界中重复生成粒子）。
 */
public class VoidSacrificeAltarRenderer implements BlockEntityRenderer<VoidSacrificeAltarBlockEntity> {
    /** 悬浮高度：台面 1.0 上方约 0.37 格。 */
    private static final double HOVER_Y = 1.37d;
    /** 物品每刻自转角度。 */
    private static final float SPIN_DEGREES_PER_TICK = 1.8f;

    private final ItemRenderer itemRenderer;

    public VoidSacrificeAltarRenderer(final BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(final VoidSacrificeAltarBlockEntity altar, final float partialTick,
                       final PoseStack poseStack, final MultiBufferSource buffers, final int packedLight,
                       final int packedOverlay) {
        final ItemStack stack = altar.getHeld();
        if (stack.isEmpty()) {
            return;
        }
        final float time = (altar.getLevel() == null
                ? 0.0f : (float) (altar.getLevel().getGameTime() % 72000L)) + partialTick;

        poseStack.pushPose();
        poseStack.translate(0.5d, HOVER_Y + Mth.sin(time * 0.05f) * 0.04d, 0.5d);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * SPIN_DEGREES_PER_TICK % 360.0f));
        poseStack.scale(0.5f, 0.5f, 0.5f);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, buffers, altar.getLevel(), 0);
        poseStack.popPose();
    }
}
