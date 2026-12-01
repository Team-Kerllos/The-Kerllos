// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidManaTankBlockEntity;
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
 * 画面虚无魔力储罐里的液体：8x8 内腔，液面按 0..1000 mB 线性映射到
 * y = 2/16 .. 11.9/16，画顶面 + 四内壁。
 */
public class VoidManaTankRenderer implements BlockEntityRenderer<VoidManaTankBlockEntity> {
    public VoidManaTankRenderer(final BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(final VoidManaTankBlockEntity tank, final float partialTick,
                       final PoseStack poseStack, final MultiBufferSource buffers, final int packedLight,
                       final int packedOverlay) {
        final FluidStack fluid = tank.getFluid();
        if (fluid.isEmpty()) {
            return;
        }
        final IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid.getFluid());
        final ResourceLocation still = extensions.getStillTexture(fluid);
        if (still == null) {
            return;
        }
        final TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(still);
        if (sprite == null) {
            return;
        }
        final int tint = extensions.getTintColor(fluid);
        final int alpha = (tint >>> 24) == 0 ? 255 : (tint >>> 24);
        final int red = (tint >> 16) & 0xFF;
        final int green = (tint >> 8) & 0xFF;
        final int blue = tint & 0xFF;

        final float eps = 0.002f;
        final float min = VoidManaTankBlockEntity.INNER_MIN + eps;
        final float max = VoidManaTankBlockEntity.INNER_MAX - eps;
        final float bottom = VoidManaTankBlockEntity.BOTTOM;
        final float top = tank.fluidSurfaceY();
        final float u0 = sprite.getU0();
        final float u1 = sprite.getU1();
        final float v0 = sprite.getV0();
        final float v1 = sprite.getV1();

        final VertexConsumer consumer = buffers.getBuffer(RenderType.translucent());
        final PoseStack.Pose pose = poseStack.last();

        // 顶面同样正反各画一遍，俯视和从下方看都不会缺面，背面法线取反。
        vertex(consumer, pose, min, top, min, u0, v0, red, green, blue, alpha, packedLight, 0, 1, 0);
        vertex(consumer, pose, min, top, max, u0, v1, red, green, blue, alpha, packedLight, 0, 1, 0);
        vertex(consumer, pose, max, top, max, u1, v1, red, green, blue, alpha, packedLight, 0, 1, 0);
        vertex(consumer, pose, max, top, min, u1, v0, red, green, blue, alpha, packedLight, 0, 1, 0);

        vertex(consumer, pose, max, top, min, u1, v0, red, green, blue, alpha, packedLight, 0, -1, 0);
        vertex(consumer, pose, max, top, max, u1, v1, red, green, blue, alpha, packedLight, 0, -1, 0);
        vertex(consumer, pose, min, top, max, u0, v1, red, green, blue, alpha, packedLight, 0, -1, 0);
        vertex(consumer, pose, min, top, min, u0, v0, red, green, blue, alpha, packedLight, 0, -1, 0);

        side(consumer, pose, min, bottom, min, max, bottom, min, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 0, 0, -1);
        side(consumer, pose, max, bottom, max, min, bottom, max, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 0, 0, 1);
        side(consumer, pose, max, bottom, min, max, bottom, max, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, 1, 0, 0);
        side(consumer, pose, min, bottom, max, min, bottom, min, top, red, green, blue, alpha,
                packedLight, u0, u1, v0, v1, -1, 0, 0);
    }

    private static void side(final VertexConsumer consumer, final PoseStack.Pose pose,
                             final float x0, final float y0, final float z0,
                             final float x1, final float y1, final float z1,
                             final float top, final int red, final int green, final int blue,
                             final int alpha, final int packedLight,
                             final float u0, final float u1, final float v0, final float v1,
                             final float nx, final float ny, final float nz) {
        // 正反两遍：储罐的液体从玻璃外能看到，也可能从上方俯视看到内壁，
        // 单靠一种绕序会因为背面剔除而在某一侧整面消失。
        vertex(consumer, pose, x0, y0, z0, u0, v1, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x1, y1, z1, u1, v1, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x1, top, z1, u1, v0, red, green, blue, alpha, packedLight, nx, ny, nz);
        vertex(consumer, pose, x0, top, z0, u0, v0, red, green, blue, alpha, packedLight, nx, ny, nz);

        vertex(consumer, pose, x0, top, z0, u0, v0, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
        vertex(consumer, pose, x1, top, z1, u1, v0, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
        vertex(consumer, pose, x1, y1, z1, u1, v1, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
        vertex(consumer, pose, x0, y0, z0, u0, v1, red, green, blue, alpha, packedLight, -nx, -ny, -nz);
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
