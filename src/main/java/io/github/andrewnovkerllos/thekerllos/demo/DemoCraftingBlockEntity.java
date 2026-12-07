// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * 虚无仪式台的方块实体：中央 3×3 九宫格共 9 个可交互输入槽（外圈 8 格在 GUI 中只读镜像
 * 多方块结构内对应 8 座虚无仪式基座上的物品，不重复存盘）。不引用任何 LDLib2 类型——GUI
 * 的构建全部在 {@link DemoGuiBridge}（仅当实例装有 ldlib2 时才被加载）。
 */
public class DemoCraftingBlockEntity extends BlockEntity {
    public static final int SLOT_COUNT = 9;
    private static final String ITEMS_TAG = "items";
    private static final String LEGACY_DROPS_TAG = "legacy_drops";
    private static final Logger LOGGER = LogUtils.getLogger();

    private final ItemStackHandler items = new ItemStackHandler(SLOT_COUNT) {
        @Override
        protected void onContentsChanged(final int slot) {
            setChanged();
        }
    };
    private LazyOptional<IItemHandler> itemsCapability = LazyOptional.of(() -> items);
    /**
     * 旧 17 槽存档升级迁移暂存列表：区块从磁盘加载触发 {@link #load} 时 {@code level} 仍为 null，
     * 必须暂存并在 {@link #onLoad} 注入 {@link ServerLevel} 后弹出，避免旧槽物品静默丢失。
     */
    private final List<ItemStack> pendingLegacyDrops = new ArrayList<>();

    public DemoCraftingBlockEntity(final BlockPos pos, final BlockState state) {
        super(DemoRegistry.DEMO_BLOCK_ENTITY.get(), pos, state);
    }

    /** The 9 center-grid inventory slots backing the GUI (shared by the server menu and the client UI). */
    public ItemStackHandler getItems() {
        return items;
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(ITEMS_TAG, items.serializeNBT());
        if (!pendingLegacyDrops.isEmpty()) {
            final ListTag pendingTag = new ListTag();
            for (final ItemStack stack : pendingLegacyDrops) {
                if (!stack.isEmpty()) {
                    pendingTag.add(stack.save(new CompoundTag()));
                }
            }
            if (!pendingTag.isEmpty()) {
                tag.put(LEGACY_DROPS_TAG, pendingTag);
            }
        }
    }

    @Override
    public void load(final CompoundTag tag) {
        super.load(tag);
        pendingLegacyDrops.clear();
        if (tag.contains(LEGACY_DROPS_TAG, Tag.TAG_LIST)) {
            final ListTag pendingTag = tag.getList(LEGACY_DROPS_TAG, Tag.TAG_COMPOUND);
            for (int i = 0; i < pendingTag.size(); i++) {
                final ItemStack stack = ItemStack.of(pendingTag.getCompound(i));
                if (!stack.isEmpty()) {
                    pendingLegacyDrops.add(stack);
                }
            }
        }
        // Guard against missing/wrongly-typed items tags or forged Size values that would resize
        // the handler to <9 (GUI OOB), <0 (chunk load crash), or huge sizes (OOM).
        if (tag.contains(ITEMS_TAG, Tag.TAG_COMPOUND)) {
            final CompoundTag saved = tag.getCompound(ITEMS_TAG);
            final int savedSize = saved.contains("Size", Tag.TAG_INT) ? saved.getInt("Size") : SLOT_COUNT;
            final CompoundTag itemsTag = saved.copy();
            itemsTag.putInt("Size", SLOT_COUNT);
            items.deserializeNBT(itemsTag);
            if (savedSize > SLOT_COUNT && saved.contains("Items", Tag.TAG_LIST)) {
                collectLegacyOverflowSlots(saved.getList("Items", Tag.TAG_COMPOUND), savedSize);
            }
        } else {
            for (int i = 0; i < SLOT_COUNT; i++) {
                items.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        // 若是已加载到服务端的方块实体收到热 load（此时 level 非空），立即弹出迁移物品；
        // 若是区块从磁盘反序列化（此时 level 为 null），则留给 onLoad() 在服务端安全弹出。
        if (!pendingLegacyDrops.isEmpty() && level instanceof ServerLevel serverLevel) {
            flushPendingLegacyDrops(serverLevel);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!pendingLegacyDrops.isEmpty() && level instanceof ServerLevel serverLevel) {
            // 区块加载回调中直接 addFreshEntity 可能触碰加载中区块，延后到服务端主循环安全弹出。
            serverLevel.getServer().execute(() -> {
                if (!isRemoved() && level == serverLevel && !pendingLegacyDrops.isEmpty()) {
                    flushPendingLegacyDrops(serverLevel);
                }
            });
        }
    }

    /** 弹出所有尚未落地的旧版超界槽位物品（供 onLoad 与方块被破坏时兜底调用）。 */
    public void dropPendingLegacyDrops(final Level targetLevel, final BlockPos pos) {
        if (targetLevel.isClientSide || pendingLegacyDrops.isEmpty()) {
            return;
        }
        final List<ItemStack> toDrop = new ArrayList<>(pendingLegacyDrops);
        pendingLegacyDrops.clear();
        for (final ItemStack stack : toDrop) {
            if (!stack.isEmpty()) {
                Block.popResource(targetLevel, pos, stack);
                LOGGER.warn("Void ritual table at {} migrated legacy overflow item -> {}", pos, stack);
            }
        }
        setChanged();
    }

    private void collectLegacyOverflowSlots(final ListTag list, final int savedSize) {
        // 上限防止恶意伪造超大 Size + 超长列表；正常旧档最多 17 槽。
        final int maxEntries = Math.min(list.size(), 64);
        for (int i = 0; i < maxEntries; i++) {
            final CompoundTag entry = list.getCompound(i);
            final int slot = entry.getInt("Slot");
            if (slot < SLOT_COUNT || slot >= savedSize) {
                continue;
            }
            final ItemStack stack = ItemStack.of(entry);
            if (!stack.isEmpty()) {
                pendingLegacyDrops.add(stack);
            }
        }
    }

    private void flushPendingLegacyDrops(final ServerLevel serverLevel) {
        dropPendingLegacyDrops(serverLevel, worldPosition);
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
