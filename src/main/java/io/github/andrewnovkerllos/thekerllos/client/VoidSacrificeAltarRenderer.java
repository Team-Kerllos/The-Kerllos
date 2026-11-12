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
 * 献祭台上的悬浮物 + 粒子工坊「球壳 dna」粒子层。
 * 参数与 Particle Studio 导出脚本逐字一致：
 * 104 个 soul_fire_flame、RADIUS 1.1、LIFETIME 3s、EXPAND 0.2、RISE 0.3、SPIN 0.3 圈/s、
 * PULSE 0.06 / 2.4s、SPEED 1、无启动序列（常亮）。
 */
public class VoidSacrificeAltarRenderer implements BlockEntityRenderer<VoidSacrificeAltarBlockEntity> {
    /** 悬浮高度：台面 1.0 上方约 0.37 格。 */
    private static final double HOVER_Y = 1.37d;
    /** 物品每秒自转角度。 */
    private static final float SPIN_DEGREES_PER_TICK = 1.8f;
    /** 粒子基准位置相对物品再抬高多少格。 */
    private static final double PARTICLE_Y_OFFSET = 1.5d;

    // ---- 与导出脚本一致的粒子参数 ----
    private static final int COUNT = 104;
    /** 实际生成数量：从 104 个点里等间隔抽样，保持球壳分布不变。 */
    private static final int SPAWN_COUNT = 20;
    private static final double RADIUS = 1.1d;
    private static final double LIFETIME = 3.0d;
    private static final double EXPAND = 0.2d;
    private static final double RISE = 0.3d;
    private static final double SPIN_TURNS_PER_SECOND = 0.3d;
    private static final double PULSE = 0.06d;
    private static final double PULSE_PERIOD = 2.4d;
    private static final double SPEED = 1.0d;

    /** 脚本里的 SHAPE_L111_TLNL：104 个归一化点，按 x,y,z 排列。 */
    private static final float[] SHAPE = {
            0.7071f, -0.7071f, 0f, -0.6953f, -0.6934f, -0.1287f, 0.6603f, -0.6796f, 0.2531f,
            -0.6032f, -0.6659f, -0.369f, 0.526f, -0.6522f, 0.4726f, -0.4312f, -0.6385f, -0.5604f,
            0.322f, -0.6247f, 0.6295f, -0.202f, -0.611f, -0.6776f, 0.0753f, -0.5973f, 0.7031f,
            -0.0269f, -0.5835f, 0.3525f, 0f, -0.5698f, 0f, 0.1513f, -0.5561f, -0.3195f,
            -0.4139f, -0.5423f, 0.5733f, 0.5113f, -0.5286f, -0.4884f, -0.5917f, -0.5149f, 0.3872f,
            0.6522f, -0.5012f, -0.2731f, -0.6911f, -0.4874f, 0.1498f, 0.7068f, -0.4737f, -0.0216f,
            -0.6989f, -0.46f, -0.1074f, 0.6677f, -0.4462f, 0.2328f, -0.6142f, -0.4325f, -0.3504f,
            -0.2701f, -0.4188f, -0.2282f, 0f, -0.405f, 0f, 0.1705f, -0.3913f, 0.3097f,
            -0.2226f, -0.3776f, -0.6712f, 0.0967f, -0.3639f, 0.7005f, 0.0323f, -0.3501f, -0.7064f,
            -0.1603f, -0.3364f, 0.6887f, 0.283f, -0.3227f, -0.648f, -0.3962f, -0.3089f, 0.5857f,
            0.4962f, -0.2952f, -0.5038f, -0.5796f, -0.2815f, 0.4051f, 0.6436f, -0.2677f, -0.2929f,
            0.3431f, -0.254f, -0.0854f, 0f, -0.2403f, 0f, -0.3509f, -0.2265f, -0.043f,
            0.6745f, -0.2128f, 0.2123f, -0.6246f, -0.1991f, -0.3315f, 0.5538f, -0.1854f, 0.4397f,
            -0.4645f, -0.1716f, -0.5331f, 0.3598f, -0.1579f, 0.6087f, -0.243f, -0.1442f, -0.6641f,
            0.1181f, -0.1304f, 0.6972f, 0.0108f, -0.1167f, -0.707f, -0.1393f, -0.103f, 0.6933f,
            -0.1316f, -0.0892f, 0.3282f, 0f, -0.0755f, 0f, 0.2403f, -0.0618f, -0.2593f,
            -0.5669f, -0.0481f, 0.4226f, 0.6344f, -0.0343f, -0.3123f, -0.6806f, -0.0206f, 0.1917f,
            0.7041f, -0.0069f, -0.0646f, -0.7041f, 0.0069f, -0.0646f, 0.6806f, 0.0206f, 0.1917f,
            -0.6344f, 0.0343f, -0.3123f, 0.5669f, 0.0481f, 0.4226f, -0.4806f, 0.0618f, -0.5187f,
            -0.1891f, 0.0755f, -0.2987f, 0f, 0.0892f, 0f, 0.0696f, 0.103f, 0.3466f,
            -0.0108f, 0.1167f, -0.707f, -0.1181f, 0.1304f, 0.6972f, 0.243f, 0.1442f, -0.6641f,
            -0.3598f, 0.1579f, 0.6087f, 0.4645f, 0.1716f, -0.5331f, -0.5538f, 0.1854f, 0.4397f,
            0.6246f, 0.1991f, -0.3315f, -0.6745f, 0.2128f, 0.2123f, 0.7019f, 0.2265f, -0.0861f,
            0.3529f, 0.2403f, 0.0216f, 0f, 0.254f, 0f, -0.3218f, 0.2677f, -0.1464f,
            0.5796f, 0.2815f, 0.4051f, -0.4962f, 0.2952f, -0.5038f, 0.3962f, 0.3089f, 0.5857f,
            -0.283f, 0.3227f, -0.648f, 0.1603f, 0.3364f, 0.6887f, -0.0323f, 0.3501f, -0.7064f,
            -0.0967f, 0.3639f, 0.7005f, 0.2226f, 0.3776f, -0.6712f, -0.341f, 0.3913f, 0.6194f,
            -0.224f, 0.405f, 0.2735f, 0f, 0.4188f, 0f, 0.3071f, 0.4325f, -0.1752f,
            -0.6677f, 0.4462f, 0.2328f, 0.6989f, 0.46f, -0.1074f, -0.7068f, 0.4737f, -0.0216f,
            0.6911f, 0.4874f, 0.1498f, -0.6522f, 0.5012f, -0.2731f, 0.5917f, 0.5149f, 0.3872f,
            -0.5113f, 0.5286f, -0.4884f, 0.4139f, 0.5423f, 0.5733f, -0.3026f, 0.5561f, -0.6391f,
            -0.0906f, 0.5698f, -0.3417f, 0f, 0.5835f, 0f, -0.0377f, 0.5973f, 0.3515f,
            0.202f, 0.611f, -0.6776f, -0.322f, 0.6247f, 0.6295f, 0.4312f, 0.6385f, -0.5604f,
            -0.526f, 0.6522f, 0.4726f, 0.6032f, 0.6659f, -0.369f, -0.6603f, 0.6796f, 0.2531f,
            0.6953f, 0.6934f, -0.1287f, -0.7071f, 0.7071f, 0f
    };

