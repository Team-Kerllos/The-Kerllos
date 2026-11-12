// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 献祭台上的悬浮物：贴在台面上方一小段距离，缓慢自转并轻微上下浮动；
 * 有物品时在周围持续生成紫色粒子环绕。
 */
public class VoidSacrificeAltarRenderer implements BlockEntityRenderer<VoidSacrificeAltarBlockEntity> {
    /** 悬浮高度：台面 1.0 上方约 0.12 格。 */
    private static final double HOVER_Y = 1.37d;
    /** 每秒自转角度。 */
    private static final float SPIN_DEGREES_PER_TICK = 1.8f;
    /** 环绕粒子的数量与半径。 */
    private static final int ORBIT_PARTICLES = 2;
    private static final double ORBIT_RADIUS = 0.38d;

    private final ItemRenderer itemRenderer;
    private final RandomSource random = RandomSource.create();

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
        final float time = (altar.getLevel() == null ? 0.0f : altar.getLevel().getGameTime()) + partialTick;

        // 环绕的紫色粒子（只画在客户端，服务端不参与）。
        if (altar.getLevel() != null && altar.getLevel().isClientSide) {
            for (int i = 0; i < ORBIT_PARTICLES; i++) {
                final double angle = time * 0.15d + i * (Math.PI * 2.0d / ORBIT_PARTICLES);
                final double px = altar.getBlockPos().getX() + 0.5d + Math.cos(angle) * ORBIT_RADIUS;
                final double pz = altar.getBlockPos().getZ() + 0.5d + Math.sin(angle) * ORBIT_RADIUS;
                final double py = altar.getBlockPos().getY() + HOVER_Y + Mth.sin(time * 0.1f + i) * 0.05d;
                altar.getLevel().addParticle(ParticleTypes.PORTAL, px, py, pz,
                        random.nextGaussian() * 0.01d, random.nextGaussian() * 0.01d,
                        random.nextGaussian() * 0.01d);
            }
        }

        poseStack.pushPose();
        poseStack.translate(0.5d, HOVER_Y + Mth.sin(time * 0.05f) * 0.04d, 0.5d);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * SPIN_DEGREES_PER_TICK % 360.0f));
        poseStack.scale(0.5f, 0.5f, 0.5f);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, buffers, altar.getLevel(), 0);
        poseStack.popPose();
    }
}
