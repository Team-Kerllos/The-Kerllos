// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 虚无仪式台的方块实体：中央 3×3 九宫格共 9 个可交互输入槽（外圈 8 格在 GUI 中只读镜像
 * 多方块结构内对应 8 座虚无仪式基座上的物品，不重复存盘）。不引用任何 LDLib2 类型——GUI
 * 的构建全部在 {@link DemoGuiBridge}（仅当实例装有 ldlib2 时才被加载）。
 */
public class DemoCraftingBlockEntity extends BlockEntity {
    public static final int SLOT_COUNT = 9;
    /**
     * 旧版 17 槽按 7×7 菱形行序（r0:{3}, r1:{1,5}, r2:{2,3,4}, r3:{0,2,3,4,6}, r4:{2,3,4}, r5:{1,5}, r6:{3}）
     * 绑定时，中央 3×3 对应的旧槽位索引；其余 8 槽（0,1,2,6,10,14,15,16）为旧外圈槽位。
     */
    private static final int[] LEGACY_CENTER_TO_NEW = {3, 4, 5, 7, 8, 9, 11, 12, 13};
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

    /** 客户端专用：记录上一刻虚无仪式阵是否已成型，用于初次成型时立即触发顶部法阵粒子，不写入 NBT。 */
    private transient boolean clientArrayWasFormed;
    /** 客户端专用：上次校验虚无仪式阵成型状态的客户端游戏刻，用于节流校验与 O(1) 粒子守卫，不写入 NBT。 */
    private transient long clientLastArrayCheckTick = Long.MIN_VALUE;

    public DemoCraftingBlockEntity(final BlockPos pos, final BlockState state) {
        super(DemoRegistry.DEMO_BLOCK_ENTITY.get(), pos, state);
    }

    public boolean wasClientArrayFormed() {
        return clientArrayWasFormed;
    }

    public void setClientArrayWasFormed(final boolean formed) {
        this.clientArrayWasFormed = formed;
    }

    public long getClientLastArrayCheckTick() {
        return clientLastArrayCheckTick;
    }

    public void setClientLastArrayCheckTick(final long tick) {
        this.clientLastArrayCheckTick = tick;
    }

    /** 客户端每刻驱动成型「虚无仪式阵」顶部悬空法阵粒子（破坏即停，服务端不执行）。 */
    public static void clientTick(final Level level, final BlockPos pos, final BlockState state,
                                  final DemoCraftingBlockEntity table) {
        if (!level.isClientSide) {
            return;
        }
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            io.github.andrewnovkerllos.thekerllos.client.VoidRitualArrayClientEffects.tick(level, pos, table);
        }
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
            if (savedSize > SLOT_COUNT) {
                migrateLegacyLayout(saved, savedSize);
            } else {
                final CompoundTag itemsTag = saved.copy();
                itemsTag.putInt("Size", SLOT_COUNT);
                items.deserializeNBT(itemsTag);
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

    /** 弹出所有尚未落地的旧版外圈/超界槽位物品（供 onLoad 与方块被破坏时兜底调用）。 */
    public void dropPendingLegacyDrops(final Level targetLevel, final BlockPos pos) {
        if (targetLevel.isClientSide || pendingLegacyDrops.isEmpty()) {
            return;
        }
        // 返还旧库存不受 doTileDrops 影响。生成成功后才移除待返还记录。
        final var pending = pendingLegacyDrops.iterator();
        while (pending.hasNext()) {
            final ItemStack stack = pending.next();
            final ItemEntity drop = new ItemEntity(targetLevel, pos.getX() + 0.5d,
                    pos.getY() + 0.8d, pos.getZ() + 0.5d, stack.copy());
            drop.setDefaultPickUpDelay();
            if (targetLevel.addFreshEntity(drop)) {
                pending.remove();
                setChanged();
                LOGGER.warn("Void ritual table at {} migrated legacy outer/overflow item -> {}", pos, stack);
            }
        }
    }

    /**
     * 旧 17 槽存档精确迁移：旧中央 3×3（{3,4,5,7,8,9,11,12,13}）按行序迁入新槽 0..8，
     * 旧外圈 8 槽（{0,1,2,6,10,14,15,16}）及其他超界槽位转入 {@link #pendingLegacyDrops} 弹出。
     */
    private void migrateLegacyLayout(final CompoundTag saved, final int savedSize) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            items.setStackInSlot(i, ItemStack.EMPTY);
        }
        if (!saved.contains("Items", Tag.TAG_LIST)) {
            return;
        }
        final ListTag list = saved.getList("Items", Tag.TAG_COMPOUND);
        // 上限防止恶意伪造超大 Size + 超长列表；正常旧档最多 17 槽。
        final int maxEntries = Math.min(list.size(), 64);
        final Map<Integer, ItemStack> byOldSlot = new LinkedHashMap<>();
        for (int i = 0; i < maxEntries; i++) {
            final CompoundTag entry = list.getCompound(i);
            final int slot = entry.getInt("Slot");
            if (slot < 0 || slot >= savedSize) {
                continue;
            }
            final ItemStack stack = ItemStack.of(entry);
            if (!stack.isEmpty()) {
                byOldSlot.put(slot, stack);
            }
        }
        for (int newSlot = 0; newSlot < SLOT_COUNT; newSlot++) {
            final ItemStack centerStack = byOldSlot.remove(LEGACY_CENTER_TO_NEW[newSlot]);
            if (centerStack != null && !centerStack.isEmpty()) {
                items.setStackInSlot(newSlot, centerStack);
            }
        }
        for (final ItemStack outerStack : byOldSlot.values()) {
            if (!outerStack.isEmpty()) {
                pendingLegacyDrops.add(outerStack);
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
