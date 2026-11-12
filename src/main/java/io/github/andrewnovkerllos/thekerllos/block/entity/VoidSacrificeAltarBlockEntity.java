// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 虚无献祭台：台面上悬浮一件献祭物（当前第一条件需要「虚无反应核心」）。
 */
public class VoidSacrificeAltarBlockEntity extends BlockEntity {
    private static final String TAG_HELD = "Held";
    private static final String TAG_TARGET = "TargetTank";

    private ItemStack held = ItemStack.EMPTY;
    /** 当前锁定的储罐；装满或失效后由献祭逻辑重新随机挑选。 */
    private BlockPos targetTank;
    /**
     * 仅客户端渲染使用：上一次喷射球壳粒子的游戏刻。存在方块实体上而不是渲染器里，
     * 因为渲染器实例是全局单例——放渲染器里会变成所有祭台共用一个计数器。
     */
    private long lastShellSpawnTick = Long.MIN_VALUE;

    public VoidSacrificeAltarBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.VOID_SACRIFICE_ALTAR_BE.get(), pos, state);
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

    public long getLastShellSpawnTick() {
        return lastShellSpawnTick;
    }

    public void setLastShellSpawnTick(final long tick) {
        this.lastShellSpawnTick = tick;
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
