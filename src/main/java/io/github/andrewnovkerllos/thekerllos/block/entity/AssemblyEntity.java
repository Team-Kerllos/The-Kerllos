// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.block.entity;

import io.github.andrewnovkerllos.thekerllos.TheKerllos;
import io.github.andrewnovkerllos.thekerllos.block.AssemblyMenu;
import io.github.andrewnovkerllos.thekerllos.item.GravityStaffItem;
import io.github.andrewnovkerllos.thekerllos.mana.ManaConservation;
import io.github.andrewnovkerllos.thekerllos.multiblock.ConstructAssemblyArray;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.List;

public final class AssemblyEntity extends BlockEntity implements MenuProvider {
    public static final int DURATION = 160;
    public final boolean table;
    public final SimpleContainer items;
    private ItemStack result = ItemStack.EMPTY;
    private boolean formed;
    private CompoundTag materialMana = new CompoundTag();

    public void setMaterialMana(net.minecraft.world.item.ItemStack stack) {
        materialMana = io.github.andrewnovkerllos.thekerllos.mana.ManaStorage.peekItemTag(stack).copy();
        setChanged();
    }

    private long start = -1;
    // 仅客户端记录本次成功出货的时刻，不存档，也不随取件清空。
    private long completionTime = -1;
    public long completionTime() { return completionTime; }
    private boolean loading;

    public AssemblyEntity(BlockPos pos, BlockState state) {
        super(TheKerllos.ASSEMBLY_BE.get(), pos, state);
        table = state.is(TheKerllos.CONSTRUCT_ASSEMBLY_TABLE.get());
        items = new SimpleContainer(table ? 9 : 1);
        items.addListener(c -> {
            if (loading || level == null || level.isClientSide) return;
            setChanged();
            if (!table) sync();
        });
    }

    public boolean formed() { return formed; }
    public boolean running() { return start >= 0; }
    public long startTime() { return start; }
    public ItemStack result() { return result; }

    public AssemblyEntity stand(int index) {
        BlockPos pos = worldPosition.offset(ConstructAssemblyArray.STANDS.get(index));
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AssemblyEntity tile
                && !tile.table ? tile : null;
    }

