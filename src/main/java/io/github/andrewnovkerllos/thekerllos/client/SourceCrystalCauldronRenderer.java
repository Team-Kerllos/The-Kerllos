// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.andrewnovkerllos.thekerllos.block.entity.SourceCrystalCauldronBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;

/**
 * 本源镶晶炼药锅的内部流体：按原版炼药锅的三档液面高度画 12×12 顶面与四内壁，
 * 纹理取流体自身的 still 贴图并叠加流体 tint（与原版水锅的 content 面一致）。
 */
public class SourceCrystalCauldronRenderer implements BlockEntityRenderer<SourceCrystalCauldronBlockEntity> {
    public SourceCrystalCauldronRenderer(final BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(final SourceCrystalCauldronBlockEntity cauldron, final float partialTick,
                       final PoseStack poseStack, final MultiBufferSource buffers, final int packedLight,
                       final int packedOverlay) {
        final FluidStack fluid = cauldron.getFluid();
        if (fluid.isEmpty()) {
            return;
        }
        final float top = cauldron.fluidSurfaceY();
        if (top <= 0.0f) {
            return;
        }
        final IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
        final ResourceLocation stillTexture = extensions.getStillTexture(fluid);
        final TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(stillTexture);
        final int tint = extensions.getTintColor(fluid);
        final int alpha = (tint >>> 24) == 0 ? 255 : (tint >>> 24);
        final int red = (tint >> 16) & 0xFF;
        final int green = (tint >> 8) & 0xFF;
        final int blue = tint & 0xFF;

        final float min = SourceCrystalCauldronBlockEntity.INNER_MIN;
        final float max = SourceCrystalCauldronBlockEntity.INNER_MAX;
        final float floor = SourceCrystalCauldronBlockEntity.FLOOR;
        final float u0 = sprite.getU0();
        final float u1 = sprite.getU1();
        final float v0 = sprite.getV0();
        final float v1 = sprite.getV1();

        final VertexConsumer consumer = buffers.getBuffer(RenderType.translucent());
        final PoseStack.Pose pose = poseStack.last();

        // Top surface, facing up so it is lit like a normal block face.
        vertex(consumer, pose, min, top, min, u0, v0, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, min, top, max, u0, v1, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, max, top, max, u1, v1, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);
        vertex(consumer, pose, max, top, min, u1, v0, red, green, blue, alpha, packedLight, 0.0f, 1.0f, 0.0f);

        // Four inner walls between the cauldron floor and the surface.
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
}
