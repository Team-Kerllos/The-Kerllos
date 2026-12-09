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
    /** 锁定储罐时在储罐盖子正上方生成随机飞行粒子的范围。 */
    private static final double TANK_ABOVE_SPREAD_XZ = 0.42d;
    private static final double TANK_ABOVE_MIN_Y = 0.24d;
    private static final double TANK_ABOVE_MAX_Y = 0.85d;
    /** 服务端自动维护锁定储罐的节拍（每 10 刻校验一次）。 */
    private static final long TARGET_REFRESH_INTERVAL_TICKS = 10L;

    private ItemStack held = ItemStack.EMPTY;
    /** 当前锁定的储罐；装满或失效后由献祭逻辑重新随机挑选。 */
    private BlockPos targetTank;
    /** 仅客户端用于检测多方块成型状态边沿跳变（不入 NBT）。 */
    private boolean clientCircleWasFormed;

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
     * 客户端定期生成随机飞行汇聚粒子：
     * <ul>
     *   <li>未判定到可用储罐时，在献祭台悬浮物品周围生成；</li>
     *   <li>判定到 9×9 范围内存在锁定储罐时，随机飞行粒子仅在储罐盖子上方生成，
     *       献祭台周围及献祭台与储罐中间不再生成平时粒子（仅献祭传输脉冲飞行时呈现线性轨迹）。</li>
     * </ul>
     */
    public static void clientTick(final Level level, final BlockPos pos, final BlockState state,
                                  final VoidSacrificeAltarBlockEntity altar) {
        if (!level.isClientSide) {
            return;
        }
        // 多方块「虚无献祭法阵」成型激活 Lodestone 顶部旋涡粒子（不依赖台面是否放置献祭物，破坏即停）。
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            io.github.andrewnovkerllos.thekerllos.client.VoidSacrificeCircleClientEffects.tick(level, pos, altar);
        }
        if (altar.held.isEmpty()) {
            return;
        }
        final long gameTime = level.getGameTime();
        final long ambientPhase = Math.floorMod(pos.hashCode(), PARTICLE_INTERVAL_TICKS);
        if (Math.floorMod(gameTime + ambientPhase, PARTICLE_INTERVAL_TICKS) != 0L) {
            return;
        }
        if (altar.hasCore() && altar.targetTank != null && isWithinSearchRange(pos, altar.targetTank)) {
            spawnTankAboveAmbientParticles(level, altar.targetTank);
        } else {
            spawnAmbientParticles(level, pos);
        }
    }

    private static boolean isWithinSearchRange(final BlockPos altarPos, final BlockPos tankPos) {
        return Math.abs(tankPos.getX() - altarPos.getX()) <= AltarSacrificeEvents.TANK_SEARCH_RADIUS
                && Math.abs(tankPos.getY() - altarPos.getY()) <= AltarSacrificeEvents.TANK_SEARCH_RADIUS
                && Math.abs(tankPos.getZ() - altarPos.getZ()) <= AltarSacrificeEvents.TANK_SEARCH_RADIUS;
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

    /** 判定到储罐在触及范围内时，随机飞行汇聚粒子仅在储罐盖子上方生成并汇入盖子顶部。 */
    private static void spawnTankAboveAmbientParticles(final Level level, final BlockPos tankPos) {
        final double tx = tankPos.getX() + 0.5d;
        final double ty = tankPos.getY() + VoidManaBurstEntity.TANK_LID_TOP_Y_OFFSET;
        final double tz = tankPos.getZ() + 0.5d;
        final VoidAbsorptionOptions options = new VoidAbsorptionOptions(tx, ty, tz);
        final RandomSource random = level.random;

        for (int i = 0; i < PARTICLE_SPAWN_COUNT; i++) {
            final double dx = (random.nextDouble() * 2.0d - 1.0d) * TANK_ABOVE_SPREAD_XZ;
            final double dy = TANK_ABOVE_MIN_Y + random.nextDouble() * (TANK_ABOVE_MAX_Y - TANK_ABOVE_MIN_Y);
            final double dz = (random.nextDouble() * 2.0d - 1.0d) * TANK_ABOVE_SPREAD_XZ;
            level.addParticle(options, tx + dx, ty + dy, tz + dz, 0.0d, 0.0d, 0.0d);
        }
    }

    public BlockPos getTargetTank() {
        return targetTank;
    }

    public boolean wasClientCircleFormed() {
        return clientCircleWasFormed;
    }

    public void setClientCircleWasFormed(final boolean formed) {
        this.clientCircleWasFormed = formed;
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
