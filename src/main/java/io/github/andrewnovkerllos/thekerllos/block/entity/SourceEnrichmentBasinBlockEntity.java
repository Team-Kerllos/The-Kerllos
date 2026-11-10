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

/** Stores the single item resting on the basin shelf. */
public class SourceEnrichmentBasinBlockEntity extends BlockEntity {
    private static final String TAG_HELD = "Held";

    private ItemStack held = ItemStack.EMPTY;

    public SourceEnrichmentBasinBlockEntity(final BlockPos pos, final BlockState state) {
        super(TheKerllos.SOURCE_ENRICHMENT_BASIN_BE.get(), pos, state);
    }

    public ItemStack getHeld() {
        return held;
    }

    public void setHeld(final ItemStack stack) {
        this.held = stack;
        setChanged();
        if (level != null && !level.isClientSide) {
            // UPDATE_CLIENTS only: neighbours do not care, but every tracking client must
            // redraw, including when the shelf becomes empty again.
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(),
                    Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        if (!held.isEmpty()) {
            tag.put(TAG_HELD, held.save(new CompoundTag()));
        }
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        // Type-check the tag: a corrupted save (e.g. /data merge writing a non-compound Held)
        // must not break chunk loading with a ClassCastException-style read.
        held = tag.contains(TAG_HELD, Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound(TAG_HELD)) : ItemStack.EMPTY;
    }

    @Override
    public CompoundTag getUpdateTag() {
        final CompoundTag tag = super.getUpdateTag();
        // Always write the key, even for an empty shelf, so removing an item explicitly
        // clears it on the client instead of leaving the old stack rendered.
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
