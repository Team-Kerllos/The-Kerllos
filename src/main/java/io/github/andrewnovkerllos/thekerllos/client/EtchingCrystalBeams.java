// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.block.EtchingTableBlock.TableEntity;
import io.github.andrewnovkerllos.thekerllos.etching.EtchingCrystalLinkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 聚魔水晶 ↔ 蚀刻台中央光球的魔力色粒子连线。
 *
 * <p>颜色严格匹配蚀刻台当前存储的魔力属性（空台无色微光、本源翡翠绿、虚无深蓝、衍构绯红、
 * 第四态对已解锁玩家呈纯白流光，对未解锁玩家保持无色浅灰不泄密）；
 * 导入魔力时加速、刷新时短暂波动、确认蚀刻时同步汇聚，断开链接立即消退，并按距离控制满配密度。</p>
 */
public final class EtchingCrystalBeams {
    /** 空台无色微光 RGB。 */
    public static final int COLOR_EMPTY = 0xD6DFF0;
    /** 虚无魔力发光粒子主色（与南柱/光球辉光一致，避免纯暗藏蓝在暗处不可见）。 */
    public static final int COLOR_VOID_BEAM = 0x3A46F2;
    /** 未解锁第四态时的无色替代色（与 EtchingTableRenderer 一致）。 */
    public static final int COLOR_HIDDEN_FOURTH = 0xA5A5A5;

    static SpriteSet beamSprites;

    private EtchingCrystalBeams() {
    }

    /** 由 SourceAbsorptionParticles 在 RegisterParticleProvidersEvent 时绑定纯白发光精灵图集。 */
    public static void bindSprites(final SpriteSet sprites) {
        beamSprites = sprites;
    }

    /** 根据蚀刻台当前魔力状态与观察者第四态权限计算粒子连线 RGB 颜色。 */
    public static int resolveBeamColor(final TableEntity table, final boolean fourthKnown) {
        return EtchingCrystalLinkManager.resolveBeamColor(table, fourthKnown);
    }

    /** 客户端每刻驱动该蚀刻台名下全部已链接聚魔水晶的流光粒子。 */
    public static void tick(final Level level, final BlockPos tablePos, final TableEntity table) {
        final Minecraft mc = Minecraft.getInstance();
        if (!(level instanceof ClientLevel client) || mc.player == null || beamSprites == null
                || mc.options.particles().get() == ParticleStatus.MINIMAL) {
            return;
        }
        final List<BlockPos> crystals = table.getLinkedCrystalsSnapshot();
        if (crystals.isEmpty()) {
            return;
        }
        final double distSq = tablePos.distToCenterSqr(mc.player.position());
        if (distSq > 48.0D * 48.0D) {
            return;
        }
        final boolean boosting = table.isClientBeamBoosting(level.getGameTime());
        final int baseInterval;
        if (distSq > 32.0D * 32.0D) {
            baseInterval = boosting ? 5 : 12;
        } else if (distSq > 16.0D * 16.0D) {
            baseInterval = boosting ? 3 : 6;
        } else {
            baseInterval = boosting ? 1 : 3;
        }

        final long gameTime = level.getGameTime();
        final int rgb = resolveBeamColor(table, ClientFourthState.isKnown());
        final Vec3 orbCenter = orbCenterOf(tablePos);
        final int count = crystals.size();
        for (int i = 0; i < count; i++) {
            if (Math.floorMod(gameTime + i * 2L, baseInterval) != 0) {
                continue;
            }
            final BlockPos cPos = crystals.get(i);
            spawnBeamMote(client, table, cPos, orbCenter, rgb, boosting ? 13 : 22,
                    boosting ? 0.14F : 0.115F, 0.22D);
        }
    }