    private final ItemRenderer itemRenderer;
    /** 上一次喷射粒子所在的游戏刻，保证每秒只喷 20 次（脚本是 tick 驱动，渲染是逐帧）。 */
    private long lastSpawnTick = Long.MIN_VALUE;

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

        if (altar.getLevel() != null && altar.getLevel().isClientSide) {
            final long gameTime = altar.getLevel().getGameTime();
            if (gameTime != lastSpawnTick) {
                lastSpawnTick = gameTime;
                spawnShell(altar, gameTime / 20.0d);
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

    /** 与脚本 layer0 完全一致的逐点计算：旋转、呼吸、沿 t 扩张并上升，再附带初速。 */
    private static void spawnShell(final VoidSacrificeAltarBlockEntity altar, final double time) {
        final double ox = altar.getBlockPos().getX() + 0.5d;
        final double oy = altar.getBlockPos().getY() + HOVER_Y + PARTICLE_Y_OFFSET;
        final double oz = altar.getBlockPos().getZ() + 0.5d;

        final double spinAngle = time * SPIN_TURNS_PER_SECOND * Math.PI * 2.0d;
        final double cosSpin = Math.cos(spinAngle);
        final double sinSpin = Math.sin(spinAngle);
        final double pulse = 1.0d + PULSE * Math.sin(time / PULSE_PERIOD * Math.PI * 2.0d);
        final double scale = RADIUS * pulse;

        for (int n = 0; n < SPAWN_COUNT; n++) {
            // 等间隔抽取原始 104 点：球壳形状与疏密比例保持不变，只是点变少。
            final int i = (int) ((long) n * COUNT / SPAWN_COUNT);
            final double t = i / (double) COUNT;
            final int o = i * 3;
            final double ux = SHAPE[o];
            final double uy = SHAPE[o + 1];
            final double uz = SHAPE[o + 2];

            final double k = scale * (1.0d + EXPAND * SPEED * LIFETIME * t);
            final double x = ux * k;
            final double z = uz * k;
            final double y = uy * k + RISE * SPEED * LIFETIME * t;
            final double rx = x * cosSpin - z * sinSpin;
            final double rz = x * sinSpin + z * cosSpin;

            final double vx = ux * scale * EXPAND * SPEED / 20.0d;
            final double vy = RISE * SPEED / 20.0d;
            final double vz = uz * scale * EXPAND * SPEED / 20.0d;

            altar.getLevel().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    ox + rx, oy + y, oz + rz, vx, vy, vz);
        }
    }
}
