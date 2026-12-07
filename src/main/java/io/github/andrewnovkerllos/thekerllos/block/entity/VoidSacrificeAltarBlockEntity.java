// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.particle.VoidAbsorptionOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 虚无献祭台：台面上悬浮一件献祭物（当前第一条件需要「虚无反应核心」）。
 */
public class VoidSacrificeAltarBlockEntity extends BlockEntity {
    private static final String TAG_HELD = "Held";
    private static final String TAG_TARGET = "TargetTank";
    private static final double HOVER_Y = 1.37d;
    /** 虚无汇聚粒子生成节拍（每 4 刻生成一轮，整体节奏舒缓）。 */
    private static final long PARTICLE_INTERVAL_TICKS = 4L;
    private static final int PARTICLE_SPAWN_COUNT = 2;
    private static final double SPREAD_XZ = 0.55d;
    private static final double SPREAD_Y = 0.35d;
    private static final double MIN_SPAWN_RADIUS = 0.40d;

    private ItemStack held = ItemStack.EMPTY;
    /** 当前锁定的储罐；装满或失效后由献祭逻辑重新随机挑选。 */
    private BlockPos targetTank;

    public VoidSacrificeAltarBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.VOID_SACRIFICE_ALTAR_BE.get(), pos, state);
    }

    /**
     * 客户端定期在悬浮献祭物周围生成缓慢汇聚的虚无吸收粒子（风格与富集池保持一致），
     * 与 BER 渲染和光影阴影 Pass 隔离。
     */
    public static void clientTick(final Level level, final BlockPos pos, final BlockState state,
                                  final VoidSacrificeAltarBlockEntity altar) {
        if (!level.isClientSide || altar.held.isEmpty()) {
            return;
        }
        final long phase = Math.floorMod(pos.hashCode(), PARTICLE_INTERVAL_TICKS);
        if (Math.floorMod(level.getGameTime() + phase, PARTICLE_INTERVAL_TICKS) != 0L) {
            return;
        }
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

    public BlockPos getTargetTank() {
        return targetTank;
    }

    public void setTargetTank(final BlockPos pos) {
        this.targetTank = pos == null ? null : pos.immutable();
        setChanged();
    }

    public ItemStack getHeld() {
        return held;
    }

    public void setHeld(final ItemStack stack) {
        this.held = stack;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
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
        // 始终写入，空台面也能把「已取走」同步给客户端。
        tag.put(TAG_HELD, held.save(new CompoundTag()));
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