    /** 刷新棋盘或确认蚀刻时，从全部已链接聚魔水晶发出同步波动或汇聚爆发。 */
    public static void triggerPulse(final Level level, final BlockPos tablePos,
                                    final TableEntity table, final boolean converge) {
        final Minecraft mc = Minecraft.getInstance();
        if (!(level instanceof ClientLevel client) || mc.player == null || beamSprites == null
                || mc.options.particles().get() == ParticleStatus.MINIMAL
                || !tablePos.closerToCenterThan(mc.player.position(), 48.0D)) {
            return;
        }
        final List<BlockPos> crystals = table.getLinkedCrystalsSnapshot();
        if (crystals.isEmpty()) {
            return;
        }
        final int rgb = resolveBeamColor(table, ClientFourthState.isKnown());
        final int bright = FastColor.ARGB32.lerp(converge ? 0.45F : 0.25F, rgb | 0xFF000000, 0xFFFFFFFF) & 0xFFFFFF;
        final Vec3 orbCenter = orbCenterOf(tablePos);
        final int perCrystal = converge ? 4 : 2;
        for (final BlockPos cPos : crystals) {
            for (int k = 0; k < perCrystal; k++) {
                final double arc = converge ? (0.35D + k * 0.08D) : 0.28D;
                spawnBeamMote(client, table, cPos, orbCenter, k == 0 ? bright : rgb,
                        converge ? (10 + k * 2) : (15 + k * 3),
                        converge ? 0.16F : 0.13F, arc);
            }
        }
    }

    private static Vec3 orbCenterOf(final BlockPos tablePos) {
        return new Vec3(tablePos.getX() + 0.5D, tablePos.getY() + 6.5D / 16.0D, tablePos.getZ() + 0.5D);
    }

    private static void spawnBeamMote(final ClientLevel level, final TableEntity table,
                                      final BlockPos crystalPos, final Vec3 end,
                                      final int rgb, final int lifetime,
                                      final float size, final double arcLift) {
        final Vec3 start = new Vec3(
                crystalPos.getX() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.14D,
                crystalPos.getY() + 0.52D + (level.random.nextDouble() - 0.5D) * 0.14D,
                crystalPos.getZ() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.14D);
        final BeamMote mote = new BeamMote(level, table, crystalPos, start, end, rgb, lifetime, size, arcLift,
                beamSprites);
        if (mote.ready()) {
            Minecraft.getInstance().particleEngine.add(mote);
        }
    }

    private static final class BeamMote extends TextureSheetParticle {
        private final TableEntity table;
        private final BlockPos crystalPos;
        private final Vec3 start;
        private final Vec3 end;
        private final double arcLift;
        private final float baseSize;

        private BeamMote(final ClientLevel level, final TableEntity table, final BlockPos crystalPos,
                         final Vec3 start, final Vec3 end, final int rgb,
                         final int maxAge, final float size, final double arcLift,
                         @Nullable final SpriteSet sprites) {
            super(level, start.x, start.y, start.z);
            this.table = table;
            this.crystalPos = crystalPos;
            this.start = start;
            this.end = end;
            this.arcLift = arcLift;
            this.baseSize = size;
            this.lifetime = Math.max(6, maxAge);
            this.quadSize = size * 0.65F;
            this.hasPhysics = false;
            this.gravity = 0.0F;
            if (sprites != null) {
                try {
                    pickSprite(sprites);
                } catch (final RuntimeException ignored) {
                    return;
                }
            }
            final float r = ((rgb >> 16) & 0xFF) / 255.0F;
            final float g = ((rgb >> 8) & 0xFF) / 255.0F;
            final float b = (rgb & 0xFF) / 255.0F;
            setColor(r, g, b);
            setAlpha(0.88F);
        }

        boolean ready() {
            return sprite != null;
        }

        @Override
        public void tick() {
            if (table.isRemoved() || !table.hasLinkedCrystal(crystalPos) || ++age > lifetime) {
                remove();
                return;
            }
            xo = x;
            yo = y;
            zo = z;
            final double t = (double) age / lifetime;
            // 缓入缓出曲线向中央光球优雅汇聚
            final double ease = t * t * (3.0D - 2.0D * t);
            final double lift = 4.0D * arcLift * t * (1.0D - t);
            x = Mth.lerp(ease, start.x, end.x);
            y = Mth.lerp(ease, start.y, end.y) + lift;
            z = Mth.lerp(ease, start.z, end.z);
            setPos(x, y, z);
            // 头尾柔和淡入淡出，避免突兀闪现
            final float envelope = (float) Math.sin(Math.PI * t);
            quadSize = baseSize * (0.55F + 0.55F * envelope);
            setAlpha(0.35F + 0.60F * envelope);
        }

        @Override
        public int getLightColor(final float partialTick) {
            return 0xF000F0;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
