// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 虚无仪式台的方块实体：17 个输入槽（布局取自设计表 AC9:AK17，中央 3×3 加外圈 8 个菱形位），
 * 物品用普通 ItemStackHandler 存盘。不引用任何 LDLib2 类型——GUI 的构建全部在
 * {@link DemoGuiBridge}（仅当实例装有 ldlib2 时才被加载）。
 */
public class DemoCraftingBlockEntity extends BlockEntity {
    private static final int SLOT_COUNT = 17;
    private static final String ITEMS_TAG = "items";

    private final ItemStackHandler items = new ItemStackHandler(SLOT_COUNT) {
        @Override
        protected void onContentsChanged(final int slot) {
            setChanged();
        }
    };
    private LazyOptional<IItemHandler> itemsCapability = LazyOptional.of(() -> items);

    public DemoCraftingBlockEntity(final BlockPos pos, final BlockState state) {
        super(DemoRegistry.DEMO_BLOCK_ENTITY.get(), pos, state);
    }

    /** The 17 inventory slots backing the GUI (shared by the server menu and the client UI). */
    public ItemStackHandler getItems() {
        return items;
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(ITEMS_TAG, items.serializeNBT());
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        // Guard against missing/wrongly-typed items tags or forged Size values that would resize
        // the handler to <17 (GUI OOB), <0 (chunk load crash), or huge sizes (OOM).
        if (tag.contains(ITEMS_TAG, Tag.TAG_COMPOUND)) {
            final CompoundTag itemsTag = tag.getCompound(ITEMS_TAG).copy();
            itemsTag.putInt("Size", SLOT_COUNT);
            items.deserializeNBT(itemsTag);
        } else {
            for (int i = 0; i < SLOT_COUNT; i++) {
                items.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull final Capability<T> capability,
                                             @Nullable final Direction side) {
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            return itemsCapability.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemsCapability.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemsCapability = LazyOptional.of(() -> items);
    }

    /** Convenience for callers that need the block entity through the registry object. */
    public static DemoCraftingBlockEntity at(final net.minecraft.world.level.Level level, final BlockPos pos) {
        return level.getBlockEntity(pos) instanceof DemoCraftingBlockEntity demo ? demo : null;
    }
}
