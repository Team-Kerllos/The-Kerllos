// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.andrewnovkerllos.thekerllos.block.entity.VoidSacrificeAltarBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 献祭台上的悬浮物：贴在台面上方一小段距离，缓慢自转并轻微上下浮动；
 * 有物品时外面套一层由粒子组成的旋转球壳（粒子工坊 icosahedron 造型的等效分布）。
 */
public class VoidSacrificeAltarRenderer implements BlockEntityRenderer<VoidSacrificeAltarBlockEntity> {
    /** 悬浮高度：台面 1.0 上方约 0.37 格。 */
    private static final double HOVER_Y = 1.37d;
    /** 每秒自转角度。 */
    private static final float SPIN_DEGREES_PER_TICK = 1.8f;

    /** 球壳粒子总数与半径（格）。 */
    private static final int SHELL_POINTS = 264;
    private static final double SHELL_RADIUS = 0.52d;
    /** 每 tick 只喷出一小段，整圈约 22 tick 走完，避免 264 颗同时生成。 */
    private static final int SHELL_PER_TICK = 12;
    /** 球壳自转（圈/秒）与呼吸幅度/周期。 */
    private static final double SHELL_SPIN_TURNS_PER_SECOND = 0.25d;
    private static final double SHELL_PULSE = 0.06d;
    private static final double SHELL_PULSE_PERIOD = 2.4d;

    /** 斐波那契球面分布：均匀铺满球壳，等效 icosahedron 点云的观感。 */
    private static final double[][] SHELL = buildShell();

    private final ItemRenderer itemRenderer;

    public VoidSacrificeAltarRenderer(final BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    private static double[][] buildShell() {
        final double[][] points = new double[SHELL_POINTS][3];
        final double golden = Math.PI * (3.0d - Math.sqrt(5.0d));
        for (int i = 0; i < SHELL_POINTS; i++) {
            final double y = 1.0d - (i / (double) (SHELL_POINTS - 1)) * 2.0d;
            final double r = Math.sqrt(Math.max(0.0d, 1.0d - y * y));
            final double theta = golden * i;
            points[i][0] = Math.cos(theta) * r;
            points[i][1] = y;
            points[i][2] = Math.sin(theta) * r;
        }
        return points;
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

        if (altar.getLevel() != null && altar.getLevel().isClientSide) {
            spawnShell(altar, time / 20.0d);
        }

        poseStack.pushPose();
        poseStack.translate(0.5d, HOVER_Y + Mth.sin(time * 0.05f) * 0.04d, 0.5d);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * SPIN_DEGREES_PER_TICK % 360.0f));
        poseStack.scale(0.5f, 0.5f, 0.5f);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, buffers, altar.getLevel(), 0);
        poseStack.popPose();
    }

    /** 按时间轮转地喷出一小段球壳粒子：整体旋转 + 呼吸缩放 + 极轻上飘。 */
    private static void spawnShell(final VoidSacrificeAltarBlockEntity altar, final double seconds) {
        final double cx = altar.getBlockPos().getX() + 0.5d;
        final double cy = altar.getBlockPos().getY() + HOVER_Y;
        final double cz = altar.getBlockPos().getZ() + 0.5d;
        final double spin = seconds * SHELL_SPIN_TURNS_PER_SECOND * Math.PI * 2.0d;
        final double cos = Math.cos(spin);
        final double sin = Math.sin(spin);
        final double radius = SHELL_RADIUS
                * (1.0d + SHELL_PULSE * Math.sin(seconds / SHELL_PULSE_PERIOD * Math.PI * 2.0d));

        final int start = (int) ((seconds * 20.0d * SHELL_PER_TICK) % SHELL_POINTS);
        for (int i = 0; i < SHELL_PER_TICK; i++) {
            final double[] p = SHELL[(start + i) % SHELL_POINTS];
            final double x = p[0] * radius;
            final double y = p[1] * radius;
            final double z = p[2] * radius;
            final double rx = x * cos - z * sin;
            final double rz = x * sin + z * cos;
            altar.getLevel().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    cx + rx, cy + y, cz + rz, 0.0d, 0.002d, 0.0d);
        }
    }
}