    private boolean locked() {
        for (var offset : ConstructAssemblyArray.STANDS) {
            BlockPos pos = worldPosition.subtract(offset);
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AssemblyEntity tile
                    && tile.table && tile.running()) return true;
        }
        return false;
    }

    public void exchange(Player player) {
        if (table || level == null || level.isClientSide || locked()) return;
        ItemStack held = player.getMainHandItem();
        ItemStack old = items.getItem(0);
        if (held.isEmpty() || player.isShiftKeyDown()) {
            if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(items.removeItem(0, old.getCount()));
            return;
        }
        if (!old.isEmpty() && !ItemStack.isSameItemSameTags(old, held)) return;
        int count = Math.min(held.getCount(), Math.min(64, held.getMaxStackSize()) - old.getCount());
        if (count <= 0) return;
        ItemStack next = held.copyWithCount(old.getCount() + count);
        if (!player.getAbilities().instabuild) held.shrink(count);
        items.setItem(0, next);
    }

    public void collect(Player player) {
        if (level == null || level.isClientSide || result.isEmpty()) return;
        var taken = result;
        result = ItemStack.EMPTY;
        sync();
        player.getInventory().placeItemBackInInventory(taken);
    }

    public boolean checkStructure() {
        boolean valid = table && level != null && ConstructAssemblyArray.formed(level, worldPosition);
        if (formed != valid || (!valid && running())) {
            formed = valid;
            if (!valid) start = -1;
            sync();
        }
        return valid;
    }

    public static final class Recipe {
        static final Item ALLOY = TheKerllos.DIORITE_ALLOY_INGOT.get();
        static final Item GOLD = TheKerllos.MOLTEN_GOLD_INGOT.get();
        public static final List<Item> GRID = List.of(
                GOLD, TheKerllos.REDGLOW_CRYSTAL_BLOCK_ITEM.get(), GOLD,
                ALLOY, Items.ENCHANTING_TABLE, ALLOY,
                ALLOY, TheKerllos.CONSTRUCTION_CORE.get(), ALLOY);
        public static final List<Item> OUTER = List.of(TheKerllos.SOURCE_GILDED_INGOT.get(),
                TheKerllos.SOURCE_CRYSTAL.get(), TheKerllos.CONSTRUCTION_CORE.get(),
                TheKerllos.CONSTRUCTION_CRYSTAL.get(), TheKerllos.VOID_REACTION_CORE.get(),
                TheKerllos.VOID_OBSIDIAN_ITEM.get(), TheKerllos.DISORDER_CRYSTAL.get(),
                TheKerllos.POWERED_REDGLOW_MIXED_DUST.get());
    }

    // 预检与结算走同一条路径。始终保留原料，直至最后一刻再统一扣除。
    private ItemStack assemble(boolean consume) {
        long[] totals = new long[4];
        for (int i = 0; i < 9; i++) {
            ItemStack stack = items.getItem(i);
            if (!stack.is(Recipe.GRID.get(i))) return ItemStack.EMPTY;
            ManaConservation.addItemMana(totals, stack);
        }
        var missing = new HashSet<>(Recipe.OUTER);
        for (int i = 0; i < 12; i++) {
            var tile = stand(i);
            if (tile == null) return ItemStack.EMPTY;
            var stack = tile.items.getItem(0);
            if (stack.isEmpty()) continue;
            if (!missing.remove(stack.getItem())) return ItemStack.EMPTY;
            ManaConservation.addItemMana(totals, stack);
        }
        if (!missing.isEmpty()) return ItemStack.EMPTY;
        var output = ManaConservation.applyExact(new ItemStack(TheKerllos.THREE_PHASE_ETCHING_TABLE.get()), totals);
        if (consume && !output.isEmpty()) {
            for (int i = 0; i < 9; i++) items.removeItem(i, 1);
            for (int i = 0; i < 12; i++) stand(i).items.removeItem(0, 1);
        }
        return output;
    }

    public void activate(Player player) {
        if (!table || level == null || level.isClientSide || running() || !result.isEmpty()) return;
        var staff = player.getMainHandItem();
        if (!(staff.getItem() instanceof GravityStaffItem) || GravityStaffItem.modelForm(staff) != 0.75F) {
            player.displayClientMessage(Component.literal("需要衍构形态的引力法杖"), true);
        } else if (!checkStructure()) {
            player.displayClientMessage(Component.literal("衍构装配阵尚未成型"), true);
        } else if (assemble(false).isEmpty()) {
            player.displayClientMessage(Component.literal("请检查中央配方、外围材料及魔力上限"), true);
        } else {
            start = level.getGameTime();
            sync();
            level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, .7F, 1.3F);
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, AssemblyEntity tile) {
        if (level.isClientSide) {
            if (tile.formed) io.github.andrewnovkerllos.thekerllos.client.AssemblyEffects.tick(tile);
            return;
        }
        if (!tile.running()) {
            if ((level.getGameTime() + pos.asLong()) % 20 == 0) tile.checkStructure();
            return;
        }
        if (!tile.checkStructure()) return;
        if (level.getGameTime() - tile.start < DURATION) return;
        tile.result = tile.assemble(true);
        tile.start = -1;
        tile.sync();
        if (!tile.result.isEmpty()) {
            level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, .8F, 1.5F);
        }
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new AssemblyMenu(id, inventory, this);
    }

    private void sync() {
        setChanged();
        if (level instanceof ServerLevel server && !isRemoved()) {
            var packet = getUpdatePacket();
            for (var player : server.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition), false)) {
                player.connection.send(packet);
            }
        }
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public CompoundTag getUpdateTag() {
        var tag = new CompoundTag();
        tag.putBoolean("Formed", formed);
        tag.putLong("Start", start);
        tag.put("Display", (table ? result : items.getItem(0)).save(new CompoundTag()));
        return tag;
    }

    @Override public void handleUpdateTag(CompoundTag tag) {
        formed = tag.getBoolean("Formed");
        start = tag.getLong("Start");
        var shown = ItemStack.of(tag.getCompound("Display"));
        if (table) result = shown;
        else items.setItem(0, shown);
    }

    @Override public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() == null) return;
        boolean wasRunning = running();
        handleUpdateTag(packet.getTag());
        if (wasRunning && !running() && formed && !result.isEmpty() && level != null) {
            completionTime = level.getGameTime();
        }
    }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!materialMana.isEmpty()) tag.put("MaterialMana", materialMana.copy());
        tag.put("Result", result.save(new CompoundTag()));
        for (int i = 0; i < items.getContainerSize(); i++) {
            tag.put("Slot" + i, items.getItem(i).save(new CompoundTag()));
        }
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        materialMana = tag.getCompound("MaterialMana").copy();
        start = -1;
        formed = false;
        result = ItemStack.of(tag.getCompound("Result"));
        loading = true;
        try {
            for (int i = 0; i < items.getContainerSize(); i++) {
                items.setItem(i, ItemStack.of(tag.getCompound("Slot" + i)));
            }
        } finally {
            loading = false;
        }
    }
}
