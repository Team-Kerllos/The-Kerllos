// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.demo;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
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
import java.util.UUID;

/**
 * 仪式台（本源仪式台 / 虚无仪式台）共用的方块实体：中央 3×3 九宫格共 9 个可交互输入槽
 * （本源外圈 12 格 / 虚无外圈 8 格在 GUI 中只读镜像结构内对应仪式基座上的物品，不重复存盘）。
 * 旧版独立 21 槽本源存档与 17 槽虚无存档加载时均自动将中央 3×3 迁入 0..8 槽、旧外圈物品安全弹出不丢失。
 * 不引用任何 LDLib2 类型——GUI 的构建全部在 {@link DemoGuiBridge}（仅当实例装有 ldlib2 时才被加载）。
 */
public class DemoCraftingBlockEntity extends BlockEntity {
    public static final int SLOT_COUNT = 9;
    /**
     * 旧版虚无 17 槽按 7×7 菱形行序（r0:{3}, r1:{1,5}, r2:{2,3,4}, r3:{0,2,3,4,6}, r4:{2,3,4}, r5:{1,5}, r6:{3}）
     * 绑定时，中央 3×3 对应的旧槽位索引；其余 8 槽（0,1,2,6,10,14,15,16）为旧外圈槽位。
     */
    private static final int[] LEGACY_VOID_CENTER_TO_NEW = {3, 4, 5, 7, 8, 9, 11, 12, 13};
    /**
     * 旧版单台本源 21 槽按 3/5/5/5/3 行序绑定时，中央 3×3 对应的旧槽位索引；
     * 其余 12 槽（0,1,2,3,7,8,12,13,17,18,19,20）为旧外圈槽位。
     */
    private static final int[] LEGACY_SOURCE_CENTER_TO_NEW = {4, 5, 6, 9, 10, 11, 14, 15, 16};
    private static final String ITEMS_TAG = "items";
    private static final String LEGACY_DROPS_TAG = "legacy_drops";
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int DURATION = 100;
    private long retryAt;
    private UUID ritual;
    private int remaining;
    private ItemStack product = ItemStack.EMPTY;
    private final Map<Integer, ItemStack> remainders = new LinkedHashMap<>();
    private final List<ItemStack> committedInputs = new ArrayList<>();
    /** 虚无仪式启动时从柱顶各储罐实际扣取的虚无魔力，用于中途取消时尽量退回原储罐。 */
    private final Map<BlockPos, Integer> drainedTanks = new LinkedHashMap<>();
    private final ItemStackHandler items;
    private LazyOptional<IItemHandler> itemsCapability;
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
        super(state.is(DemoRegistry.SOURCE_TABLE.get())
                ? DemoRegistry.SOURCE_BLOCK_ENTITY.get() : DemoRegistry.DEMO_BLOCK_ENTITY.get(), pos, state);
        items = new ItemStackHandler(SLOT_COUNT) {
            @Override
            protected void onContentsChanged(final int slot) {
                setChanged();
            }
        };
        itemsCapability = LazyOptional.of(() -> items);
    }

    public boolean isBusy() {
        return remaining > 0;
    }

    public ItemStack getResult() {
        return isBusy() ? ItemStack.EMPTY : product;
    }

    public boolean ownsRitual(UUID id) {
        return isBusy() && id != null && id.equals(ritual);
    }

    UUID beginRitual(ItemStack result, List<ItemStack> inputs, Map<Integer, ItemStack> pending,
                     Map<BlockPos, Integer> tankDrains) {
        ritual = UUID.randomUUID();
        remainders.clear();
        remainders.putAll(pending);
        committedInputs.clear();
        committedInputs.addAll(inputs);
        drainedTanks.clear();
        drainedTanks.putAll(tankDrains);
        remaining = DURATION;
        product = result;
        syncRitual();
        return ritual;
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, DemoCraftingBlockEntity table) {
        if (!table.isBusy()) return;
        if (table.remaining == 1) {
            if (level.getGameTime() < table.retryAt) return;
            var outcome = RitualCrafting.settle(table, table.ritual, false);
            if (outcome == RitualCrafting.Settlement.WAIT) {
                table.retryAt = level.getGameTime() + 10;
                return;
            }
            table.ritual = null;
            if (outcome == RitualCrafting.Settlement.CANCEL) {
                table.dropRitualContents(level, pos);
                table.syncRitual();
                return;
            }
            table.remaining = 0;
            table.committedInputs.clear();
            table.drainedTanks.clear();
            RitualCrafting.finishRemainders(table, table.remainders);
            table.syncRitual();
            RitualEffects.complete(level, pos);
        } else {
            table.remaining--;
            RitualEffects.pulse(level, pos, DURATION - table.remaining);
            table.setChanged();
        }
    }

    ItemStack takeResult() {
        if (isBusy()) return ItemStack.EMPTY;
        ItemStack result = product;
        product = ItemStack.EMPTY;
        syncRitual();
        return result;
    }

    void dropRitualContents(Level world, BlockPos pos) {
        if (isBusy()) {
            RitualCrafting.settle(this, ritual, true);
            RitualCrafting.refundTanks(world, drainedTanks);
            ritual = null;
            for (ItemStack stack : committedInputs) spawnUnconditionalDrop(world, pos, stack);
        } else if (!product.isEmpty()) {
            spawnUnconditionalDrop(world, pos, product);
        }
        committedInputs.clear();
        remainders.clear();
        drainedTanks.clear();
        remaining = 0;
        product = ItemStack.EMPTY;
    }

    /** 显式构造掉落物实体，确保仪式原料、成品与副产物退还不因 doTileDrops=false 被静默吞没。 */
    static void spawnUnconditionalDrop(final Level world, final BlockPos pos, final ItemStack stack) {
        if (world == null || world.isClientSide || stack.isEmpty()) {
            return;
        }
        final ItemEntity drop = new ItemEntity(world,
                pos.getX() + 0.5d, pos.getY() + 0.5d, pos.getZ() + 0.5d, stack.copy());
        drop.setDefaultPickUpDelay();
        world.addFreshEntity(drop);
    }

    private void syncRitual() {
        setChanged();
        if (level instanceof ServerLevel server) server.getChunkSource().blockChanged(worldPosition);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Running", isBusy());
        tag.put("Display", getResult().save(new CompoundTag()));
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        remaining = tag.getBoolean("Running") ? 1 : 0;
        product = ItemStack.of(tag.getCompound("Display"));
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() == null) return;
        boolean running = isBusy();
        handleUpdateTag(packet.getTag());
        if (running && !getResult().isEmpty() && level != null && level.isClientSide
                && net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            io.github.andrewnovkerllos.thekerllos.client.RitualBeams.burst(worldPosition, isSource());
        }
    }

    public boolean isSource() {
        return getType() == DemoRegistry.SOURCE_BLOCK_ENTITY.get();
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

    /** 客户端每刻驱动成型仪式阵（本源/虚无）顶部悬空法阵或旋涡粒子（破坏即停，服务端不执行）。 */
    public static void clientTick(final Level level, final BlockPos pos, final BlockState state,
                                  final DemoCraftingBlockEntity table) {
        if (!level.isClientSide) {
            return;
        }
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            if (table.isBusy()) {
                io.github.andrewnovkerllos.thekerllos.client.RitualBeams.tick(level, pos, table.isSource());
            }
            if (table.isSource()) {
                io.github.andrewnovkerllos.thekerllos.client.SourceRitualArrayClientEffects.tick(level, pos, table);
            } else {
                io.github.andrewnovkerllos.thekerllos.client.VoidRitualArrayClientEffects.tick(level, pos, table);
            }
        }
    }

    /** 界面与物品能力共用同一份库存。 */
    public ItemStackHandler getItems() {
        return items;
    }

    @Override
    protected void saveAdditional(final CompoundTag tag) {
        super.saveAdditional(tag);
        if (!product.isEmpty()) {
            tag.put("Product", product.save(new CompoundTag()));
            tag.putInt("Remaining", remaining);
            if (ritual != null) tag.putUUID("RitualId", ritual);
            ListTag inputs = new ListTag();
            for (ItemStack stack : committedInputs) inputs.add(stack.save(new CompoundTag()));
            tag.put("Committed", inputs);
            ListTag outputs = new ListTag();
            remainders.forEach((slot, item) -> {
                var entry = item.save(new CompoundTag());
                entry.putInt("Slot", slot);
                outputs.add(entry);
            });
            tag.put("Remainders", outputs);
            if (!drainedTanks.isEmpty()) {
                ListTag tanks = new ListTag();
                drainedTanks.forEach((tankPos, amount) -> {
                    if (amount > 0) {
                        CompoundTag entry = new CompoundTag();
                        entry.putLong("Pos", tankPos.asLong());
                        entry.putInt("Amount", amount);
                        tanks.add(entry);
                    }
                });
                if (!tanks.isEmpty()) {
                    tag.put("DrainedTanks", tanks);
                }
            }
        }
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
        retryAt = 0;
        ritual = tag.hasUUID("RitualId") ? tag.getUUID("RitualId") : null;
        product = ItemStack.of(tag.getCompound("Product"));
        remaining = product.isEmpty() ? 0 : Math.max(0, Math.min(DURATION, tag.getInt("Remaining")));
        committedInputs.clear();
        remainders.clear();
        drainedTanks.clear();
        if (isBusy()) {
            for (Tag output : tag.getList("Remainders", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) output;
                remainders.put(entry.getInt("Slot"), ItemStack.of(entry));
            }
            for (Tag input : tag.getList("Committed", Tag.TAG_COMPOUND)) {
                committedInputs.add(ItemStack.of((CompoundTag) input));
            }
            for (Tag drained : tag.getList("DrainedTanks", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) drained;
                int amount = entry.getInt("Amount");
                if (amount > 0) {
                    drainedTanks.put(BlockPos.of(entry.getLong("Pos")), amount);
                }
            }
        }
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
        // 两种仪式台自身库存固定为中央 9 槽；旧版 17/21 槽存档按对应布局精确迁移，防篡改 Size 缩容或丢物。
        final CompoundTag saved = tag.getCompound(ITEMS_TAG);
        final int savedSize = saved.getInt("Size");
        if (savedSize > SLOT_COUNT) {
            migrateLegacyLayout(saved, savedSize,
                    isSource() ? LEGACY_SOURCE_CENTER_TO_NEW : LEGACY_VOID_CENTER_TO_NEW);
        } else {
            final CompoundTag itemsTag = saved.copy();
            itemsTag.putInt("Size", SLOT_COUNT);
            items.deserializeNBT(itemsTag);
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
                LOGGER.warn("{} at {} migrated legacy outer/overflow item -> {}",
                        isSource() ? "Source ritual table" : "Void ritual table", pos, stack);
            }
        }
    }

    /**
     * 旧版多槽存档（虚无 17 槽 / 本源 21 槽）精确迁移：中央 3×3 按行序迁入新槽 0..8，
     * 旧外圈及其他超界槽位转入 {@link #pendingLegacyDrops} 弹出。
     */
    private void migrateLegacyLayout(final CompoundTag saved, final int savedSize, final int[] centerMap) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            items.setStackInSlot(i, ItemStack.EMPTY);
        }
        if (!saved.contains("Items", Tag.TAG_LIST)) {
            return;
        }
        final ListTag list = saved.getList("Items", Tag.TAG_COMPOUND);
        // 上限防止恶意伪造超大 Size + 超长列表；正常旧档最多 21 槽。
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
            final ItemStack centerStack = byOldSlot.remove(centerMap[newSlot]);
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
