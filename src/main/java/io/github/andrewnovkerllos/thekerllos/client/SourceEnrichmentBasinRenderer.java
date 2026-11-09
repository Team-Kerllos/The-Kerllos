// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the item resting on the basin shelf. The model's shelf occupies x 5..11, y 12..13,
 * z 1..2, so the item sits just above y = 13/16 on the side the block faces.
 */
public class SourceEnrichmentBasinRenderer implements BlockEntityRenderer<SourceEnrichmentBasinBlockEntity> {
    private static final float SHELF_TOP = 13.0f / 16.0f;
    private static final double SHELF_DEPTH = 1.5d / 16.0d;
    private static final double CENTER = 0.5d;
    /** Items render centred on the origin, so the origin sits half an item above the shelf. */
    private static final float ITEM_SCALE = 0.28f;

    private final ItemRenderer itemRenderer;

    public SourceEnrichmentBasinRenderer(final BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(final SourceEnrichmentBasinBlockEntity basin, final float partialTick,
                       final PoseStack poseStack, final MultiBufferSource buffers, final int packedLight,
                       final int packedOverlay) {
        final ItemStack stack = basin.getHeld();
        if (stack.isEmpty()) {
            return;
        }
        final Direction facing = basin.getBlockState().getValue(SourceEnrichmentBasinBlock.FACING);

        poseStack.pushPose();
        // Bottom of the item rests exactly on the shelf surface.
        poseStack.translate(CENTER, SHELF_TOP + ITEM_SCALE * 0.5d, CENTER);
        // Push the item towards the shelf side, then rotate it with the block.
        switch (facing) {
            case SOUTH -> poseStack.translate(0.0d, 0.0d, CENTER - SHELF_DEPTH);
            case EAST -> poseStack.translate(CENTER - SHELF_DEPTH, 0.0d, 0.0d);
            case WEST -> poseStack.translate(-(CENTER - SHELF_DEPTH), 0.0d, 0.0d);
            default -> poseStack.translate(0.0d, 0.0d, -(CENTER - SHELF_DEPTH));
        }
        // Blockstate "y" rotations and Axis.YP run in opposite directions, so the item has to be
        // turned by the negated angle; otherwise the +-90 cases end up 180 degrees off (mirrored).
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case EAST -> -90.0f;
            case SOUTH -> 180.0f;
            case WEST -> 90.0f;
            default -> 0.0f;
        }));
        poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, buffers, basin.getLevel(), 0);
        poseStack.popPose();
    }
}
