// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AltarSacrificeEvents;
import io.github.andrewnovkerllos.thekerllos.entity.VoidManaBurstEntity;
import io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/**
 * 虚无献祭台：台面上悬浮一件献祭物（当前第一条件需要「虚无反应核心」）。
 */
public class VoidSacrificeAltarBlockEntity extends BlockEntity {
    private static final String TAG_HELD = "Held";
    private static final String TAG_TARGET = "TargetTank";
    private static final double HOVER_Y = VoidManaBurstEntity.LAUNCH_Y_OFFSET;
    /** 虚无汇聚粒子生成节拍（每 4 刻生成一轮，整体节奏舒缓）。 */
    private static final long PARTICLE_INTERVAL_TICKS = 4L;
    private static final int PARTICLE_SPAWN_COUNT = 2;
    private static final double SPREAD_XZ = 0.55d;
    private static final double SPREAD_Y = 0.35d;
    private static final double MIN_SPAWN_RADIUS = 0.40d;
    /** 点对点线型轨迹粒子节拍与间距。 */
    private static final long TRAJECTORY_INTERVAL_TICKS = 3L;
    private static final double TRAJECTORY_STEP = 0.45d;
    private static final double TRAJECTORY_GLIDE = 0.42d;
    /** 服务端自动维护锁定储罐的节拍（每 10 刻校验一次）。 */
    private static final long TARGET_REFRESH_INTERVAL_TICKS = 10L;

    private ItemStack held = ItemStack.EMPTY;
    /** 当前锁定的储罐；装满或失效后由献祭逻辑重新随机挑选。 */
    private BlockPos targetTank;

