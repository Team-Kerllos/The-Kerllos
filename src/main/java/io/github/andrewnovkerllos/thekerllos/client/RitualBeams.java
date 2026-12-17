// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.client;

import io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity;
import io.github.andrewnovkerllos.thekerllos.demo.RitualCrafting;
import io.github.andrewnovkerllos.thekerllos.multiblock.SourceRitualArrayMultiblock;
import io.github.andrewnovkerllos.thekerllos.multiblock.VoidRitualArrayMultiblock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** 每条射线共用一条路径，每五刻重新检测碰撞，飞行中的粒子也跟随新路径。 */
public final class RitualBeams {
    private static final Map<DemoCraftingBlockEntity, Path[]> PATHS = new WeakHashMap<>();
    static SpriteSet sourceSprites;
    static SpriteSet voidSprites;

    private RitualBeams() {}

    /** 收到成品同步时向球面均匀发射，显式指定速度以免原版尘粒随机漂移。 */
    public static void burst(BlockPos pos, boolean source) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.particles().get() == ParticleStatus.MINIMAL
                || !pos.closerToCenterThan(mc.player.position(), 48)) return;
        var color = source ? new Vector3f(34 / 255F, 226 / 255F, 162 / 255F) : new Vector3f(0.28F, 0.32F, 0.94F);
        var dust = new DustParticleOptions(color, 1.45F);
        var center = Vec3.atBottomCenterOf(pos).add(0, 1.37, 0);
        int count = 64;
        for (int i = 0; i < count; i++) {
            double y = 1 - (2.0 * i + 1) / count;
            double horizontal = Math.sqrt(1 - y * y);
            double angle = i * 2.399963229728653;
            var spark = mc.particleEngine.createParticle(dust, center.x, center.y, center.z, 0, 0, 0);
            if (spark == null) continue;
            double speed = 0.16 + (i % 4) * 0.04;
            spark.setParticleSpeed(Math.cos(angle) * horizontal * speed, y * speed, Math.sin(angle) * horizontal * speed);
            spark.setColor(color.x(), color.y(), color.z());
            spark.setLifetime(10 + i % 6);
        }
    }

    public static void tick(Level level, BlockPos pos, boolean source) {
        var mc = Minecraft.getInstance();
        SpriteSet sprites = source ? sourceSprites : voidSprites;
        if (!(level instanceof ClientLevel client) || mc.player == null || sprites == null
                || mc.options.particles().get() == ParticleStatus.MINIMAL
                || !pos.closerToCenterThan(mc.player.position(), 48)
                || !(level.getBlockEntity(pos) instanceof DemoCraftingBlockEntity table)) return;
        Path[] paths = PATHS.computeIfAbsent(table, key -> {
            BlockPos[] outer = source ? SourceRitualArrayMultiblock.MAPPED_PEDESTAL_OFFSETS
                    : VoidRitualArrayMultiblock.PEDESTAL_OFFSETS;
            BlockPos[] corners = SourceRitualArrayMultiblock.CORNER_PEDESTAL_OFFSETS;
            Path[] result = new Path[outer.length + (source ? corners.length : 0)];
            Vec3 end = Vec3.atBottomCenterOf(pos).add(0, 1.37, 0);
            for (int i = 0; i < result.length; i++) {
                BlockPos offset = i < outer.length ? outer[i] : corners[i - outer.length];
                BlockPos pedestalPos = pos.offset(offset).immutable();
                result[i] = new Path(pedestalPos, Vec3.atBottomCenterOf(pedestalPos).add(0, 1.37, 0), end);
            }
            return result;
        });
        for (var path : paths) {
            if (!RitualCrafting.shouldEmitBeam(level, path.pedestalPos)) continue;
            if (level.getGameTime() >= path.nextCheck) path.update(level);
            var spark = new Spark(client, table, path, sprites);
            if (spark.ready()) mc.particleEngine.add(spark);
        }
    }

    private static final class Path {
        final BlockPos pedestalPos;
        final Vec3 start, end;
        double height;
        long nextCheck = Long.MIN_VALUE;

        Path(BlockPos pedestalPos, Vec3 start, Vec3 end) {
            this.pedestalPos = pedestalPos;
            this.start = start;
            this.end = end;
        }

        void update(Level level) {
            nextCheck = level.getGameTime() + 5;
            height = 0;
            if (clear(level, start, end)) return;
            for (height = 1; height <= 4; height++) {
                Vec3 last = start;
                int i = 1;
                for (; i <= 8; i++) {
                    Vec3 point = start.lerp(end, i / 8.0).add(0, lift(i / 8.0), 0);
                    if (!clear(level, last, point)) break;
                    last = point;
                }
                if (i > 8) return;
            }
            height = 4;
        }

        double lift(double t) {
            return 4 * height * t * (1 - t);
        }

        boolean clear(Level level, Vec3 from, Vec3 to) {
            return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    Minecraft.getInstance().player)).getType() == HitResult.Type.MISS;
        }
    }

    private static final class Spark extends TextureSheetParticle {
        private final DemoCraftingBlockEntity table;
        private final Path path;

        Spark(ClientLevel level, DemoCraftingBlockEntity table, Path path, SpriteSet sprites) {
            super(level, path.start.x, path.start.y, path.start.z);
            this.table = table;
            this.path = path;
            lifetime = 18;
            quadSize = 0.15F;
            try {
                pickSprite(sprites);
            } catch (RuntimeException unavailable) {
                // 资源重载期间图集可能尚未绑定，下一刻重试。
                return;
            }
            if (table.isSource()) setColor(0.4F, 1F, 0.8F);
            else setColor(0.7F, 0.75F, 1F);
        }

        boolean ready() {
            return sprite != null;
        }

        @Override
        public void tick() {
            if (table.isRemoved() || !table.isBusy() || ++age > lifetime) {
                remove();
                return;
            }
            xo = x;
            yo = y;
            zo = z;
            double t = (double) age / lifetime;
            x = path.start.x + (path.end.x - path.start.x) * t;
            y = path.start.y + (path.end.y - path.start.y) * t + path.lift(t);
            z = path.start.z + (path.end.z - path.start.z) * t;
            setPos(x, y, z);
        }

        @Override
        public int getLightColor(float partialTick) {
            return 0xF000F0;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
