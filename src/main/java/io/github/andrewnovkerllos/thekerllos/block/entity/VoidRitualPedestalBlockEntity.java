// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.demo.DemoCraftingBlockEntity;
import io.github.andrewnovkerllos.thekerllos.item.SourceGildedIngotItem;
import net.minecraft.world.level.Level;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 虚无仪式基座的方块实体：台面上方悬浮存放一件物品，并实时同步到客户端渲染。
 */
public class VoidRitualPedestalBlockEntity extends BlockEntity {
    private static final String TAG_HELD = "Held";

    private long lastTemperingTick = Long.MIN_VALUE;
    private long finishedAt = Long.MIN_VALUE;

    public static void tickTempering(Level level, BlockPos pos, BlockState state, VoidRitualPedestalBlockEntity pedestal) {
        if (level.isClientSide) {
            float phase = pedestal.finishPhase(0);
            if (phase > 0) SolarTempering.spiral(level, pos, phase);
            else if (pedestal.finishedAt != Long.MIN_VALUE && level.getGameTime() > pedestal.finishedAt) {
                pedestal.finishedAt = Long.MIN_VALUE;
            }
            return;
        }
        if (pedestal.held.getItem() instanceof SourceGildedIngotItem && pedestal.held.getCount() == 1
                && !pedestal.isLocked() && level instanceof ServerLevel server) {
            pedestal.temper(server, pos);
        }
    }

    private void temper(ServerLevel server, BlockPos pos) {
        if (!SolarTempering.exposed(server, pos)) return;
        int sun = SourceGildedIngotItem.percent(held, true);
        int moon = SourceGildedIngotItem.percent(held, false);
        boolean continuous = lastTemperingTick == server.getGameTime() - 1;
        lastTemperingTick = server.getGameTime();
        if (!SolarTempering.advance(server, pos, held, continuous)) return;
        int newSun = SourceGildedIngotItem.percent(held, true);
        int newMoon = SourceGildedIngotItem.percent(held, false);
        if (newSun == 100 && newMoon == 100) {
            held = SourceGildedIngotItem.finish(held);
            changed();
            server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1F, 1.2F);
        } else if (sun != newSun || moon != newMoon) {
            changed();
        } else {
            // 保证随时存盘，只有可见百分比变化时才同步给客户端。
            server.getChunkAt(pos).setUnsaved(true);
        }
    }

    public float finishPhase(float partialTick) {
        if (finishedAt == Long.MIN_VALUE || level == null || !held.is(TheKerllos.CONFLUENCE_INGOT.get())) return 0;
        float age = level.getGameTime() - finishedAt + partialTick;
        return age >= 0 && age < 20 ? age / 20F : 0;
    }

    private BlockPos owner;
    private UUID ritual;
    private ItemStack afterRitual = ItemStack.EMPTY;
    private ItemStack held = ItemStack.EMPTY;

    public VoidRitualPedestalBlockEntity(final BlockPos pos, final BlockState state) {
        super(state.is(TheKerllos.SOURCE_RITUAL_PEDESTAL.get())
                ? TheKerllos.SOURCE_RITUAL_PEDESTAL_BE.get() : TheKerllos.VOID_RITUAL_PEDESTAL_BE.get(), pos, state);
    }

    public ItemStack getHeld() {
        return held;
    }

    /** 真实物品仍在台面，扣费后的状态只在服务端保存。跨区块时不能因主台未加载而解锁。 */
    public boolean isLocked() {
        if (owner == null) return false;
        if (level == null || level.isClientSide || !level.isLoaded(owner)) return true;
        if (level.getBlockEntity(owner) instanceof DemoCraftingBlockEntity table
                && table.ownsRitual(ritual)) return true;
        release(false);
        return false;
    }

    public void reserve(BlockPos pos, UUID id, ItemStack remainder) {
        lastTemperingTick = Long.MIN_VALUE;
        owner = pos.immutable();
        ritual = id;
        afterRitual = remainder.copy();
        changed();
    }

    public boolean reservedBy(BlockPos pos, UUID id) {
        return pos.equals(owner) && id.equals(ritual);
    }

    public void release(boolean consume) {
        if (consume) held = afterRitual;
        afterRitual = ItemStack.EMPTY;
        owner = null;
        ritual = null;
        changed();
    }

    public void setHeld(final ItemStack stack) {
        if (isLocked()) return;
        lastTemperingTick = Long.MIN_VALUE;
        this.held = (stack == null || stack.isEmpty()) ? ItemStack.EMPTY : stack.copy();
        changed();
    }

    private void changed() {
        setChanged();
        if (level instanceof ServerLevel server) {
            server.getChunkSource().blockChanged(worldPosition);
        }
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            tag.putLong("RitualTable", owner.asLong());
            tag.putUUID("RitualId", ritual);
            tag.put("AfterRitual", afterRitual.save(new CompoundTag()));
        }
        tag.put(TAG_HELD, held.save(new CompoundTag()));
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        lastTemperingTick = Long.MIN_VALUE;
        finishedAt = Long.MIN_VALUE;
        ritual = tag.hasUUID("RitualId") ? tag.getUUID("RitualId") : null;
        owner = ritual == null ? null : BlockPos.of(tag.getLong("RitualTable"));
        afterRitual = ItemStack.of(tag.getCompound("AfterRitual"));
        held = tag.contains(TAG_HELD, Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound(TAG_HELD)) : ItemStack.EMPTY;
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
        if (owner != null) {
            tag.putLong("RitualTable", owner.asLong());
            tag.putUUID("RitualId", ritual);
        }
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
            boolean gilded = held.getItem() instanceof SourceGildedIngotItem;
            load(packet.getTag());
            if (gilded && held.is(TheKerllos.CONFLUENCE_INGOT.get()) && level != null) {
                finishedAt = level.getGameTime();
            }
        }
    }
}