    public VoidSacrificeAltarBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.VOID_SACRIFICE_ALTAR_BE.get(), pos, state);
    }

    /**
     * 服务端定期同步献祭台锁定的目标储罐：放入核心且 9×9 范围内有可用储罐时自动建立连接并同步给客户端显示线型轨迹；
     * 取走核心或储罐满/失效时自动切换或断开。
     */
    public static void serverTick(final Level level, final BlockPos pos, final BlockState state,
                                  final VoidSacrificeAltarBlockEntity altar) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        final long phase = Math.floorMod(pos.hashCode(), TARGET_REFRESH_INTERVAL_TICKS);
        if (Math.floorMod(serverLevel.getGameTime() + phase, TARGET_REFRESH_INTERVAL_TICKS) != 0L) {
            return;
        }
        if (!altar.hasCore()) {
            if (altar.targetTank != null) {
                altar.setTargetTank(null);
            }
            return;
        }
        AltarSacrificeEvents.resolveTarget(serverLevel, pos, altar);
    }

    /**
     * 客户端定期在悬浮献祭物周围生成缓慢汇聚的虚无吸收粒子，并在锁定储罐时沿点对点直线路径
     * 持续渲染线型轨迹粒子（复用献祭台自身 {@code thekerllos:void_absorption} 粒子）。
     */
    public static void clientTick(final Level level, final BlockPos pos, final BlockState state,
                                  final VoidSacrificeAltarBlockEntity altar) {
        if (!level.isClientSide || altar.held.isEmpty()) {
            return;
        }
        final long gameTime = level.getGameTime();
        final long ambientPhase = Math.floorMod(pos.hashCode(), PARTICLE_INTERVAL_TICKS);
        if (Math.floorMod(gameTime + ambientPhase, PARTICLE_INTERVAL_TICKS) == 0L) {
            spawnAmbientParticles(level, pos);
        }
        if (altar.hasCore() && altar.targetTank != null) {
            final long trackPhase = Math.floorMod(pos.hashCode(), TRAJECTORY_INTERVAL_TICKS);
            if (Math.floorMod(gameTime + trackPhase, TRAJECTORY_INTERVAL_TICKS) == 0L) {
                spawnLinearTrajectory(level, pos, altar.targetTank, gameTime);
            }
        }
    }

    private static void spawnAmbientParticles(final Level level, final BlockPos pos) {
        final double ox = pos.getX() + 0.5d;
        final double oy = pos.getY() + HOVER_Y;
        final double oz = pos.getZ() + 0.5d;
        final VoidAbsorptionOptions options = new VoidAbsorptionOptions(ox, oy, oz);
        final RandomSource random = level.random;

        for (int i = 0; i < PARTICLE_SPAWN_COUNT; i++) {
            double dx = random.nextGaussian() * SPREAD_XZ;
            double dy = random.nextGaussian() * SPREAD_Y;
            double dz = random.nextGaussian() * SPREAD_XZ;
            final double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < MIN_SPAWN_RADIUS) {
                final double scale = dist > 1.0E-4d ? MIN_SPAWN_RADIUS / dist : 1.0d;
                if (dist <= 1.0E-4d) {
                    dx = MIN_SPAWN_RADIUS;
                    dy = 0.0d;
                    dz = 0.0d;
                } else {
                    dx *= scale;
                    dy *= scale;
                    dz *= scale;
                }
            }
            level.addParticle(options, ox + dx, oy + dy, oz + dz, 0.0d, 0.0d, 0.0d);
        }
    }

    /** 沿献祭台核心到锁定储罐中心的点对点直线生成流动的线型轨迹粒子（遇阻截断在碰撞面）。 */
    private static void spawnLinearTrajectory(final Level level, final BlockPos altarPos,
                                              final BlockPos targetPos, final long gameTime) {
        if (Math.abs(targetPos.getX() - altarPos.getX()) > AltarSacrificeEvents.TANK_SEARCH_RADIUS
                || Math.abs(targetPos.getY() - altarPos.getY()) > AltarSacrificeEvents.TANK_SEARCH_RADIUS
                || Math.abs(targetPos.getZ() - altarPos.getZ()) > AltarSacrificeEvents.TANK_SEARCH_RADIUS) {
            return;
        }
        final Vec3 origin = VoidManaBurstEntity.launchOrigin(altarPos);
        final Vec3 target = VoidManaBurstEntity.tankTarget(targetPos);
        final Vec3 end = VoidManaBurstEntity.traceVisualEnd(level, origin, target, altarPos);
        final double length = origin.distanceTo(end);
        if (!Double.isFinite(length) || length < 0.16d) {
            return;
        }
        final Vec3 dir = end.subtract(origin).scale(1.0d / length);
        final double phaseOffset = (Math.floorMod(gameTime, 12L) / 12.0d) * TRAJECTORY_STEP;

        for (double d = phaseOffset; d < length - 0.14d; d += TRAJECTORY_STEP) {
            final double remaining = length - d;
            final double travel = Math.min(TRAJECTORY_GLIDE, remaining);
            if (travel < 0.14d) {
                break;
            }
            final double px = origin.x + dir.x * d;
            final double py = origin.y + dir.y * d;
            final double pz = origin.z + dir.z * d;
            final VoidAbsorptionOptions stepTarget = new VoidAbsorptionOptions(
                    px + dir.x * travel, py + dir.y * travel, pz + dir.z * travel);
            level.addParticle(stepTarget, px, py, pz, 0.0d, 0.0d, 0.0d);
        }
    }

    public BlockPos getTargetTank() {
        return targetTank;
    }

    public void setTargetTank(final BlockPos pos) {
        final BlockPos normalized = pos == null ? null : pos.immutable();
        if (Objects.equals(this.targetTank, normalized)) {
            return;
        }
        this.targetTank = normalized;
        setChanged();
        syncToClients();
    }

    public ItemStack getHeld() {
        return held;
    }

    public void setHeld(final ItemStack stack) {
        this.held = stack;
        if (!hasCore()) {
            this.targetTank = null;
        }
        setChanged();
        syncToClients();
    }

    private void syncToClients() {
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            final ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this);
            final double cx = worldPosition.getX() + 0.5d;
            final double cy = worldPosition.getY() + 0.5d;
            final double cz = worldPosition.getZ() + 0.5d;
            for (final ServerPlayer player : serverLevel.players()) {
                if (player.distanceToSqr(cx, cy, cz) <= 64.0d * 64.0d) {
                    player.connection.send(packet);
                }
            }
        }
    }

    public boolean hasCore() {
        return held.is(TheKerllos.VOID_REACTION_CORE.get());
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_HELD, held.save(new CompoundTag()));
        if (targetTank != null) {
            tag.putLong(TAG_TARGET, targetTank.asLong());
        }
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        held = tag.contains(TAG_HELD, Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound(TAG_HELD)) : ItemStack.EMPTY;
        targetTank = tag.contains(TAG_TARGET, Tag.TAG_LONG) ? BlockPos.of(tag.getLong(TAG_TARGET)) : null;
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
        // 始终写入，空台面与断开锁定也能准确同步给客户端。
        tag.put(TAG_HELD, held.save(new CompoundTag()));
        if (targetTank != null) {
            tag.putLong(TAG_TARGET, targetTank.asLong());
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(final CompoundTag tag) {
        load(tag);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(final Connection connection, final ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() != null) {
            load(packet.getTag());
        }
    }
}
