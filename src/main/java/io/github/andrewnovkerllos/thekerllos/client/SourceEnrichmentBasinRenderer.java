// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.SourceEnrichmentBasinBlock;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceEnrichmentBasinBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;

/**
 * 画富集池里的两样东西：置物台上的物品，以及池内的魔力流体。
 * 流体按 0..{@value SourceEnrichmentBasinBlockEntity#CAPACITY} mB 线性映射到池深 12/16..15.5/16。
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
        renderFluid(basin, poseStack, buffers, packedLight);
        renderShelfItem(basin, poseStack, buffers, packedLight, packedOverlay);
    }

    /** Draws the fluid as a cuboid filling the 8x8 pool up to the mapped surface height. */
    private void renderFluid(final SourceEnrichmentBasinBlockEntity basin, final PoseStack poseStack,
                             final MultiBufferSource buffers, final int packedLight) {
        final FluidStack fluid = basin.getFluid();
        if (fluid.isEmpty()) {
            return;
        }
        final IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
        final ResourceLocation stillTexture = extensions.getStillTexture(fluid);
        if (stillTexture == null) {
            return;
        }
        final TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(stillTexture);
        if (sprite == null) {
            return;
        }
        final int tint = extensions.getTintColor(fluid);
        final int alpha = (tint >>> 24) == 0 ? 255 : (tint >>> 24);

        final float min = SourceEnrichmentBasinBlockEntity.POOL_MIN;
        final float max = SourceEnrichmentBasinBlockEntity.POOL_MAX;
        final float top = basin.fluidSurfaceY();
        final float u0 = sprite.getU0();
        final float u1 = sprite.getU1();
        final float v0 = sprite.getV0();
        final float v1 = sprite.getV1();
        final int red = (tint >> 16) & 0xFF;
        final int green = (tint >> 8) & 0xFF;
        final int blue = tint & 0xFF;

        final VertexConsumer consumer = buffers.getBuffer(RenderType.translucent());
        final PoseStack.Pose pose = poseStack.last();

        // Top surface only (inner side walls would be coplanar with the opaque basin rim and z-fight).
        vertex(consumer, pose, min, top, min, u0, v0, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, min, top, max, u0, v1, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, max, top, max, u1, v1, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, max, top, min, u1, v0, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
    }

    private static void vertex(final VertexConsumer consumer, final PoseStack.Pose pose,
                               final float x, final float y, final float z,
                               final float u, final float v,
                               final int red, final int green, final int blue, final int alpha,
                               final int packedLight, final float nx, final float ny, final float nz) {
        consumer.vertex(pose.pose(), x, y, z)
                .color(red, green, blue, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(pose.normal(), nx, ny, nz)
                .endVertex();
    }

    /** The item resting on the shelf, rotated with the block's facing. */
    private void renderShelfItem(final SourceEnrichmentBasinBlockEntity basin, final PoseStack poseStack,
                                 final MultiBufferSource buffers, final int packedLight, final int packedOverlay) {
        final ItemStack stack = basin.getHeld();
        if (stack.isEmpty()) {
            return;
        }
        final Direction facing = basin.getBlockState().hasProperty(SourceEnrichmentBasinBlock.FACING)
                ? basin.getBlockState().getValue(SourceEnrichmentBasinBlock.FACING)
                : Direction.NORTH;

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
