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
 * 画富集盆里的两样东西：置物台上的物品，以及池内的魔力流体。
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
        spawnAbsorptionIfGrew(basin);
    }

    /**
     * 液量变多时，从半径 1.0~1.5 格的随机高度位置喷 10 颗本源吸收粒子，
     * 它们会朝池心汇聚并在抵达后消失。每次增量只喷一轮。
     */
    private void spawnAbsorptionIfGrew(final SourceEnrichmentBasinBlockEntity basin) {
        if (basin.getLevel() == null || !basin.getLevel().isClientSide) {
            return;
        }
        final int amount = basin.getFluid().getAmount();
        final int last = basin.getClientLastFluidAmount();
        basin.setClientLastFluidAmount(amount);
        if (last < 0 || amount <= last) {
            return;
        }
        final double cx = basin.getBlockPos().getX() + 0.5d;
        final double cy = basin.getBlockPos().getY() + 0.95d;
        final double cz = basin.getBlockPos().getZ() + 0.5d;
        for (int i = 0; i < 10; i++) {
            final double angle = Math.random() * Math.PI * 2.0d;
            final double radius = 1.0d + Math.random() * 0.5d;
            final double px = cx + Math.cos(angle) * radius;
            final double pz = cz + Math.sin(angle) * radius;
            final double py = basin.getBlockPos().getY() + 0.35d + Math.random() * 0.55d;
            // 速度参数在这里当作目标点传下去（见 SourceAbsorptionParticles）。
            basin.getLevel().addParticle(TheKerllos.SOURCE_ABSORPTION.get(), px, py, pz, cx, cy, cz);
        }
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
        final TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(stillTexture);
        final int tint = extensions.getTintColor(fluid);
        final int alpha = (tint >>> 24) == 0 ? 255 : (tint >>> 24);

        final float min = SourceEnrichmentBasinBlockEntity.POOL_MIN;
        final float max = SourceEnrichmentBasinBlockEntity.POOL_MAX;
        final float floor = SourceEnrichmentBasinBlockEntity.POOL_FLOOR;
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

        // Top surface, facing up so it is lit like a normal block face.
        vertex(consumer, pose, min, top, min, u0, v0, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, min, top, max, u0, v1, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, max, top, max, u1, v1, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, max, top, min, u1, v0, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);

        // Four inner walls between the pool floor and the surface, visible from above when partly full.
        side(consumer, pose, min, floor, min, max, floor, min, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 0.0f, 0.0f, -1.0f);
        side(consumer, pose, max, floor, max, min, floor, max, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 0.0f, 0.0f, 1.0f);
        side(consumer, pose, max, floor, min, max, floor, max, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 1.0f, 0.0f, 0.0f);
        side(consumer, pose, min, floor, max, min, floor, min, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, -1.0f, 0.0f, 0.0f);
    }

    /** One vertical wall spanning floor..top between two horizontal points. */
    private static void side(final VertexConsumer consumer, final PoseStack.Pose pose,
                             final float x0, final float y0, final float z0,
                             final float x1, final float y1, final float z1,
                             final float top, final int red, final int green, final int blue,
                             final int alpha, final int packedLight,
                             final float u0, final float u1, final float v0, final float v1,
                             final float nx, final float ny, final float nz) {
        vertex(consumer, pose, x0, y0, z0, u0, v1, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x1, y1, z1, u1, v1, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x1, top, z1, u1, v0, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x0, top, z0, u0, v0, red, green, blue, alpha, packedLight, nx, ny, nz);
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
